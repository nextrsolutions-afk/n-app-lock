package com.napplock.app

import com.napplock.app.security.PinCredentialStore
import com.napplock.shared.security.SecureVault
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinCredentialStoreTest {
    private class MemoryVault : SecureVault {
        private val values = mutableMapOf<String, ByteArray>()
        override fun write(key: String, value: ByteArray) { values[key] = value.copyOf() }
        override fun read(key: String): ByteArray? = values[key]?.copyOf()
        override fun delete(key: String) { values.remove(key) }
    }

    @Test
    fun createsAndVerifiesPinWithoutStoringPlaintext() {
        val vault = MemoryVault()
        val store = PinCredentialStore(vault)

        store.create("804291")

        assertTrue(store.hasCredential())
        assertTrue(store.verify("804291"))
        assertFalse(store.verify("804292"))
        assertFalse(vault.read("auth.pin.verifier.v1")!!.decodeToString().contains("804291"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsWeakPinAtCreation() {
        PinCredentialStore(MemoryVault()).create("123456")
    }

    @Test
    fun clearingCredentialRemovesVerifier() {
        val vault = MemoryVault()
        val store = PinCredentialStore(vault)
        store.create("804291")
        store.clear()
        assertFalse(store.hasCredential())
        assertFalse(store.verify("804291"))
    }
}
