package com.napplock.app.protection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinLockoutPolicyTest {
    @Test fun noLockoutBeforeFiveFailures() {
        for (attempt in 0..4) assertEquals(0L, PinLockoutPolicy.durationMillis(attempt))
    }

    @Test fun escalatesAtFiveAttemptMilestones() {
        assertEquals(30_000L, PinLockoutPolicy.durationMillis(5))
        assertEquals(5 * 60_000L, PinLockoutPolicy.durationMillis(10))
        assertEquals(30 * 60_000L, PinLockoutPolicy.durationMillis(15))
        assertEquals(60 * 60_000L, PinLockoutPolicy.durationMillis(20))
        assertEquals(60 * 60_000L, PinLockoutPolicy.durationMillis(100))
    }

    @Test fun deadlineAndBoundaryAreDeterministic() {
        assertEquals(130_000L, PinLockoutPolicy.deadline(100_000L, 5))
        assertTrue(PinLockoutPolicy.isBlocked(130_000L, 129_999L))
        assertFalse(PinLockoutPolicy.isBlocked(130_000L, 130_000L))
    }

    @Test fun deadlineSaturatesInsteadOfWrappingNegative() {
        assertEquals(Long.MAX_VALUE, PinLockoutPolicy.deadline(Long.MAX_VALUE - 10_000L, 5))
    }
}
