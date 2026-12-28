package com.cavylife

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RescueTest {
    @Test fun twoRecentCrashesOpenTheRescueScreen() {
        val now = 100 * 60_000L; val min = 60_000L
        assertTrue(crashLoop(listOf(now - min, now - 2 * min), 0, now))
        assertFalse(crashLoop(listOf(now - min), 0, now))
        assertFalse(crashLoop(listOf(now - min, now - 30 * min), 0, now)) // an old one does not count
        assertFalse(crashLoop(listOf(now - min, now - 2 * min), now - 90_000, now)) // answered in between
    }
}
