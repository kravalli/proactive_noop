package com.noop.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.noop.data.DemoSeeder
import com.noop.data.WhoopRepository
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import kotlin.math.roundToInt
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DailyTrendCardTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun changesPeriodWithoutWideningAndInspectsStoredValuesInBothStyles() {
        val today = LocalDate.of(2026, 12, 11)
        val points = listOf(DailyTrendPoint(today.minusDays(12), 42.0), DailyTrendPoint(today.minusDays(9), 0.0))
        val period = mutableStateOf<Int?>(30)
        val bar = mutableStateOf(false)
        composeRule.setContent {
            NoopTheme(if (bar.value) AppearanceMode.LIGHT else AppearanceMode.DARK) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    DailyTrendSelector(DailyTrendMetric.Hrv, {}, period.value) { period.value = it }
                    DailyTrendCard("HRV", "ms", dailyTrendWindow(points, today, period.value),
                        Palette.metricPurple, bar.value, { it.toInt().toString() }, "my-whoop")
                }
            }
        }

        composeRule.onNodeWithText("· 0 ms ·", substring = true).assertExists()
        composeRule.onNodeWithText("Previous reading").performScrollTo().performClick()
        composeRule.onNodeWithText("· 42 ms ·", substring = true).assertExists()
        composeRule.onNodeWithText("Previous reading").assertIsNotEnabled()
        composeRule.runOnIdle { bar.value = true }
        composeRule.onNodeWithText("Next reading").performScrollTo().performClick()
        composeRule.onNodeWithText("· 0 ms ·", substring = true).assertExists()

        composeRule.onNodeWithText("7 days").performScrollTo().performClick()
        composeRule.onNodeWithText("No readings in this period.").assertExists()
        composeRule.onNodeWithText("Previous reading").assertDoesNotExist()
        composeRule.onNodeWithText("30 days").performScrollTo().performClick()
        composeRule.onNodeWithText("· 0 ms ·", substring = true).assertExists()
    }

    @Test
    fun seededReadoutsMatchStoredDemoReadings() {
        val today = LocalDate.now()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repo = WhoopRepository.from(context)
        val seed = runBlocking {
            DemoSeeder.seedIfEmpty(repo, context)
            val rows = repo.daysMerged("my-whoop")
            val rest = repo.resolvedSeries(
                "sleep_performance", "my-whoop", today.minusDays(6).toString(), today.toString(),
            ).points
            val storedRest = repo.metricSeries("my-whoop", "sleep_performance", today.toString(), today.toString())
                .single().value
            Triple(rows, rest, storedRest)
        }
        val (rows, rest, storedRest) = seed
        val latest = rows.single { it.day == today.toString() }
        val selection = mutableStateOf(DailyTrendMetric.Charge to EffortScale.HUNDRED)
        fun unit(metric: DailyTrendMetric, scale: EffortScale) = when (metric) {
            DailyTrendMetric.Charge, DailyTrendMetric.Rest -> "/100"
            DailyTrendMetric.Effort -> "/${UnitFormatter.effortScaleMax(scale)}"
            DailyTrendMetric.Hrv -> "ms"
            DailyTrendMetric.RestingHr -> "bpm"
        }
        fun display(metric: DailyTrendMetric, value: Double, scale: EffortScale) =
            if (metric == DailyTrendMetric.Effort) UnitFormatter.effortDisplay(value, scale)
            else value.roundToInt().toString()

        composeRule.setContent {
            NoopTheme {
                val (metric, scale) = selection.value
                val points = if (metric == DailyTrendMetric.Rest) {
                    rest.map { DailyTrendPoint(LocalDate.parse(it.day), it.value, it.source) }
                } else {
                    rows.mapNotNull { row ->
                        metric.value(row)?.let { DailyTrendPoint(LocalDate.parse(row.day), it) }
                    }
                }
                DailyTrendCard(
                    stringResource(metric.title), unit(metric, scale), dailyTrendWindow(points, today, 7),
                    Palette.accent, bar = false, format = { display(metric, it, scale) }, activeDevice = "my-whoop",
                )
            }
        }
        val cases = listOf(
            DailyTrendMetric.Charge to checkNotNull(latest.recovery),
            DailyTrendMetric.Effort to checkNotNull(latest.strain),
            DailyTrendMetric.Rest to storedRest,
            DailyTrendMetric.Hrv to checkNotNull(latest.avgHrv),
            DailyTrendMetric.RestingHr to checkNotNull(latest.restingHr).toDouble(),
        )
        for ((metric, value) in cases) {
            val scales = if (metric == DailyTrendMetric.Effort) EffortScale.entries else listOf(EffortScale.HUNDRED)
            for (scale in scales) {
                composeRule.runOnIdle { selection.value = metric to scale }
                val expected = "· ${display(metric, value, scale)} ${unit(metric, scale)} · Demo data"
                composeRule.onNodeWithText(expected, substring = true).assertExists()
            }
        }
    }
}
