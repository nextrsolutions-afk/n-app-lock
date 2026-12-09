# iOS application target

The iOS client will use SwiftUI for platform-native navigation and presentation.
The shared Kotlin module contains platform-neutral security policy and domain
models. iOS-only protection must be implemented with Apple's Screen Time APIs:

- FamilyControls for user-authorized app selection and authorization.
- ManagedSettings for shields and restrictions.
- DeviceActivity for schedules and threshold monitoring.
- Keychain for locally stored secrets and protected data.

**Distribution gate:** Family Controls distribution entitlement approval is
required from Apple for App Store distribution. Development signing and
distribution signing are separate checks. The app must not advertise universal
iOS app blocking; available behavior depends on Apple's authorization,
entitlements, OS version, and user consent.

A macOS host with Xcode is required to compile and sign the iOS application.
