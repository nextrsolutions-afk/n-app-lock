# N APP LOCK

A privacy-first Android app locker built as a standalone application.

## Project identity

- **Application name:** N APP LOCK
- **Android application ID:** `com.napplock.app`
- **Primary language:** Kotlin
- **UI:** Jetpack Compose and Material 3
- **Minimum supported Android version:** Android 10 (API 29), subject to device/API verification during implementation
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

## Android platform constraints

A regular third-party Android app cannot guarantee that every app launch is intercepted on every device. App-launch detection and the lock gate depend on Android version, granted special access, background-start rules, and manufacturer battery-management behavior. The implementation must explain these limitations and never claim system-level enforcement.

Accessibility access, overlay access, usage access, and device-administrator features will only be requested when a feature genuinely needs them. Each permission must have an in-app explanation and a clear route to Android Settings. Device-owner capabilities will not be claimed unless the device is actually provisioned as device owner.

Biometric data is handled only by Android's biometric APIs; N APP LOCK must never read or store fingerprint/face templates.

## Engineering principles

- Keep the project independent of any other application or repository.
- Use stable, mutually compatible Android Gradle Plugin, Gradle, Kotlin, Compose, and AndroidX versions verified at build time.
- Avoid preview, alpha, and beta dependencies in production builds.
- Keep secrets out of source control and logs.
- Add tests for credential verification, lock-state transitions, persistence, and recovery.
- Verify builds, lint, and tests before reporting them as passing.

## Planned milestones

1. **Foundation:** Gradle project, app shell, theme, navigation, and CI build.
2. **Authentication:** PIN setup/verification, biometric prompt, secure storage, and recovery flow.
3. **App manager:** installed launchable app discovery, search, and protected-app persistence.
4. **Protection engine:** permission-aware foreground detection and lock gate, with documented OEM limitations.
5. **Privacy and polish:** re-lock settings, privacy dashboard, security activity, accessibility, and UI refinement.
6. **Verification and delivery:** automated checks, debug APK, installation guidance, and known-limitations report.

## Status

Repository initialized. Implementation and verification status will be updated here as milestones are completed.
