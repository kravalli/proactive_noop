package com.noop.ui

import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.border
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.noop.R
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.noop.data.StrengthPage
import com.noop.data.StrengthRow
import com.noop.data.StrengthState
import kotlinx.coroutines.launch

@Composable
private fun ExerciseChip(page: StrengthPage, selected: Boolean, modifier: Modifier) {
    Row(
        modifier.heightIn(min = Metrics.minTouchTarget)
            .background(
                if (selected) Palette.accentMuted else Palette.surfaceRaised,
                RoundedCornerShape(Metrics.actionRadius),
            )
            .padding(horizontal = Metrics.space12, vertical = Metrics.space8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Metrics.space6),
    ) {
        Text(
            page.name,
            color = if (selected) Palette.textPrimary else Palette.textSecondary,
            style = NoopType.body,
        )
        if (page.complete) {
            Icon(Icons.Default.Check, null, Modifier.size(Metrics.iconSmall), tint = Palette.accent)
        }
    }
}

@Composable
private fun InlineStrengthNote(label: Int, value: String, edit: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = Metrics.minTouchTarget)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.strength_edit_note), onClick = edit)
            .padding(vertical = Metrics.space8),
    ) {
        Text(stringResource(label), style = NoopType.footnote, color = Palette.textSecondary)
        Text(value, color = Palette.textPrimary)
    }
}

internal fun StrengthPage.restSummary(): String {
    val categoryLabel = category.ifBlank { "General" }
    val source = if (rest == null) categoryLabel else "$categoryLabel · Override"
    val duration = if (restDuration == 0) "Off" else "$restDuration s"
    return "$source · $duration"
}

internal class RestExpiry {
    private var previousTime = 0L
    private var previousDeadline = 0L

    fun tick(now: Long, deadline: Long): Boolean {
        val crossed = previousDeadline > previousTime && deadline != 0L && now >= deadline
        previousTime = now
        previousDeadline = deadline
        return crossed
    }
}

private fun Modifier.restGlow(color: androidx.compose.ui.graphics.Color) = drawWithCache {
    val depth = (Metrics.space24 * 2).toPx().coerceAtMost(size.minDimension / 4)
    val radius = depth * 1.5f
    val bands = 32
    val paths = List(bands) { index ->
        val inset = depth * index / bands
        val next = depth * (index + 1) / bands
        fun outline(distance: Float) = RoundRect(
            Rect(distance, distance, size.width - distance, size.height - distance),
            CornerRadius(radius - distance),
        )
        Path().apply {
            fillType = PathFillType.EvenOdd
            // The outermost band fills the rectangular tips. Only the inner fade curves.
            if (index == 0) addRect(Rect(Offset.Zero, size)) else addRoundRect(outline(inset))
            addRoundRect(outline(next))
        }
    }
    onDrawWithContent {
        drawContent()
        paths.forEachIndexed { index, path ->
            val weight = 1f - index.toFloat() / bands
            drawPath(path, color.copy(alpha = 0.4f * weight * weight))
        }
    }
}.testTag("rest-expiry")

@Composable
private fun rememberRestFlash(now: Long, deadline: Long): Boolean {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val context = LocalContext.current
    val reduced = rememberQuietMotion()
    val time by rememberUpdatedState(now)
    val until by rememberUpdatedState(deadline)
    var flashing by remember { mutableStateOf(false) }
    LaunchedEffect(lifecycle, context, reduced) {
        if (reduced) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val expiry = RestExpiry()
            val resumedAt = System.currentTimeMillis()
            var pulse: kotlinx.coroutines.Job? = null
            try {
                snapshotFlow { time to until }.collect { (tick, target) ->
                    if (expiry.tick(maxOf(tick, resumedAt), target) &&
                        !systemMotionReduced(context)
                    ) {
                        pulse?.cancel()
                        flashing = true
                        pulse = launch {
                            delay(450)
                            flashing = false
                        }
                    } else if (target == 0L || tick < target) {
                        pulse?.cancel()
                        flashing = false
                    }
                }
            } finally {
                flashing = false
            }
        }
    }
    return flashing && !reduced
}

@OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun StrengthLive(
    vm: AppViewModel,
    workout: AppViewModel.ActiveWorkout,
    elapsed: String,
    bpm: Int?,
    zone: Int,
    now: Long,
    zoneSet: com.noop.analytics.HrZoneSet,
) {
    val id = checkNotNull(workout.strengthDraftId)
    var showHr by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) { vm.restoreStrength(id) }
    val current by vm.strengthState.collectAsState()
    val state = current ?: return
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var fieldBounds by remember { mutableStateOf<Rect?>(null) }
    var screenOrigin by remember { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = state.selected) { state.pages.size }
    val exerciseRail = rememberLazyListState()
    var picker by remember { mutableStateOf(false) }
    var list by remember { mutableStateOf(false) }
    var finish by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    var invalid by remember { mutableStateOf(false) }
    var removingPage by remember { mutableStateOf<StrengthPage?>(null) }
    var restSettings by remember { mutableStateOf<StrengthPage?>(null) }
    var timerMenu by remember { mutableStateOf(false) }
    var instructions by remember { mutableStateOf<StrengthPage?>(null) }
    var history by remember { mutableStateOf<StrengthPage?>(null) }
    var note by remember { mutableStateOf<StrengthPage?>(null) }
    var substitute by remember { mutableStateOf<StrengthPage?>(null) }
    var chooseAlternative by remember { mutableStateOf(false) }
    var resolveAlternative by remember { mutableStateOf<String?>(null) }
    var remove by remember { mutableStateOf<StrengthRow?>(null) }
    var menu by remember { mutableStateOf<StrengthRow?>(null) }
    val rows = state.pages.flatMap { it.allRows }
    val done = rows.count { it.done }
    val unit = if (state.factor == 1.0) "kg" else "lb"
    val paused = workout.pausedAtMs != null
    val remaining = state.restSeconds(workout.pausedAtMs ?: now)
    val flash = rememberRestFlash(now, if (paused) 0L else state.restUntil) && !paused
    val countdownGreen = Palette.restGreen
    val fresh = bpm != null
    val order = state.pages.map { it.id }
    var dragging by remember(order) { mutableStateOf<String?>(null) }
    var dragX by remember(order) { mutableFloatStateOf(0f) }
    var dragMoved by remember(order) { mutableStateOf(false) }
    var grabOffset by remember(order) { mutableFloatStateOf(0f) }
    var chipWidth by remember(order) { mutableIntStateOf(0) }
    val spacing = with(LocalDensity.current) { Metrics.space8.toPx() }
    val reducedMotion = rememberQuietMotion()
    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    val edge = with(LocalDensity.current) { Metrics.minTouchTarget.toPx() }
    val dropIndex by remember(order) {
        derivedStateOf {
            exerciseRail.layoutInfo.visibleItemsInfo.minByOrNull {
                kotlin.math.abs(it.offset + it.size / 2f - dragX)
            }?.index
        }
    }
    fun moveExercise(pageId: String, target: Int) {
        val latest = vm.strengthState.value ?: return
        val moved = latest.moveExercise(pageId, target)
        if (moved !== latest) vm.updateStrength(moved)
    }
    LaunchedEffect(order) {
        if (order.isEmpty()) return@LaunchedEffect
        pager.scrollToPage(state.selected)
        snapshotFlow { pager.settledPage }.collect { index ->
            val latest = vm.strengthState.value ?: return@collect
            if (latest.pages.map { it.id } == order && index in order.indices && index != latest.selected) {
                vm.updateStrength(latest.copy(selected = index))
            }
        }
    }
    LaunchedEffect(dragging, dragMoved, order) {
        var previousFrame = 0L
        while (dragging != null && dragMoved) {
            val frame = withFrameNanos { it }
            val seconds = if (previousFrame == 0L) 0f else {
                ((frame - previousFrame) / 1_000_000_000f).coerceAtMost(0.05f)
            }
            previousFrame = frame
            val width = exerciseRail.layoutInfo.viewportSize.width
            val delta = when {
                dragX < edge -> -edge * 10 * seconds
                dragX > width - edge -> edge * 10 * seconds
                else -> 0f
            }
            if (delta != 0f) exerciseRail.scrollBy(delta)
        }
    }
    @Composable
    fun WorkoutOptions(page: StrengthPage?) {
        var actionsOpen by remember(page?.id) { mutableStateOf(false) }
        Box {
            IconButton(onClick = { actionsOpen = true }) {
                Icon(Icons.Default.MoreVert, "Workout options", tint = Palette.textPrimary)
            }
            DropdownMenu(
                expanded = actionsOpen,
                onDismissRequest = { actionsOpen = false },
            ) {
                DropdownMenuItem(text = { Text("Add exercise") }, onClick = {
                    actionsOpen = false
                    picker = true
                })
                if (page != null) DropdownMenuItem(text = { Text("Rest settings") }, onClick = {
                    actionsOpen = false
                    restSettings = page
                })
                if (page != null) DropdownMenuItem(text = { Text(stringResource(R.string.strength_remove_exercise)) }, onClick = {
                    actionsOpen = false
                    removingPage = page
                })
                DropdownMenuItem(
                    text = { Text(if (workout.pausedAtMs == null) "Pause" else "Resume") },
                    onClick = { actionsOpen = false; vm.toggleWorkoutPause() },
                )
                DropdownMenuItem(text = { Text("Finish") }, onClick = {
                    actionsOpen = false
                    finish = true
                })
                DropdownMenuItem(text = { Text("Discard") }, onClick = {
                    actionsOpen = false
                    discard = true
                })
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(Palette.surfaceBase)
            .onGloballyPositioned { screenOrigin = it.positionInRoot() }
            .pointerInput(focusManager, keyboard) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (fieldBounds?.contains(screenOrigin + down.position) == false) {
                        focusManager.clearFocus(force = true)
                        keyboard?.hide()
                    }
                }
            }
            .then(if (flash) Modifier.restGlow(countdownGreen) else Modifier)
            .navigationBarsPadding().imePadding()
            .padding(Metrics.space16),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(elapsed, style = NoopType.title1, color = Palette.textPrimary)
            }
            if (state.pages.isNotEmpty()) {
                TextButton(onClick = { list = true }, modifier = Modifier.heightIn(min = Metrics.minTouchTarget)) {
                    Text(stringResource(R.string.strength_position, pager.currentPage + 1, state.pages.size))
                }
            }
            val liveLabel = if (fresh) "$bpm bpm · Zone $zone" else "HR unavailable"
            val liveColor = if (fresh && zone > 0) Palette.hrZoneColor(zone) else Palette.textSecondary
            Text(
                liveLabel,
                modifier = Modifier.weight(1f).heightIn(min = Metrics.minTouchTarget)
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.strength_hr_chart)) {
                        showHr = true
                    }.wrapContentHeight(),
                textAlign = TextAlign.End,
                color = liveColor,
            )
            if (showHr) {
                StrengthHrSheet(workout, maxOf(now, System.currentTimeMillis()), zoneSet, liveLabel, liveColor) {
                    showHr = false
                }
            }
        }
        if (state.pages.isNotEmpty()) {
            LaunchedEffect(pager.currentPage, order) {
                val index = pager.currentPage
                val layout = exerciseRail.layoutInfo
                val item = layout.visibleItemsInfo.firstOrNull { it.index == index }
                if (index in state.pages.indices && (item == null || item.offset < layout.viewportStartOffset ||
                        item.offset + item.size > layout.viewportEndOffset)) {
                    exerciseRail.scrollToItem(index)
                }
            }
            Box(Modifier.fillMaxWidth()) {
                LazyRow(
                    state = exerciseRail,
                    modifier = Modifier.fillMaxWidth().selectableGroup().pointerInput(order, layoutDirection) {
                        fun railX(x: Float) = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) {
                            size.width - x
                        } else x
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                            dragMoved = false
                            val startX = railX(held.position.x)
                            dragX = startX
                            val chip = exerciseRail.layoutInfo.visibleItemsInfo.firstOrNull {
                                dragX >= it.offset && dragX < it.offset + it.size
                            } ?: return@awaitEachGesture
                            grabOffset = dragX - chip.offset
                            chipWidth = chip.size
                            dragging = chip.key as? String ?: return@awaitEachGesture
                            try {
                                // Claim movement before LazyRow scrolls, only after the long press.
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.singleOrNull() ?: break
                                    if (change.id != held.id || change.isConsumed) break
                                    change.consume()
                                    if (!change.pressed) {
                                        val target = dropIndex
                                        if (dragMoved && event.type == PointerEventType.Release && target != null) {
                                            dragging?.let { moveExercise(it, target) }
                                        }
                                        break
                                    }
                                    val x = railX(change.position.x)
                                    if (kotlin.math.abs(x - startX) > viewConfiguration.touchSlop) dragMoved = true
                                    dragX = x
                                }
                            } finally {
                                dragging = null
                            }
                        }
                    },
                    horizontalArrangement = Arrangement.spacedBy(Metrics.space8),
                ) {
                    itemsIndexed(state.pages, key = { _, page -> page.id }) { index, page ->
                        val selected = index == pager.currentPage
                        val held = dragging == page.id
                        val origin = order.indexOf(dragging)
                        val destination = dropIndex ?: origin
                        val displacement = when {
                            !dragMoved || origin < 0 -> 0f
                            index > origin && index <= destination -> -chipWidth - spacing
                            index < origin && index >= destination -> chipWidth + spacing
                            else -> 0f
                        }
                        val slide by animateFloatAsState(displacement)
                        val direction = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) -1 else 1
                        ExerciseChip(
                            page, selected, Modifier.graphicsLayer {
                                translationX = direction * (if (reducedMotion) displacement else slide)
                            }.alpha(if (held) 0f else 1f)
                                .selectable(selected = selected, role = Role.Tab) {
                                    scope.launch { pager.animateScrollToPage(index) }
                                }
                                .semantics { stateDescription = if (page.complete) "Completed" else "Pending" },
                        )
                    }
                }
                state.pages.firstOrNull { it.id == dragging }?.let { page ->
                    val width = with(LocalDensity.current) { chipWidth.toDp() }
                    ExerciseChip(
                        page, true, Modifier.clearAndSetSemantics { }
                            .width(width)
                            .graphicsLayer {
                                val x = dragX - grabOffset
                                translationX = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) -x else x
                            }
                            .border(Metrics.space2, Palette.accent, RoundedCornerShape(Metrics.actionRadius)),
                    )
                }
            }
            HorizontalPager(
                state = pager, modifier = Modifier.weight(1f).fillMaxWidth(),
                key = { state.pages[it].id },
            ) { index ->
                val page = state.pages[index]
                LazyColumn(
                    Modifier.fillMaxSize().testTag("strength-sets-${page.id}"),
                    verticalArrangement = Arrangement.spacedBy(Metrics.space12),
                ) {
                    item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(page.name, Modifier.weight(1f), style = NoopType.title1, color = Palette.textPrimary)
                            IconButton(
                                onClick = { substitute = page },
                                modifier = Modifier.size(Metrics.minTouchTarget),
                            ) {
                                Icon(
                                    Icons.Default.SwapHoriz,
                                    contentDescription = stringResource(R.string.strength_alternatives),
                                    tint = Palette.accent,
                                    modifier = Modifier.size(Metrics.space24),
                                )
                            }
                            WorkoutOptions(page)
                        }
                        if (page.previous.isNotBlank()) Text(page.previous, color = Palette.textSecondary)
                        FlowRow {
                            TextButton(onClick = { history = page }) { Text("History") }
                            if (page.catalogId != null) {
                                TextButton(onClick = { instructions = page }) { Text("Instructions") }
                            }
                            if (page.note.isBlank()) TextButton(onClick = { note = page }) {
                                Text(stringResource(R.string.strength_exercise_note))
                            }
                        }
                        if (page.note.isNotBlank()) {
                            InlineStrengthNote(R.string.strength_exercise_note, page.note) { note = page }
                        }
                    }
                    itemsIndexed(page.rows, key = { _, row -> row.id }) { position, row ->
                        val number = if (row.warmup) null else page.rows.take(position + 1).count { !it.warmup }
                        fun edit(change: (StrengthRow) -> StrengthRow) {
                            vm.updateStrength(state.edit(page.id, row.id, change = change))
                        }
                        StrengthSetRow(
                            number, row.load, unit, row.reps, row.done,
                            onLoad = { value ->
                                invalid = false
                                edit { it.copy(load = value, done = it.done && it.copy(load = value).actual(index, state.factor) != null) }
                            },
                            onReps = { value ->
                                invalid = false
                                edit { it.copy(reps = value, done = it.done && it.copy(reps = value).actual(index, state.factor) != null) }
                            },
                            onOptions = { menu = row },
                            onFieldFocus = { fieldBounds = it },
                            onToggle = {
                                if (!row.done && row.actual(index, state.factor) == null) {
                                    invalid = true
                                } else {
                                    if (!row.done) vm.resumeStrength(id)
                                    val latest = vm.strengthState.value ?: state
                                    val updated = latest.edit(page.id, row.id) { it.copy(done = !it.done) }
                                    vm.updateStrength(updated)
                                    if (!row.done) {
                                        invalid = false
                                        focusManager.clearFocus(force = true)
                                        keyboard?.hide()
                                        if (updated.complete) finish = true
                                    }
                                }
                            },
                        )
                    }
                    item {
                        Row {
                            TextButton(onClick = {
                                vm.updateStrength(state.withPage(index, page.copy(rows = page.rows + StrengthRow())))
                            }) { Text("Add set") }
                            TextButton(onClick = {
                                val warm = StrengthRow(warmup = true)
                                vm.updateStrength(state.withPage(index, page.copy(rows = listOf(warm) + page.rows)))
                            }) { Text("Add warm-up") }
                        }
                    }
                }
            }
        } else {
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { picker = true }, modifier = Modifier.weight(1f)) { Text("Add exercise") }
                WorkoutOptions(null)
            }
        }
        if (invalid) {
            Text("Enter positive reps and a valid weight or leave weight blank.", color = Palette.statusCritical)
        }
        state.pages.getOrNull(pager.currentPage)?.let { page ->
            TextButton(
                onClick = { restSettings = page },
                modifier = Modifier.align(Alignment.CenterHorizontally)
                    .heightIn(min = Metrics.minTouchTarget),
            ) {
                Text(page.restSummary(), textAlign = TextAlign.Center)
            }
        }
        if (paused) {
            Column(
                Modifier.align(Alignment.CenterHorizontally)
                    .background(Palette.surfaceRaised, RoundedCornerShape(Metrics.cardRadius))
                    .padding(horizontal = Metrics.space24, vertical = Metrics.space8),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(uiString(R.string.workout_action_paused), color = Palette.statusWarning)
                TextButton(onClick = { vm.resumeStrength(id) }) {
                    Text(uiString(R.string.workout_action_resume))
                }
            }
        } else if (remaining != null) {
            val overtime = now >= state.restUntil
            val time = if (remaining < 0) "−${elapsedClock(-remaining)}" else elapsedClock(remaining)
            Box(Modifier.align(Alignment.CenterHorizontally)) {
                Column(
                    modifier = Modifier
                        .background(
                            if (overtime || Palette.isLight) Palette.surfaceRaised else Palette.accentMuted,
                            RoundedCornerShape(Metrics.cardRadius),
                        )
                        .clickable(role = Role.Button, onClickLabel = "Adjust rest") { timerMenu = true }
                        .heightIn(min = Metrics.minTouchTarget)
                        .padding(horizontal = Metrics.space24, vertical = Metrics.space8),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(if (overtime) "Overtime" else "Rest", style = NoopType.caption, color = Palette.textSecondary)
                    Text(time, style = NoopType.title1, color = if (overtime) Palette.textPrimary else countdownGreen)
                }
                DropdownMenu(expanded = timerMenu, onDismissRequest = { timerMenu = false }) {
                    for (seconds in listOf(-15, 15)) {
                        DropdownMenuItem(
                            text = { Text(if (seconds < 0) "−15 s" else "+15 s") },
                            onClick = {
                                timerMenu = false
                                vm.updateStrength(state.adjustRest(seconds))
                            },
                        )
                    }
                }
            }
        }
    }
    restSettings?.let { page ->
        StrengthRestSettings(page, { restSettings = null }) { updated ->
            val pages = state.pages.map { currentPage ->
                if (currentPage.id == page.id) updated else strengthDefaults(context, currentPage)
            }
            vm.updateStrength(state.copy(pages = pages))
            restSettings = null
        }
    }
    if (picker) {
        ExercisePicker(vm.strengthStore, { picker = false }) { choice ->
            picker = false
            scope.launch {
                val page = vm.strengthPage(choice.name, choice.id, workout.startMs / 1000, state.factor)
                val latest = vm.strengthState.value ?: return@launch
                vm.updateStrength(latest.copy(pages = latest.pages + page, selected = latest.pages.size))
            }

        }
    }
    if (list) {
        AlertDialog(
            onDismissRequest = { list = false },
            title = { Text("Exercises") },
            text = {
                LazyColumn {
                    itemsIndexed(state.pages) { index, page ->
                        FlowRow {
                            for (step in listOf(-1, 1)) {
                                val next = index + step
                                if (next in state.pages.indices) {
                                    TextButton(onClick = {
                                        val latest = vm.strengthState.value ?: return@TextButton
                                        val source = latest.pages.indexOfFirst { it.id == page.id }
                                        moveExercise(page.id, source + step)
                                    }) { Text(if (step < 0) "Move up" else "Move down") }
                                }
                            }
                            TextButton(onClick = { list = false; removingPage = page }) { Text("Remove") }
                        }
                        TextButton(onClick = {
                            list = false
                            scope.launch { pager.scrollToPage(index) }
                        }) { Text(page.name) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { list = false }) { Text("Close") } },
        )
    }
    removingPage?.let { page ->
        AlertDialog(
            onDismissRequest = { removingPage = null },
            title = { Text(stringResource(R.string.strength_remove_title, page.name)) },
            text = {
                val count = page.allRows.count { it.done }
                Text(when (count) {
                    0 -> stringResource(R.string.strength_remove_empty)
                    1 -> stringResource(R.string.strength_remove_one)
                    else -> stringResource(R.string.strength_remove_many, count)
                })
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.strengthState.value?.let { vm.updateStrength(it.removeExercise(page.id)) }
                    removingPage = null
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { removingPage = null }) { Text("Cancel") } },
        )
    }
    instructions?.let { page ->
        val choice by produceState(ExerciseChoice(page.name), page.id) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                loadExercises(context).firstOrNull { it.id == page.catalogId } ?: ExerciseChoice(page.name)
            }
        }
        ExerciseInstructions(choice) { instructions = null }
    }
    history?.let { page ->
        StrengthHistory(vm, page, workout.startMs / 1000, state.factor) { history = null }
    }
    note?.let { page ->
        var text by remember(page.id) { mutableStateOf(page.note) }
        AlertDialog(
            onDismissRequest = { note = null },
            title = { Text(stringResource(R.string.strength_exercise_note)) },
            text = { OutlinedTextField(text, { text = it }) },
            confirmButton = {
                TextButton(onClick = {
                    val index = state.pages.indexOfFirst { it.id == page.id }
                    if (index >= 0) {
                        vm.updateStrength(state.withPage(index, state.pages[index].copy(note = text)))
                    }
                    note = null
                }) { Text("Save") }
            },
        )
    }
    substitute?.let { page ->
        fun editAlternatives(names: List<String>) {
            val currentState = vm.strengthState.value ?: return
            val index = currentState.pages.indexOfFirst { it.id == page.id }
            if (index < 0) return
            val activePage = currentState.pages[index]
            val changed = activePage.copy(
                alternatives = names,
                inactive = activePage.inactive.filter {
                    it.name == activePage.originalName || it.name in names || it.rows.any(StrengthRow::done)
                },
            )
            vm.updateStrength(currentState.withPage(index, changed))
            substitute = changed
        }
        fun switchTo(choice: StrengthPage) {
            val latest = vm.strengthState.value ?: return
            val index = latest.pages.indexOf(page)
            if (index < 0) return
            vm.updateStrength(latest.withPage(index, page.switchTo(choice)))
            substitute = null
        }
        val resolving = resolveAlternative
        if (resolving != null) {
            ExercisePicker(vm.strengthStore, { resolveAlternative = null }, exactName = resolving) { choice ->
                resolveAlternative = null
                scope.launch {
                    val prior = vm.strengthStore.history(choice.name, choice.id, workout.startMs / 1000).firstOrNull()
                    val replacement = vm.strengthPageFromHistory(
                        choice.name, choice.id, state.factor, prior,
                        setCount = page.rows.count { !it.done && !it.warmup },
                    )
                    if (substitute == page) switchTo(replacement)
                }
            }
        } else if (chooseAlternative) {
            ExercisePicker(vm.strengthStore, { chooseAlternative = false }, nameOnly = true) { choice ->
                editAlternatives(com.noop.data.addAlternative(page.originalName, page.alternatives, choice.name))
                chooseAlternative = false
            }
        } else {
            StrengthChooser(
                vm, page, workout.startMs / 1000, state.factor,
                onClose = { substitute = null },
                onAdd = { chooseAlternative = true },
                onRemove = { name -> editAlternatives(page.alternatives - name) },
                onResolve = { resolveAlternative = it },
                onSwitch = { switchTo(it) },
            )
        }
    }
    menu?.let { row ->
        val index = state.pages.indexOfFirst { row in it.rows }
        val page = state.pages[index]
        val position = page.rows.indexOf(row)
        AlertDialog(
            onDismissRequest = { menu = null },
            title = { Text(if (row.warmup) "Warm-up" else "Set") },
            text = {
                Column {
                    for (step in listOf(-1, 1)) {
                        val destination = position + step
                        if (destination in page.rows.indices && page.rows[destination].warmup == row.warmup) {
                            TextButton(onClick = {
                                val reordered = page.rows.toMutableList()
                                reordered.removeAt(position)
                                reordered.add(destination, row)
                                vm.updateStrength(state.withPage(index, page.copy(rows = reordered)))
                                menu = null
                            }) { Text(if (step < 0) "Move up" else "Move down") }
                        }
                    }
                    TextButton(onClick = { menu = null; remove = row }) { Text("Remove") }
                }
            },
            confirmButton = { TextButton(onClick = { menu = null }) { Text("Cancel") } },
        )
    }
    remove?.let { row ->
        AlertDialog(
            onDismissRequest = { remove = null },
            title = { Text(if (row.done) "Remove completed set?" else "Remove set?") },
            confirmButton = {
                TextButton(onClick = {
                    val index = state.pages.indexOfFirst { row in it.rows }
                    val page = state.pages[index]
                    val updated = state.withPage(index, page.copy(
                        rows = page.rows - row, performed = page.performed - row.id,
                    ))
                    vm.updateStrength(if (state.restOwner == row.id) updated.copy(restUntil = 0, restOwner = "") else updated)
                    remove = null
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { remove = null }) { Text("Cancel") } },
        )
    }
    if (finish || discard) {
        val canSave = done > 0 || (workout.samples.size >= 2 && now - workout.startMs >= 60000)
        AlertDialog(
            onDismissRequest = { finish = false; discard = false },
            title = { Text(if (discard) "Discard workout?" else "Finish workout?") },
            text = {
                Text("$done completed · ${rows.size - done} pending" +
                    if (!discard && !canSave) "\nComplete a set or discard this workout." else "")
            },
            confirmButton = {
                TextButton(enabled = discard || canSave, onClick = {
                    if (discard) vm.discardWorkout() else vm.endWorkout()
                    finish = false
                    discard = false
                }) { Text(if (discard) "Discard" else "Finish") }
            },
            dismissButton = { TextButton(onClick = { finish = false; discard = false }) { Text("Cancel") } },
        )
    }
}

private fun StrengthState.withPage(index: Int, page: StrengthPage) =
    copy(pages = pages.mapIndexed { i, previous -> if (i == index) page else previous })
