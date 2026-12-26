package com.cavylife

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTest {
    private fun contrast(a: Color, b: Color) = (maxOf(a.luminance(), b.luminance()) + 0.05f) / (minOf(a.luminance(), b.luminance()) + 0.05f)

    @Test fun brandTextReadsOnThePage() {
        val cream = Color(0xFFFFF6E5); val ink = Color(0xFF2B2118)
        val carrot = readable(Color(0xFFF28C28), cream, ink)
        assertTrue(contrast(carrot, cream) >= 4.5f)
        assertTrue(contrast(carrot, Color.White) >= 4.0f) // white button text stays readable too
        assertEquals(ink, readable(ink, cream, ink)) // already dark enough: unchanged
    }
}
