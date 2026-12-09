package com.napplock.app.apps

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

data class InstalledApp(
    val packageName: String,
    val label: String,
    val icon: android.graphics.drawable.Drawable
)

/** Lists launchable apps visible under Android package-visibility rules. */
class InstalledAppRepository(private val packageManager: PackageManager) {
    fun loadLaunchableApps(excludedPackage: String): List<InstalledApp> {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val results = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                launcherIntent,
                PackageManager.ResolveInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(launcherIntent, 0)
        }

        return results.mapNotNull { resolveInfo ->
            val activityInfo = resolveInfo.activityInfo ?: return@mapNotNull null
            val appInfo = activityInfo.applicationInfo
            val packageName = appInfo.packageName
            if (packageName == excludedPackage) return@mapNotNull null
            InstalledApp(
                packageName = packageName,
                label = resolveInfo.loadLabel(packageManager).toString(),
                icon = resolveInfo.loadIcon(packageManager)
            )
        }
            .distinctBy(InstalledApp::packageName)
            .sortedBy { it.label.lowercase() }
    }
}
