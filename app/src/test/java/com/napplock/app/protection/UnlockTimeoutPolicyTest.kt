package com.napplock.app.protection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnlockTimeoutPolicyTest {
    @Test fun zeroMeansUntilExit() {
        assertEquals(0L, UnlockTimeoutPolicy.deadline(10_000L, 0))
        assertFalse(UnlockTimeoutPolicy.isExpired(0L, Long.MAX_VALUE))
    }

    @Test fun positiveTimeoutExpiresAtDeadline() {
        val deadline = UnlockTimeoutPolicy.deadline(10_000L, 15)
        assertEquals(25_000L, deadline)
        assertFalse(UnlockTimeoutPolicy.isExpired(deadline, 24_999L))
        assertTrue(UnlockTimeoutPolicy.isExpired(deadline, 25_000L))
    }

    @Test fun timeoutIsClampedToOneHour() {
        assertEquals(3_610_000L, UnlockTimeoutPolicy.deadline(10_000L, 99_999))
    }

    @Test fun negativeTimeoutBecomesUntilExit() {
        assertEquals(0L, UnlockTimeoutPolicy.deadline(10_000L, -10))
    }

    @Test fun internalBiometricActivityDoesNotCountAsLeavingProtectedApp() {
        assertTrue(UnlockTimeoutPolicy.shouldPreserveLockForInternalAuth(
            "com.napplock.app", "com.napplock.app", true, false, 0L, 1_000L
        ))
        assertFalse(UnlockTimeoutPolicy.shouldPreserveLockForInternalAuth(
            "com.napplock.app", "com.napplock.app", false, false, 0L, 1_000L
        ))
        assertFalse(UnlockTimeoutPolicy.shouldPreserveLockForInternalAuth(
            "com.example.protected", "com.napplock.app", true, true, 5_000L, 1_000L
        ))
        assertFalse(UnlockTimeoutPolicy.shouldPreserveLockForInternalAuth(
            null, "com.napplock.app", true, true, 5_000L, 1_000L
        ))
    }

    @Test fun successfulBiometricTransitionPreservesUnlockAfterOverlayIsRemoved() {
        assertTrue(UnlockTimeoutPolicy.shouldPreserveLockForInternalAuth(
            "com.napplock.app", "com.napplock.app", false, true, 10_000L, 9_999L
        ))
        assertFalse(UnlockTimeoutPolicy.shouldPreserveLockForInternalAuth(
            "com.napplock.app", "com.napplock.app", false, true, 10_000L, 10_000L
        ))
    }

    @Test fun deadlineSaturatesInsteadOfOverflowing() {
        assertEquals(
            Long.MAX_VALUE,
            UnlockTimeoutPolicy.deadline(Long.MAX_VALUE - 1_000L, 3_600)
        )
    }
}
