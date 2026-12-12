# Security audit

This document is an engineering checklist, not a certification or penetration-test report.

## Scope and caveats

- Review covers the Android Kotlin app, shared Kotlin Multiplatform module, iOS Swift app, GitHub Actions workflows, and local credential/protection flows.
- Findings are based on source review and CI evidence. Physical-device testing and an independent penetration test have not been performed.
- An ordinary consumer App Lock cannot prevent OS force-stop/uninstall, rooted/jailbroken bypass, or revocation of platform permissions.

## Positive controls observed

- Android PIN/pattern/password verifier uses a per-credential random 16-byte salt, PBKDF2-HMAC-SHA256, a 256-bit verifier, constant-time comparison, and clears temporary arrays where practical. New V3 credentials use 600,000 iterations; existing V2 records remain verifiable at 210,000 iterations and are automatically upgraded to V3 after a successful authentication when the secure write succeeds.
- Android vault uses AES-256-GCM with randomized IV and Android Keystore-held key.
- Android manifest has allowBackup=false; app-internal activities, service and boot receiver are exported=false.
- Biometric authentication is delegated to AndroidX BiometricPrompt; biometric templates are not read or stored by the app.
- Android lock-screen and sensitive in-app confirmation paths share persistent escalating lockout counters across all credential modes.
- PIN recovery requires Android device authentication (secure device credential / strong biometric); this is not Android Device Owner provisioning.
- iOS uses Keychain with WhenUnlockedThisDeviceOnly and LocalAuthentication for sensitive UI actions.
- iOS app selection is controlled through Apple's FamilyControls/ManagedSettings APIs.
- GitHub Actions workflows use least-privilege workflow permissions and immutable action commit pins. Gitleaks scans full Git history.

## Findings and remaining work

### High priority
1. Threat-boundary limitation: rooted/jailbroken devices and OS-level force-stop/uninstall can defeat an ordinary App Lock. Keep this limitation explicit. Optional fully managed Android Device Owner mode is a separate deployment choice and must never be enabled silently.
2. Four-digit PIN risk: 4-digit PINs have only 10,000 possibilities. Keep 4–6 as requested, but strongly recommend six digits and make 6 the default. Pattern credentials are generally weaker against shoulder-surfing/smudge attacks; a long passphrase is preferable.
3. Credential mode integration: Android PIN, pattern and password are wired through one verifier for setup, protected-app lock overlay, app-list changes, shutdown, and escalating lockout. The pattern is a continuous swipe across nine nodes; skipped intermediate nodes are inserted automatically. Remaining verification: exercise legacy PIN migration, reboot recovery and recovery on CI/devices, and validate keyboard/accessibility behavior.
4. Android lockout tamperability: attempt counters live in app-private preferences. They resist other ordinary apps, but a rooted attacker can alter/delete them or patch the client. Test reset, reinstall, data-clear and clock-change behavior; do not claim server-enforced lockout.
5. iOS enforcement boundary: Screen Time authorization can be revoked through iOS settings and does not equal Android-style app-launch interception. Verify shields after app restart, authorization revocation and device restart.

### Medium priority
6. Hardware-backed assurance: StrongBox is now preferred, but fallback devices may use TEE or software-backed Keystore. Add diagnostics that report hardware security level without exposing secrets; test representative devices.
7. Release hardening (partially complete): R8 minification/resource shrinking and a dedicated ProGuard rules file are configured, and CI now includes release assembly. Still required: confirm the minified build passes on the latest exact head, keep signing keys isolated, establish artifact provenance, and test update/rollback.
8. Supply-chain checks: weekly Dependabot update monitoring is configured for Gradle and GitHub Actions. CI workflows pin checkout, Java setup, Gradle setup, Android SDK setup (Android workflow), and artifact upload actions to immutable commit SHAs. Gitleaks scans the full Git history. Still required: Gradle dependency locking and verification, vulnerability/SBOM scanning, and a repeatable Kotlin static-analysis gate.
9. CodeQL coverage limitation: the app currently uses Kotlin Gradle plugin 2.5.0. The CodeQL Kotlin extractor on the hosted runner used for the failed run rejected this compiler version as too recent. The CodeQL workflow has therefore been narrowed to Swift, with an explicit manual iOS Simulator build so the Swift analysis can run reliably. This means Kotlin source is NOT currently covered by CodeQL; do not describe the repository as having full Kotlin CodeQL coverage. Re-enable Kotlin CodeQL only after the CodeQL bundle supports Kotlin 2.5.0, or after a separately validated compatible analysis setup is available.
10. Security tests: add Android instrumentation tests for non-exported components, backup disabled, secure-window flags, lockout persistence, vault corruption/key invalidation, and recovery. Add iOS tests for Keychain migration, write failures, authorization revocation, and shield restoration.
11. Tampering resilience: assess Play Integrity / root detection / debugger or hooking signals as risk indicators only. They are bypassable and must not be the sole security boundary.
12. Input leakage: confirm no credentials enter logs, crash reports, analytics, clipboard, autofill, or keyboard learning. Consider secure text entry, clearing input buffers and screenshot checks on every sensitive screen.
13. Security state integrity: iOS protection toggle writes now fail closed and surface errors. App selection changes are staged locally and only committed to the published selection/shields after Keychain confirms persistence; a failed write leaves the previous selection and shields intact. Keychain read/corruption failures now block protection changes, expose storage health, preserve existing OS-managed shields, and retry secure-state loading when the app returns to the foreground (including after first device unlock). Still test iOS selection-write/read failures and Android KeyStore/vault write failures/key invalidation. Never visually claim protection is enabled or a new credential is saved if secure persistence failed.
14. Android overlay design: Usage Access polling and overlays are inherently less robust than OS-level app-lock APIs. Validate OEM battery-kill behavior, permission overlays, accessibility interaction and notification visibility.

## Required verification before release

- Android CI and iOS CI both passed on commit `df10a2e1745e82dd468f78e03e2e569e4ec63096`: Android run [48947578055](https://github.com/nextrsolutions-afk/n-app-lock/actions/runs/48947578055), iOS run [48947578390](https://github.com/nextrsolutions-afk/n-app-lock/actions/runs/48947578390). Gitleaks passed on the same commit: [48947578092](https://github.com/nextrsolutions-afk/n-app-lock/actions/runs/48947578092). The initial CodeQL run [48947578056](https://github.com/nextrsolutions-afk/n-app-lock/actions/runs/48947578056) failed due to Kotlin 2.5.0 extractor incompatibility and Swift autobuild selecting an iPhoneOS build without the required simulator framework. A follow-up changed CodeQL to a manual simulator build and current pinned v4.39.5 action; its result is pending.
- Android CI completed debug and minified release assembly, release lint, Android unit tests, and shared Android host tests on commit `740518b76aa80947ab406e533d75f2ddef64aa32` (run [48946660976](https://github.com/nextrsolutions-afk/n-app-lock/actions/runs/48946660976)). iOS CI built the shared Kotlin iOS Simulator framework and iOS Simulator app on that commit (run [48946660967](https://github.com/nextrsolutions-afk/n-app-lock/actions/runs/48946660967)). The newer documentation and security-workflow commits also have successful Android/iOS CI. CI success is build/test automation evidence only: it is not physical-device verification, App Store entitlement approval, or proof that iOS provides Android-equivalent app-launch interception.
- Verify monotonic lockout behavior on device: change wall-clock time forward/backward, reboot during each escalation tier, and confirm an active lockout cannot be skipped by clock adjustment. A reboot may restart the active tier's full interval by design.
- Run OWASP MASVS/MASTG checklist with evidence for every applicable control; record PASS / FAIL / NOT APPLICABLE rather than assuming compliance.
- Run CredentialStoreTest for PIN, pattern, password validation, verifier round trips and legacy PIN compatibility; add device/instrumentation tests for all three lock surfaces and credential reset.
- Static analysis: Android Lint, Kotlin analysis, Swift CodeQL analysis, dependency/SBOM and secret scan. Kotlin CodeQL remains a known coverage gap until the extractor supports the project's Kotlin version.
- Dynamic testing on physical Android devices: normal, no-StrongBox, StrongBox/TEE if available, biometric absent/enrolled, screen-off, reboot, permission revoked, app force-stop, low-memory/OEM battery policy.
- Dynamic testing on physical iOS devices with Family Controls entitlement: authorization granted/revoked, app restart, device restart, shield restoration, Keychain unavailable while locked.
- Authorized penetration test: exported components/IPC, local storage, credential brute force, recovery abuse, overlay interaction, tampering, backups, logs, screenshots, dependency vulnerabilities.
- Do not claim unhackable, 100% secure, OWASP certified, or MASVS compliant unless independently verified and accurately scoped.

## Release gate

No production security sign-off until all high-priority findings are resolved or explicitly accepted, CI passes on the exact release commit, and physical-device testing plus an independent security review are complete.
