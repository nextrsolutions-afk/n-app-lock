# N APP LOCK — Security Audit & Hardening Plan

Audit baseline: OWASP MASVS control groups (STORAGE, CRYPTO, AUTH, NETWORK, PLATFORM, CODE, RESILIENCE, PRIVACY) and MASTG-style static/dynamic verification.

## Scope and threat model

N APP LOCK is a local device utility. It has no remote account/backend in the inspected code. Relevant assets are the credential verifier, protected-app selection, protection-enabled state, lockout state, security activity, and OS authorization state.

Assume an attacker may probe exported Android components, observe screenshots/app-switcher snapshots/logs, reverse engineer the package, guess credentials, use rooted/jailbroken devices or runtime instrumentation, exploit dependencies/build pipeline, or revoke Usage Access/overlay/Screen Time authorization.

Important boundary: a normal consumer app cannot prevent Android Settings from force-stopping or uninstalling it, and cannot provide kernel-level app-launch interception. Root/jailbreak/device-owner compromise can bypass local client-side controls. iOS third-party apps cannot intercept arbitrary app launches; FamilyControls/ManagedSettings shields are Apple's supported model. Never market this product as unhackable.

## Changes applied in this audit pass

- Android main app, biometric activity, PIN recovery activity, and overlay lock surface now set secure-window flags to reduce screenshots and recent-app snapshot leakage.
- Android recovery PIN entry now enforces the same 4–6 digit maximum and guidance as the new PIN policy.
- Android lock overlay supports PIN, continuous 3×3 swipe patterns (with intermediate nodes included), and passwords; text entry is masked, blocks obscured touches, excludes autofill, and requests no personalized keyboard learning.
- Android Settings now supports a unified credential dispatcher for PIN (4–6 digits), 3×3 pattern (at least four distinct nodes), and password (8–64 characters with letters and numbers). Lock-screen verification, app-list changes and protection shutdown use the same verifier and throttling policy. Pattern/password credentials are salted PBKDF2-HMAC-SHA256 verifiers in the encrypted Keystore vault; raw values are not persisted. Existing legacy PIN verifier records remain supported until credential upgrade.
- Secure recovery now resets any credential mode to a new PIN after Android device-credential / strong-biometric authentication. The new verifier is committed before lockout counters are cleared, and partial lockout-reset failures are reported accurately. If vault metadata cannot be read, recovery can reset the credential-only encrypted vault and its Keystore key, but only after the Android system-authentication gate succeeds; PIN strength is checked before that reset.
- Credential metadata reads now fail closed: vault read errors or corrupt/unsupported v2 records are not treated as a missing credential; Settings blocks normal credential replacement and offers device-authenticated recovery. Failed in-app-attempt counters report persistence failures rather than silently claiming a saved throttle.
- Android sensitive-control throttling rejects malformed/negative persisted counters and deadlines instead of coercing them into a fresh state. A correct credential is not accepted for protected-list changes or protection shutdown unless clearing the prior failure state is durably committed; credential replacement is likewise blocked if that reset cannot be saved.
- iOS credential replacement commits the new Keychain verifier before attempting to clear the old failure-state record. If failure-state cleanup is unavailable, the prior lockout remains in force (fail closed). iOS PINs accept ASCII digits only, matching Android validation.
- Android secure-vault writes/deletes now use synchronous commit and fail visibly instead of reporting success before persistence completes.
- Android app-lock and sensitive-control throttles now use `SystemClock.elapsedRealtime()` plus the Android boot counter instead of adjustable wall-clock time. An active lockout is conservatively restarted for its escalation interval after a reboot; temporary app unlock timers also use elapsed realtime.
- Lockout restoration now treats an unavailable boot counter as an untrusted clock epoch and restarts the active escalation tier. Lockout and temporary-unlock deadline arithmetic saturates at `Long.MAX_VALUE` rather than wrapping into an expired/negative deadline.
- Added unit coverage for unavailable boot identity, reboot lockout restoration, lockout/temporary-unlock deadline overflow, V3's fixed 600,000-iteration work factor, rejection of modified V3 work factors, and backward verification and automatic V3 upgrade of V2 credentials, including safe behavior when the upgrade write fails.
- Android Keystore now attempts StrongBox-backed AES-256-GCM key generation, then falls back to the platform Keystore provider if StrongBox is unavailable.
- Android manifest explicitly disables cleartext network traffic; backup was already disabled and internal activities/services/receiver are non-exported.
- iOS Keychain writes now update existing items rather than deleting first, reducing the gap in which a credential/state item could be absent.
- iOS protected-app selection and protection-enabled state are migrated from UserDefaults into Keychain using WhenUnlockedThisDeviceOnly; legacy values are migrated on startup.
- iOS protection toggles now persist to Keychain before changing published UI state or applying/removing shields; Keychain write errors are returned to the Settings UI instead of being silently ignored.
- iOS now includes an optional local PIN (4–6 digits), 3×3 node-sequence pattern (4–9 unique nodes), or password (8–64 characters including letters and numbers). Only a random-salted PBKDF2-HMAC-SHA256 verifier (600,000 iterations, 256-bit output) is stored in the device-only Keychain; comparisons are constant-time. Protected-app list changes and protection shutdown require the configured app credential plus iOS device authentication. Changing an existing credential requires device authentication. Failed credential checks are persisted in Keychain and escalate to timed lockouts; a reboot conservatively restarts the current lockout interval.
- iOS credential scope is deliberately limited: this local credential gates N APP LOCK's own sensitive settings/actions. It does not replace Apple's FamilyControls authorization and does not make arbitrary iOS app launches ask for this PIN/pattern/password. iOS app shielding continues to be enforced only through Apple's Screen Time APIs.
- Android release builds now enable R8 minification and resource shrinking with a dedicated conservative ProGuard rules file; Android CI builds debug and minified release variants, runs release lint, and executes Android/shared unit tests.
- Android Lint failure on `PACKAGE_USAGE_STATS` was traced to `ProtectedPermissions`. The manifest declaration is retained with a narrowly scoped `tools:ignore` because this is an AppOp granted by the user through Settings, not a runtime permission. Android and iOS CI both passed on commit `37a1b3d9c8c0defe129890572328a5b29b7577b0` after this correction.
- Android reboot recovery previously checked only the legacy PIN store, so new unified PIN/pattern/password credentials could prevent protection from restarting after reboot. The receiver now checks `CredentialStore` and fails safely on vault errors.
- Android protection startup now validates selected apps, Usage Access, overlay access and the unified credential before starting. Service-start exceptions and preference-persistence failures are reported to the UI instead of showing a false success state. Stop state is committed before the service is stopped.
- Android CI now uploads the release Lint HTML/text reports even when the build step fails, so future warnings can be reviewed rather than hidden by the first fatal error.

## Positive controls observed

- Android PIN/pattern/password verifier uses a per-credential random 16-byte salt, PBKDF2-HMAC-SHA256, a 256-bit verifier, constant-time comparison, and clears temporary arrays where practical. New V3 credentials use 600,000 iterations; existing V2 records remain verifiable at 210,000 iterations and are automatically upgraded to V3 after a successful authentication when the secure write succeeds.
- Android vault uses AES-256-GCM with randomized IV and Android Keystore-held key.
- Android manifest has allowBackup=false; app-internal activities, service and boot receiver are exported=false.
- Biometric authentication is delegated to AndroidX BiometricPrompt; biometric templates are not read or stored by the app.
- Android lock-screen and sensitive in-app confirmation paths share persistent escalating lockout counters across all credential modes.
- PIN recovery requires Android device authentication (secure device credential / strong biometric); this is not Android Device Owner provisioning.
- iOS uses Keychain with WhenUnlockedThisDeviceOnly and LocalAuthentication for sensitive UI actions.
- iOS app selection is controlled through Apple's FamilyControls/ManagedSettings APIs.

## Findings and remaining work

### High priority
1. Threat-boundary limitation: rooted/jailbroken devices and OS-level force-stop/uninstall can defeat an ordinary App Lock. Keep this limitation explicit. Optional fully managed Android Device Owner mode is a separate deployment choice and must never be enabled silently.
2. Four-digit PIN risk: 4-digit PINs have only 10,000 possibilities. Keep 4–6 as requested, but strongly recommend six digits and make 6 the default. Pattern credentials are generally weaker against shoulder-surfing/smudge attacks; a long passphrase is preferable.
3. Credential mode integration: Android PIN, pattern and password are wired through one verifier for setup, protected-app lock overlay, app-list changes, shutdown, and escalating lockout. The pattern is a continuous swipe across nine nodes; skipped intermediate nodes are inserted automatically. Remaining verification: confirm the new unit tests pass on the exact release commit, exercise legacy PIN migration, reboot recovery and recovery on CI/devices, and validate keyboard/accessibility behavior.
4. Android lockout tamperability: attempt counters live in app-private preferences. They resist other ordinary apps, but a rooted attacker can alter/delete them or patch the client. Test reset, reinstall, data-clear and clock-change behavior; do not claim server-enforced lockout.
5. iOS enforcement boundary: Screen Time authorization can be revoked through iOS settings and does not equal Android-style app-launch interception. Verify shields after app restart, authorization revocation and device restart.

### Medium priority
6. Hardware-backed assurance: StrongBox is now preferred, but fallback devices may use TEE or software-backed Keystore. Add diagnostics that report hardware security level without exposing secrets; test representative devices.
7. Release hardening (partially complete): R8 minification/resource shrinking and a dedicated ProGuard rules file are configured, and CI now includes release assembly. Still required: confirm the minified build passes, keep signing keys isolated, establish artifact provenance, and test update/rollback.
8. Supply-chain checks: weekly Dependabot update monitoring is configured for Gradle and GitHub Actions. Both CI workflows now pin checkout, Java setup, Gradle setup, Android SDK setup (Android workflow), and artifact upload actions to immutable commit SHAs. Still required: Gradle dependency locking and verification, vulnerability/SBOM scanning, secret scanning, and a repeatable static-analysis gate.
9. Security tests: add Android instrumentation tests for non-exported components, backup disabled, secure-window flags, lockout persistence, vault corruption/key invalidation, and recovery. Add iOS tests for Keychain migration, write failures, authorization revocation, and shield restoration.
10. Tampering resilience: assess Play Integrity / root detection / debugger or hooking signals as risk indicators only. They are bypassable and must not be the sole security boundary.
11. Input leakage: confirm no credentials enter logs, crash reports, analytics, clipboard, autofill, or keyboard learning. Consider secure text entry, clearing input buffers and screenshot checks on every sensitive screen.
12. Security state integrity: iOS protection toggle writes now fail closed and surface errors. App selection changes are staged locally and only committed to the published selection/shields after Keychain confirms persistence; a failed write leaves the previous selection and shields intact. Keychain read/corruption failures now block protection changes, expose storage health, preserve existing OS-managed shields, and retry secure-state loading when the app returns to the foreground (including after first device unlock). Still test iOS selection-write/read failures and Android KeyStore/vault write failures/key invalidation. Never visually claim protection is enabled or a new credential is saved if secure persistence failed.
13. Android overlay design: Usage Access polling and overlays are inherently less robust than OS-level app-lock APIs. Validate OEM battery-kill behavior, permission overlays, accessibility interaction and notification visibility.

## Required verification before release

- Exact-head CI verification: on 2026-12-12, Android CI run `48946660976` and iOS CI run `48946660967` both completed successfully on commit `740518b76aa80947ab406e533d75f2ddef64aa32`. Android CI completed debug and minified release assembly, release lint, Android unit tests, and shared Android host tests; it uploaded both debug and minified release APK artifacts. iOS CI built the shared Kotlin iOS Simulator framework and iOS Simulator app, then uploaded the simulator app. The verified code includes Android fail-closed sensitive-control throttle handling and iOS credential-save ordering/ASCII PIN validation. CI success is build/test automation evidence only: it is not physical-device verification, App Store entitlement approval, or proof that iOS provides Android-equivalent app-launch interception.
- Verify monotonic lockout behavior on device: change wall-clock time forward/backward, reboot during each escalation tier, and confirm an active lockout cannot be skipped by clock adjustment. A reboot may restart the active tier's full interval by design.
- Run OWASP MASVS/MASTG checklist with evidence for every applicable control; record PASS / FAIL / NOT APPLICABLE rather than assuming compliance.
- Run CredentialStoreTest for PIN, pattern, password validation, verifier round trips and legacy PIN compatibility; add device/instrumentation tests for all three lock surfaces and credential reset.
- Static analysis: Android Lint, Kotlin analysis, Swift analysis, dependency/SBOM and secret scan.
- Dynamic testing on physical Android devices: normal, no-StrongBox, StrongBox/TEE if available, biometric absent/enrolled, screen-off, reboot, permission revoked, app force-stop, low-memory/OEM battery policy.
- Dynamic testing on physical iOS devices with Family Controls entitlement: authorization granted/revoked, app restart, device restart, shield restoration, Keychain unavailable while locked.
- Authorized penetration test: exported components/IPC, local storage, credential brute force, recovery abuse, overlay interaction, tampering, backups, logs, screenshots, dependency vulnerabilities.
- Do not claim unhackable, 100% secure, OWASP certified, or MASVS compliant unless independently verified and accurately scoped.

## Release gate

No production security sign-off until all high-priority findings are resolved or explicitly accepted, CI passes on the exact release commit, and physical-device testing plus an independent security review are complete.