package com.kris.keyboard

import org.junit.Assert.assertEquals
import org.junit.Test

class SmokeTest {
    @Test
    fun smokeTest() {
        assertEquals("com.kris.keyboard", BuildConfig.APPLICATION_ID)
    }
}
