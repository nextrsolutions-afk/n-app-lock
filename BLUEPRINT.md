# N APP LOCK — Project Blueprint

> **Document type:** Product + Technical Architecture Blueprint  
> **Audit date:** 11 December 2026  
> **Repository:** https://github.com/nextrsolutions-afk/n-app-lock  
> **Audited branch / baseline:** \`main\`  
> **Audited source commit:** \`6a6aa844a1565e95847eff92777c5cc10f1bbbec\`  
> **Status:** Architecture and repository map based on the source tree at the audited commit. This is not a claim of physical-device or app-store certification.

---

## 1. Purpose and product definition

N APP LOCK is a privacy-first, local-device app protection product. It lets a user choose apps or websites for protection and uses the operating system's supported security mechanisms to restrict access.

This repository is an **application project**, not a website. It currently contains:
- An Android application built with Kotlin and Jetpack Compose.
- An iOS application built with SwiftUI and Apple's Screen Time frameworks.
- A Kotlin Multiplatform shared module for platform-neutral security models and policies.
- Automated Android and iOS build/test workflows.
- Product, platform, credential and security documentation.

### Product principles

1. Keep user data on the device by default.
2. Do not require an account, remote server or cloud sync for core app protection.
3. Use platform-native security APIs; never collect biometric templates.
4. Ask for sensitive permissions only when the user enables a feature that needs them.
5. Explain platform limitations honestly. Never promise universal app blocking, anti-uninstall or an unbreakable lock.
6. Keep the main experience simple: exactly two primary destinations — **Overview** and **My Apps**.

## 2. Current repository inventory

The audited tree contains the following main areas:

| Path | Responsibility |
|---|---|
| \`app/\` | Android app, UI, protection service, credentials and Android-specific security |
| \`iosApp/\` | Native SwiftUI iOS app, Family Controls integration, Keychain and Xcode project |
| \`shared/\` | Kotlin Multiplatform common models, validation and shared policy tests |
| \`docs/\` | Platform architecture, credential modes, Android discovery and security audit |
| \`.github/workflows/\` | Android and iOS CI pipelines |
| Root Gradle files | Project modules, plugin versions and build configuration |

### Android source map

- \`MainActivity.kt\`: Android application entry point and Compose screens — Overview, My Apps, Settings and credential-related UI flows.
- \`apps/InstalledAppRepository.kt\`: discovers launcher-visible apps, labels, icons and system/user classification.
- \`apps/UsageAccess.kt\`: checks Usage Access and reads recent foreground activity events.
- \`protection/ProtectionService.kt\`: user-started foreground monitoring service and overlay lock experience.
- \`protection/BootRecoveryReceiver.kt\`: attempts recovery after normal device reboot when protection was enabled.
- \`protection/PinLockoutPolicy.kt\` and \`UnlockTimeoutPolicy.kt\`: lockout and temporary-unlock timing rules.
- \`security/AndroidKeystoreVault.kt\`: encrypted local vault backed by Android Keystore.
- \`security/CredentialStore.kt\`: unified PIN, pattern and password verifier.
- \`security/PatternInputView.kt\`: pattern input interaction.
- \`security/PinConfirmationThrottle.kt\`: throttling for sensitive in-app confirmation actions.
- \`security/SecurityHistory.kt\`: capped local security event history.
- \`BiometricUnlockActivity.kt\` and \`PinRecoveryActivity.kt\`: optional system biometric unlock and secure credential recovery.
- \`app/src/test/\`: Android unit tests for credential storage, lockout and unlock timing.

### iOS source map

- \`NAppLockApp.swift\`: SwiftUI app entry point.
- \`ContentView.swift\`: Overview, My Apps, Locked Apps / Unlocked Apps presentation and Settings navigation.
- \`ProtectionPickerView.swift\`: app/site selection presentation.
- \`Security/FamilyControlsManager.swift\`: Family Controls authorization, selection persistence and ManagedSettings shields.
- \`Security/KeychainVault.swift\`: local Keychain persistence.
- \`NAppLock.entitlements\`: Family Controls entitlement declaration for the build target.
- \`NAppLock.xcodeproj/\`: Xcode project and shared scheme.

### Shared source map

- \`SecurityModels.kt\`: authentication and protection data models, PIN validation, secure-vault contract and unlock-window policy.
- \`commonTest/\`: shared policy tests, including PIN validation.

The shared module is deliberately small today. It is not yet a complete cross-platform application/domain layer.

## 3. System architecture

### High-level view

\`\`\`text
                  N APP LOCK — LOCAL DEVICE ARCHITECTURE

       Android device                              iPhone / iPad
  ┌─────────────────────────┐                 ┌─────────────────────────┐
  │ Compose UI               │                 │ SwiftUI UI              │
  │ Overview / My Apps       │                 │ Overview / My Apps      │
  │ Settings / credentials   │                 │ Settings / picker       │
  └────────────┬────────────┘                 └────────────┬────────────┘
               │                                           │
  ┌────────────▼────────────┐                 ┌────────────▼────────────┐
  │ Android app/domain code  │                 │ iOS app/domain code     │
  │ app selection + state    │                 │ FamilyControlsManager  │
  └───────┬─────────┬───────┘                 └───────┬─────────┬───────┘
          │         │                                 │         │
  ┌───────▼───┐ ┌───▼────────────┐            ┌────────▼───┐ ┌─▼───────────┐
  │ Keystore  │ │ Usage Access + │            │ Keychain   │ │ FamilyControls│
  │ AES-GCM   │ │ foreground     │            │ local data │ │ ManagedSettings│
  │ vault     │ │ service/overlay│            │            │ │ shields       │
  └───────────┘ └────────────────┘            └────────────┘ └──────────────┘

                 ┌───────────────────────────────────┐
                 │ Kotlin Multiplatform shared core  │
                 │ shared models / validation /      │
                 │ platform-neutral policy contracts │
                 └───────────────────────────────────┘

       No remote API, hosted backend, cloud database or user account
       is implemented in the audited repository.
\`\`\`

### Frontend

**Android**
- Native Kotlin + Jetpack Compose UI with Material 3 components.
- Two primary navigation items: Overview and My Apps.
- My Apps has Locked Apps and Unlocked Apps lists.
- Settings is reached from the My Apps overflow menu; it is not a third primary tab.
- The Overview brand header/logo is tappable and opens security setup. On first setup, if no credential exists and the secure vault is readable, the credential chooser opens automatically. PIN, Pattern and Password are selectable; changing an existing credential still requires the current credential.
- Android UI state and app preferences are currently handled in the app layer, with local SharedPreferences usage visible in the implementation.

**iOS**
- Native SwiftUI interface.
- Two primary destinations: Overview and My Apps.
- My Apps uses Locked Apps and Unlocked Apps presentation.
- Settings is secondary navigation.
- Apple's FamilyActivityPicker is the selection experience; iOS does not expose a full installed-app inventory to ordinary third-party apps.

### Backend: what exists and what does not

**There is currently no traditional backend.** No server application, REST/GraphQL API, hosted database, authentication server, Firebase/Supabase service or cloud sync is present in the inspected repository.

For the current product scope, this is intentional and appropriate: credentials, app selections, preferences and security history remain local to each device. The platform's own secure storage is the security boundary.

Do not add a backend merely to make the architecture look complete. Add one only if a separately approved product requirement needs multi-device sync, account recovery, subscriptions/licensing, remote administration or user-authorized backup. Those features would require a new privacy and threat-model review.

### Data ownership and persistence

| Data | Android implementation | iOS implementation / status |
|---|---|---|
| Credential verifier / secret material | CredentialStore + Android Keystore-backed encrypted vault | Keychain exists; a complete iOS PIN/pattern/password credential flow is not implemented |
| Protected app selection | Local app preferences (SharedPreferences) | FamilyActivitySelection persisted through Keychain vault |
| Protection runtime | Foreground service and local state | ManagedSettings shield state |
| Failed-attempt / lockout state | Local app-private preferences, with fail-closed handling in sensitive paths | Full equivalent credential lockout flow not yet implemented |
| Security history | Local capped history (up to 100 events) | Local informational history; not a tamper-proof audit log |
| User account / cloud sync | Not implemented | Not implemented |

Do not store raw PINs, patterns, passwords or biometric templates. SharedPreferences are local app-private configuration storage, not a substitute for a secure vault for secrets.

## 4. Security and protection flows

### Android protection lifecycle

1. User opens N APP LOCK and chooses apps in My Apps.
2. User completes credential setup.
3. User opens Settings and explicitly enables protection.
4. The app explains and checks Usage Access, overlay permission and notification requirements.
5. The user grants required system access and starts the protection service.
6. The foreground probe reads UsageEvents and identifies a recently resumed app as a best-effort signal.
7. If a selected app is detected, the service presents the app's overlay lock surface.
8. The user unlocks using the configured PIN, pattern or password; optional biometric unlock can be enabled with a credential fallback.
9. Screen-off clears temporary unlock state. A configured grace period controls re-lock timing.
10. A normal reboot can trigger a recovery attempt if protection was enabled and required permissions/credential state remain available.

**Reliability boundary:** UsageEvents and overlays are not a privileged system app-launch interceptor. Background restrictions, OEM battery management, multi-window, permission revocation and system UI can affect timing. The user must be told when protection is unavailable or degraded.

### Credential model

- PIN: 4–6 digits; weak repeated and sequential PINs are rejected by shared policy.
- Pattern: 3×3 grid; at least four distinct nodes, with intermediate nodes included.
- Password: 8–64 characters; current implementation validates the configured password policy.
- First-time Android setup: tapping the N APP LOCK brand mark opens credential setup; the existing PIN / Pattern / Password selector is reused rather than creating a second credential path.
- Android launcher icon and in-app/lock-screen brand mark use the same initial shield identity; this is a starter brand asset and can be replaced with an approved final logo.
- Credential verifier: versioned PBKDF2-HMAC-SHA256 with a random 16-byte salt and 256-bit verifier. New V3 records use 600,000 iterations; V2 records at 210,000 iterations remain backward-verifiable and automatically upgrade after successful authentication when the secure write succeeds.
- Android vault: AES-256-GCM encrypted data with key material protected by Android Keystore.
- Failed attempts: persistent escalating throttle shared across credential methods and sensitive in-app confirmation paths.
- Recovery: Android system strong biometric or device credential is required before resetting the selected credential to a new PIN.
- Biometrics: OS authentication result only; N APP LOCK must never access or save face/fingerprint templates.

### iOS protection model

- Ask for Family Controls authorization only when the user enables the feature.
- Use FamilyActivityPicker to let the user choose apps/categories/domains.
- Persist opaque selection tokens locally in Keychain.
- Apply shields using ManagedSettings.
- Re-check authorization and surface revocation/unavailable states.
- Family Controls distribution entitlement approval and signing configuration are required for distribution.

**iOS is not Android parity.** iOS does not provide arbitrary app-launch interception or general installed-app enumeration to ordinary apps. The current iOS build is a Screen Time shield foundation; standalone PIN/pattern/password unlock, complete recovery, schedules and full settings/security parity remain future work.

## 5. Platform permissions and entitlements

### Android permissions and special access in the manifest

- \`POST_NOTIFICATIONS\`: foreground-service notification visibility on supported Android versions.
- \`RECEIVE_BOOT_COMPLETED\`: reboot recovery receiver.
- \`PACKAGE_USAGE_STATS\`: Usage Access special access, granted through Android Settings.
- \`SYSTEM_ALERT_WINDOW\`: overlay special access, granted through Android Settings.
- \`FOREGROUND_SERVICE\` and \`FOREGROUND_SERVICE_SPECIAL_USE\`: foreground protection service.
- Launcher intent query: app discovery is limited to launcher-visible activities.

The project intentionally does not declare \`QUERY_ALL_PACKAGES\` at this stage. It is restricted by Google Play policy and requires a legitimate core-use justification and review.

### iOS

- Family Controls entitlement is declared in \`NAppLock.entitlements\`.
- Family Controls authorization is user-driven.
- App Store distribution requires Apple's approval of the relevant Family Controls distribution entitlement; a simulator build does not prove distribution entitlement approval.

## 6. Build, test and release management

### Current toolchain declared by the repository

- Kotlin Multiplatform plugin: 2.5.0.
- Android Gradle Plugin: 9.4.0.
- Gradle wrapper: 9.8.1 (see wrapper properties).
- Android compile SDK: 37; target SDK: 36; minimum SDK: 29.
- Java compatibility: 17.
- Android application ID: \`com.napplock.app\`.
- Android version in current Gradle config: versionCode 1, versionName 0.1.0.
- iOS native project: Xcode project and SwiftUI target.

Treat declared versions as configuration, not proof that every supported device or store toolchain is validated.

### CI workflows

**Android CI** — \`.github/workflows/android-ci.yml\`
- Runs on pushes and pull requests to main, and manual dispatch.
- Sets up JDK 17 and Android SDK.
- Installs Android platform/build tools.
- Runs debug and minified release assembly.
- Runs Android app unit tests and shared Android host tests.
- Uploads the debug APK artifact.

**iOS CI** — \`.github/workflows/ios-ci.yml\`
- Runs on pushes and pull requests to main, and manual dispatch.
- Sets up JDK 17 and Xcode.
- Builds the shared Kotlin framework for iOS Simulator.
- Builds the iOS app for the simulator.
- Uploads the simulator app artifact.

### Latest verified CI baseline

For source commit \`6a6aa844a1565e95847eff92777c5cc10f1bbbec\`:
- Android workflow run \`48510119237\`: **success**; build/test step and debug APK upload both succeeded.
- iOS workflow run \`48510119223\`: **success**; shared framework build, simulator app build and artifact upload all succeeded.
- Android artifact: \`n-app-lock-android-debug\`.
- iOS artifact: \`n-app-lock-ios-simulator\`.

These results verify the automated CI tasks on that commit. They do **not** prove real-device protection reliability, iOS distribution entitlement approval, signed production packages, store policy acceptance or penetration-test completion.

### Release checklist

Before publishing a production release:
1. Build and test the exact release commit on both CI workflows.
2. Confirm the minified Android release build succeeds.
3. Run Android lint/static analysis and Swift/Kotlin analysis.
4. Add dependency vulnerability, secret and license scanning; pin GitHub Actions to immutable commit SHAs.
5. Test Android lock timing, screen-off/on, reboot, permission revocation, lockout, force-stop and OEM battery behavior on physical devices.
6. Test iOS authorization, selection, shield restoration, revocation and restart behavior on physical devices with the required entitlement.
7. Review privacy disclosures, data safety, permission justifications and store policy requirements.
8. Set up secure signing and release artifact provenance. Never commit signing keys or passwords.
9. Perform an independent security review before making high-assurance claims.

## 7. Known limitations and product boundaries

| Area | Current reality | Product rule |
|---|---|---|
| Android app blocking | Best-effort Usage Access + foreground service + overlay | Never advertise guaranteed interception on every device |
| Android app inventory | Launcher-visible apps only | Do not say every installed package is listed |
| Android Active apps / Task Manager Stop | Android 13+ can stop the entire app process without a callback; normal consumer apps cannot hide or block this control | Detect/recover when the user next opens N APP LOCK; clearly disclose the temporary protection gap |
| Android force-stop / uninstall | Ordinary app cannot reliably prevent OS Settings actions | Do not promise anti-uninstall |
| Managed-device stop prevention | Optional Device Owner policy support via DevicePolicyManager; requires enterprise provisioning on a fresh/reset device | Never imply normal personal installs have this policy; do not activate it without explicit managed-device setup |
| iOS blocking | Family Controls / ManagedSettings shields | Do not claim arbitrary launch interception |
| iOS credential parity | Not complete | Label as incomplete until implemented and tested |
| Schedules | Not implemented as a complete cross-platform feature | Design per-platform using supported APIs |
| Intruder camera capture | Not implemented | If ever added, require explicit opt-in and visible, foreground-only capture |
| Private Vault | Not implemented | Separate feature, encrypted storage and explicit import/export required |
| Cloud/backend | None | Keep local-first unless a product requirement is approved |
| Physical-device QA | Not evidenced by CI | Must be completed before release claims |

### Android Active apps Stop behavior

Android 13 and later expose foreground-service apps in the system Task Manager. Pressing Stop terminates the entire app process, removes its task and notification, and sends no callback. N APP LOCK therefore cannot guarantee uninterrupted protection on a normal personal install. When the user next opens N APP LOCK, the app checks whether protection was previously enabled and attempts to restart the foreground monitor.

An optional managed-device path is implemented using `DevicePolicyManager.setUserControlDisabledPackages`. It is applied only when Android confirms that N APP LOCK is already provisioned as Device Owner. This policy can disable user force-stop controls, but Device Owner provisioning is an enterprise/device-setup operation, not a normal runtime permission or a switch that a consumer app can grant itself. Physical provisioning and Task Manager verification are mandatory before claiming it works on a device.

## 8. Development roadmap and priorities

### P0 — Stabilize the current product
- Download and install the CI APK on multiple Android devices.
- Verify first-run setup, app discovery, lock/unlock, credential change and recovery.
- Verify protection health and clear user-facing states for missing/revoked permissions.
- Test service survival, reboot recovery, screen-off/on and OEM battery behavior.
- Verify the iOS Family Controls flow on a real entitled device.
- Add instrumentation/UI tests for critical lock and permission flows.

### P1 — Complete parity and reliability foundations
- Add a dedicated protection-health state model and diagnostics.
- Expand iOS authorization/revocation/recovery handling.
- Implement iOS credential UX only where it adds value without pretending to replace Screen Time shields.
- Expand shared domain models and policy tests; keep platform APIs behind platform adapters.
- Add explicit schedules only after validating DeviceActivity and Android scheduling behavior.
- Improve accessibility, localization, error recovery and UI state consistency.

### P2 — Optional advanced features, only after approval
- Private Vault with platform-backed encryption and explicit user import.
- Intruder alert only as a foreground, user-visible and permission-gated flow.
- Device-management guidance for managed Android deployments; no consumer anti-uninstall promise.
- Optional backup/sync only after defining encryption, key recovery, consent, deletion and server threat models.

### Definition of Done for every feature

A feature is complete only when:
1. UI and navigation are implemented.
2. State persists correctly across process/device restart where expected.
3. Permission denial and revocation are handled.
4. Security and privacy implications are documented.
5. Automated tests cover success, failure and edge cases.
6. Android and iOS behavior is described separately.
7. CI passes on the feature commit.
8. Physical-device verification is completed where OS behavior requires it.

## 9. How to manage this repository

### Source-control rules
- Keep \`main\` buildable; work in short-lived feature branches for substantial changes.
- Make one focused commit per fix/feature.
- Never bundle unrelated refactors with security-critical changes.
- Require Android and iOS CI success before merging.
- Review changes to permissions, manifest, entitlements, credential storage and recovery as security-sensitive.

### Change-impact map
- UI/navigation changes: Android \`MainActivity.kt\`; iOS \`ContentView.swift\`.
- Android protection behavior: \`ProtectionService.kt\`, \`UsageAccess.kt\`, manifest and protection tests.
- Credential/security changes: \`CredentialStore.kt\`, \`AndroidKeystoreVault.kt\`, \`PinConfirmationThrottle.kt\`, \`SecurityModels.kt\`, credential docs and tests.
- iOS app selection/shield changes: \`FamilyControlsManager.swift\`, entitlements and Xcode project.
- Shared policy changes: \`shared/src/commonMain\` and \`commonTest\`.
- Build/toolchain changes: Gradle files and both CI workflows.

### Documentation maintenance
Whenever behavior changes, update the relevant docs in the same change:
- Platform boundaries → \`docs/PLATFORM-ARCHITECTURE.md\`
- Credentials → \`docs/CREDENTIAL-MODES.md\`
- Security risks and verification → \`docs/SECURITY-AUDIT.md\`
- Android discovery → \`docs/ANDROID-APP-DISCOVERY.md\`
- Overall project map and roadmap → this \`BLUEPRINT.md\` and \`README.md\`

## 10. Architecture decisions to preserve

1. N APP LOCK remains an independent application and repository.
2. Local-first operation remains the default; no mandatory account/backend.
3. Two primary destinations only: Overview and My Apps.
4. Locked Apps and Unlocked Apps remain inside My Apps.
5. Settings remains secondary navigation from the My Apps overflow.
6. Android and iOS use native security/protection APIs and may have different capabilities.
7. Shared code contains portable rules/contracts, not platform-specific OS enforcement.
8. Security features are opt-in and permission explanations precede OS prompts.
9. No feature may be marketed beyond what its implementation and device tests prove.

---

## 11. Executive status

**What exists:** Android Compose app, iOS SwiftUI app foundation, local security storage, Android credential and overlay protection flows, iOS Family Controls selection/shields, shared security models, documentation and CI pipelines.

**What is not present:** a remote backend, website, account system, cloud database, cloud sync, complete iOS credential parity, complete scheduling, Private Vault, intruder camera feature, consumer anti-uninstall mechanism or physical-device certification.

**Current automated build status:** Android and iOS CI both passed on the audited commit and their artifacts were uploaded successfully.

**Next most important work:** validate the Android APK on real devices, validate iOS on an entitled physical device, improve protection-health diagnostics, and complete the security/release checklist before public production release.

*This blueprint describes the repository at the audited commit. Update it whenever architecture, security boundaries, permissions, build configuration or release status changes.*
