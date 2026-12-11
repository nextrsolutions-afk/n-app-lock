import Combine
import Foundation
import FamilyControls
import ManagedSettings

@MainActor
final class FamilyControlsManager: ObservableObject {
    @Published private(set) var selection = FamilyActivitySelection()
    @Published private(set) var isAuthorized = false
    @Published private(set) var recentActivity: [String] = []
    @Published private(set) var protectionEnabled = false
    @Published private(set) var secureStorageAvailable = true

    private let settingsStore = ManagedSettingsStore()
    private let selectionVault = KeychainVault()
    private let selectionKey = "n_app_lock.family_activity_selection.v1"
    private let protectionEnabledKey = "n_app_lock.protection_enabled.v1"

    init() {
        do {
            if let storedState = try selectionVault.read(for: protectionEnabledKey) {
                if storedState.count == 1, let value = storedState.first, value == 0 || value == 1 {
                    protectionEnabled = value == 1
                } else {
                    secureStorageAvailable = false
                    protectionEnabled = true
                }
            } else {
                let legacyValue = UserDefaults.standard.object(forKey: protectionEnabledKey) as? Bool ?? false
                protectionEnabled = legacyValue
                do {
                    try selectionVault.write(Data([legacyValue ? 1 : 0]), for: protectionEnabledKey)
                    UserDefaults.standard.removeObject(forKey: protectionEnabledKey)
                } catch {
                    secureStorageAvailable = false
                    protectionEnabled = true
                }
            }
        } catch {
            // Do not interpret Keychain errors as "protection disabled" or missing data.
            secureStorageAvailable = false
            protectionEnabled = true
        }

        recentActivity = UserDefaults.standard.stringArray(forKey: "n_app_lock.ios_activity.v1") ?? []
        isAuthorized = AuthorizationCenter.shared.authorizationStatus == .approved

        do {
            if let data = try selectionVault.read(for: selectionKey) {
                selection = try JSONDecoder().decode(FamilyActivitySelection.self, from: data)
            } else if let legacyData = UserDefaults.standard.data(forKey: selectionKey) {
                let saved = try JSONDecoder().decode(FamilyActivitySelection.self, from: legacyData)
                try selectionVault.write(legacyData, for: selectionKey)
                UserDefaults.standard.removeObject(forKey: selectionKey)
                selection = saved
            }
        } catch {
            // Keep the system's existing shields untouched when protected selection cannot be read.
            secureStorageAvailable = false
        }

        if isAuthorized && protectionEnabled && secureStorageAvailable {
            applySelectedShields()
        }
    }

    func setProtectionEnabled(_ enabled: Bool) throws {
        // Persist first. The UI state and shields change only after Keychain confirms the write.
        guard secureStorageAvailable else { throw KeychainVaultError.unavailable }
        do {
            try selectionVault.write(Data([enabled ? 1 : 0]), for: protectionEnabledKey)
        } catch {
            secureStorageAvailable = false
            throw error
        }
        protectionEnabled = enabled
        recordActivity(enabled ? "Protection enabled" : "Protection disabled")
        if enabled { applySelectedShields() } else { clearShields() }
    }

    func requestAuthorization() async throws {
        try await AuthorizationCenter.shared.requestAuthorization(for: .individual)
        refreshAuthorizationStatus()
    }

    func refreshAuthorizationStatus() {
        refreshSecureStorageState()
        isAuthorized = AuthorizationCenter.shared.authorizationStatus == .approved
        recordActivity(isAuthorized ? "Screen Time authorization confirmed" : "Screen Time authorization unavailable")
        if secureStorageAvailable {
            if isAuthorized && protectionEnabled { applySelectedShields() }
            else { clearShields() }
        }
        // If Keychain is temporarily unavailable (for example, before first unlock after reboot),
        // leave the OS-managed shield state untouched and retry when the app becomes active again.
    }

    private func refreshSecureStorageState() {
        do {
            if let storedState = try selectionVault.read(for: protectionEnabledKey) {
                guard storedState.count == 1, let value = storedState.first, value == 0 || value == 1 else {
                    throw KeychainVaultError.invalidData
                }
                protectionEnabled = value == 1
            } else {
                let legacyValue = UserDefaults.standard.object(forKey: protectionEnabledKey) as? Bool ?? false
                try selectionVault.write(Data([legacyValue ? 1 : 0]), for: protectionEnabledKey)
                UserDefaults.standard.removeObject(forKey: protectionEnabledKey)
                protectionEnabled = legacyValue
            }

            if let data = try selectionVault.read(for: selectionKey) {
                selection = try JSONDecoder().decode(FamilyActivitySelection.self, from: data)
            } else if let legacyData = UserDefaults.standard.data(forKey: selectionKey) {
                let saved = try JSONDecoder().decode(FamilyActivitySelection.self, from: legacyData)
                try selectionVault.write(legacyData, for: selectionKey)
                UserDefaults.standard.removeObject(forKey: selectionKey)
                selection = saved
            }
            secureStorageAvailable = true
        } catch {
            secureStorageAvailable = false
            protectionEnabled = true
        }
    }

    func applySelectedShields() {
        guard secureStorageAvailable && isAuthorized && protectionEnabled else { return }
        settingsStore.shield.applications = selection.applicationTokens.isEmpty
            ? nil : selection.applicationTokens
        settingsStore.shield.webDomains = selection.webDomainTokens.isEmpty
            ? nil : selection.webDomainTokens
    }

    func clearShields() {
        settingsStore.shield.applications = nil
        settingsStore.shield.webDomains = nil
    }

    func clearActivity() {
        recentActivity = []
        UserDefaults.standard.removeObject(forKey: "n_app_lock.ios_activity.v1")
    }

    private func recordActivity(_ message: String) {
        let formatter = DateFormatter()
        formatter.dateStyle = .medium
        formatter.timeStyle = .short
        recentActivity.insert("\(formatter.string(from: Date())) · \(message)", at: 0)
        if recentActivity.count > 50 { recentActivity = Array(recentActivity.prefix(50)) }
        UserDefaults.standard.set(recentActivity, forKey: "n_app_lock.ios_activity.v1")
    }

    func setSelection(_ newSelection: FamilyActivitySelection) throws {
        // Persist the complete new selection before publishing it or changing shields.
        // If Keychain is unavailable, the previous in-memory selection and active shields remain.
        let data = try JSONEncoder().encode(newSelection)
        guard secureStorageAvailable else { throw KeychainVaultError.unavailable }
        do {
            try selectionVault.write(data, for: selectionKey)
        } catch {
            secureStorageAvailable = false
            throw error
        }
        UserDefaults.standard.removeObject(forKey: selectionKey)
        selection = newSelection
        recordActivity("App and website selection updated")
        if isAuthorized && protectionEnabled {
            applySelectedShields()
        }
    }
}
