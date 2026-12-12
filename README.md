# N APP LOCK

A standalone, privacy-first app-protection project for Android and iOS. The Android client uses Kotlin and Jetpack Compose; the iOS client uses SwiftUI and Apple's Screen Time frameworks. The two platforms intentionally do not claim identical enforcement because their operating-system APIs differ.

## Project identity

- Android application ID: `com.napplock.app`
- Shared core: Kotlin Multiplatform
- Android UI: Kotlin + Jetpack Compose / Material 3
- iOS UI: SwiftUI
- Android minimum runtime: API 29
- Android target runtime: API 36 (compile SDK 37)
- iOS initial deployment target: see Xcode project settings
- Storage: local device only; no account or cloud sync

## Implemented Android functionality

- Two primary destinations: Overview and My Apps.
- My Apps separates Locked Apps and Unlocked Apps, with launcher-visible app discovery, app icons, and System/User filters.
- Unified Android credential setup and verification supports PIN (4–6 digits), a 3×3 swipe pattern (at least 4 distinct nodes, with intermediate nodes included), or a text password (8–64 characters with letters and numbers). All modes use a random salt and PBKDF2-HMAC-SHA256 verifier stored in the Android Keystore-backed encrypted vault; raw credentials are not persisted. Existing PIN verifier records remain verifiable until the user changes credentials.
- Credential recovery gated by Android strong biometric or device credential; recovery resets the selected credential to a new PIN and can reset damaged credential-vault records/Keystore key only after successful Android system authentication.
- Optional Android lock-screen biometric unlock using AndroidX BiometricPrompt; when enabled, the lock screen presents fingerprint/strong-biometric as the primary method and hides the PIN field until the user chooses “Use app PIN instead”. It is OFF by default and the app PIN remains available.
- User-started foreground protection service using Usage Access and a user-approved overlay lock surface.
- Failed-credential throttling and persistent lockout state shared by PIN, pattern and password.
- Screen-off clears temporary unlock state; screen-on/user-present restarts foreground probing.
- Best-effort reboot recovery restarts protection after a normal device reboot when protection was explicitly enabled and all required permissions/PIN remain available.
- Configurable post-unlock grace period: Until exit, 15, 30, or 60 seconds.
- On-device security activity list for lock events and credential success/failure, with a Clear action and a 100-event cap.
- Permission and protection controls in the Settings overflow, not a third primary tab.
- Current app credential confirmation is required before changing the protected-app list or stopping protection from inside N APP LOCK.
- Repeated incorrect credential confirmations for sensitive in-app controls are persistently throttled using the same escalating lockout schedule as the lock screen.
- Automated Android unit tests covering credential round-trips, weak credentials, legacy migration, corrupt records, and vault read/write failures; CI APK artifact generation.
- Android release variant configured with R8 minification and resource shrinking; CI attempts both debug and minified release assembly.

### Android limitations

This is best-effort protection, not a system-level launch interceptor. Usage Access, overlay permission, background execution limits, multi-window behavior, and manufacturer battery policies affect reliability. An ordinary Android app cannot reliably prevent a user or OS settings screen from force-stopping or uninstalling it; PIN confirmation protects in-app controls, but is not a force-stop/uninstall barrier. The initial app inventory includes launcher-visible apps only; it is not a complete list of every installed package. The user must start protection and grant the required special access. No Device Admin or Device Owner mode is enabled. No camera-based intruder capture is implemented.

## Implemented iOS functionality

- Two primary destinations: Overview and My Apps, with FamilyActivityPicker selection and Apple's ManagedSettings shields.
- Family Controls authorization is requested through the user-facing flow; selected app/site tokens and protection state are stored locally in device-only Keychain storage.
- Optional local PIN (4–6 digits), 3×3 swipe pattern (4–9 unique nodes), or password (8–64 characters with letters and numbers) gates sensitive N APP LOCK settings and actions.
- Credential verifiers use PBKDF2-HMAC-SHA256 with a random salt and 600,000 iterations; raw credentials are not stored. Failed attempts are persisted in Keychain and trigger escalating lockouts.
- Changing the protected-app selection or disabling protection requires the configured app credential (when enabled) and iOS device authentication. Changing an existing credential requires device authentication.
- Pattern entry supports continuous swipe selection and automatic insertion of skipped intermediate dots.
- Keychain persistence failures block state changes rather than showing a false success; existing OS-managed shields are preserved if secure state cannot be loaded.

### iOS limitations and remaining work

iOS does not allow an ordinary third-party app to intercept arbitrary app launches or enumerate all installed apps. The local PIN/pattern/password protects N APP LOCK's own sensitive settings/actions; it is **not** a custom unlock prompt for every other iOS app. App protection uses Apple's Screen Time authorization and shield model. Scheduling and richer recovery/settings flows remain future work. The activity history is informational, not a tamper-proof audit log. Distribution requires Apple's Family Controls entitlement approval and signing configuration. CI simulator builds do not constitute a signed App Store IPA or device-level validation.

## Security and privacy

- No raw PIN, pattern, password or biometric templates are stored.
- Android PIN verification uses Keystore-backed cryptography.
- iOS app-selection tokens are kept local.
- iOS protection can be explicitly enabled or disabled after Family Controls authorization; changes are persisted to Keychain before the UI/shields change, and persistence errors are surfaced.
- iOS stores a local, capped security activity history for authorization, protection toggles, and selection changes.
- Security history stores event type, timestamp, and package identifier only; no credential input or screen contents are logged.
- Optional/high-risk capabilities remain disabled unless separately implemented and explicitly opted into.
- No hidden camera capture, cloud upload, or silent monitoring is part of the current build.

## Verification status

CI is the source of truth for build/test status. On source commit `16f57e31a7081bd0abc3e07c3de7bb5cfc84c15d`, both latest main-branch workflows completed successfully on 2026-12-11:
- Android CI run `48805500838`: debug APK and minified release APK assembly, release lint, Android unit tests, and shared Android host tests all succeeded.
- iOS CI run `48805500708`: shared Kotlin iOS Simulator framework build, iOS Simulator app build, and simulator artifact upload all succeeded.

The Android workflow uploads the debug APK and minified release APK as separate CI artifacts; the iOS workflow uploads an unsigned simulator app. These are test artifacts, not store-signed release packages. CI success does not prove every feature works on physical devices, nor does it prove Apple distribution entitlement approval or store policy acceptance.

Physical-device testing has been reported by the project owner. Continue recording the exact device model, Android/iOS version, app build commit, test scenario and result for each manual verification. Do not mark a device-specific issue resolved without reproducing the fix on the affected device.

## Samsung Secure Folder installation note

Samsung Secure Folder is a separate Android user/profile space. An app installed from inside Secure Folder can appear only inside that protected profile and remain separate from the normal phone profile, even when the package name is identical. To install N APP LOCK in the normal profile, leave Secure Folder, download the APK using the normal phone browser or My Files app, then open the APK from the normal profile's Downloads folder and approve installation. If Android reports that the package is already installed for another user/profile, check the Secure Folder app list and install/enable the normal-profile copy from the normal profile. Do not disable Android security protections to force installation.

## Remaining engineering work

1. Validate the opt-in Android fingerprint-first flow, reboot recovery, and iOS Touch ID/Face ID + passcode fallback on physical devices.
2. Expand automated tests for lockout persistence, history retention, and protection state transitions; credential lifecycle and vault-failure regression tests are now included.
3. Add iOS DeviceActivity scheduling only where platform authorization and APIs support the use case.
4. Verify current code on physical Android and iOS devices and document supported OEM/OS combinations.
5. Produce signed release builds only after store entitlement, signing, privacy, and policy requirements are satisfied.

## Build principles

- Keep this repository independent of other applications.
- Use native platform security APIs; never collect biometric templates.
- Request special access only when a visible feature needs it.
- Do not claim universal app blocking, complete package enumeration, or uninstall prevention.
- Keep all limitations visible to users and verify builds/tests before calling a release complete.
