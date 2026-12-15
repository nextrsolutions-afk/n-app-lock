package com.napplock.app.protection

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build

data class ManagedStopStatus(
    val protected: Boolean,
    val message: String
)

/**
 * Optional enterprise-grade protection against Android's user Stop/force-stop
 * control. This works only after the app has been provisioned as Device Owner;
 * normal consumer installs cannot grant themselves this authority.
 */
object ManagedDeviceProtection {
    fun enforceIfDeviceOwner(context: Context): ManagedStopStatus {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return ManagedStopStatus(false, "Not supported on this Android version")
        }
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(DevicePolicyManager::class.java)
            ?: return ManagedStopStatus(false, "Device policy service unavailable")
        if (!manager.isDeviceOwnerApp(appContext.packageName)) {
            return ManagedStopStatus(
                false,
                "Requires managed-device enrollment; normal personal-device mode cannot remove Android's Stop control"
            )
        }

        return runCatching {
            val admin = ComponentName(appContext, NAppLockDeviceAdminReceiver::class.java)
            val packages = manager.getUserControlDisabledPackages(admin).toMutableSet()
            packages.add(appContext.packageName)
            manager.setUserControlDisabledPackages(admin, packages.toList())
            val applied = appContext.packageName in manager.getUserControlDisabledPackages(admin)
            if (applied) {
                ManagedStopStatus(true, "Android system Stop/force-stop control is disabled by device-owner policy")
            } else {
                ManagedStopStatus(false, "Device-owner policy could not be confirmed")
            }
        }.getOrElse {
            ManagedStopStatus(false, "Device-owner policy failed: ${it.javaClass.simpleName}")
        }
    }
}
