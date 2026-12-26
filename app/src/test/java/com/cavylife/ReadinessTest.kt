package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ReadinessTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    private val today = LocalDate.of(2026, 12, 18)
    private val now = today.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
    private val H = 3_600_000L
    private fun heart(rest: Int, hrv: Double) = (0L..20L).associate { d -> today.minusDays(d).toString() to HeartDay(List(48) { 70 }, if (d == 0L) rest else 60, if (d == 0L) hrv else 50.0) }

    @Test fun scoreFromSleepRestingRateAndHrv() {
        assertNull(readiness(AppState(), now, zone))
        val good = readiness(AppState(heart = heart(60, 55.0)), now, zone)!!
        assertEquals(100, good.rest); assertEquals(100, good.hrv); assertEquals(2, good.level)
        val bad = readiness(AppState(heart = heart(66, 30.0)), now, zone)!! // +6 bpm -> 40; HRV 60 % -> 0
        assertEquals(20, bad.score); assertEquals(0, bad.level)
    }

    @Test fun weekReportAndFatLean() {
        val D = 24 * H
        val s = AppState(
            weights = listOf(Weight(now - 10 * D, 100.0), Weight(now - 2 * D, 99.0)),
            comps = listOf(BodyComp(now - 10 * D, mapOf("fat" to 25.0)), BodyComp(now - 2 * D, mapOf("lean" to 75.5))),
            fasts = listOf(Fast(1, now - 3 * D, now - 3 * D + 18 * H, 16 * 60), Fast(2, now - 2 * D, now - 2 * D + 12 * H, 16 * 60)))
        val fl = fatLean(s)
        assertEquals(25.0, fl[0].fatKg, 0.01); assertEquals(23.5, fl[1].fatKg, 0.01) // 100 x 25 % -> 99 - 75.5
        val r = weekReport(s, now, zone)
        assertEquals(2, r.fasts); assertEquals(1, r.goalsHit); assertEquals(15.0, r.avgFastH!!, 0.01)
        assertEquals(-1.0, r.kgChange!!, 0.01); assertEquals(-1.5, r.fatKgChange!!, 0.01); assertEquals(0.5, r.leanKgChange!!, 0.01)
    }
}
