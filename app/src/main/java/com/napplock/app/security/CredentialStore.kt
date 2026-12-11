package com.napplock.app.security

import com.napplock.shared.security.PinPolicy
import com.napplock.shared.security.SecureVault
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

enum class CredentialType(val id: Byte, val label: String) {
    PIN(1, "PIN"),
    PATTERN(2, "Pattern"),
    PASSWORD(3, "Password");

    companion object {
        fun fromId(id: Byte): CredentialType? = entries.firstOrNull { it.id == id }
    }
}

/**
 * Unified local credential verifier. Only a salted PBKDF2 verifier is stored;
 * raw credentials never enter the vault.
 *
 * V3 records use 600,000 PBKDF2-HMAC-SHA256 iterations. Existing V2 records
 * remain readable at their original 210,000 iterations until the user changes
 * their credential, at which point create() writes the stronger V3 format.
 */
class CredentialStore(
    private val vault: SecureVault,
    private val random: SecureRandom = SecureRandom()
) {
    fun hasCredential(): Boolean = currentType() != null

    /**
     * Returns null only when no credential exists. A corrupt or unsupported
     * record is an explicit error so callers fail closed instead of silently
     * falling back to setup or credential replacement.
     */
    fun currentType(): CredentialType? {
        val record = vault.read(STORAGE_KEY)
        if (record != null) {
            try {
                return decodeType(record)
                    ?: throw IllegalStateException(
                        "Saved credential data is damaged or unsupported. Use secure recovery before changing protection."
                    )
            } finally {
                record.fill(0)
            }
        }
        val legacy = vault.read(LEGACY_PIN_KEY)
        return try {
            if (legacy != null) CredentialType.PIN else null
        } finally {
            legacy?.fill(0)
        }
    }

    fun create(type: CredentialType, value: String) {
        require(validate(type, value)) { validationMessage(type) }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        var verifier: ByteArray? = null
        try {
            verifier = derive(value, salt, CURRENT_ITERATIONS)
            val record = ByteBuffer.allocate(RECORD_BYTES_V3)
                .put(FORMAT_VERSION_V3)
                .put(type.id)
                .putInt(CURRENT_ITERATIONS)
                .put(salt)
                .put(verifier)
                .array()
            try {
                // Commit the replacement before attempting legacy cleanup.
                vault.write(STORAGE_KEY, record)
            } finally {
                record.fill(0)
            }
            // A stale legacy verifier is harmless once V3 exists; cleanup is best effort.
            runCatching { vault.delete(LEGACY_PIN_KEY) }
        } finally {
            verifier?.fill(0)
            salt.fill(0)
        }
    }

    fun verify(value: String): Boolean {
        val record = vault.read(STORAGE_KEY)
        if (record == null) {
            // Backward-compatible verification for installs created before V2.
            return PinCredentialStore(vault).verify(value)
        }
        try {
            val iterations: Int
            val saltOffset: Int
            when (record.firstOrNull()) {
                FORMAT_VERSION_V2 -> {
                    if (record.size != RECORD_BYTES_V2) return false
                    iterations = LEGACY_ITERATIONS
                    saltOffset = V2_SALT_OFFSET
                }
                FORMAT_VERSION_V3 -> {
                    if (record.size != RECORD_BYTES_V3) return false
                    iterations = ByteBuffer.wrap(record, V3_ITERATIONS_OFFSET, Int.SIZE_BYTES).getInt()
                    // Never accept attacker-controlled iteration counts. V3 has
                    // one fixed, reviewed work factor; future changes need a new version.
                    if (iterations != CURRENT_ITERATIONS) return false
                    saltOffset = V3_SALT_OFFSET
                }
                else -> return false
            }
            val type = CredentialType.fromId(record[1]) ?: return false
            if (!validate(type, value)) return false
            val salt = record.copyOfRange(saltOffset, saltOffset + SALT_BYTES)
            val expected = record.copyOfRange(saltOffset + SALT_BYTES, saltOffset + SALT_BYTES + VERIFIER_BYTES)
            val actual = try {
                derive(value, salt, iterations)
            } catch (error: Exception) {
                expected.fill(0)
                salt.fill(0)
                throw error
            }
            val matched = try {
                MessageDigest.isEqual(expected, actual)
            } finally {
                salt.fill(0)
                expected.fill(0)
                actual.fill(0)
            }
            // Upgrade a valid legacy V2 verifier immediately after successful
            // authentication. A failed write leaves the old verifier intact.
            if (matched && record[0] == FORMAT_VERSION_V2) {
                runCatching { create(type, value) }
            }
            return matched
        } finally {
            record.fill(0)
        }
    }

    fun clear() {
        vault.delete(STORAGE_KEY)
        vault.delete(LEGACY_PIN_KEY)
    }

    fun validate(type: CredentialType, value: String): Boolean = when (type) {
        CredentialType.PIN -> value.length in 4..6 && value.all { it in '0'..'9' } && PinPolicy.validate(value).accepted
        CredentialType.PATTERN -> {
            val nodes = value.split("-")
            nodes.size in 4..9 && nodes.all { it.length == 1 && it[0] in '1'..'9' } &&
                nodes.distinct().size == nodes.size
        }
        CredentialType.PASSWORD -> value.length in 8..64 &&
            value.any(Char::isLetter) && value.any(Char::isDigit)
    }

    private fun validationMessage(type: CredentialType): String = when (type) {
        CredentialType.PIN -> "PIN must be 4–6 digits. Avoid repeated or sequential digits."
        CredentialType.PATTERN -> "Pattern must use at least 4 different nodes from the 3×3 grid."
        CredentialType.PASSWORD -> "Password must be 8–64 characters and include letters and numbers."
    }

    private fun decodeType(record: ByteArray): CredentialType? {
        val validRecord = when (record.firstOrNull()) {
            FORMAT_VERSION_V2 -> record.size == RECORD_BYTES_V2
            FORMAT_VERSION_V3 -> record.size == RECORD_BYTES_V3 &&
                ByteBuffer.wrap(record, V3_ITERATIONS_OFFSET, Int.SIZE_BYTES).getInt() == CURRENT_ITERATIONS
            else -> false
        }
        return if (validRecord) CredentialType.fromId(record[1]) else null
    }

    private fun derive(value: String, salt: ByteArray, iterations: Int): ByteArray {
        val password = value.toCharArray()
        val spec = PBEKeySpec(password, salt, iterations, VERIFIER_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            password.fill('\u0000')
        }
    }

    private companion object {
        const val STORAGE_KEY = "auth.credential.verifier.v2"
        const val LEGACY_PIN_KEY = "auth.pin.verifier.v1"
        const val FORMAT_VERSION_V2: Byte = 2
        const val FORMAT_VERSION_V3: Byte = 3
        const val SALT_BYTES = 16
        const val VERIFIER_BITS = 256
        const val VERIFIER_BYTES = VERIFIER_BITS / 8
        const val LEGACY_ITERATIONS = 210_000
        const val CURRENT_ITERATIONS = 600_000
        const val V2_SALT_OFFSET = 2
        const val V3_ITERATIONS_OFFSET = 2
        const val V3_SALT_OFFSET = 2 + Int.SIZE_BYTES
        const val RECORD_BYTES_V2 = V2_SALT_OFFSET + SALT_BYTES + VERIFIER_BYTES
        const val RECORD_BYTES_V3 = V3_SALT_OFFSET + SALT_BYTES + VERIFIER_BYTES
    }
}
