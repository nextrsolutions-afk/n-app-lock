import SwiftUI
import FamilyControls
import LocalAuthentication

@available(iOS 16.0, *)
struct ProtectionPickerView: View {
    @ObservedObject var manager: FamilyControlsManager
    @State private var isPickerPresented = false
    @State private var errorMessage: String?

    var body: some View {
        VStack(spacing: 16) {
            Button("Authorize Screen Time access") {
                Task {
                    do { try await manager.requestAuthorization() }
                    catch { errorMessage = error.localizedDescription }
                }
            }
            .buttonStyle(.borderedProminent)

            Button("Choose apps and websites") {
                Task {
                    let context = LAContext()
                    do {
                        let accepted = try await context.evaluatePolicy(
                            .deviceOwnerAuthentication,
                            localizedReason: "Authenticate before changing your protected app list"
                        )
                        if accepted { isPickerPresented = true }
                    } catch {
                        errorMessage = "Authentication cancelled or failed. Your protected app list was not changed."
                    }
                }
            }
            .disabled(!manager.isAuthorized)
            .buttonStyle(.bordered)

            Button("Apply selected shields") { manager.applySelectedShields() }
                .disabled(!manager.isAuthorized || !manager.protectionEnabled)
                .buttonStyle(.bordered)

            if let errorMessage {
                Text(errorMessage).font(.footnote).foregroundStyle(.red)
            }
        }
        .familyActivityPicker(isPresented: $isPickerPresented, selection: $manager.selection)
        .padding()
    }
}
