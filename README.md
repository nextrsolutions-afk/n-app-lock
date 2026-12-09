# N APP LOCK

A privacy-first, standalone app-protection product for Android and iPhone (iOS). The two clients share platform-neutral security rules while using native operating-system protection APIs.

## Project identity

- **Application name:** N APP LOCK
- **Android application ID:** `com.napplock.app`
- **Android application ID:** `com.napplock.app`
- **Shared core:** Kotlin Multiplatform
- **Android UI:** Kotlin + Jetpack Compose / Material 3
- **iOS UI:** SwiftUI
- **Android baseline:** Android 10 (API 29), subject to device/API verification
- **iOS baseline:** iOS 16 for the initial Screen Time API implementation, subject to verification
- **Data policy:** Authentication secrets and protected-app preferences stay on-device. No account or cloud service is required.

## Product goals

N APP LOCK will provide a polished app-locking experience with:

- A protected-app manager with search, app icons, selection, and lock status.
- PIN authentication and Android system biometric authentication where available.
- Secure local credential storage using Android Keystore-backed cryptography.
- Clear permission onboarding and a privacy/permission status screen.
- Automatic re-lock behavior, configurable grace periods, and screen-off handling.
- A security activity view with minimal, local-only event history.
- Light and dark themes with accessible, responsive layouts.

## Platform architecture

- Shared domain models and validation live in `shared/`.
- Android-specific security adapters live in the Android application.
- iOS-specific security adapters use SwiftUI, Keychain, FamilyControls, and ManagedSettings.
- Shared code must not contain platform identifiers that reveal private app names; iOS Family Controls tokens remain opaque.

## Android platform constraints

A regular third-party Android app cannot guarantee that every app launch is intercepted on every device. App-launch detection and the lock gate depend on Android version, granted special access, background-start rules, and manufacturer battery-management behavior. The implementation must explain these limitations and never claim system-level enforcement.

Accessibility access, overlay access, usage access, and device-administrator features will only be requested when a feature genuinely needs them. Each permission must have an in-app explanation and a clear route to Android Settings. Device-owner capabilities will not be claimed unless the device is actually provisioned as device owner.

Biometric data is handled only by Android's biometric APIs; N APP LOCK must never read or store fingerprint/face templates.

## iOS platform constraints

A normal iOS app cannot intercept every app launch like an unrestricted system-level app locker. N APP LOCK uses Apple's Screen Time frameworks for user-authorized shields and restrictions. Family Controls distribution entitlement approval is required before App Store distribution; development capability and distribution approval must be tracked separately. The app must explain the exact iOS behavior and never promise universal app blocking.

## Engineering principles

- Keep the project independent of any other application or repository.
- Use stable, mutually compatible Android Gradle Plugin, Gradle, Kotlin, Compose, and AndroidX versions verified at build time.
- Avoid preview, alpha, and beta dependencies in production builds.
- Keep secrets out of source control and logs.
- Add tests for credential verification, lock-state transitions, persistence, and recovery.
- Verify builds, lint, and tests before reporting them as passing.

## Planned milestones

1. **Foundation:** Android app shell, Kotlin Multiplatform shared core, iOS SwiftUI shell, and CI.
2. **Authentication:** Android Keystore + salted PIN verifier, Android BiometricPrompt, iOS Keychain + Face ID / device authentication, and recovery.
3. **App selection:** Android launchable-app discovery and iOS FamilyActivityPicker.
4. **Protection engines:** Android permission-aware detection and iOS FamilyControls / ManagedSettings / DeviceActivity.
5. **Privacy and polish:** re-lock settings, privacy dashboard, local security activity, accessibility, and UI refinement.
6. **Verification and delivery:** Android APK, iOS build, platform test reports, installation guidance, and known-limitations report.

## Status

Repository initialized. Implementation and verification status will be updated here as milestones are completed.
