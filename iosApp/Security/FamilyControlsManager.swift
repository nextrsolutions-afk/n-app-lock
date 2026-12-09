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
    @Published var protectionEnabled: Bool {
        didSet {
            UserDefaults.standard.set(protectionEnabled, forKey: protectionEnabledKey)
            if protectionEnabled { applySelectedShields() } else { clearShields() }
        }
    }

    private let settingsStore = ManagedSettingsStore()
    private let selectionKey = "n_app_lock.family_activity_selection.v1"
    private let protectionEnabledKey = "n_app_lock.protection_enabled.v1"

    init() {
        protectionEnabled = UserDefaults.standard.object(forKey: protectionEnabledKey) as? Bool ?? false
        isAuthorized = AuthorizationCenter.shared.authorizationStatus == .approved
        if let data = UserDefaults.standard.data(forKey: selectionKey),
           let saved = try? JSONDecoder().decode(FamilyActivitySelection.self, from: data) {
            selection = saved
        }
        if isAuthorized && protectionEnabled {
            applySelectedShields()
        }
    }

    func requestAuthorization() async throws {
        try await AuthorizationCenter.shared.requestAuthorization(for: .individual)
        refreshAuthorizationStatus()
    }

    func refreshAuthorizationStatus() {
        isAuthorized = AuthorizationCenter.shared.authorizationStatus == .approved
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

    private func persistSelection() {
        guard let data = try? JSONEncoder().encode(selection) else { return }
        UserDefaults.standard.set(data, forKey: selectionKey)
        // Keep active shields synchronized when the user edits their selection.
        if isAuthorized && protectionEnabled {
            applySelectedShields()
        }
    }
}
