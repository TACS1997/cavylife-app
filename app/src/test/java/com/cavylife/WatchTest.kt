package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class WatchTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    private val h = 3_600_000L

    @Test fun hourlyFastingTimeOnlyWithTheWatchSwitch() {
        val start = 1_000_000_000_000L
        val s = AppState(fasts = listOf(Fast(1, start, null, 16 * 60)))
        val now = start + 5 * h + 10 * 60_000L
        assertTrue(nextEvents(s, now, zone).none { it.kind == EventKind.WATCH_HOUR })
        val w = s.copy(settings = s.settings.copy(notif = s.settings.notif.copy(watchFast = true, stages = false)))
        val ev = nextEvents(w, now, zone)
        assertEquals(start + 6 * h, ev.first { it.kind == EventKind.WATCH_HOUR }.at) // the next full hour of the fast
        assertTrue(ev.any { it.kind == EventKind.STAGE }) // stages come to the watch even with the phone stage switch off
    }

    @Test fun eachSwitchSendsItsOwnKinds() {
        val n = Notif(watchRest = true)
        assertTrue(Alarms.forWatch(n, EventKind.REST))
        assertFalse(Alarms.forWatch(n, EventKind.WATER))
        assertTrue(Alarms.forWatch(Notif(watchRemind = true), EventKind.MED))
        assertTrue(Alarms.forWatch(Notif(watchMilestones = true), EventKind.GOAL_REACHED))
        assertFalse(Alarms.forWatch(Notif(watchRemind = true), EventKind.REFRESH))
    }

    @Test fun switchesAreSaved() {
        val s = AppState().let { it.copy(settings = it.settings.copy(notif = Notif(watchFast = true, watchMilestones = true))) }
        val back = parseState(s.toJson()).settings.notif
        assertTrue(back.watchFast); assertTrue(back.watchMilestones); assertFalse(back.watchRest)
    }
}
