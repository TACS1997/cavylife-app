package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class SleepTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    private fun at(d: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, d, h, m).atZone(zone).toInstant().toEpochMilli()

    @Test fun twoAppsWritingTheSameNightCountOnce() {
        // Mi Fitness (stages) and Fit (plain) both wrote 23:00-08:00: 9 h, not 18 h.
        val watch = Sleep(at(16, 23), at(17, 8), deep = 90, rem = 100, light = 330, awake = 20)
        val fit = Sleep(at(16, 23, 5), at(17, 7, 55))
        val n = nights(listOf(watch, fit), zone).single()
        assertEquals(520, n.minutes) // the staged one: 90 + 100 + 330
        assertEquals(90, n.deep)
    }

    @Test fun halfSyncedNightIsReplacedByTheFullOne() {
        val partial = Sleep(at(16, 23), at(17, 1, 48))
        val full = Sleep(at(16, 23, 2), at(17, 8))
        assertEquals(538, nights(listOf(partial, full), zone).single().minutes) // the longest, not 2h48 + 8h58
        // The next import replaces what was stored in its range: the partial record is gone.
        val kept = mergeSleeps(listOf(partial), listOf(full), at(17, 9), at(10, 0))
        assertEquals(listOf(full), kept)
    }

    @Test fun napsAndSplitNightsStillAddUp() {
        // A night split at midnight (no overlap) still adds up; an afternoon nap counts too.
        val a = Sleep(at(16, 23), at(17, 0)); val b = Sleep(at(17, 0), at(17, 7)); val nap = Sleep(at(17, 15), at(17, 15, 30))
        assertEquals(8 * 60 + 30, nights(listOf(a, b, nap), zone).single().minutes)
    }

    @Test fun ownEditWinsOverHealthConnectAndStays() {
        val hc = Sleep(at(16, 23), at(17, 8))
        val n = nights(listOf(hc), zone).single()
        val edited = withNight(listOf(hc), n, at(16, 23, 30), at(17, 7))
        assertEquals(450, nights(edited, zone).single().minutes)
        // Health Connect sends the old night again: your edit stays.
        val again = mergeSleeps(edited, listOf(hc), at(17, 9), at(10, 0))
        assertEquals(450, nights(again, zone).single().minutes)
    }

    @Test fun deletedNightDoesNotComeBackAndAddedNightCounts() {
        val hc = Sleep(at(16, 23), at(17, 8))
        val gone = withoutNight(listOf(hc), nights(listOf(hc), zone).single())
        assertEquals(0, nights(mergeSleeps(gone, listOf(hc), at(17, 9), at(10, 0)), zone).size)
        val added = withNight(emptyList(), null, at(15, 0), at(15, 6))
        assertEquals(360, nights(added, zone).single().minutes)
        assertEquals(EditError.START_IN_FUTURE, nightError(at(17, 0), at(17, 10), at(17, 9)))
        assertEquals(EditError.END_BEFORE_START, nightError(at(17, 8), at(17, 7), at(17, 9)))
    }
}
