package com.cavylife

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    @Test fun compares() {
        assertTrue(isNewer("v0.2", "0.1"))
        assertTrue(isNewer("v1.0", "0.9"))
        assertFalse(isNewer("v0.1", "0.1"))
        assertTrue(isNewer("v0.10", "0.9"))
        assertTrue(isNewer("v0.1.1", "0.1"))
        assertFalse(isNewer("v0.1", "0.1.1"))
        assertFalse(isNewer("garbage", "0.1"))
    }
}
