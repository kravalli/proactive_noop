package com.noop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.noop.R
import com.noop.analytics.HrZoneSet
import com.noop.data.HrSample

internal data class StrengthHrTrace(
    val times: List<Long>,
    val values: List<Double>,
    val segments: List<String>,
)

internal fun strengthHrTrace(
    samples: List<HrSample>,
    session: LongRange,
    pauses: List<LongRange>,
): StrengthHrTrace {
    val times = mutableListOf<Long>()
    val values = mutableListOf<Double>()
    val segments = mutableListOf<String>()
    var segment = 0
    var pauseIndex = 0
    for (sample in samples) {
        // Keep the first recorded second at the left edge of a fractional start.
        if (sample.ts !in session.first / 1000..session.last / 1000 || sample.bpm <= 0) continue
        var time = maxOf(session.first, sample.ts * 1000)
        // A resumed reading can share the second containing the end of a pause.
        // The recorder skips paused samples, so place that reading at the resume boundary.
        while (pauseIndex < pauses.size && pauses[pauseIndex].last <= time) pauseIndex++
        val pause = pauses.getOrNull(pauseIndex)
        if (pause != null && time >= pause.first && time < pause.last) {
            if (pause.last / 1000 != sample.ts || pause.last >= session.last) continue
            time = pause.last
        }
        val previous = times.lastOrNull()
        if (previous != null) {
            if (time <= previous) continue
            val crossedPause = pauses.getOrNull(pauseIndex - 1)?.last?.let { it > previous } == true
            if (time - previous > 1000 || crossedPause || pause != null && pause.first < time) segment++
        }
        times.add(time)
        values.add(sample.bpm.toDouble())
        segments.add(segment.toString())
    }
    return StrengthHrTrace(times, values, segments)
}

@Composable
internal fun StrengthHrSheet(
    workout: AppViewModel.ActiveWorkout,
    now: Long,
    zones: HrZoneSet,
    liveLabel: String,
    liveColor: Color,
    onDismiss: () -> Unit,
) {
    val end = maxOf(now, workout.startMs)
    val session = workout.startMs..end
    val pauses = workout.completedPauses + listOfNotNull(workout.pausedAtMs?.let { it..end })
    val trace = remember(workout.samples, session, pauses) {
        strengthHrTrace(workout.samples, session, pauses)
    }
    NoopBottomSheet(onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(Metrics.space8)) {
            Text(stringResource(R.string.strength_hr_chart), style = NoopType.headline, color = Palette.textPrimary)
            Text(stringResource(R.string.strength_hr_live, liveLabel), color = liveColor)
            if (workout.pausedAtMs != null) {
                Text(stringResource(R.string.strength_hr_paused), color = Palette.statusWarning)
            }
            if (trace.values.isEmpty()) {
                Text(stringResource(R.string.strength_hr_empty), color = Palette.textSecondary)
            } else {
                val low = trace.values.min().toInt()
                val high = trace.values.max().toInt()
                Text(stringResource(R.string.strength_hr_range, low, high), color = Palette.textPrimary)
                val shade = Palette.statusWarning.copy(alpha = StrandAlpha.chartFillStrong)
                Box(Modifier.fillMaxWidth().height(Metrics.compactChartHeight)) {
                    Canvas(Modifier.matchParentSize()) {
                        val span = (end - session.first).coerceAtLeast(1)
                        for (pause in pauses) {
                            val left = (pause.first - session.first).coerceIn(0, span)
                            val right = (pause.last - session.first).coerceIn(0, span)
                            drawRect(
                                shade,
                                topLeft = Offset(size.width * left / span, 0f),
                                size = Size(size.width * (right - left) / span, size.height),
                            )
                        }
                    }
                    LineChart(
                        values = trace.values,
                        modifier = Modifier.matchParentSize(),
                        timestamps = trace.times,
                        xDomain = session,
                        segmentIds = trace.segments,
                        showsPoints = trace.values.size == 1,
                        fill = false,
                        pointColors = trace.values.map { bpm ->
                            val zone = zones.zoneNumber(bpm)
                            if (zone > 0) Palette.hrZoneColor(zone) else Palette.textSecondary
                        },
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(elapsedClock(0), color = Palette.textSecondary)
                    Text(elapsedClock((end - session.first) / 1000), color = Palette.textSecondary)
                }
                Text(stringResource(R.string.strength_hr_gaps), color = Palette.textSecondary)
                if (pauses.isNotEmpty()) {
                    Text(stringResource(R.string.strength_hr_shading), color = Palette.statusWarning)
                    for (pause in pauses) {
                        val from = elapsedClock((pause.first - session.first) / 1000)
                        val to = elapsedClock((pause.last - session.first) / 1000)
                        Text(stringResource(R.string.strength_pause_range, from, to), color = Palette.textSecondary)
                    }
                }
            }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.strength_hr_close)) }
        }
    }
}
