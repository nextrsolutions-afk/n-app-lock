package com.napplock.app

import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.napplock.app.security.AndroidKeystoreVault
import com.napplock.app.security.CredentialStore
import com.napplock.app.security.CredentialType
import com.napplock.app.security.PinConfirmationThrottle
import com.napplock.app.protection.ProtectionService
import java.util.concurrent.Executor

/**
 * Offline PIN recovery gated by the Android device's own secure credential or
 * a strong enrolled biometric. This activity is internal and never exported.
 */
class PinRecoveryActivity : FragmentActivity() {
    private var vaultNeedsReset = false
    private val authenticators =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)

        val store = CredentialStore(AndroidKeystoreVault(this))
        val credentialConfigured = runCatching { store.hasCredential() }.getOrElse {
            // Continue only to Android's system-authentication gate. After that
            // gate, recovery may reset the credential-only vault if its Keystore
            // key or encrypted verifier record is damaged.
            vaultNeedsReset = true
            Toast.makeText(
                this,
                "Credential storage needs recovery. Verify your phone identity to continue.",
                Toast.LENGTH_LONG
            ).show()
            true
        }
        if (!credentialConfigured) {
            Toast.makeText(this, "No N APP LOCK credential is configured on this device.", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        val availability = BiometricManager.from(this).canAuthenticate(authenticators)
        if (availability != BiometricManager.BIOMETRIC_SUCCESS) {
            showUnavailableMessage(availability)
            return
        }

        val executor: Executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(this, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                showNewPinDialog()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                    errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                    errorCode != BiometricPrompt.ERROR_CANCELED
                ) {
                    Toast.makeText(this@PinRecoveryActivity, errString, Toast.LENGTH_LONG).show()
                }
                finish()
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                Toast.makeText(this@PinRecoveryActivity, "Authentication not recognized. Try again.", Toast.LENGTH_SHORT).show()
            }
        })

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Recover N APP LOCK credential")
            .setSubtitle("Verify with your phone's screen lock or a strong biometric")
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(promptInfo)
    }

    private fun showUnavailableMessage(status: Int) {
        val message = when (status) {
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
                "Set up a secure screen lock or enroll a supported fingerprint/biometric in Android Settings, then try recovery again."
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ->
                "This device does not provide supported biometric hardware. Recovery requires a secure Android screen lock."
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE ->
                "Android authentication is temporarily unavailable. Try again later."
            else ->
                "A secure Android screen lock or supported biometric is required for PIN recovery."
        }
        AlertDialog.Builder(this)
            .setTitle("Secure recovery unavailable")
            .setMessage(message)
            .setPositiveButton("OK") { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
    }

    private fun showNewPinDialog() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 8, 48, 0)
        }
        val explanation = TextView(this).apply {
            text = "Android verified your device identity. Create a new 4–6 digit N APP LOCK PIN. Recovery changes any previous PIN, pattern, or password to this new PIN."
            gravity = Gravity.START
        }
        val newPin = EditText(this).apply {
            hint = "New PIN"
            filters = arrayOf(android.text.InputFilter.LengthFilter(6))
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            setFilterTouchesWhenObscured(true)
            setSingleLine(true)
        }
        val confirmPin = EditText(this).apply {
            hint = "Confirm new PIN"
            filters = arrayOf(android.text.InputFilter.LengthFilter(6))
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            setFilterTouchesWhenObscured(true)
            setSingleLine(true)
        }
        content.addView(explanation, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        content.addView(newPin, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        content.addView(confirmPin, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val dialog = AlertDialog.Builder(this)
            .setTitle("Set a new PIN")
            .setView(content)
            .setNegativeButton("Cancel") { _, _ -> finish() }
            .setPositiveButton("Save PIN", null)
            .setOnCancelListener { finish() }
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val candidate = newPin.text?.toString().orEmpty()
                val confirmation = confirmPin.text?.toString().orEmpty()
                if (candidate != confirmation) {
                    confirmPin.error = "PINs do not match."
                    return@setOnClickListener
                }
                val vault = AndroidKeystoreVault(this)
                val credentialStore = CredentialStore(vault)
                if (!credentialStore.validate(CredentialType.PIN, candidate)) {
                    newPin.error = "PIN must be 4–6 ASCII digits and must not be repeated or sequential."
                    return@setOnClickListener
                }
                val result = runCatching {
                    // If the verifier could not be read, the Android device-auth
                    // prompt above authorizes resetting only the credential vault.
                    if (vaultNeedsReset) {
                        vault.resetCredentialDataAfterSystemAuthentication()
                    }
                    // Persist the new verifier before clearing either lockout counter.
                    credentialStore.create(CredentialType.PIN, candidate)
                }
                result.onSuccess {
                    val controlReset = PinConfirmationThrottle.resetAfterRecovery(this)
                    val appReset = ProtectionService.resetAttempts(this)
                    val status = if (controlReset && appReset) {
                        "Your N APP LOCK credential has been reset to a PIN."
                    } else {
                        "Your new PIN is saved, but a lockout counter could not be cleared. Protection remains locked until its remaining timeout expires."
                    }
                    Toast.makeText(this, status, Toast.LENGTH_LONG).show()
                    dialog.dismiss()
                    finish()
                }.onFailure {
                    newPin.error = if (vaultNeedsReset) {
                        "Secure credential recovery did not complete. Keep this app installed and retry recovery; the previous verifier may no longer be available."
                    } else {
                        it.message ?: "PIN could not be saved. Your previous credential remains active."
                    }
                }
            }
        }
        dialog.show()
    }
}
