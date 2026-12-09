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

    private let settingsStore = ManagedSettingsStore()
    private let selectionKey = "n_app_lock.family_activity_selection.v1"

    init() {
        isAuthorized = AuthorizationCenter.shared.authorizationStatus == .approved
        if let data = UserDefaults.standard.data(forKey: selectionKey),
           let saved = try? JSONDecoder().decode(FamilyActivitySelection.self, from: data) {
            selection = saved
        }
        if isAuthorized {
            applySelectedShields()
        }
    }

    func requestAuthorization() async throws {
        try await AuthorizationCenter.shared.requestAuthorization(for: .individual)
        isAuthorized = AuthorizationCenter.shared.authorizationStatus == .approved
        if isAuthorized { applySelectedShields() }
    }

    func applySelectedShields() {
        guard isAuthorized else { return }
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
    }
}
