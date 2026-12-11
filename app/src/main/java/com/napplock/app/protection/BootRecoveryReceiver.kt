package com.napplock.app.protection

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.napplock.app.apps.UsageAccess
import com.napplock.app.security.AndroidKeystoreVault
import com.napplock.app.security.CredentialStore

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
            runCatching { CredentialStore(AndroidKeystoreVault(context)).hasCredential() }.getOrDefault(false)
        if (!ready) {
            prefs.edit().putBoolean("boot_recovery_needs_attention", true).apply()
            return
        }

        val started = runCatching { ProtectionService.start(context) }.getOrDefault(false)
        prefs.edit().putBoolean("boot_recovery_needs_attention", !started).commit()
    }
}
