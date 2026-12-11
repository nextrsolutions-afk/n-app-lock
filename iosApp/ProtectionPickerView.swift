import SwiftUI
import FamilyControls
import LocalAuthentication

@available(iOS 16.0, *)
struct ProtectionPickerView: View {
    @ObservedObject var manager: FamilyControlsManager
    @State private var isPickerPresented = false
    @State private var pickerWasPresented = false
    @State private var draftSelection = FamilyActivitySelection()
    @State private var errorMessage: String?
    @State private var isCredentialChallengePresented = false
    private let credentialStore = LocalCredentialStore()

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
                if credentialStore.hasCredential {
                    isCredentialChallengePresented = true
                } else {
                    authenticateAndOpenPicker()
                }
            }
            .disabled(!manager.isAuthorized || !manager.secureStorageAvailable)
            .buttonStyle(.bordered)

            Button("Apply selected shields") { manager.applySelectedShields() }
                .disabled(!manager.isAuthorized || !manager.protectionEnabled || !manager.secureStorageAvailable)
                .buttonStyle(.bordered)

            if !manager.secureStorageAvailable {
                Text("Secure local storage is unavailable. App selection changes are blocked until Keychain access is restored.")
                    .font(.footnote)
                    .foregroundStyle(.red)
            }
            if let errorMessage {
                Text(errorMessage).font(.footnote).foregroundStyle(.red)
            }
        }
        .familyActivityPicker(isPresented: $isPickerPresented, selection: $draftSelection)
        .sheet(isPresented: $isCredentialChallengePresented) {
            CredentialChallengeView {
                isCredentialChallengePresented = false
                authenticateAndOpenPicker()
            }
        }
        .onChange(of: isPickerPresented) { presented in
            guard !presented && pickerWasPresented else { return }
            pickerWasPresented = false
            do {
                try manager.setSelection(draftSelection)
                errorMessage = nil
            } catch {
                // Keep the prior selection visible and leave the previously applied shields untouched.
                draftSelection = manager.selection
                errorMessage = "Could not securely save your app selection. Your previous protection list remains active."
            }
        }
        .padding()
    }

    private func authenticateAndOpenPicker() {
        Task {
            let context = LAContext()
            do {
                let accepted = try await context.evaluatePolicy(
                    .deviceOwnerAuthentication,
                    localizedReason: "Authenticate before changing your protected app list"
                )
                if accepted {
                    draftSelection = manager.selection
                    pickerWasPresented = true
                    isPickerPresented = true
                }
            } catch {
                errorMessage = "Authentication cancelled or failed. Your protected app list was not changed."
            }
        }
    }
}
