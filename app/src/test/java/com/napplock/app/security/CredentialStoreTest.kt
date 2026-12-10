package com.napplock.app.security

import com.napplock.shared.security.SecureVault
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CredentialStoreTest {
    private class MemoryVault : SecureVault {
        private val values = mutableMapOf<String, ByteArray>()
        var failReads = false
        var failWrites = false
        fun putRaw(key: String, value: ByteArray) { values[key] = value.copyOf() }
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
}
