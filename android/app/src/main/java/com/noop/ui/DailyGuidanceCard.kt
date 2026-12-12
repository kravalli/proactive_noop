package com.noop.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.noop.R
import com.noop.analytics.recommendation.DailyRecommendations
import com.noop.analytics.recommendation.DailyRecommendations.Result
import com.noop.data.RecommendationSnapshot
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
internal fun todayGuidance(
    viewModel: AppViewModel,
    enabled: Boolean,
    displayedDay: String,
): Result? {
    val context = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    val registeredSource by viewModel.activeStrapIdFlow.collectAsState()
    val source = registeredSource ?: viewModel.activeStrapId
    val revision by RecommendationSnapshot.revision.collectAsState()
    var result by remember(source, revision, enabled, displayedDay) { mutableStateOf<Result?>(null) }

    LaunchedEffect(source, revision, enabled, displayedDay, owner) {
        if (!enabled) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                observeGuidance(context, viewModel, source, displayedDay) { result = it }
            } finally {
                result = null
            }
        }
    }
    return result
}

private suspend fun observeGuidance(
    context: Context,
    viewModel: AppViewModel,
    source: String,
    displayedDay: String,
    publish: (Result?) -> Unit,
) {
    val nights = withContext(Dispatchers.IO) {
        val sources = viewModel.repo.importedSourceIds(source)
        RecommendationSnapshot.read(context).filter { it.sourceId in sources }
    }
    if (nights.isEmpty()) {
        publish(Result.Insufficient)
        awaitCancellation()
    }
    val evidenceSource = nights.first().sourceId
    viewModel.repo.observeRecommendationSessions(
        evidenceSource,
        nights.minOf { it.startedAt.epochSecond },
        nights.maxOf { it.startedAt.epochSecond },
    ).collectLatest { sessions ->
        val byStart = sessions.associateBy { it.startTs }
        val intact = nights.filter { night ->
            val stored = byStart[night.startedAt.epochSecond]
            stored != null && !stored.userEdited && stored.startTsAdjusted == null &&
                stored.endTs == night.endedAt.epochSecond
        }
        while (true) {
            val now = Instant.now()
            val zone = ZoneId.systemDefault()
            val day = logicalDay(now.atZone(zone))
            val guidance = if (displayedDay == day.toString()) {
                withContext(Dispatchers.Default) {
                    DailyRecommendations.evaluate(now, zone, day, intact)
                }
            } else {
                null
            }
            publish(guidance)
            // Room invalidation interrupts this timer. Align to the next clock minute.
            delay(60_000L - Math.floorMod(now.toEpochMilli(), 60_000L))
        }
    }
}

@Composable
internal fun DailyGuidanceCard(
    result: Result,
    onOpenSleep: () -> Unit,
    onOpenReadiness: () -> Unit,
) {
    when (result) {
        Result.NoMatch -> Unit
        Result.Insufficient -> Text(
            text = stringResource(R.string.daily_guidance_insufficient),
            style = NoopType.footnote,
            color = Palette.textSecondary,
        )
        is Result.SleepOpportunity -> {
            val night = result.night
            GuidanceAction(
                action = stringResource(R.string.daily_guidance_sleep_action),
                evidence = stringResource(
                    R.string.daily_guidance_sleep_evidence,
                    night.wakeDay.toString(),
                    durationText(requireNotNull(night.asleepMinutes)),
                    durationText(requireNotNull(night.needMinutes)),
                ),
                limitation = stringResource(R.string.daily_guidance_sleep_limit),
                link = stringResource(R.string.daily_guidance_open_sleep),
                onOpen = onOpenSleep,
            )
        }
        is Result.ActivityCheckIn -> GuidanceAction(
            action = stringResource(R.string.daily_guidance_activity_action),
            evidence = stringResource(
                R.string.daily_guidance_activity_evidence,
                result.night.wakeDay.toString(),
                result.baselineStart.toString(),
                result.baselineEnd.toString(),
                result.hrv.value.roundToInt().toString(),
                result.hrv.baseline.roundToInt().toString(),
                result.restingHr.value.roundToInt().toString(),
                result.restingHr.baseline.roundToInt().toString(),
            ),
            limitation = stringResource(R.string.daily_guidance_activity_limit),
            link = stringResource(R.string.daily_guidance_open_readiness),
            onOpen = onOpenReadiness,
        )
    }
}

@Composable
private fun GuidanceAction(
    action: String,
    evidence: String,
    limitation: String,
    link: String,
    onOpen: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Metrics.space8)) {
        InsightCard(
            category = stringResource(R.string.daily_guidance_title),
            status = action,
            detail = stringResource(R.string.daily_guidance_detail, evidence, limitation),
        )
        NoopButton(text = link, kind = NoopButtonKind.Secondary, onClick = onOpen)
    }
}
