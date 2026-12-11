import SwiftUI
import FamilyControls
import LocalAuthentication

struct ContentView: View {
    @Environment(\.scenePhase) private var scenePhase
    @StateObject private var familyControls = FamilyControlsManager()

    var body: some View {
        TabView {
            OverviewView()
                .tabItem { Label("Overview", systemImage: "lock.shield") }

            MyAppsView(manager: familyControls)
                .tabItem { Label("My Apps", systemImage: "square.grid.2x2") }
        }
        .tint(Color(red: 0.55, green: 0.49, blue: 1.0))
        .preferredColorScheme(.dark)
        .onChange(of: scenePhase) { phase in
            if phase == .active {
                // Re-check Screen Time authorization whenever the app returns to the foreground.
                familyControls.refreshAuthorizationStatus()
            }
        }
    }
}

private struct OverviewView: View {
    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 22) {
                VStack(alignment: .leading, spacing: 6) {
                    Text("N APP LOCK")
                        .font(.system(size: 14, weight: .bold, design: .rounded))
                        .tracking(2)
                        .foregroundStyle(.mint)
                    Text("Your privacy,\nyour rules.")
                        .font(.system(size: 34, weight: .bold, design: .rounded))
                }

                VStack(alignment: .leading, spacing: 12) {
                    Label("Privacy overview", systemImage: "lock.shield")
                        .font(.headline)
                        .foregroundStyle(.mint)
                    Text("Your protected apps and security status at a glance.")
                        .foregroundStyle(.secondary)
                    Text("iOS protection uses Apple's Screen Time capabilities and requires your authorization.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }
                .padding(20)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(.white.opacity(0.07), in: RoundedRectangle(cornerRadius: 24))

                Spacer()
            }
            .padding(24)
            .navigationTitle("Overview")
        }
    }
}

@available(iOS 16.0, *)
private struct MyAppsView: View {
    @ObservedObject var manager: FamilyControlsManager
    @State private var selectedList = "Locked Apps"

    var body: some View {
        NavigationStack {
            VStack(spacing: 16) {
                Picker("App status", selection: $selectedList) {
                    Text("Locked Apps").tag("Locked Apps")
                    Text("Unlocked Apps").tag("Unlocked Apps")
                }
                .pickerStyle(.segmented)

                if selectedList == "Locked Apps" {
                    VStack(alignment: .leading, spacing: 8) {
                        Text("Selected for protection")
                            .font(.headline)
                        Text("\(manager.selection.applicationTokens.count) apps selected")
                            .foregroundStyle(.secondary)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)

                    ProtectionPickerView(manager: manager)
                } else {
                    VStack(spacing: 12) {
                        Image(systemName: "lock.open")
                            .font(.system(size: 30))
                            .foregroundStyle(.secondary)
                        Text("Unlocked Apps")
                            .font(.headline)
                        Text("Apple does not provide third-party apps with a complete installed-app inventory. Use Apple's app selection control under Locked Apps to choose which apps N APP LOCK should shield.")
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .padding()
                }

                Spacer(minLength: 0)
            }
            .padding(20)
            .navigationTitle("My Apps")
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Menu {
                        NavigationLink {
                            SettingsView(manager: manager)
                        } label: {
                            Label("Settings", systemImage: "gear")
                        }
                    } label: {
                        Image(systemName: "ellipsis")
                            .accessibilityLabel("More options")
                    }
                }
            }
        }
    }
}

private struct SettingsView: View {
    @ObservedObject var manager: FamilyControlsManager
    @State private var authMessage: String?

    var body: some View {
        List {
            Section("Protection health") {
                LabeledContent("Screen Time authorization", value: manager.isAuthorized ? "Granted" : "Not granted")
                LabeledContent("Secure local storage", value: manager.secureStorageAvailable ? "Available" : "Unavailable — changes blocked")
                LabeledContent("Apps selected", value: "\(manager.selection.applicationTokens.count)")
                if manager.protectionEnabled {
                    Button("Disable protection (authenticate)", role: .destructive) {
                        Task {
                            let context = LAContext()
                            do {
                                let accepted = try await context.evaluatePolicy(
                                    .deviceOwnerAuthentication,
                                    localizedReason: "Authenticate to disable N APP LOCK protection"
                                )
                                if accepted {
                                    do { try manager.setProtectionEnabled(false) }
                                    catch { authMessage = "Could not securely save the protection change. Protection state was not changed." }
                                }
                            } catch {
                                authMessage = "Authentication cancelled or failed. Protection remains enabled."
                            }
                        }
                    }
                    .disabled(!manager.isAuthorized || !manager.secureStorageAvailable)
                } else {
                    Button("Enable protection") {
                        do { try manager.setProtectionEnabled(true) }
                        catch { authMessage = "Could not securely save the protection change. Protection remains off." }
                    }
                    .disabled(!manager.isAuthorized || !manager.secureStorageAvailable)
                }
                if !manager.secureStorageAvailable {
                    Text("Secure Keychain data could not be read or migrated. N APP LOCK has blocked protection changes and will not overwrite the saved security state.")
                        .font(.footnote)
                        .foregroundStyle(.red)
                }
                if let authMessage {
                    Text(authMessage).font(.footnote).foregroundStyle(.red)
                }
                Button("Refresh authorization status") { manager.refreshAuthorizationStatus() }
                Text("Turn protection off to remove N APP LOCK shields. iOS restrictions depend on Apple's Screen Time authorization and approved capabilities.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
            Section("Security activity") {
                if manager.recentActivity.isEmpty {
                    Text("No security activity recorded yet.")
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(Array(manager.recentActivity.enumerated()), id: \.offset) { _, item in
                        Text(item).font(.footnote)
                    }
                }
                Button("Clear activity history", role: .destructive) {
                    manager.clearActivity()
                }
            }
            Section("Advanced Security") {
                Text("Intruder camera capture and device-admin controls are not included. iOS only exposes Apple's authorized Screen Time controls.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
            Section("About") {
                Text("N APP LOCK")
                Text("iOS client foundation")
                    .foregroundStyle(.secondary)
            }
        }
        .navigationTitle("Settings")
        .navigationBarTitleDisplayMode(.inline)
    }
}
