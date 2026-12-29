package com.cavylife

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The bottom bar and the pages under it: a tap always ends on the menu that was tapped. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FollowTabTest {
    @get:Rule val rule = createComposeRule()
    private var tab by mutableStateOf(Tab.HOME)
    private lateinit var pager: PagerState

    @Before fun show() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            pager = rememberPagerState(0) { Tab.entries.size }
            FollowTab(pager, tab, Tab.entries) { tab = it }
            SnapWhenStuck(pager)
            HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { Box(Modifier.fillMaxSize()) }
        }
        rule.mainClock.advanceTimeBy(500)
    }

    private fun tap(t: Tab, ms: Long) {
        rule.runOnUiThread { tab = t; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }
        // Frame by frame, letting the main thread run in between, as on a phone.
        repeat((ms / 16).toInt()) { rule.mainClock.advanceTimeByFrame(); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }
    }

    @Test fun aSecondTapOnTheWayEndsOnTheSecondMenu() {
        for (ms in listOf(32L, 64, 96, 128, 160, 200, 250)) for ((a, b) in listOf(Tab.PROGRESS to Tab.HABITS, Tab.PROGRESS to Tab.FOOD, Tab.FOOD to Tab.PROGRESS, Tab.PROGRESS to Tab.HOME)) {
            tap(Tab.HOME, 3_000)
            tap(a, ms); tap(b, 3_000)
            assertEquals("$a then $b after $ms ms", listOf(b, b), listOf(tab, Tab.entries[pager.settledPage]))
        }
    }

    @Test fun aFarMenuIsNotReachedThroughTheOnesBetween() {
        tap(Tab.FOOD, 3_000)
        assertEquals(Tab.FOOD.ordinal, pager.settledPage)
        tap(Tab.HOME, 0)
        val seen = mutableListOf<Int>()
        repeat(90) { tap(Tab.HOME, 16); seen += pager.currentPage }
        assertEquals(listOf(Tab.HOME.ordinal), seen.distinct())
        assertEquals(listOf(Tab.HOME, Tab.HOME), listOf(tab, Tab.entries[pager.settledPage]))
    }
}
