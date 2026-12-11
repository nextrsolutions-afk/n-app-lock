import SwiftUI
import FamilyControls
import LocalAuthentication

struct ContentView: View {
    @Environment(\.scenePhase) private var scenePhase
    @StateObject private var familyControls = FamilyControlsManager()
    @State private var selectedTab = 0
    @State private var isSecuritySettingsPresented = false

    var body: some View {
        TabView(selection: $selectedTab) {
            OverviewView {
                selectedTab = 1
                isSecuritySettingsPresented = true
            }
            .tabItem { Label("Overview", systemImage: "lock.shield") }
            .tag(0)

            MyAppsView(manager: familyControls)
                .tabItem { Label("My Apps", systemImage: "square.grid.2x2") }
                .tag(1)
        }
        .sheet(isPresented: $isSecuritySettingsPresented) {
            NavigationStack {
                SettingsView(manager: familyControls)
            }
        }
        .tint(Color(red: 0.55, green: 0.49, blue: 1.0))
        .preferredColorScheme(.dark)
        .onChange(of: scenePhase) { phase in
            if phase == .active {
                familyControls.refreshAuthorizationStatus()
            }
        }
    }
}

private struct OverviewView: View {
    let onLogoTap: () -> Void

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 22) {
                VStack(alignment: .leading, spacing: 6) {
                    Button(action: onLogoTap) {
                        Label("N APP LOCK", systemImage: "lock.shield")
                            .font(.system(size: 14, weight: .bold, design: .rounded))
                            .tracking(2)
                            .foregroundStyle(.mint)
                    }
                    .buttonStyle(.plain)
                    Text("Tap the logo to set your security.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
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
    @State private var isCredentialEditorPresented = false
    @State private var credentialKind: LocalCredentialKind = .pin
    @State private var credentialInput = ""
    @State private var credentialConfirmation = ""
    @State private var patternNodes: [Int] = []
    @State private var confirmationPatternNodes: [Int] = []
    @State private var credentialMessage: String?
    private let credentialStore = LocalCredentialStore()
    @State private var isDisableCredentialChallengePresented = false

    var body: some View {
        List {
            Section("Protection health") {
                LabeledContent("Screen Time authorization", value: manager.isAuthorized ? "Granted" : "Not granted")
                LabeledContent("Secure local storage", value: manager.secureStorageAvailable ? "Available" : "Unavailable — changes blocked")
                LabeledContent("Apps selected", value: "\(manager.selection.applicationTokens.count)")
                if manager.protectionEnabled {
                    Button("Disable protection (authenticate)", role: .destructive) {
                        if credentialStore.hasCredential {
                            isDisableCredentialChallengePresented = true
                        } else {
                            authenticateAndDisableProtection()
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
            Section("App credential") {
                LabeledContent(
                    "Local credential",
                    value: credentialDescription
                )
                Button(credentialStore.hasCredential ? "Change local credential" : "Set local credential") {
                    Task {
                        if credentialStore.hasCredential {
                            let context = LAContext()
                            do {
                                let accepted = try await context.evaluatePolicy(
                                    .deviceOwnerAuthentication,
                                    localizedReason: "Authenticate before changing your N APP LOCK credential"
                                )
                                guard accepted else { return }
                            } catch {
                                credentialMessage = "Authentication failed. Your existing credential was not changed."
                                return
                            }
                        }
                        credentialInput = ""
                        credentialConfirmation = ""
                        patternNodes = []
                        confirmationPatternNodes = []
                        credentialMessage = nil
                        do { credentialKind = try credentialStore.configuredKind() ?? .pin }
                        catch { credentialKind = .pin }
                        isCredentialEditorPresented = true
                    }
                }
                Text("PIN, Pattern and Password are stored as salted PBKDF2-SHA256 verifiers in the device-only Keychain. This credential protects N APP LOCK's own security settings; iOS app shielding itself is provided by Apple's Screen Time APIs.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                if let credentialMessage {
                    Text(credentialMessage).font(.footnote).foregroundStyle(.red)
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
        .sheet(isPresented: $isCredentialEditorPresented) {
            credentialEditor
        }
        .sheet(isPresented: $isDisableCredentialChallengePresented) {
            CredentialChallengeView {
                isDisableCredentialChallengePresented = false
                authenticateAndDisableProtection()
            }
        }
    }

    private func authenticateAndDisableProtection() {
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

    private var credentialDescription: String {
        guard credentialStore.hasCredential else { return "Not set" }
        do { return try credentialStore.configuredKind()?.rawValue ?? "Configured" }
        catch { return "Unavailable" }
    }

    @ViewBuilder
    private var credentialEditor: some View {
        NavigationStack {
            Form {
                Section("Choose security method") {
                    Picker("Credential type", selection: $credentialKind) {
                        ForEach(LocalCredentialKind.allCases) { kind in
                            Text(kind.rawValue).tag(kind)
                        }
                    }
                    .pickerStyle(.segmented)
                }
                if credentialKind == .pattern {
                    Section("Create pattern") {
                        Text("Swipe across 4–9 different nodes in order. Skipped nodes between two points are added automatically.")
                            .font(.footnote).foregroundStyle(.secondary)
                        CredentialPatternGrid(nodes: $patternNodes)
                        Text("Confirm pattern")
                            .font(.headline)
                        CredentialPatternGrid(nodes: $confirmationPatternNodes)
                    }
                } else {
                    Section("Create credential") {
                        SecureField(credentialKind == .pin ? "4–6 digit PIN" : "New password", text: $credentialInput)
                            .textContentType(.newPassword)
                            .keyboardType(credentialKind == .pin ? .numberPad : .default)
                        SecureField("Confirm credential", text: $credentialConfirmation)
                            .textContentType(.newPassword)
                            .keyboardType(credentialKind == .pin ? .numberPad : .default)
                    }
                }
                Section {
                    Button("Save credential") {
                        let first = credentialKind == .pattern
                            ? patternNodes.map(String.init).joined()
                            : credentialInput
                        let second = credentialKind == .pattern
                            ? confirmationPatternNodes.map(String.init).joined()
                            : credentialConfirmation
                        guard first == second else {
                            credentialMessage = "The two entries do not match."
                            return
                        }
                        do {
                            try credentialStore.save(first, kind: credentialKind)
                            credentialMessage = "Credential saved securely."
                            isCredentialEditorPresented = false
                        } catch {
                            credentialMessage = error.localizedDescription
                        }
                    }
                    .disabled(
                        credentialKind == .pattern
                            ? patternNodes.count < 4 || confirmationPatternNodes.count < 4
                            : credentialInput.isEmpty || credentialConfirmation.isEmpty
                    )
                }
            }
            .navigationTitle("App Security")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { isCredentialEditorPresented = false }
                }
            }
            .onDisappear {
                // Do not retain plaintext credentials in view state after the editor closes.
                credentialInput = ""
                credentialConfirmation = ""
                patternNodes.removeAll()
                confirmationPatternNodes.removeAll()
            }
        }
    }
}

struct CredentialPatternGrid: View {
    @Binding var nodes: [Int]

    var body: some View {
        VStack(spacing: 10) {
            GeometryReader { geometry in
                let side = min(geometry.size.width, 240)
                ZStack {
                    Canvas { context, size in
                        guard nodes.count > 1 else { return }
                        var path = Path()
                        for (index, node) in nodes.enumerated() {
                            let point = point(for: node, in: size)
                            if index == 0 { path.move(to: point) } else { path.addLine(to: point) }
                        }
                        context.stroke(path, with: .color(.mint), style: StrokeStyle(lineWidth: 4, lineCap: .round, lineJoin: .round))
                    }
                    ForEach(1...9, id: \.self) { node in
                        let point = point(for: node, in: CGSize(width: side, height: side))
                        ZStack {
                            Circle().fill(nodes.contains(node) ? Color.mint : Color.white.opacity(0.10)).frame(width: 42, height: 42)
                            Text(nodes.contains(node) ? "\(nodes.firstIndex(of: node)! + 1)" : "•")
                                .font(.title2.bold()).foregroundStyle(nodes.contains(node) ? .black : .white)
                        }
                        .position(point)
                        .accessibilityLabel("Pattern node \(node)")
                    }
                }
                .frame(width: side, height: side)
                .contentShape(Rectangle())
                .gesture(DragGesture(minimumDistance: 0, coordinateSpace: .local).onChanged { value in
                    let x = value.location.x / side
                    let y = value.location.y / side
                    guard (0...1).contains(x), (0...1).contains(y) else { return }
                    let column = min(2, max(0, Int(x * 3)))
                    let row = min(2, max(0, Int(y * 3)))
                    let node = row * 3 + column + 1
                    appendNodeWithIntermediates(node)
                })
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
            .frame(height: 240)
            Text("\(nodes.count) of 9 nodes selected").font(.footnote).foregroundStyle(.secondary)
            Button("Clear pattern") { nodes.removeAll() }.font(.footnote)
        }
        .padding(.vertical, 8)
    }

    private func appendNodeWithIntermediates(_ node: Int) {
        guard (1...9).contains(node), !nodes.contains(node), nodes.count < 9 else { return }
        if let previous = nodes.last {
            let previousRow = (previous - 1) / 3
            let previousColumn = (previous - 1) % 3
            let nextRow = (node - 1) / 3
            let nextColumn = (node - 1) % 3
            let rowDelta = nextRow - previousRow
            let columnDelta = nextColumn - previousColumn
            let divisor = greatestCommonDivisor(abs(rowDelta), abs(columnDelta))
            if divisor > 1 {
                for step in 1..<divisor {
                    let row = previousRow + (rowDelta / divisor) * step
                    let column = previousColumn + (columnDelta / divisor) * step
                    let intermediate = row * 3 + column + 1
                    if !nodes.contains(intermediate), nodes.count < 9 {
                        nodes.append(intermediate)
                    }
                }
            }
        }
        if nodes.count < 9 { nodes.append(node) }
    }

    private func greatestCommonDivisor(_ lhs: Int, _ rhs: Int) -> Int {
        rhs == 0 ? lhs : greatestCommonDivisor(rhs, lhs % rhs)
    }

    private func point(for node: Int, in size: CGSize) -> CGPoint {
        CGPoint(x: size.width * (CGFloat((node - 1) % 3) + 0.5) / 3,
                y: size.height * (CGFloat((node - 1) / 3) + 0.5) / 3)
    }
}\n