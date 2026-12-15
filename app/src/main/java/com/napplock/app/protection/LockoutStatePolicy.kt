package com.napplock.app.protection

/** Rejects corrupted persisted lockout state instead of silently weakening throttling. */
object LockoutStatePolicy {
    fun isValid(failedAttempts: Int, blockedUntilElapsed: Long, savedBootCount: Int): Boolean =
        failedAttempts in 0..100 &&
            blockedUntilElapsed >= 0L &&
            (savedBootCount == -2 || savedBootCount >= 0)
}
