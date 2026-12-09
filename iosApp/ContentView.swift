import SwiftUI

struct ContentView: View {
    @StateObject private var familyControls = FamilyControlsManager()

    var body: some View {
        TabView {
            OverviewView()
                .tabItem { Label("Overview", systemImage: "lock.shield") }

            ProtectionView(manager: familyControls)
                .tabItem { Label("Protection", systemImage: "square.grid.2x2") }

            SettingsView()
                .tabItem { Label("Settings", systemImage: "slider.horizontal.3") }
        }
        .tint(Color(red: 0.55, green: 0.49, blue: 1.0))
        .preferredColorScheme(.dark)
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
                    Text("Choose the apps and schedules you want to manage.")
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
private struct ProtectionView: View {
    @ObservedObject var manager: FamilyControlsManager

    var body: some View {
        NavigationStack {
            ProtectionPickerView(manager: manager)
                .navigationTitle("Protection")
        }
    }
}

private struct SettingsView: View {
    var body: some View {
        NavigationStack {
            List {
                Section("Security") {
                    Label("Authentication", systemImage: "faceid")
                    Label("Privacy controls", systemImage: "hand.raised")
                }
                Section("About") {
                    Text("N APP LOCK")
                    Text("iOS client foundation")
                        .foregroundStyle(.secondary)
                }
            }
            .navigationTitle("Settings")
        }
    }
}
