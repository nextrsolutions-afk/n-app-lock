import Foundation
import Security
import CommonCrypto

enum LocalCredentialKind: String, CaseIterable, Identifiable, Codable {
    case pin = "PIN"
    case pattern = "Pattern"
    case password = "Password"

    var id: String { rawValue }
}

enum LocalCredentialError: LocalizedError {
    case invalidValue(String)
    case randomGenerationFailed
    case derivationFailed
    case noCredential

    var errorDescription: String? {
        switch self {
        case .invalidValue(let message): return message
        case .randomGenerationFailed: return "Could not generate secure random data."
        case .derivationFailed: return "Could not create the credential verifier."
        case .noCredential: return "No app credential has been configured."
        }
    }
}

private struct LocalCredentialRecord: Codable {
    let version: Int
    let kind: LocalCredentialKind
    let salt: Data
    let verifier: Data
    let iterations: Int
}

/// Stores only a salted PBKDF2 verifier in the device-only Keychain. The raw credential is never persisted.
struct LocalCredentialStore {
    private let vault = KeychainVault()
    private let recordKey = "n_app_lock.local_credential.v1"
    private let iterations = 600_000
    private let saltLength = 16
    private let verifierLength = 32

    var hasCredential: Bool {
        do { return try vault.read(for: recordKey) != nil }
        catch { return false }
    }

    func configuredKind() throws -> LocalCredentialKind? {
        guard let data = try vault.read(for: recordKey) else { return nil }
        return try decodeRecord(data).kind
    }

    func save(_ value: String, kind: LocalCredentialKind) throws {
        try Self.validate(value, kind: kind)
        var salt = Data(count: saltLength)
        let randomStatus = salt.withUnsafeMutableBytes { buffer in
            SecRandomCopyBytes(kSecRandomDefault, saltLength, buffer.baseAddress!)
        }
        guard randomStatus == errSecSuccess else { throw LocalCredentialError.randomGenerationFailed }
        let verifier = try Self.derive(value, salt: salt, iterations: iterations, length: verifierLength)
        let record = LocalCredentialRecord(
            version: 1,
            kind: kind,
            salt: salt,
            verifier: verifier,
            iterations: iterations
        )
        try vault.write(try JSONEncoder().encode(record), for: recordKey)
    }

    func verify(_ value: String) throws -> Bool {
        guard let data = try vault.read(for: recordKey) else { throw LocalCredentialError.noCredential }
        let record = try decodeRecord(data)
        try Self.validate(value, kind: record.kind)
        let candidate = try Self.derive(
            value,
            salt: record.salt,
            iterations: record.iterations,
            length: record.verifier.count
        )
        guard candidate.count == record.verifier.count else { return false }
        var difference: UInt8 = 0
        for index in candidate.indices {
            difference |= candidate[index] ^ record.verifier[index]
        }
        return difference == 0
    }

    private func decodeRecord(_ data: Data) throws -> LocalCredentialRecord {
        let record = try JSONDecoder().decode(LocalCredentialRecord.self, from: data)
        guard record.version == 1,
              record.salt.count == saltLength,
              record.verifier.count == verifierLength,
              record.iterations == iterations else {
            throw KeychainVaultError.invalidData
        }
        return record
    }

    private static func validate(_ value: String, kind: LocalCredentialKind) throws {
        switch kind {
        case .pin:
            guard value.count >= 4, value.count <= 6, value.allSatisfy(\.isNumber) else {
                throw LocalCredentialError.invalidValue("PIN must contain 4 to 6 digits. Six digits are recommended.")
            }
        case .pattern:
            let nodes = Array(value)
            guard nodes.count >= 4, nodes.count <= 9,
                  nodes.allSatisfy({ $0.isNumber && ("1"..."9").contains(String($0)) }),
                  Set(nodes).count == nodes.count else {
                throw LocalCredentialError.invalidValue("Pattern must use 4 to 9 different nodes, numbered 1–9.")
            }
        case .password:
            guard value.count >= 8, value.count <= 64,
                  value.contains(where: \.isLetter),
                  value.contains(where: \.isNumber) else {
                throw LocalCredentialError.invalidValue("Password must be 8–64 characters and include letters and numbers.")
            }
        }
    }

    private static func derive(_ value: String, salt: Data, iterations: Int, length: Int) throws -> Data {
        let password = Array(value.utf8)
        var derived = Data(count: length)
        let status = password.withUnsafeBufferPointer { passwordBuffer in
            salt.withUnsafeBytes { saltBuffer in
                derived.withUnsafeMutableBytes { derivedBuffer in
                    passwordBuffer.baseAddress!.withMemoryRebound(to: Int8.self, capacity: password.count) { passwordPointer in
                        CCKeyDerivationPBKDF(
                            CCPBKDFAlgorithm(kCCPBKDF2),
                            passwordPointer,
                            password.count,
                            saltBuffer.bindMemory(to: UInt8.self).baseAddress!,
                            salt.count,
                            CCPseudoRandomAlgorithm(kCCPRFHmacAlgSHA256),
                            UInt32(iterations),
                            derivedBuffer.bindMemory(to: UInt8.self).baseAddress!,
                            length
                        )
                    }
                }
            }
        }
        guard status == kCCSuccess else { throw LocalCredentialError.derivationFailed }
        return derived
    }
}
