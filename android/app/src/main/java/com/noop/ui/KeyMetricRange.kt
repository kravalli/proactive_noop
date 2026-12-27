package com.noop.ui

import com.noop.analytics.Baselines
import com.noop.analytics.MetricCfg
import com.noop.analytics.VitalBands
import com.noop.data.DailyMetric
import kotlin.math.abs

/** Visual distance beyond the Health Monitor's personal band, in units of its half-width. */
internal fun keyMetricDistance(
    value: Double?,
    readingDay: String?,
    days: List<DailyMetric>,
    cfg: MetricCfg,
    selector: (DailyMetric) -> Double?,
): Float? {
    if (value == null || readingDay == null || value !in cfg.minVal..cfg.maxVal) return null
    val history = VitalBands.calendarSeries(
        days.filter { it.day < readingDay }.map { it.day to selector(it) },
    )
    val state = Baselines.foldHistory(history, cfg)
    if (!state.trusted) return null
    val distance = abs(Baselines.deviation(value, state).z) / VitalBands.sigmaK
    return (distance - 1.0).coerceIn(0.0, 1.0).toFloat()
}
