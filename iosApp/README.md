# iOS application target

The iOS client is a native SwiftUI application target in NAppLock.xcodeproj.
It links the static Kotlin Multiplatform Shared framework built from the
shared module.

Platform integrations:
- FamilyControls for user-authorized app selection and authorization.
- ManagedSettings for app and website shields.
- DeviceActivity will be used for schedules and threshold monitoring.
- Keychain for local secrets and protected data.
- Optional local PIN, node-sequence pattern, or password for sensitive N APP LOCK settings/actions. The verifier is PBKDF2-HMAC-SHA256 with a random salt and persistent escalating lockout.
- Changing the protected-app selection requires the configured app credential (when set) and iOS device authentication. Disabling protection likewise requires both checks when a local credential is configured.

**Credential/enforcement boundary:** The app PIN/pattern/password gates N APP LOCK's own sensitive settings; it is not a custom unlock screen for arbitrary iOS app launches. App shielding is provided by Apple's FamilyControls/ManagedSettings system and is subject to Apple's authorization and entitlement model.

**Distribution gate:** Apple approval of the Family Controls distribution
entitlement is required for App Store distribution. Development signing and
distribution signing are separate checks. The app must not advertise universal
iOS app blocking; available behavior depends on Apple's authorization,
entitlements, OS version, and user consent.

A macOS host with Xcode is required to compile and sign the iOS application.
