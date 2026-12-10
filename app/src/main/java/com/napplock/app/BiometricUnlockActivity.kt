package com.napplock.app

import android.os.Bundle
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.napplock.app.protection.ProtectionService
import java.util.concurrent.Executor

/** Short-lived, explicit system biometric prompt launched from the visible lock surface. */
class BiometricUnlockActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        val target = intent.getStringExtra(ProtectionService.EXTRA_TARGET_PACKAGE)
        if (target.isNullOrBlank()) {
            finish()
            return
        }

        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG
        val availability = BiometricManager.from(this).canAuthenticate(authenticators)
        if (availability != BiometricManager.BIOMETRIC_SUCCESS) {
            Toast.makeText(this, "Strong biometric authentication is unavailable. Use your app credential.", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        val executor: Executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(this, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                val unlock = android.content.Intent(this@BiometricUnlockActivity, ProtectionService::class.java)
                    .setAction(ProtectionService.ACTION_BIOMETRIC_UNLOCK)
                    .putExtra(ProtectionService.EXTRA_TARGET_PACKAGE, target)
                runCatching { startService(unlock) }
                    .onFailure {
                        Toast.makeText(this@BiometricUnlockActivity, "Protection service is unavailable. Use your app credential.", Toast.LENGTH_LONG).show()
                    }
                finish()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                    errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                    errorCode != BiometricPrompt.ERROR_CANCELED
                ) {
                    Toast.makeText(this@BiometricUnlockActivity, errString, Toast.LENGTH_SHORT).show()
                }
                finish()
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                Toast.makeText(this@BiometricUnlockActivity, "Biometric not recognized. Try again or use your app credential.", Toast.LENGTH_SHORT).show()
            }
        })
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock protected app")
            .setSubtitle("Verify with your enrolled fingerprint or strong biometric")
            .setNegativeButtonText("Use app credential")
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(promptInfo)
    }
}
