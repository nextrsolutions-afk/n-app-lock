# N APP LOCK Credential Modes — Design Specification

## User-facing choices

N APP LOCK should offer a credential choice during first-time setup and in Settings > Security:
1. **PIN** — numeric keypad, 4–6 digits (user-requested hard maximum: 6).
2. **Pattern** — 3×3 dot grid; require at least 4 distinct dots; show a clear replay/confirm step.
3. **Password / passphrase** — text keyboard, 8–64 characters; allow letters, numbers, symbols and spaces. Do not force arbitrary character mixtures; encourage a longer memorable passphrase.
4. **Biometric unlock** — optional convenience layer, never the only recovery method; always retain the chosen knowledge credential as fallback.

## Setup and change flow

- Choose one primary knowledge credential (PIN, Pattern, or Password).
- Enter it, confirm it, then show a completion state and the selected method in Settings.
- Changing the method requires successful verification of the current credential or strong OS biometric/device-credential recovery.
- Do not silently migrate or discard a user's existing credential. Preserve the legacy PIN verifier and migrate only after successful verification.
- In-app sensitive actions (changing locked apps, stopping protection, changing credential) must verify the currently selected credential, not assume a numeric PIN.

## Security controls

- Store only a salted, slow password verifier inside the platform secure vault; never store raw credentials or pattern coordinates.
- Use a versioned credential record containing credential type, salt, KDF parameters and verifier. Keep legacy PIN records readable during migration.
- Apply the same persistent escalating failed-attempt throttle to every credential type and every sensitive in-app confirmation path.
- Clear credential input after every attempt; mask password by default with an explicit show/hide toggle.
- Protect credential screens against screenshots where supported; do not log typed secrets or pattern paths.
- Reject obvious weak PINs (repeated digits and simple ascending/descending sequences) and commonly used passwords. Explain why a choice is rejected.
- Pattern is a convenience option, not stronger than a well-chosen passphrase; warn that shoulder-surfing and smudge traces can expose patterns.
- Biometrics are handled only by OS APIs. Never access or store biometric templates.

## Platform constraints

- Android can support all three knowledge methods in the app's own lock surface, subject to the current Usage Access/overlay architecture and its reliability limits.
- iOS cannot intercept arbitrary app launches. Its app shielding remains based on Apple's Screen Time / Family Controls APIs; do not imply Android-style per-app launch interception or claim identical behavior.
- A generic Android strong-biometric prompt may accept face authentication on some devices; the app cannot guarantee fingerprint-only across all manufacturers.

## Implementation acceptance criteria

- PIN accepts 4, 5, or 6 digits only; rejects fewer than 4 and more than 6.
- Pattern accepts only a valid 3×3 path of at least 4 distinct nodes and requires confirmation.
- Password accepts 8–64 characters, including spaces and symbols; includes show/hide and confirm.
- Lock-screen unlock, app-list confirmation, stop-protection confirmation, and credential-change verification all dispatch through the same selected credential type.
- Legacy PIN users can still unlock and then explicitly migrate to the new credential-record format.
- Unit tests cover validation, record-version compatibility, migration, lockout, and all sensitive confirmation paths.
- No release claim until CI passes and the final physical-device check is performed.
