package com.napplock.app.protection

import org.junit.Assert.assertEquals
import org.junit.Test

class LockoutClockPolicyTest {
    @Test fun sameBootKeepsAnActiveMonotonicDeadline() {
        assertEquals(
            150_000L,
            LockoutClockPolicy.restoreDeadline(5, 12, 12, 150_000L, 100_000L)
        )
    }

    @Test fun sameBootDoesNotRestoreAnExpiredLockout() {
        assertEquals(
            0L,
            LockoutClockPolicy.restoreDeadline(5, 12, 12, 99_999L, 100_000L)
        )
    }

    @Test fun rebootRestartsTheCurrentEscalationInterval() {
        assertEquals(
            130_000L,
            LockoutClockPolicy.restoreDeadline(5, 12, 13, 0L, 100_000L)
        )
        assertEquals(
            400_000L,
            LockoutClockPolicy.restoreDeadline(10, 12, 13, 0L, 100_000L)
        )
    }

    @Test fun attemptsBelowLockoutThresholdDoNotCreateDeadline() {
        assertEquals(
            0L,
            LockoutClockPolicy.restoreDeadline(4, 12, 13, 0L, 100_000L)
        )
    }

    @Test fun unavailableBootIdentityRestartsActiveLockout() {
        assertEquals(
            130_000L,
            LockoutClockPolicy.restoreDeadline(5, -1, -1, 999_999L, 100_000L)
        )
    }

    @Test fun rebootDeadlineSaturatesInsteadOfOverflowing() {
        assertEquals(
            Long.MAX_VALUE,
            LockoutClockPolicy.restoreDeadline(5, 12, 13, 0L, Long.MAX_VALUE - 10_000L)
        )
    }
}
