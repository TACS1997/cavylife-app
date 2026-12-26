package com.cavylife

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A food logged in one language shows in the language the app is in now; foods not in the list keep their saved name. */
@RunWith(RobolectricTestRunner::class)
class EntryNameTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val pickedInEnglish = FoodEntry("c8703", "Blood sausage (morcela)", 100.0, 313.0, 12.2, 4.5, 27.1)

    @Test @Config(qualifiers = "pt") fun englishPickShowsInPortuguese() = assertEquals("Morcela", entryName(ctx, pickedInEnglish))
    @Test fun englishStaysEnglish() = assertEquals("Blood sausage (morcela)", entryName(ctx, pickedInEnglish.copy(name = "Morcela")))
    @Test fun quickAddKeepsItsName() = assertEquals("Bolo da avó", entryName(ctx, FoodEntry("quick", "Bolo da avó", 0.0, 300.0, 0.0, 0.0, 0.0)))
}
