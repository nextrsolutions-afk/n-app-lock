import SwiftUI

struct ContentView: View {
    var body: some View {
        TabView {
            OverviewView()
                .tabItem {
                    Label("Overview", systemImage: "lock.shield")
                }

            ProtectionView()
                .tabItem {
                    Label("Protection", systemImage: "square.grid.2x2")
                }

            SettingsView()
                .tabItem {
                    Label("Settings", systemImage: "slider.horizontal.3")
                }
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
                    Text("iOS protection requires your authorization and Apple's supported Screen Time capabilities.")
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

private struct ProtectionView: View {
    var body: some View {
        NavigationStack {
            ContentUnavailableView(
                "Protection setup",
                systemImage: "hand.raised.square",
                description: Text("Family Controls authorization and app selection will be connected in the iOS security phase.")
            )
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
