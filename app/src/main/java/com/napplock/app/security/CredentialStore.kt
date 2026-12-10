package com.napplock.app.security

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
 * raw PINs, patterns and passwords never enter the vault.
 *
 * Pattern is a 3x3 grid sequence using node IDs 1..9, with at least four
 * distinct nodes. Passwords are 8..64 characters. PIN remains 4..6 digits.
 */
class CredentialStore(
    private val vault: SecureVault,
    private val random: SecureRandom = SecureRandom()
) {
    fun hasCredential(): Boolean = runCatching {
        vault.read(STORAGE_KEY)?.let { decodeType(it) } != null ||
            vault.read(LEGACY_PIN_KEY) != null
    }.getOrDefault(false)

    fun currentType(): CredentialType? = runCatching {
        vault.read(STORAGE_KEY)?.let(::decodeType)
            ?: if (vault.read(LEGACY_PIN_KEY) != null) CredentialType.PIN else null
    }.getOrNull()

    fun create(type: CredentialType, value: String) {
        require(validate(type, value)) { validationMessage(type) }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val verifier = derive(value, salt)
        try {
            val record = ByteBuffer.allocate(RECORD_BYTES)
                .put(FORMAT_VERSION).put(type.id).put(salt).put(verifier).array()
            vault.write(STORAGE_KEY, record)
            // Remove the old PIN record only after the replacement was saved.
            runCatching { vault.delete(LEGACY_PIN_KEY) }
        } finally {
            verifier.fill(0)
            salt.fill(0)
        }
    }

    fun verify(value: String): Boolean {
        val record = vault.read(STORAGE_KEY)
        if (record == null) {
            // Backward-compatible verification for installs created before v2.
            return runCatching { PinCredentialStore(vault).verify(value) }.getOrDefault(false)
        }
        if (record.size != RECORD_BYTES || record[0] != FORMAT_VERSION) return false
        val type = CredentialType.fromId(record[1]) ?: return false
        if (!validate(type, value)) return false
        val salt = record.copyOfRange(2, 2 + SALT_BYTES)
        val expected = record.copyOfRange(2 + SALT_BYTES, RECORD_BYTES)
        val actual = derive(value, salt)
        return try {
            MessageDigest.isEqual(expected, actual)
        } finally {
            salt.fill(0)
            actual.fill(0)
            expected.fill(0)
        }
    }

    fun clear() {
        vault.delete(STORAGE_KEY)
        vault.delete(LEGACY_PIN_KEY)
    }

    fun validate(type: CredentialType, value: String): Boolean = when (type) {
        CredentialType.PIN -> value.length in 4..6 && value.all(Char::isDigit)
        CredentialType.PATTERN -> {
            val nodes = value.split("-")
            nodes.size in 4..9 && nodes.all { it.length == 1 && it[0] in '1'..'9' } &&
                nodes.distinct().size == nodes.size
        }
        CredentialType.PASSWORD -> value.length in 8..64 && value.any(Char::isLetter) &&
            value.any(Char::isDigit)
    }

    private fun validationMessage(type: CredentialType): String = when (type) {
        CredentialType.PIN -> "PIN must contain 4–6 digits."
        CredentialType.PATTERN -> "Pattern must use at least 4 different nodes from the 3×3 grid."
        CredentialType.PASSWORD -> "Password must be 8–64 characters and include letters and numbers."
    }

    private fun decodeType(record: ByteArray): CredentialType? =
        if (record.size == RECORD_BYTES && record[0] == FORMAT_VERSION) CredentialType.fromId(record[1]) else null

    private fun derive(value: String, salt: ByteArray): ByteArray {
        val password = value.toCharArray()
        val spec = PBEKeySpec(password, salt, PBKDF2_ITERATIONS, VERIFIER_BITS)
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
        const val FORMAT_VERSION: Byte = 2
        const val SALT_BYTES = 16
        const val VERIFIER_BITS = 256
        const val PBKDF2_ITERATIONS = 210_000
        const val RECORD_BYTES = 2 + SALT_BYTES + VERIFIER_BITS / 8
    }
}
