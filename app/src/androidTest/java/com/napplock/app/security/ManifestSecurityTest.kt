package com.napplock.app.security

import android.content.pm.PackageManager
import android.content.Intent
import android.view.WindowManager
import com.napplock.app.MainActivity
import org.xmlpull.v1.XmlPullParser
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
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
            if (receiver.name == "com.napplock.app.protection.NAppLockDeviceAdminReceiver") {
                assertTrue("Device-admin receiver must be available for managed provisioning", receiver.exported)
                assertEquals(
                    "Device-admin receiver must require the platform binding permission",
                    "android.permission.BIND_DEVICE_ADMIN",
                    receiver.permission
                )
            } else {
                assertFalse("Receiver must not be exported: ${receiver.name}", receiver.exported)
            }
        }
        info.services.orEmpty().forEach { service ->
            assertFalse("Service must not be exported: ${service.name}", service.exported)
        }
        assertNotNull("Package info must be readable", info)
    }

    private fun excludedDomains(resourceId: Int, requiredScopes: Set<String> = emptySet()): Map<String, Set<String>> {
        val parser = context.resources.getXml(resourceId)
        val exclusions = mutableMapOf<String, MutableSet<String>>()
        val scopesSeen = mutableSetOf<String>()
        try {
            var event = parser.eventType
            var currentScope: String? = null
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    when (parser.name) {
                        "cloud-backup", "device-transfer" -> {
                            currentScope = parser.name
                            scopesSeen += parser.name
                        }
                        "exclude" -> {
                            val scope = currentScope ?: "full-backup"
                            val domain = parser.getAttributeValue(null, "domain") ?: ""
                            val path = parser.getAttributeValue(null, "path") ?: ""
                            if (path == ".") exclusions.getOrPut(scope) { mutableSetOf() } += domain
                        }
                    }
                } else if (event == XmlPullParser.END_TAG &&
                    (parser.name == "cloud-backup" || parser.name == "device-transfer")
                ) {
                    currentScope = null
                }
                event = parser.next()
            }
        } finally {
            parser.close()
        }
        assertTrue("All required backup scopes must be present", scopesSeen.containsAll(requiredScopes))
        return exclusions.mapValues { it.value.toSet() }
    }

    @Test
    fun backupRulesExcludePrivateAppDataFromEveryBackupChannel() {
        val fullBackup = excludedDomains(com.napplock.app.R.xml.backup_rules)
        val fullDomains = fullBackup["full-backup"].orEmpty()
        assertTrue("Full backup must exclude app files", fullDomains.contains("file"))
        assertTrue("Full backup must exclude app databases", fullDomains.contains("database"))
        assertTrue("Full backup must exclude shared preferences", fullDomains.contains("sharedpref"))

        val extraction = excludedDomains(
            com.napplock.app.R.xml.data_extraction_rules,
            setOf("cloud-backup", "device-transfer")
        )
        for (scope in setOf("cloud-backup", "device-transfer")) {
            val domains = extraction[scope].orEmpty()
            assertTrue("$scope must exclude app files", domains.contains("file"))
            assertTrue("$scope must exclude app databases", domains.contains("database"))
            assertTrue("$scope must exclude shared preferences", domains.contains("sharedpref"))
        }
    }

    @Test
    fun mainActivityPreventsScreenshotsAndRecentTaskPreviews() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val activity = instrumentation.startActivitySync(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        try {
            assertTrue(
                "MainActivity must set FLAG_SECURE to block screenshots and insecure previews",
                activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
            )
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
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
