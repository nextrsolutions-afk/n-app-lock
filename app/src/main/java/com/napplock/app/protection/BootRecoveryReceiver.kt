package com.napplock.app.protection

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.napplock.app.apps.UsageAccess
import com.napplock.app.security.AndroidKeystoreVault
import com.napplock.app.security.PinCredentialStore

/**
 * Best-effort recovery after a normal device reboot.
 * Android does not deliver boot broadcasts to a force-stopped package until
 * the user launches it again; this receiver cannot bypass that OS safeguard.
 */
class BootRecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = context.getSharedPreferences("n_app_lock_settings", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("protection_enabled", false)) return

        val protectedApps = prefs.getStringSet("protected_packages", emptySet()).orEmpty()
        val ready = protectedApps.isNotEmpty() &&
            UsageAccess.isGranted(context) &&
            Settings.canDrawOverlays(context) &&
            PinCredentialStore(AndroidKeystoreVault(context)).hasCredential()
        if (!ready) {
            prefs.edit().putBoolean("boot_recovery_needs_attention", true).apply()
            return
        }

        runCatching { ProtectionService.start(context) }
            .onSuccess { prefs.edit().putBoolean("boot_recovery_needs_attention", false).apply() }
            .onFailure { prefs.edit().putBoolean("boot_recovery_needs_attention", true).apply() }
    }
}
