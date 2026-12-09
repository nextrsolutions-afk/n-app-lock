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

The Android application compiles against Android 17 API 37.0, while the runtime target remains API 36 until Android 17 behavior changes have been explicitly tested. The minimum supported runtime remains API 29.

The build baseline is aligned with the published Kotlin Multiplatform
compatibility table: Kotlin 2.5.0, Android Gradle Plugin 9.4.0, Gradle 9.8.1.
These versions must still pass CI before being treated as a verified build.
Compose UI and platform SDK versions are managed in their respective clients.


## Opt-in advanced security features

All optional security features live under a dedicated **Advanced Security** section.
Each feature has its own persisted enabled/disabled state, an explanation of what
it does, a platform-availability status, and a dedicated setup action. Features
default to OFF. Installation and first launch must not trigger camera, biometric,
or other optional permission prompts.

The activation flow is:

1. User opens Advanced Security and switches a feature ON.
2. Show a short, plain-language explanation of the feature and the exact access
   it needs.
3. Only after the user taps **Continue / Allow**, check platform capability and
   request the relevant OS authorization.
4. Enable the feature only after authorization succeeds. If denied or unavailable,
   leave it OFF, explain why, and keep core PIN/app-lock functionality working.
5. User can switch the feature OFF at any time. Disable its behavior immediately
   and release associated resources/permissions where the OS allows it.
6. Re-check authorization when the app resumes because users can revoke access
   in system settings.

### Feature placement and behavior

| Feature | Advanced Security location | Android implementation | iOS implementation | Default |
|---|---|---|---|---|
| Biometric unlock | Authentication | AndroidX BiometricPrompt; device credential/PIN fallback; store only the opt-in preference, never biometric data | LocalAuthentication (Face ID/Touch ID/device passcode policy); app PIN fallback | OFF |
| Per-app schedules | Smart Protection > Schedules | Local schedule rules evaluated by the protection engine; user chooses days and time windows | DeviceActivity schedules/thresholds where the approved Screen Time API supports the requested behavior | OFF |
| Protection health monitor | Protection Health | Check Usage Access, overlay, service state, battery restriction guidance, and last successful probe; no extra sensitive permission | Check Family Controls authorization, selected tokens, and shield state | ON for basic, local diagnostics only |
| Intruder alert | Intruder Alert | Explicit camera permission only after opt-in; capture only in a visible, user-understood authentication flow; no hidden/background camera capture | Camera capture only while the app is foregrounded and after camera permission; no hidden capture | OFF |
| Private Vault | Private Vault | App-private encrypted files, Keystore-wrapped encryption key, biometric/PIN gate, explicit file picker import | App sandbox + file protection/Keychain-wrapped key, LocalAuthentication/PIN gate, explicit document/photo picker | OFF |
| Uninstall resistance | Device Protection | Explain limited Device Admin options only if a real, user-approved device policy use case exists; never claim it can prevent uninstall on ordinary personal devices | Not supported as an app feature; iOS controls app removal at OS level | OFF / unavailable where unsupported |

### Important platform and privacy boundaries

- Android camera access is a while-in-use permission. Android 14+ also requires
  the appropriate foreground-service type and permission for camera foreground
  services, and the service cannot generally be started from the background.
  Therefore Intruder Alert must not be designed as a covert always-on camera.
- Apple LocalAuthentication performs biometric matching inside the system
  security boundary. The app receives an authentication result, not face or
  fingerprint templates.
- iOS app blocking uses FamilyControls/ManagedSettings and the user's
  authorization. It is not a general-purpose app-launch interception API.
- Anti-uninstall cannot be promised on ordinary Android personal devices or
  iOS. Android Device Admin is not equivalent to Device Owner and does not make
  an ordinary app undeletable. The UI must label unsupported behavior honestly.
- The Protection Health Monitor is the highest-priority addition because it
  makes existing protection limitations visible instead of silently implying
  that protection is active.
- Every event log stays on-device. Camera images, if the user explicitly enables
  capture, must be stored locally in encrypted form, have a clear retention
  policy, and be deletable by the user. No upload or cloud sync is enabled by
  default.

### Delivery order

1. Advanced Security settings structure and feature-state persistence.
2. Protection Health Monitor and permission-revocation handling.
3. Biometric unlock on both platforms, always retaining PIN fallback.
4. Per-app schedules, implemented with platform-specific capabilities.
5. Private Vault with encrypted local storage and explicit import/export.
6. Intruder Alert as an explicitly enabled, foreground-only capture flow.
7. Uninstall-resistance information panel; only implement controls that the OS
   actually supports, without promising uninstall prevention.

Each milestone requires unit tests and Android/iOS CI. Device-specific behavior
must additionally be tested on physical Android hardware and a signed iPhone
build before it is described as device-verified.


## Product navigation decision (supersedes any earlier navigation sketches)

The app has exactly **two primary destinations**:

1. **Overview**
2. **My Apps**

There is no Settings destination in the bottom navigation and no third
primary Settings tab.

### My Apps screen

- The My Apps screen contains two in-screen lists/segments:
  - **Locked Apps**: apps the user has selected for protection.
  - **Unlocked Apps**: apps the user has not selected for protection, or whose
    protection is currently not active. The UI must distinguish "not selected"
    from "temporarily unlocked" if temporary unlock state is introduced.
- The top app bar has a subtle overflow (three-dot) menu.
- **Settings** is accessed from that overflow menu. It is intentionally a
  secondary, less prominent destination—not a bottom navigation item.
- Advanced Security features are grouped inside Settings, not exposed as
  additional main tabs or cluttering Overview/My Apps.
- Overview remains a concise status dashboard and does not duplicate the
  settings catalogue.

This placement follows Android's current design guidance: settings are usually
secondary navigation and can be placed in the top app bar menu/overflow when
they are not a primary user journey. Keep the Settings label explicit.

### Opt-in permission flow

Every optional feature starts OFF (except basic local health diagnostics, which
may report status without requesting additional access). Tapping a feature's
switch opens a brief explanation first. Only the user's explicit continuation
triggers the platform permission/authorization request. Denial leaves that
feature OFF and does not disable core app locking.
