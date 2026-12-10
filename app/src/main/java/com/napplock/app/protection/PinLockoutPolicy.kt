package com.napplock.app.protection

/** Pure, deterministic throttling policy for repeated failed PIN attempts. */
object PinLockoutPolicy {
    fun durationMillis(failedAttempts: Int): Long {
        val attempts = failedAttempts.coerceAtLeast(0)
        if (attempts == 0 || attempts % 5 != 0) return 0L
        return when {
            attempts >= 20 -> 60 * 60_000L
            attempts >= 15 -> 30 * 60_000L
            attempts >= 10 -> 5 * 60_000L
            else -> 30_000L
        }
    }

    fun deadline(nowMillis: Long, failedAttempts: Int): Long {
        val duration = durationMillis(failedAttempts)
        return if (duration == 0L) 0L else nowMillis + duration
    }

    fun isBlocked(blockedUntilMillis: Long, nowMillis: Long): Boolean =
        blockedUntilMillis > nowMillis
}
