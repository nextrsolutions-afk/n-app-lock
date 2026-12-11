package com.napplock.app.security

import com.napplock.shared.security.SecureVault
import java.nio.ByteBuffer
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CredentialStoreTest {
    private class MemoryVault : SecureVault {
        private val values = mutableMapOf<String, ByteArray>()
        var failReads = false
        var failWrites = false
        fun putRaw(key: String, value: ByteArray) { values[key] = value.copyOf() }
        fun getRaw(key: String): ByteArray? = values[key]?.copyOf()
        override fun write(key: String, value: ByteArray) {
            check(!failWrites) { "simulated vault write failure" }
            values[key] = value.copyOf()
        }
        override fun read(key: String): ByteArray? {
            check(!failReads) { "simulated vault read failure" }
            return values[key]?.copyOf()
        }
        override fun delete(key: String) { values.remove(key) }
    }

    @Test fun pinPatternAndPasswordRoundTrip() {
        val store = CredentialStore(MemoryVault())
        listOf(
            CredentialType.PIN to "5831",
            CredentialType.PATTERN to "1-5-9-6",
            CredentialType.PASSWORD to "NappLock2026!"
        ).forEach { (type, value) ->
            store.create(type, value)
            assertTrue(store.verify(value))
            assertFalse(store.verify(value + "x"))
            assertTrue(store.currentType() == type)
        }
    }

    @Test fun rejectsWeakCredentials() {
        val store = CredentialStore(MemoryVault())
        assertFalse(store.validate(CredentialType.PIN, "123"))
        assertFalse(store.validate(CredentialType.PIN, "1234567"))
        assertFalse(store.validate(CredentialType.PIN, "1111"))
        assertFalse(store.validate(CredentialType.PIN, "1234"))
        assertFalse(store.validate(CredentialType.PIN, "4321"))
        assertFalse(store.validate(CredentialType.PIN, "٥٨٣١"))
        assertTrue(store.validate(CredentialType.PIN, "5831"))
        assertFalse(store.validate(CredentialType.PATTERN, "1-2-3"))
        assertFalse(store.validate(CredentialType.PATTERN, "1-2-3-1"))
        assertFalse(store.validate(CredentialType.PASSWORD, "password"))
        assertFalse(store.validate(CredentialType.PASSWORD, "12345678"))
    }


    @Test fun newCredentialReplacesLegacyPinAfterSuccessfulWrite() {
        val vault = MemoryVault()
        PinCredentialStore(vault).create("5831")
        val store = CredentialStore(vault)

        store.create(CredentialType.PASSWORD, "NewSecure2026")

        assertTrue(store.verify("NewSecure2026"))
        assertFalse(store.verify("5831"))
        assertTrue(store.currentType() == CredentialType.PASSWORD)
    }


    @Test fun vaultReadFailureIsNotReportedAsMissingCredential() {
        val vault = MemoryVault()
        val store = CredentialStore(vault)
        vault.failReads = true

        val failure = runCatching { store.hasCredential() }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        assertTrue(failure?.message?.contains("simulated vault read failure") == true)
    }

    @Test fun corruptCredentialRecordIsNotReportedAsMissingCredential() {
        val vault = MemoryVault()
        vault.putRaw("auth.credential.verifier.v2", byteArrayOf(99, 99, 1, 2, 3))
        val store = CredentialStore(vault)

        val failure = runCatching { store.currentType() }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        assertTrue(failure?.message?.contains("damaged or unsupported") == true)
    }

    @Test fun failedUpgradeWritePreservesLegacyPin() {
        val vault = MemoryVault()
        PinCredentialStore(vault).create("5831")
        val store = CredentialStore(vault)
        vault.failWrites = true

        val failure = runCatching { store.create(CredentialType.PASSWORD, "NewSecure2026") }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        vault.failWrites = false
        assertTrue(store.verify("5831"))
        assertTrue(store.currentType() == CredentialType.PIN)
    }

    @Test fun malformedV2RecordNeverVerifies() {
        val vault = MemoryVault()
        vault.putRaw("auth.credential.verifier.v2", byteArrayOf(2, 77))
        val store = CredentialStore(vault)

        assertFalse(store.verify("5831"))
        assertTrue(runCatching { store.currentType() }.isFailure)
    }

    @Test fun legacyPinVerifierRemainsUsableUntilCredentialUpgrade() {
        val vault = MemoryVault()
        PinCredentialStore(vault).create("5831")
        val store = CredentialStore(vault)
        assertTrue(store.hasCredential())
        assertTrue(store.verify("5831"))
        assertTrue(store.currentType() == CredentialType.PIN)
    }

    @Test fun newCredentialUsesV3AndSixHundredThousandIterations() {
        val vault = MemoryVault()
        CredentialStore(vault).create(CredentialType.PASSWORD, "NappLock2026")
        val record = requireNotNull(vault.getRaw("auth.credential.verifier.v2"))

        assertTrue(record[0] == 3.toByte())
        assertTrue(ByteBuffer.wrap(record, 2, Int.SIZE_BYTES).getInt() == 600_000)
    }

    @Test fun existingV2CredentialVerifiesAndUpgradesToV3() {
        val vault = MemoryVault()
        val salt = ByteArray(16) { (it + 1).toByte() }
        val spec = PBEKeySpec("5831".toCharArray(), salt, 210_000, 256)
        val verifier = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        val record = ByteBuffer.allocate(50)
            .put(2.toByte())
            .put(CredentialType.PIN.id)
            .put(salt)
            .put(verifier)
            .array()
        vault.putRaw("auth.credential.verifier.v2", record)

        val store = CredentialStore(vault)
        assertTrue(store.currentType() == CredentialType.PIN)
        assertTrue(store.verify("5831"))
        assertTrue(requireNotNull(vault.getRaw("auth.credential.verifier.v2"))[0] == 3.toByte())
        assertFalse(store.verify("5832"))
    }

    @Test fun failedV2UpgradeKeepsOriginalCredentialUsable() {
        val vault = MemoryVault()
        val salt = ByteArray(16) { (it + 3).toByte() }
        val spec = PBEKeySpec("5831".toCharArray(), salt, 210_000, 256)
        val verifier = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        val record = ByteBuffer.allocate(50)
            .put(2.toByte())
            .put(CredentialType.PIN.id)
            .put(salt)
            .put(verifier)
            .array()
        vault.putRaw("auth.credential.verifier.v2", record)
        vault.failWrites = true

        val store = CredentialStore(vault)
        assertTrue(store.verify("5831"))
        assertTrue(requireNotNull(vault.getRaw("auth.credential.verifier.v2"))[0] == 2.toByte())
    }

    @Test fun v3RejectsUnexpectedIterationCount() {
        val vault = MemoryVault()
        val store = CredentialStore(vault)
        store.create(CredentialType.PASSWORD, "NappLock2026")
        val record = requireNotNull(vault.getRaw("auth.credential.verifier.v2"))
        ByteBuffer.wrap(record, 2, Int.SIZE_BYTES).putInt(1)
        vault.putRaw("auth.credential.verifier.v2", record)

        assertFalse(store.verify("NappLock2026"))
        assertTrue(runCatching { store.currentType() }.isFailure)
    }
}
