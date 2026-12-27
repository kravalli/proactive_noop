package com.noop.ui

import com.noop.analytics.Baselines
import com.noop.analytics.VitalBands
import com.noop.data.DailyMetric
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyMetricRangeTest {
    private val start = LocalDate.of(2026, 1, 1)
    private val days = List(21) { index ->
        DailyMetric("demo", start.plusDays(index.toLong()).toString(), avgHrv = 50.0)
    }

    private fun distance(value: Double?, history: List<DailyMetric> = days): Float? =
        keyMetricDistance(value, "2026-01-22", history, Baselines.hrvCfg) { it.avgHrv }

    @Test
    fun personalBandIsSymmetricAndExcludesTheReadingAndFutureDays() {
        val state = Baselines.foldHistory(days.map { it.avgHrv }, Baselines.hrvCfg)
        val width = Baselines.sigma(state) * VitalBands.sigmaK
        assertEquals(0f, distance(50.0))
        assertEquals(0f, distance(50.0 + width * 0.99))
        val outside = distance(50.0 + width * 1.5)!!
        assertTrue(outside in 0.49f..0.51f)
        assertEquals(outside, distance(50.0 - width * 1.5))
        assertEquals(1f, distance(50.0 + width * 2.1))
        val later = days + DailyMetric("demo", "2026-01-22", avgHrv = 90.0) +
            DailyMetric("demo", "2026-01-23", avgHrv = 100.0)
        assertEquals(outside, distance(50.0 + width * 1.5, later))
    }

    @Test
    fun missingUntrustedAndStaleReadingsStayNeutral() {
        assertNull(distance(null))
        assertNull(distance(50.0, days.take(3)))
        val stale = days + days.last().copy(day = "2026-02-20", avgHrv = null)
        assertNull(keyMetricDistance(50.0, "2026-02-21", stale, Baselines.hrvCfg) { it.avgHrv })
        assertNull(distance(Double.NaN))
    }
}
