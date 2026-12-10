package com.napplock.shared.security

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PinPolicyTest {
    @Test
    fun acceptsNonPredictableSixDigitPin() {
        assertTrue(PinPolicy.validate("804291").accepted)
    }

    @Test
    fun acceptsFourDigitPin() {
        assertTrue(PinPolicy.validate("4826").accepted)
    }

    @Test
    fun rejectsRepeatedDigits() {
        assertFalse(PinPolicy.validate("777777").accepted)
    }

    @Test
    fun rejectsAscendingSequence() {
        assertFalse(PinPolicy.validate("123456").accepted)
    }

    @Test
    fun rejectsDescendingSequence() {
        assertFalse(PinPolicy.validate("987654").accepted)
    }

    @Test
    fun rejectsNonDigitInput() {
        assertFalse(PinPolicy.validate("12ab56").accepted)
    }
    @Test
    fun securityPreferencesDefaultToSafeLocalSettings() {
        val preferences = SecurityPreferences()
        assertTrue(preferences.lockOnScreenOff)
        assertTrue(preferences.relockDelaySeconds == 0)
        assertFalse(preferences.biometricEnabled)
    }

    @Test
    fun securityPreferencesRejectOutOfRangeRelockDelay() {
        val rejected = runCatching { SecurityPreferences(relockDelaySeconds = 301) }.isFailure
        assertTrue(rejected)
    }

    @Test
    fun securityPreferencesAcceptConfiguredBiometricOptIn() {
        val preferences = SecurityPreferences(biometricEnabled = true, relockDelaySeconds = 60)
        assertTrue(preferences.biometricEnabled)
        assertTrue(preferences.relockDelaySeconds == 60)
    }

    @Test
    fun unlockWindowUsesNoExpiryForUntilExit() {
        assertTrue(UnlockWindowPolicy.expiresAt(1_000L, 0) == null)
    }

    @Test
    fun unlockWindowExpiresAtConfiguredTime() {
        val expires = UnlockWindowPolicy.expiresAt(1_000L, 30)
        assertTrue(expires == 31_000L)
        assertFalse(UnlockWindowPolicy.isExpired(expires, 30_999L))
        assertTrue(UnlockWindowPolicy.isExpired(expires, 31_000L))
    }

    @Test
    fun unlockWindowRejectsInvalidDelay() {
        assertTrue(runCatching { UnlockWindowPolicy.expiresAt(0L, 301) }.isFailure)
    }

    @Test
    fun rejectsSevenDigitPin() {
        assertFalse(PinPolicy.validate("8042917").accepted)
    }

    @Test
    fun rejectsThreeDigitPin() {
        assertFalse(PinPolicy.validate("482").accepted)
    }
}
