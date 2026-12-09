import SwiftUI
import FamilyControls

@available(iOS 16.0, *)
struct ProtectionPickerView: View {
    @ObservedObject var manager: FamilyControlsManager
    @State private var isPickerPresented = false
    @State private var errorMessage: String?

    var body: some View {
        VStack(spacing: 16) {
            Button("Authorize Screen Time access") {
                Task {
                    do {
                        try await manager.requestAuthorization()
                    } catch {
                        errorMessage = error.localizedDescription
                    }
                }
            }
            .buttonStyle(.borderedProminent)

            Button("Choose apps and websites") {
                isPickerPresented = true
            }
            .disabled(!manager.isAuthorized)
            .buttonStyle(.bordered)

            Button("Apply selected shields") {
                manager.applySelectedShields()
            }
            .disabled(!manager.isAuthorized)
            .buttonStyle(.bordered)

            if let errorMessage {
                Text(errorMessage).font(.footnote).foregroundStyle(.red)
            }
        }
        .familyActivityPicker(isPresented: $isPickerPresented, selection: $manager.selection)
        .padding()
    }
}
