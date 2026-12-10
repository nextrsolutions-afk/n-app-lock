package com.napplock.app.security

import com.napplock.shared.security.PinPolicy
import com.napplock.shared.security.SecureVault
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Legacy PIN verifier retained only for safe migration of existing installations. */
class PinCredentialStore(
    private val vault: SecureVault,
    private val random: SecureRandom = SecureRandom()
) {
    fun hasCredential(): Boolean {
        val record = runCatching { vault.read(STORAGE_KEY) }.getOrNull() ?: return false
        return try { record.size == RECORD_BYTES && record[0] == FORMAT_VERSION }
        finally { record.fill(0) }
    }

    fun create(pin: String) {
        val validation = PinPolicy.validate(pin)
        require(validation.accepted) { validation.reason ?: "PIN is not valid." }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        var verifier: ByteArray? = null
        try {
            verifier = derive(pin, salt)
            val record = ByteBuffer.allocate(RECORD_BYTES)
                .put(FORMAT_VERSION).put(salt).put(verifier).array()
            try { vault.write(STORAGE_KEY, record) } finally { record.fill(0) }
        } finally {
            verifier?.fill(0)
            salt.fill(0)
        }
    }

    fun verify(pin: String): Boolean {
        if (!PinPolicy.validate(pin).accepted) return false
        val record = vault.read(STORAGE_KEY) ?: return false
        try {
            if (record.size != RECORD_BYTES || record[0] != FORMAT_VERSION) return false
            val salt = record.copyOfRange(1, 1 + SALT_BYTES)
            val expected = record.copyOfRange(1 + SALT_BYTES, RECORD_BYTES)
            val actual = try { derive(pin, salt) } catch (error: Exception) {
                salt.fill(0)
                expected.fill(0)
                throw error
            }
            return try { MessageDigest.isEqual(expected, actual) }
            finally {
                salt.fill(0)
                expected.fill(0)
                actual.fill(0)
            }
        } finally {
            record.fill(0)
        }
    }

    fun clear() = vault.delete(STORAGE_KEY)

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val password = pin.toCharArray()
        val spec = PBEKeySpec(password, salt, PBKDF2_ITERATIONS, VERIFIER_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            password.fill('\u0000')
        }
    }

    private companion object {
        const val STORAGE_KEY = "auth.pin.verifier.v1"
        const val FORMAT_VERSION: Byte = 1
        const val SALT_BYTES = 16
        const val VERIFIER_BITS = 256
        const val PBKDF2_ITERATIONS = 210_000
        const val RECORD_BYTES = 1 + SALT_BYTES + VERIFIER_BITS / 8
    }
}
