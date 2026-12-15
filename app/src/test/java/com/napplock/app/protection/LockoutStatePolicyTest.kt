package com.napplock.app.protection

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockoutStatePolicyTest {
    @Test fun acceptsValidFreshAndPersistedStates() {
        assertTrue(LockoutStatePolicy.isValid(0, 0L, -2))
        assertTrue(LockoutStatePolicy.isValid(5, 30_000L, 12))
        assertTrue(LockoutStatePolicy.isValid(100, Long.MAX_VALUE, 12))
    }

    @Test fun rejectsInvalidAttemptCountsAndDeadlines() {
        assertFalse(LockoutStatePolicy.isValid(-1, 0L, 12))
        assertFalse(LockoutStatePolicy.isValid(101, 0L, 12))
        assertFalse(LockoutStatePolicy.isValid(5, -1L, 12))
        assertFalse(LockoutStatePolicy.isValid(5, 0L, -1))
    }
}
