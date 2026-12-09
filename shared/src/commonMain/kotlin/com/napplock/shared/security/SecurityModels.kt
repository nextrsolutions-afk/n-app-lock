package com.napplock.shared.security

/**
 * Platform-neutral security contracts.
 *
 * Secrets are never stored by this module. Platform adapters must use
 * Android Keystore or the iOS Keychain and must not persist raw PINs.
 */
enum class AuthenticationMethod {
    PIN,
    BIOMETRIC,
    DEVICE_CREDENTIAL
}

data class ProtectionTarget(
    /** Opaque identifier: Android package name or an iOS Family Controls token reference. */
    val platformIdentifier: String,
    val displayName: String,
    val isProtected: Boolean
)

data class SecurityPreferences(
    val lockOnScreenOff: Boolean = true,
    val relockDelaySeconds: Int = 0,
    val maxFailedAttempts: Int = 5,
    val biometricEnabled: Boolean = false
) {
    init {
        require(relockDelaySeconds in 0..300) { "Re-lock delay must be between 0 and 300 seconds." }
        require(maxFailedAttempts in 3..20) { "Failed-attempt limit must be between 3 and 20." }
    }
}

data class PinValidation(
    val accepted: Boolean,
    val reason: String? = null
)

object PinPolicy {
    fun validate(pin: String): PinValidation {
        if (pin.length !in 6..12) {
            return PinValidation(false, "PIN must contain 6 to 12 digits.")
        }
        if (pin.any { it !in '0'..'9' }) {
            return PinValidation(false, "PIN can contain digits only.")
        }
        if (pin.all { it == pin.first() }) {
            return PinValidation(false, "Choose a PIN that is not made of one repeated digit.")
        }
        val ascending = pin.windowed(6).any { window ->
            window.zipWithNext().all { (a, b) -> b.code == a.code + 1 }
        }
        val descending = pin.windowed(6).any { window ->
            window.zipWithNext().all { (a, b) -> b.code == a.code - 1 }
        }
        if (ascending || descending) {
            return PinValidation(false, "Avoid predictable sequential PINs.")
        }
        return PinValidation(true)
    }
}

/**
 * Implementations belong to each platform:
 * Android: Android Keystore-backed encryption.
 * iOS: Keychain with an appropriate accessibility policy.
 */
interface SecureVault {
    fun write(key: String, value: ByteArray)
    fun read(key: String): ByteArray?
    fun delete(key: String)
}


/** Pure timing policy for temporary app unlocks; zero means unlock until app exit. */
object UnlockWindowPolicy {
    fun expiresAt(nowMillis: Long, delaySeconds: Int): Long? {
        require(delaySeconds in 0..300) { "Unlock delay must be between 0 and 300 seconds." }
        return if (delaySeconds == 0) null else nowMillis + delaySeconds * 1_000L
    }

    fun isExpired(expiresAtMillis: Long?, nowMillis: Long): Boolean =
        expiresAtMillis != null && nowMillis >= expiresAtMillis
}
