package com.napplock.app.security

import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Checks security-sensitive properties of the installed, merged Android manifest.
 * These tests intentionally inspect the packaged app rather than source XML alone.
 */
@RunWith(AndroidJUnit4::class)
class ManifestSecurityTest {
    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Suppress("DEPRECATION")
    private fun packageInfo() = context.packageManager.getPackageInfo(
        context.packageName,
        PackageManager.GET_ACTIVITIES or
            PackageManager.GET_RECEIVERS or
            PackageManager.GET_SERVICES or
            PackageManager.GET_PERMISSIONS
    )

    @Test
    fun appDisablesPlatformBackupAndCleartextTraffic() {
        val appInfo = context.packageManager.getApplicationInfo(context.packageName, 0)
        assertFalse(
            "App backup must remain disabled because credentials and protection state are local-only",
            appInfo.flags and android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP != 0
        )
        assertFalse("Cleartext network traffic must remain disabled", appInfo.usesCleartextTraffic)
    }

    @Test
    fun onlyLauncherActivityIsExported() {
        val activities = packageInfo().activities.orEmpty()
        assertTrue("Launcher activity must be packaged", activities.any { it.name == "com.napplock.app.MainActivity" })
        activities.forEach { activity ->
            if (activity.name == "com.napplock.app.MainActivity") {
                assertTrue("Only the launcher activity should be externally launchable", activity.exported)
            } else {
                assertFalse("Sensitive activity must not be exported: ${activity.name}", activity.exported)
            }
        }
    }

    @Test
    fun protectionComponentsAreNotExported() {
        val info = packageInfo()
        info.receivers.orEmpty().forEach { receiver ->
            assertFalse("Receiver must not be exported: ${receiver.name}", receiver.exported)
        }
        info.services.orEmpty().forEach { service ->
            assertFalse("Service must not be exported: ${service.name}", service.exported)
        }
        assertNotNull("Package info must be readable", info)
    }

    @Test
    fun usageAccessDeclarationIsPresent() {
        val permissions = packageInfo().requestedPermissions.orEmpty()
        assertTrue(
            "Usage Access declaration is required for foreground-app detection",
            permissions.contains("android.permission.PACKAGE_USAGE_STATS")
        )
    }
}
