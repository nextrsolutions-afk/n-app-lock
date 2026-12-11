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
                        Text("Enter your saved pattern by tapping the nodes in order.")
                            .font(.footnote).foregroundStyle(.secondary)
                        LazyVGrid(columns: Array(repeating: GridItem(.flexible()), count: 3), spacing: 12) {
                            ForEach(1...9, id: \.self) { node in
                                Button {
                                    if !nodes.contains(node) && nodes.count < 9 { nodes.append(node) }
                                } label: {
                                    ZStack {
                                        Circle()
                                            .fill(nodes.contains(node) ? Color.mint : Color.gray.opacity(0.2))
                                            .frame(width: 52, height: 52)
                                        Text(nodes.contains(node) ? "\(nodes.firstIndex(of: node)! + 1)" : "•")
                                            .font(.title2.bold())
                                            .foregroundStyle(nodes.contains(node) ? .black : .primary)
                                    }
                                }
                                .buttonStyle(.plain)
                                .accessibilityLabel("Pattern node \(node)")
                            }
                        }
                        Button("Clear pattern") { nodes.removeAll() }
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
