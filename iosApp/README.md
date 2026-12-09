# iOS application target

The iOS client is a native SwiftUI application target in NAppLock.xcodeproj.
It links the static Kotlin Multiplatform Shared framework built from the
shared module.

Platform integrations:
- FamilyControls for user-authorized app selection and authorization.
- ManagedSettings for app and website shields.
- DeviceActivity will be used for schedules and threshold monitoring.
- Keychain for local secrets and protected data.

**Distribution gate:** Apple approval of the Family Controls distribution
entitlement is required for App Store distribution. Development signing and
distribution signing are separate checks. The app must not advertise universal
iOS app blocking; available behavior depends on Apple's authorization,
entitlements, OS version, and user consent.

A macOS host with Xcode is required to compile and sign the iOS application.
