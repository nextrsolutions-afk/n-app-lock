package com.napplock.app.security

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.napplock.app.protection.LockoutClockPolicy
import com.napplock.app.protection.LockoutStatePolicy
import com.napplock.app.protection.PinLockoutPolicy

/**
 * Separate persistent throttle for sensitive in-app controls (editing the protected
 * app list and stopping protection). It shares the lock-screen escalation policy.
 * Deadlines use elapsed realtime and are rebased after a device reboot.
 */
object PinConfirmationThrottle {
    private const val PREFS = "n_app_lock_control_attempts"
    private const val ATTEMPTS = "failed_attempts"
    private const val BLOCKED_UNTIL = "blocked_until_elapsed"
    private const val BOOT_COUNT = "lockout_boot_count"
    private val lock = Any()

    private fun bootCount(context: Context): Int =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)

    fun remainingLockoutMillis(
        context: Context,
        nowMillis: Long = SystemClock.elapsedRealtime()
    ): Long = synchronized(lock) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val attempts = prefs.getInt(ATTEMPTS, 0)
        val savedDeadline = prefs.getLong(BLOCKED_UNTIL, 0L)
        val savedBoot = prefs.getInt(BOOT_COUNT, -2)
        if (!LockoutStatePolicy.isValid(attempts, savedDeadline, savedBoot) || nowMillis < 0L) {
            return@synchronized -1L
        }
        val currentBoot = bootCount(context)
        if (currentBoot < 0) return@synchronized -1L
        val deadline = LockoutClockPolicy.restoreDeadline(
            failedAttempts = attempts,
            savedBootCount = savedBoot,
            currentBootCount = currentBoot,
            savedDeadlineElapsed = savedDeadline,
            nowElapsed = nowMillis
        )
        if (prefs.getInt(BOOT_COUNT, -2) != currentBoot ||
            prefs.getLong(BLOCKED_UNTIL, 0L) != deadline
        ) {
            val persisted = prefs.edit()
                .putInt(BOOT_COUNT, currentBoot)
                .putLong(BLOCKED_UNTIL, deadline)
                .commit()
            if (!persisted) return@synchronized -1L
        }
        (deadline - nowMillis).coerceAtLeast(0L)
    }

    fun recordFailure(
        context: Context,
        nowMillis: Long = SystemClock.elapsedRealtime()
    ): Long = synchronized(lock) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val storedAttempts = prefs.getInt(ATTEMPTS, 0)
        val storedDeadline = prefs.getLong(BLOCKED_UNTIL, 0L)
        val savedBoot = prefs.getInt(BOOT_COUNT, -2)
        if (!LockoutStatePolicy.isValid(storedAttempts, storedDeadline, savedBoot) || nowMillis < 0L) {
            return@synchronized -1L
        }
        val attempts = (storedAttempts + 1).coerceAtMost(100)
        val currentBoot = bootCount(context)
        if (currentBoot < 0) return@synchronized -1L
        val blockedUntil = PinLockoutPolicy.deadline(nowMillis, attempts)
        val persisted = prefs.edit()
            .putInt(ATTEMPTS, attempts)
            .putLong(BLOCKED_UNTIL, blockedUntil)
            .putInt(BOOT_COUNT, currentBoot)
            .commit()
        if (!persisted) -1L else (blockedUntil - nowMillis).coerceAtLeast(0L)
    }

    fun recordSuccess(context: Context): Boolean = synchronized(lock) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val attempts = prefs.getInt(ATTEMPTS, 0)
        val deadline = prefs.getLong(BLOCKED_UNTIL, 0L)
        val savedBoot = prefs.getInt(BOOT_COUNT, -2)
        if (!LockoutStatePolicy.isValid(attempts, deadline, savedBoot)) return@synchronized false
        val currentBoot = bootCount(context)
        if (currentBoot < 0) return@synchronized false
        prefs.edit().putInt(ATTEMPTS, 0).putLong(BLOCKED_UNTIL, 0L)
            .putInt(BOOT_COUNT, currentBoot).commit()
    }

    /** Clear control-action throttling only after the user completes secure recovery. */
    fun resetAfterRecovery(context: Context): Boolean = synchronized(lock) {
        val currentBoot = bootCount(context)
        if (currentBoot < 0) return@synchronized false
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(ATTEMPTS, 0).putLong(BLOCKED_UNTIL, 0L)
            .putInt(BOOT_COUNT, currentBoot).commit()
    }
}
