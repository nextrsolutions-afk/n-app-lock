import Combine
import Foundation
import FamilyControls
import ManagedSettings

@MainActor
final class FamilyControlsManager: ObservableObject {
    @Published var selection = FamilyActivitySelection() {
        didSet { persistSelection() }
    }
    @Published private(set) var isAuthorized = false
    @Published private(set) var recentActivity: [String] = []
    @Published private(set) var protectionEnabled: Bool

    private let settingsStore = ManagedSettingsStore()
    private let selectionVault = KeychainVault()
    private let selectionKey = "n_app_lock.family_activity_selection.v1"
    private let protectionEnabledKey = "n_app_lock.protection_enabled.v1"

    init() {
        if let storedState = try? selectionVault.read(for: protectionEnabledKey),
           let value = storedState.first {
            protectionEnabled = value == 1
        } else {
            protectionEnabled = UserDefaults.standard.object(forKey: protectionEnabledKey) as? Bool ?? false
            do {
                try selectionVault.write(Data([protectionEnabled ? 1 : 0]), for: protectionEnabledKey)
                UserDefaults.standard.removeObject(forKey: protectionEnabledKey)
            } catch {
                // Keep the legacy value until the Keychain migration succeeds.
            }
        }
        recentActivity = UserDefaults.standard.stringArray(forKey: "n_app_lock.ios_activity.v1") ?? []
        isAuthorized = AuthorizationCenter.shared.authorizationStatus == .approved
        if let data = try? selectionVault.read(for: selectionKey),
           let saved = try? JSONDecoder().decode(FamilyActivitySelection.self, from: data) {
            selection = saved
        } else if let legacyData = UserDefaults.standard.data(forKey: selectionKey),
                  let saved = try? JSONDecoder().decode(FamilyActivitySelection.self, from: legacyData) {
            selection = saved
            do {
                try selectionVault.write(legacyData, for: selectionKey)
                UserDefaults.standard.removeObject(forKey: selectionKey)
            } catch {
                // Keep the legacy selection until the Keychain migration succeeds.
            }
        }
        if isAuthorized && protectionEnabled {
            applySelectedShields()
        }
    }

    func setProtectionEnabled(_ enabled: Bool) throws {
        // Persist first. The UI state and shields change only after Keychain confirms the write.
        try selectionVault.write(Data([enabled ? 1 : 0]), for: protectionEnabledKey)
        protectionEnabled = enabled
        recordActivity(enabled ? "Protection enabled" : "Protection disabled")
        if enabled { applySelectedShields() } else { clearShields() }
    }

    func requestAuthorization() async throws {
        try await AuthorizationCenter.shared.requestAuthorization(for: .individual)
        refreshAuthorizationStatus()
    }

    func refreshAuthorizationStatus() {
        isAuthorized = AuthorizationCenter.shared.authorizationStatus == .approved
        recordActivity(isAuthorized ? "Screen Time authorization confirmed" : "Screen Time authorization unavailable")
        if isAuthorized && protectionEnabled { applySelectedShields() }
        else { clearShields() }
    }

    func applySelectedShields() {
        guard isAuthorized && protectionEnabled else { return }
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

    private func persistSelection() {
        guard let data = try? JSONEncoder().encode(selection) else { return }
        do {
            try selectionVault.write(data, for: selectionKey)
            UserDefaults.standard.removeObject(forKey: selectionKey)
        } catch {
            recordActivity("Could not securely save app selection")
            return
        }
        recordActivity("App and website selection updated")
        // Keep active shields synchronized when the user edits their selection.
        if isAuthorized && protectionEnabled {
            applySelectedShields()
        }
    }
}
