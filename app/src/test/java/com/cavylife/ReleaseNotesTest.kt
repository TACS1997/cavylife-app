package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Test

class ReleaseNotesTest {
    private val all = listOf(ReleaseNote("1.3", 30, 3), ReleaseNote("1.2", 20, 2), ReleaseNote("1.1", 10, 1))

    @Test fun nothingWhenSeen() = assertEquals(emptyList<ReleaseNote>(), notesToShow(30, 30, all))
    @Test fun firstTimeOnlyCurrent() = assertEquals(listOf("1.3"), notesToShow(0, 30, all).map { it.name })
    @Test fun skippedVersionsToo() = assertEquals(listOf("1.3", "1.2"), notesToShow(10, 30, all).map { it.name })
    @Test fun newestIsCurrentVersion() = assertEquals(RELEASES.first().code, RELEASES.maxOf { it.code })
}
