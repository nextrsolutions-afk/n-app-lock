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
    fun rejectsTooShortPin() {
        assertFalse(PinPolicy.validate("1234").accepted)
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
}
