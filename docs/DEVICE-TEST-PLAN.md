# N APP LOCK — Physical Device Verification Plan

This checklist is the manual release-verification companion to GitHub Actions. CI builds and unit tests do not replace tests on actual devices. Record the exact device model, OS version, app commit/artifact, date, tester, result, and evidence for every run. Never mark an item PASS without reproducing it.

## Test record

- Device model:
- OS version/build:
- App artifact and commit:
- Date / tester:
- Permissions and special access granted:
- Result: NOT RUN / PASS / FAIL / BLOCKED
- Evidence (screenshots with secrets hidden, logs without credentials):

## Android test matrix

### Install and first launch
- [ ] Fresh install succeeds on a supported Android API 29+ device.
- [ ] First launch shows the intended Overview and My Apps navigation.
- [ ] App discovery shows launcher-visible apps and does not claim to enumerate hidden/system packages.
- [ ] Credential setup accepts valid PIN, pattern, and password; rejects invalid lengths/formats.
- [ ] Closing/reopening the app preserves credential state without exposing raw credentials.

### APK upgrade and data retention
- [ ] Install a signed baseline APK, complete credential setup, enable at least one protected app, and change a non-secret preference.
- [ ] Install a later APK signed with the exact same release keystore using Android's normal Update flow (do not uninstall first).
- [ ] Confirm Android reports an update rather than a signature conflict or “App not installed”.
- [ ] Confirm the credential still verifies, the protected-app list and preferences remain intact, and protection can resume.
- [ ] Confirm the new APK has the same application ID and signer certificate and a strictly higher versionCode.
- [ ] Confirm the release signing keystore is backed up securely and never stored in the repository.
- [ ] Confirm uninstall/data-clear is treated as destructive and is not part of the update procedure.

### Protection lifecycle
- [ ] Usage Access and overlay access are requested only through clear user-facing explanations.
- [ ] Protection cannot start when required permissions, selected apps, or credential state are missing.
- [ ] Selected app opens to the lock surface after protection starts.
- [ ] Successful credential unlock opens the selected app and honors each configured grace period.
- [ ] Screen-off clears temporary unlock state according to policy.
- [ ] Removing an app from the protected list takes effect without stale selection.
- [ ] Stopping protection requires current credential confirmation.

### Authentication and recovery
- [ ] Enrolled fingerprint/strong biometric is offered first when the optional biometric mode is enabled.
- [ ] “Use app PIN instead” provides the configured app credential fallback.
- [ ] PIN, pattern and password lock surfaces all verify through the same credential policy.
- [ ] Wrong attempts trigger the expected escalating lockout.
- [ ] Changing wall-clock time forward/backward does not bypass an active lockout.
- [ ] Reboot during lockout conservatively restores the active escalation tier.
- [ ] Reboot with protection enabled restores protection only when permissions and credential state remain valid.
- [ ] Device-authenticated recovery can reset the app credential; unauthenticated recovery cannot.
- [ ] Corrupt/unavailable vault or failed persistence blocks unsafe state changes and does not show false success.

### Android resilience / OEM checks
- [ ] Android 13+ Active apps Task Manager Stop removes the app process and foreground-service notification as expected on a normal personal install.
- [ ] After Task Manager Stop, manually launch N APP LOCK and verify the previously enabled protection service is restarted and health status updates.
- [ ] Verify a normal personal install still shows the system Stop action; N APP LOCK must not claim it can hide or block it.
- [ ] On a separately provisioned Device Owner test device, verify `setUserControlDisabledPackages` is applied and the system no longer offers user force-stop for N APP LOCK.
- [ ] If Device Owner policy application fails or is revoked, report the limitation and do not claim Stop protection.
- [ ] App behavior after force-stop is documented as an OS limitation; do not claim force-stop prevention.
- [ ] App behavior after uninstall/data clear is documented; do not claim uninstall prevention.
- [ ] Battery optimization / background restrictions / low-memory behavior is checked.
- [ ] Multi-window, notification shade, permission overlays and accessibility interactions are checked.
- [ ] Secure-window behavior is checked on main, biometric, recovery and overlay screens.
- [ ] Backup/restore and device-transfer exclusions are checked.
- [ ] StrongBox-backed and fallback Keystore devices are tested where available.

## iOS test matrix

### Install and authorization
- [ ] Development-signed app installs on a supported physical iPhone.
- [ ] Family Controls authorization is requested with a clear explanation.
- [ ] FamilyActivityPicker selection is saved and restored.
- [ ] User cancellation/denial does not falsely show protection enabled.
- [ ] Protected-app selection changes are persisted before shields/UI state change.

### Credentials and sensitive actions
- [ ] PIN, swipe pattern and password setup validate all documented constraints.
- [ ] Pattern swipe inserts skipped intermediate nodes and rejects repeated nodes.
- [ ] Credential verifier survives app restart and is not stored as raw input.
- [ ] Wrong attempts trigger persisted escalating lockout.
- [ ] Changing a credential requires the existing authorized system-authentication flow.
- [ ] Changing protected-app selection or disabling protection requires the configured local credential and device authentication.
- [ ] Keychain read/write failure does not falsely commit a new selection or remove existing shields.

### Screen Time / lifecycle
- [ ] Selected apps/sites show the expected Apple-managed shields.
- [ ] Shields remain correct after app restart and device restart.
- [ ] Revoking Family Controls authorization is detected and accurately reflected.
- [ ] Existing shields are not silently represented as newly enabled if secure state cannot be loaded.
- [ ] Touch ID / Face ID and device-passcode fallback behave as expected.

## Release acceptance

- [ ] All applicable high-priority security findings are PASS or have a documented owner-approved exception.
- [ ] No unresolved crash, data-loss, credential persistence, or false-protection-success issue.
- [ ] Android minified release artifact installs and passes smoke tests.
- [ ] iOS development build passes device smoke tests with the required entitlement.
- [ ] Store signing, privacy disclosures, permission explanations and platform policy review are complete.
- [ ] An independent security review is completed before any broad production security claim.

## Known platform boundaries

Android Usage Access and overlay protection are best-effort and can be affected by OS settings, OEM background limits, force-stop, uninstall, root, and device compromise. iOS shields depend on Apple's FamilyControls authorization and entitlement model; a third-party iOS app cannot intercept every arbitrary app launch with its own PIN/pattern/password. These are product boundaries, not test failures.
