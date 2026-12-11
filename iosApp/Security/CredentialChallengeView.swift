import SwiftUI

struct CredentialChallengeView: View {
    let onVerified: () -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var kind: LocalCredentialKind = .pin
    @State private var value = ""
    @State private var nodes: [Int] = []
    @State private var errorMessage: String?
    private let store = LocalCredentialStore()

    var body: some View {
        NavigationStack {
            Form {
                Section("Verify your app credential") {
                    if kind == .pattern {
                        Text("Draw your saved pattern by swiping across 4–9 different nodes.")
                            .font(.footnote).foregroundStyle(.secondary)
                        CredentialPatternGrid(nodes: $nodes)
                    } else {
                        SecureField(kind == .pin ? "Enter PIN" : "Enter password", text: $value)
                            .keyboardType(kind == .pin ? .numberPad : .default)
                            .textContentType(.oneTimeCode)
                    }
                    if let errorMessage {
                        Text(errorMessage).font(.footnote).foregroundStyle(.red)
                    }
                    Button("Verify") {
                        let candidate = kind == .pattern ? nodes.map(String.init).joined() : value
                        do {
                            if try store.verify(candidate) {
                                onVerified()
                            } else {
                                value = ""
                                nodes.removeAll()
                                errorMessage = "Incorrect credential. Try again."
                            }
                        } catch {
                            errorMessage = error.localizedDescription
                        }
                    }
                    .disabled(kind == .pattern ? nodes.count < 4 : value.isEmpty)
                }
            }
            .navigationTitle("Unlock")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
            }
            .onAppear {
                do { kind = try store.configuredKind() ?? .pin }
                catch { errorMessage = "Secure credential data is unavailable." }
            }
            .onDisappear {
                // Clear any entered secret when the challenge is dismissed.
                value = ""
                nodes.removeAll()
            }
        }
    }
}
