package com.napplock.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.napplock.shared.security.SecureVault
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AES-256-GCM vault whose encryption key is protected by Android Keystore. */
class AndroidKeystoreVault(context: Context) : SecureVault {
    private val preferences = context.applicationContext.getSharedPreferences(
        "n_app_lock_secure_vault", Context.MODE_PRIVATE
    )

    override fun write(key: String, value: ByteArray) {
        require(key.isNotBlank())
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val payload = cipher.iv + cipher.doFinal(value)
        check(preferences.edit().putString(storageKey(key), Base64.encodeToString(payload, Base64.NO_WRAP)).commit()) { "Secure vault write failed." }
    }

    override fun read(key: String): ByteArray? {
        require(key.isNotBlank())
        val encoded = preferences.getString(storageKey(key), null) ?: return null
        val payload = Base64.decode(encoded, Base64.NO_WRAP)
        require(payload.size > IV_BYTES) { "Stored vault payload is invalid." }
        val iv = payload.copyOfRange(0, IV_BYTES)
        val ciphertext = payload.copyOfRange(IV_BYTES, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    override fun delete(key: String) {
        require(key.isNotBlank())
        check(preferences.edit().remove(storageKey(key)).commit()) { "Secure vault delete failed." }
    }

    /**
     * Explicit credential-recovery escape hatch. Call only after Android has
     * authenticated the device owner (secure device credential / strong biometric).
     * The vault currently stores only the app credential verifiers, so this removes
     * those encrypted records and the invalidated encryption key without touching
     * unrelated app preferences.
     */
    fun resetCredentialDataAfterSystemAuthentication() {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
        check(
            preferences.edit()
                .remove(storageKey("auth.credential.verifier.v2"))
                .remove(storageKey("auth.pin.verifier.v1"))
                .commit()
        ) { "Could not reset the encrypted credential vault." }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        // Prefer StrongBox-backed storage when the device provides it. Fall back
        // to the Android Keystore's normal hardware-backed TEE/software provider
        // on devices without StrongBox; never store the AES key in app preferences.
        fun generate(strongBox: Boolean): SecretKey {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
            val builder = KeyGenParameterSpec.Builder(
                KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
            if (strongBox) builder.setIsStrongBoxBacked(true)
            generator.init(builder.build())
            return generator.generateKey()
        }
        return try {
            generate(strongBox = true)
        } catch (_: Exception) {
            runCatching { keyStore.deleteEntry(KEY_ALIAS) }
            generate(strongBox = false)
        }
    }

    private fun storageKey(key: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8))
        return "v1_" + digest.joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "n_app_lock_aes_gcm_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
