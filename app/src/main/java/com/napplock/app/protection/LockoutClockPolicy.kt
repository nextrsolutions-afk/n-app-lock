package com.napplock.app.protection

/**
 * Restores lockout deadlines using elapsed realtime, never the adjustable wall clock.
 * A reboot invalidates elapsed-realtime deadlines, so an outstanding lockout is
 * conservatively restarted for its current escalation interval on the new boot.
 */
object LockoutClockPolicy {
    fun restoreDeadline(
        failedAttempts: Int,
        savedBootCount: Int,
        currentBootCount: Int,
        savedDeadlineElapsed: Long,
        nowElapsed: Long
    ): Long {
        val duration = PinLockoutPolicy.durationMillis(failedAttempts)
        if (duration == 0L) return 0L
        return if (savedBootCount == currentBootCount) {
            if (savedDeadlineElapsed > nowElapsed) savedDeadlineElapsed else 0L
        } else {
            nowElapsed + duration
        }
    }
}
