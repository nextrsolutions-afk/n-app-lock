package com.napplock.app

import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {
    @Test fun applicationId_isStable() {
        assertEquals("com.napplock.app", BuildConfig.APPLICATION_ID)
    }
}
