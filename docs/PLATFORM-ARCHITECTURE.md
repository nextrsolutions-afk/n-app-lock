# N APP LOCK platform architecture

## Decision

Use Kotlin Multiplatform for shared domain rules and security contracts, with
native platform integrations and native user experience where operating-system
capabilities differ.

- Android client: Kotlin + Jetpack Compose.
- iOS client: SwiftUI + Screen Time frameworks.
- Shared module: Kotlin Multiplatform common code, domain models, validation,
  and platform-neutral tests.
- Android secret storage: Android Keystore-backed encryption.
- iOS secret storage: Keychain.
- iOS app restrictions: FamilyControls, ManagedSettings, DeviceActivity,
  subject to authorization and Apple's distribution entitlement approval.

## Why not force identical app-lock behavior?

Android restricts background activity launches. A normal third-party app cannot
reliably force a lock screen over every other app on every device. Android
protection must be built around user-granted usage access and supported system
behavior, with OEM-specific testing.

iOS does not expose a general API for an ordinary app to intercept every app
launch. Screen Time APIs provide a user-authorized, privacy-preserving
restriction/shield model with entitlement and distribution requirements.

## Security rules

1. Never store raw PINs.
2. Never collect biometric templates.
3. Use Android Keystore and iOS Keychain for secrets.
4. Keep platform app identifiers/tokens opaque in shared code.
5. Request only permissions needed for a visible feature.
6. Do not claim a feature is universal until tested on supported OS versions.
7. Separate development entitlement testing from App Store distribution approval.

## Version baseline

The Android application compiles against Android 17 API 37, minor API level 2, while the runtime target remains API 36 until Android 17 behavior changes have been explicitly tested. The minimum supported runtime remains API 29.

The build baseline is aligned with the published Kotlin Multiplatform
compatibility table: Kotlin 2.5.0, Android Gradle Plugin 9.4.0, Gradle 9.8.1.
These versions must still pass CI before being treated as a verified build.
Compose UI and platform SDK versions are managed in their respective clients.
