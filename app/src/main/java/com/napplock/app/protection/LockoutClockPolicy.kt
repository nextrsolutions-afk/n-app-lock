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

        // An unavailable boot counter must never make an old elapsed deadline
        // look trustworthy. Conservatively restart the active escalation tier.
        if (currentBootCount < 0 || savedBootCount != currentBootCount) {
            return saturatingAdd(nowElapsed, duration)
        }

        return if (savedDeadlineElapsed > nowElapsed) savedDeadlineElapsed else 0L
    }

    private fun saturatingAdd(base: Long, increment: Long): Long =
        if (increment > 0L && base > Long.MAX_VALUE - increment) Long.MAX_VALUE
        else base + increment
}
