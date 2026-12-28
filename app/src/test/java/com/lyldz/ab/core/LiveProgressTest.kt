package com.lyldz.ab.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class LiveProgressTest {

    @Test
    fun splitsGoalIntoThreePositiveSegmentsSummingToGoal() {
        for (goal in listOf(1500, 2000, 2500, 3100, 100, 3)) {
            val p = LiveProgress.compute(drankMl = goal / 2, goalMl = goal)
            assertEquals(3, p.segments.size)
            assertTrue("All segments must be positive for goal=$goal", p.segments.all { it > 0 })
            assertEquals(goal, p.total)
            assertEquals(goal / 2, p.progress)
        }
    }

    @Test
    fun handlesTinyAndInvalidGoalsSafely() {
        val one = LiveProgress.compute(drankMl = 0, goalMl = 1)
        assertEquals(listOf(1), one.segments)
        assertEquals(1, one.total)
        assertEquals(0, one.progress)

        val two = LiveProgress.compute(drankMl = 2, goalMl = 2)
        assertEquals(listOf(2), two.segments)
        assertEquals(2, two.total)
        assertEquals(2, two.progress)

        val zero = LiveProgress.compute(drankMl = 500, goalMl = 0)
        assertEquals(listOf(1), zero.segments)
        assertEquals(1, zero.total)
        assertEquals(1, zero.progress)
    }

    @Test
    fun clampsProgressAndComputesPercentage() {
        val empty = LiveProgress.compute(drankMl = -100, goalMl = 2500)
        assertEquals(0, empty.progress)
        assertEquals(0, empty.percent)

        val half = LiveProgress.compute(drankMl = 1250, goalMl = 2500)
        assertEquals(1250, half.progress)
        assertEquals(50, half.percent)

        val over = LiveProgress.compute(drankMl = 3000, goalMl = 2500)
        assertEquals(2500, over.progress)
        assertEquals(120, over.percent)
    }

    @Test
    fun formatsShortChipTextWithinSevenCharsForTurkishAndEnglish() {
        val tr = Locale.forLanguageTag("tr")
        assertEquals("%0", LiveProgress.shortChipText(0, 2500, tr))
        assertEquals("%50", LiveProgress.shortChipText(1250, 2500, tr))
        assertEquals("%100", LiveProgress.shortChipText(2500, 2500, tr))
        assertEquals("%120", LiveProgress.shortChipText(3000, 2500, tr))
        assertEquals("%999", LiveProgress.shortChipText(50_000, 1000, tr))

        assertEquals("0%", LiveProgress.shortChipText(0, 2500, Locale.US))
        assertEquals("50%", LiveProgress.shortChipText(1250, 2500, Locale.US))
        assertEquals("100%", LiveProgress.shortChipText(2500, 2500, Locale.US))
        assertEquals("120%", LiveProgress.shortChipText(3000, 2500, Locale.US))
        assertEquals("999%", LiveProgress.shortChipText(50_000, 1000, Locale.US))

        for (drank in listOf(0, 250, 1250, 2500, 50_000)) {
            assertTrue(LiveProgress.shortChipText(drank, 2500, tr).length <= 7)
            assertTrue(LiveProgress.shortChipText(drank, 2500, Locale.US).length <= 7)
        }
    }
}
