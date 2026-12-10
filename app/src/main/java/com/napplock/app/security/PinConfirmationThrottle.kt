package com.napplock.app.security

import android.content.Context
import com.napplock.app.protection.PinLockoutPolicy

/**
 * Separate persistent throttle for sensitive in-app controls (editing the protected
 * app list and stopping protection). It shares the same escalating policy as the
 * lock screen but stores its own counter so a running service cannot race the UI.
 */
object PinConfirmationThrottle {
    private const val PREFS = "n_app_lock_control_attempts"
    private const val ATTEMPTS = "failed_attempts"
    private const val BLOCKED_UNTIL = "blocked_until"
    private val lock = Any()

    fun remainingLockoutMillis(context: Context, nowMillis: Long = System.currentTimeMillis()): Long =
        synchronized(lock) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            (prefs.getLong(BLOCKED_UNTIL, 0L) - nowMillis).coerceAtLeast(0L)
        }

    fun recordFailure(context: Context, nowMillis: Long = System.currentTimeMillis()): Long =
        synchronized(lock) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val attempts = (prefs.getInt(ATTEMPTS, 0) + 1).coerceAtMost(100)
            val blockedUntil = PinLockoutPolicy.deadline(nowMillis, attempts)
            val persisted = prefs.edit().putInt(ATTEMPTS, attempts).putLong(BLOCKED_UNTIL, blockedUntil).commit()
            if (!persisted) -1L else (blockedUntil - nowMillis).coerceAtLeast(0L)
        }

    fun recordSuccess(context: Context) {
        synchronized(lock) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putInt(ATTEMPTS, 0).putLong(BLOCKED_UNTIL, 0L).commit()
        }
    }

    /** Clear control-action throttling only after the user completes secure recovery. */
    fun resetAfterRecovery(context: Context): Boolean = synchronized(lock) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(ATTEMPTS, 0).putLong(BLOCKED_UNTIL, 0L).commit()
    }
}
