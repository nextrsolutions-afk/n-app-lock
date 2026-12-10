package com.napplock.app.security

import com.napplock.shared.security.SecureVault
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CredentialStoreTest {
    private class MemoryVault : SecureVault {
        private val values = mutableMapOf<String, ByteArray>()
        override fun write(key: String, value: ByteArray) { values[key] = value.copyOf() }
        override fun read(key: String): ByteArray? = values[key]?.copyOf()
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

    @Test fun legacyPinVerifierRemainsUsableUntilCredentialUpgrade() {
        val vault = MemoryVault()
        PinCredentialStore(vault).create("5831")
        val store = CredentialStore(vault)
        assertTrue(store.hasCredential())
        assertTrue(store.verify("5831"))
        assertTrue(store.currentType() == CredentialType.PIN)
    }
}
