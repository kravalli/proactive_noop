package com.noop.ui

import androidx.compose.ui.text.AnnotatedString
import com.noop.data.StrengthPage
import com.noop.data.StrengthRow
import org.junit.Assert.assertEquals
import org.junit.Test

class StrengthWeightTest {
    @Test
    fun restSummaryUsesOnlyAssignedCategoryAndEffectiveDuration() {
        val page = StrengthPage(name = "Heavy", rows = emptyList())
        assertEquals("General · 90 s", page.restSummary())
        for (category in listOf("Light", "Medium", "Heavy")) {
            val assigned = page.copy(category = category, defaultRest = 45)
            assertEquals("$category · 45 s", assigned.restSummary())
            assertEquals("$category · Override · 30 s", assigned.copy(rest = 30).restSummary())
            assertEquals("$category · Override · Off", assigned.copy(rest = 0).restSummary())
            assertEquals("$category · Off", assigned.copy(defaultRest = 0).restSummary())
        }
    }

    @Test
    fun alternativeNamesExcludeTheExerciseAndDuplicates() {
        val page = StrengthPage(name = "Press", rows = emptyList(), alternatives = listOf("Fly"))
        assertEquals(listOf("Fly"), com.noop.data.addAlternative(page.name, page.alternatives, " press "))
        assertEquals(listOf("Fly"), com.noop.data.addAlternative(page.name, page.alternatives, "FLY"))
        assertEquals(listOf("Fly", "Row"), com.noop.data.addAlternative(page.name, page.alternatives, " Row "))
    }

    @Test
    fun pausedRestPreservesCountdownAndOvertimeAcrossRepeatedResumes() {
        val state = com.noop.data.StrengthState(emptyList(), 1.0, restUntil = 90000)
        val resumed = state.resumeRest(80000, 120000).resumeRest(122000, 150000)
        assertEquals(8L, resumed.restSeconds(150000))
        assertEquals(-2L, resumed.resumeRest(160000, 180000).restSeconds(180000))
        assertEquals(0L, state.copy(restUntil = 0).resumeRest(80000, 120000).restUntil)
    }

    @Test
    fun expiryRequiresAnObservedCrossingAndRearmsAfterExtension() {
        val expiry = RestExpiry()
        check(!expiry.tick(1000, 2000))
        check(expiry.tick(2000, 2000))
        check(!expiry.tick(2000, 2000))
        check(!expiry.tick(3000, 2000))
        check(!RestExpiry().tick(3000, 2000))
        check(!expiry.tick(3000, 17000))
        check(expiry.tick(3000, 2000))
        check(!expiry.tick(3000, 0))
    }

    @Test
    fun displayPreservesPrecisionAndCaretOffsets() {
        for (input in listOf("", "77,5", "77.5", "12,", "0,1250")) {
            val display = strengthWeightDisplay.filter(AnnotatedString(input))
            assertEquals(input.replace(',', '.'), display.text.text)
            for (offset in 0..input.length) {
                assertEquals(offset, display.offsetMapping.originalToTransformed(offset))
                assertEquals(offset, display.offsetMapping.transformedToOriginal(offset))
            }
        }
    }

    @Test
    fun separatorsProduceIdenticalKilograms() {
        for (factor in listOf(1.0, UnitFormatter.POUNDS_PER_KILOGRAM)) {
            for (input in listOf("77,5", "77.5")) {
                assertEquals(77.5 / factor, StrengthRow(load = input, reps = "8").actual(0, factor)?.kg)
            }
            assertEquals(null, StrengthRow(reps = "8").actual(0, factor)?.kg)
        }
    }
}
