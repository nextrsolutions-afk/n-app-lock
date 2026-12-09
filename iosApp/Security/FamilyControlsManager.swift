import Combine
import FamilyControls
import ManagedSettings

@MainActor
final class FamilyControlsManager: ObservableObject {
    @Published var selection = FamilyActivitySelection()
    @Published private(set) var isAuthorized = false

    private let settingsStore = ManagedSettingsStore()

    func requestAuthorization() async throws {
        try await AuthorizationCenter.shared.requestAuthorization(for: .individual)
        isAuthorized = AuthorizationCenter.shared.authorizationStatus == .approved
    }

    func applySelectedShields() {
        guard isAuthorized else { return }
        settingsStore.shield.applications = selection.applicationTokens.isEmpty
            ? nil
            : selection.applicationTokens
        settingsStore.shield.webDomains = selection.webDomainTokens.isEmpty
            ? nil
            : selection.webDomainTokens
    }

    func clearShields() {
        settingsStore.shield.applications = nil
        settingsStore.shield.webDomains = nil
    }
}
