package com.napplock.app.apps

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import android.provider.Settings

object UsageAccess {
    fun isGranted(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        return appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        ) == AppOpsManager.MODE_ALLOWED
    }

    fun settingsIntent() = android.content.Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
}

/**
 * Reads recent usage events after the user grants Usage Access.
 * This is a detection signal, not a guarantee of universal app-launch interception.
 */
class ForegroundAppProbe(private val context: Context) {
    private var lastQueryTime = 0L
    private var foregroundPackage: String? = null

    /** Forget the pre-screen-off foreground state so stale app events cannot keep a lock open. */
    @Synchronized
    fun resetForegroundState() {
        foregroundPackage = null
        lastQueryTime = System.currentTimeMillis()
    }

    @Synchronized
    fun latestResumedPackage(): String? {
        if (!UsageAccess.isGranted(context)) {
            lastQueryTime = 0L
            foregroundPackage = null
            return null
        }

        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        // Seed state after service start, then consume only new events. A short rolling
        // window loses the RESUMED event after a few seconds and would drop the lock.
        val begin = if (lastQueryTime == 0L) {
            (end - INITIAL_LOOKBACK_MS).coerceAtLeast(0L)
        } else {
            lastQueryTime.coerceAtMost(end)
        }
        val events = manager.queryEvents(begin, end)
        val event = UsageEvents.Event()

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                // A pause/stop is not proof that the user left this app. Android can
                // emit these transiently while showing system UI, changing activities,
                // or bringing an overlay into focus. Clearing here makes the lock
                // disappear on the next poll. Keep the last resumed package
                // until a different activity actually reports RESUMED.
                UsageEvents.Event.ACTIVITY_RESUMED -> foregroundPackage = event.packageName
            }
        }
        lastQueryTime = end
        return foregroundPackage
    }

    private companion object {
        const val INITIAL_LOOKBACK_MS = 30L * 1000L
    }
}
