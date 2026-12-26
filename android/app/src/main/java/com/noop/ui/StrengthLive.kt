package com.noop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.noop.data.StrengthPage
import com.noop.data.StrengthRow
import com.noop.data.StrengthState
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun StrengthLive(
    vm: AppViewModel,
    workout: AppViewModel.ActiveWorkout,
    elapsed: String,
    bpm: Int?,
    zone: Int,
    now: Long,
) {
    val id = checkNotNull(workout.strengthDraftId)
    LaunchedEffect(id) { vm.restoreStrength(id) }
    val current by vm.strengthState.collectAsState()
    val state = current ?: return
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = state.selected) { state.pages.size }
    var picker by remember { mutableStateOf(false) }
    var list by remember { mutableStateOf(false) }
    var finish by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    var invalid by remember { mutableStateOf(false) }
    var removingPage by remember { mutableStateOf<StrengthPage?>(null) }
    var restSettings by remember { mutableStateOf<StrengthPage?>(null) }
    var finishedRest by remember { mutableStateOf(false) }
    var cuePage by remember { mutableStateOf<StrengthPage?>(null) }
    var instructions by remember { mutableStateOf<StrengthPage?>(null) }
    var cueRevision by remember { mutableIntStateOf(0) }
    var history by remember { mutableStateOf<StrengthPage?>(null) }
    var note by remember { mutableStateOf<StrengthPage?>(null) }
    var writingNote by remember { mutableStateOf(false) }
    var substitute by remember { mutableStateOf<StrengthPage?>(null) }
    var remove by remember { mutableStateOf<StrengthRow?>(null) }
    var menu by remember { mutableStateOf<StrengthRow?>(null) }
    val rows = state.pages.flatMap { it.rows }
    val done = rows.count { it.done }
    val unit = if (state.factor == 1.0) "kg" else "lb"
    val remaining = ((state.restUntil - now + 999) / 1000).coerceAtLeast(0)
    val fresh = bpm != null && workout.samples.lastOrNull()?.let { now - it.ts * 1000 < 10_000 } == true
    LaunchedEffect(state.restUntil, remaining == 0L) {
        if (state.restUntil > 0 && remaining == 0L) {
            vm.updateStrength(state.copy(restUntil = 0))
            finishedRest = true
        } else if (remaining > 0) {
            finishedRest = false
        }
    }
    LaunchedEffect(pager.settledPage, state.pages.size) {
        if (pager.settledPage in state.pages.indices && pager.settledPage != state.selected) {
            vm.updateStrength(state.copy(selected = pager.settledPage))
        }
    }
    Column(
        Modifier.fillMaxSize().background(Palette.surfaceBase).navigationBarsPadding().imePadding().padding(16.dp),
    ) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(elapsed, style = NoopType.title1, color = Palette.textPrimary)
            Text(
                if (fresh) "$bpm bpm" + if (zone > 0) " · Zone $zone" else "" else "HR unavailable",
                color = if (fresh && zone > 0) Palette.hrZoneColor(zone) else Palette.textSecondary,
            )
        }
        if (finishedRest) {
            TextButton(onClick = { finishedRest = false }) { Text("Rest complete") }
        }
        if (remaining > 0) {
            FlowRow {
                Text("Rest $remaining s", color = Palette.textPrimary)
                TextButton(onClick = {
                    val page = state.pages.firstOrNull { it.rows.any { row -> row.id == state.restOwner } }
                    if (page != null) vm.updateStrength(state.copy(
                        restUntil = now + (page.rest ?: page.defaultRest) * 1000L,
                    ))
                }) { Text("Restart") }
                TextButton(onClick = { vm.updateStrength(state.copy(restUntil = state.restUntil - 15000)) }) {
                    Text("−15 s")
                }
                TextButton(onClick = { vm.updateStrength(state.copy(restUntil = state.restUntil + 15000)) }) {
                    Text("+15 s")
                }
                TextButton(onClick = { vm.updateStrength(state.copy(restUntil = 0, restOwner = "")) }) { Text("Skip") }
            }
        }
        if (state.pages.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(enabled = pager.currentPage > 0, onClick = {
                    scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
                }) { Text("Previous") }
                TextButton(onClick = { list = true }) { Text("${pager.currentPage + 1} / ${state.pages.size}") }
                TextButton(enabled = pager.currentPage < state.pages.lastIndex, onClick = {
                    scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                }) { Text("Next") }
            }
            HorizontalPager(
                state = pager, modifier = Modifier.weight(1f).fillMaxWidth(),
                key = { state.pages[it].id },
            ) { index ->
                val page = state.pages[index]
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        Text(page.name, style = NoopType.title1, color = Palette.textPrimary)
                        if (page.planned.isNotBlank()) Text("Planned · ${page.planned}", color = Palette.textSecondary)
                        if (page.target.isNotBlank()) Text(page.target, color = Palette.textSecondary)
                        if (page.previous.isNotBlank()) Text(page.previous, color = Palette.textSecondary)
                        TextButton(onClick = { restSettings = page }) {
                            val duration = page.rest ?: page.defaultRest
                            val source = if (page.rest != null) "Exercise" else page.category.ifBlank { "General" }
                            Text(if (duration == 0) "Rest off · $source" else "Rest $duration s · $source")
                        }
                        FlowRow {
                            TextButton(onClick = { history = page }) { Text("History") }
                            TextButton(onClick = { cuePage = page }) { Text("Cue") }
                            if (page.catalogId != null) {
                                TextButton(onClick = { instructions = page }) { Text("Instructions") }
                            }
                            TextButton(onClick = { note = page; writingNote = true }) { Text("Note") }
                            if (page.alternatives.isNotEmpty()) {
                                TextButton(onClick = { substitute = page }) { Text("Alternatives") }
                            }
                        }
                        val cue = remember(page.id, cueRevision) { vm.strengthStore.cue(page.name, page.catalogId) }
                        if (cue.isNotBlank()) Text(cue, color = Palette.textSecondary)
                        if (page.note.isNotBlank()) Text(page.note, color = Palette.textPrimary)
                    }
                    itemsIndexed(page.rows, key = { _, row -> row.id }) { position, row ->
                        val number = if (row.warmup) null else page.rows.take(position + 1).count { !it.warmup }
                        fun edit(change: (StrengthRow) -> StrengthRow) {
                            vm.updateStrength(state.edit(page.id, row.id, change))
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
                            onToggle = {
                                if (!row.done && row.actual(index, state.factor) == null) invalid = true
                                else edit { it.copy(done = !it.done) }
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
        }
        if (invalid) {
            Text("Enter positive reps and a valid weight or leave weight blank.", color = Palette.statusCritical)
        }
        FlowRow {
            TextButton(onClick = { note = null; writingNote = true }) { Text("Workout note") }
            TextButton(onClick = { picker = true }) { Text("Add exercise") }
            TextButton(onClick = vm::toggleWorkoutPause) { Text(if (workout.pausedAtMs == null) "Pause" else "Resume") }
            TextButton(onClick = { discard = true }) { Text("Discard") }
            Button(onClick = { finish = true }) { Text("Finish") }
        }
    }
    restSettings?.let { page ->
        StrengthRestSettings(page, { restSettings = null }) { updated ->
            vm.updateStrength(state.withPage(state.pages.indexOf(page), updated))
            restSettings = null
        }
    }
    if (picker) {
        val local by produceState(emptyList<String>()) { value = vm.strengthStore.exerciseNames() }
        ExercisePicker(local, { picker = false }) { choice ->
            picker = false
            scope.launch {
                val page = vm.strengthPage(choice.name, choice.id, workout.startMs / 1000, state.factor)
                val latest = vm.strengthState.value ?: return@launch
                vm.updateStrength(latest.copy(pages = latest.pages + page))
                pager.scrollToPage(latest.pages.size)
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
                                        val pages = state.pages.toMutableList()
                                        pages.removeAt(index)
                                        pages.add(next, page)
                                        vm.updateStrength(state.copy(pages = pages, selected = next))
                                        scope.launch { pager.scrollToPage(next) }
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
            title = { Text("Remove ${page.name}?") },
            text = { Text("${page.rows.count { it.done }} completed sets") },
            confirmButton = {
                TextButton(onClick = {
                    val pages = state.pages - page
                    val next = state.selected.coerceAtMost(pages.lastIndex).coerceAtLeast(0)
                    val changed = state.copy(pages = pages, selected = next)
                    vm.updateStrength(if (page.rows.any { it.id == state.restOwner })
                        changed.copy(restUntil = 0, restOwner = "") else changed)
                    removingPage = null
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { removingPage = null }) { Text("Cancel") } },
        )
    }
    cuePage?.let { page ->
        var text by remember { mutableStateOf(vm.strengthStore.cue(page.name, page.catalogId)) }
        AlertDialog(
            onDismissRequest = { cuePage = null },
            title = { Text("Exercise cue") },
            text = { OutlinedTextField(text, { text = it }) },
            confirmButton = {
                TextButton(enabled = text.isNotBlank(), onClick = {
                    vm.strengthStore.pinCue(page.name, page.catalogId, text)
                    cueRevision++
                    cuePage = null
                }) { Text("Pin") }
            },
            dismissButton = {
                TextButton(onClick = {
                    vm.strengthStore.pinCue(page.name, page.catalogId, "")
                    cueRevision++
                    cuePage = null
                }) { Text("Unpin") }
            },
        )
    }
    instructions?.let { page ->
        val context = androidx.compose.ui.platform.LocalContext.current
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
    if (writingNote) {
        var text by remember { mutableStateOf(note?.note ?: state.note) }
        AlertDialog(
            onDismissRequest = { writingNote = false },
            title = { Text(if (note == null) "Workout note" else "Exercise note") },
            text = { OutlinedTextField(text, { text = it }) },
            confirmButton = {
                TextButton(onClick = {
                    val page = note
                    vm.updateStrength(if (page == null) state.copy(note = text)
                        else state.withPage(state.pages.indexOf(page), page.copy(note = text)))
                    writingNote = false
                }) { Text("Save") }
            },
        )
    }
    substitute?.let { page ->
        AlertDialog(
            onDismissRequest = { substitute = null },
            title = { Text(page.name) },
            text = {
                Column {
                    page.alternatives.forEach { name ->
                        TextButton(onClick = {
                            substitute = null
                            scope.launch {
                                val pending = page.rows.filterNot { it.done }
                                if (pending.isEmpty()) return@launch
                                val replacement = vm.strengthPage(name, null, workout.startMs / 1000, state.factor)
                                val updated = replacement.copy(
                                    planned = page.name,
                                    rows = pending.mapIndexed { i, row ->
                                        row.copy(load = replacement.rows.getOrNull(i)?.load.orEmpty(), reps = "")
                                    },
                                )
                                val index = state.pages.indexOf(page)
                                val pages = state.pages.toMutableList()
                                val completed = page.rows.filter { it.done }
                                if (completed.isEmpty()) pages[index] = updated
                                else {
                                    pages[index] = page.copy(rows = completed)
                                    pages.add(index + 1, updated)
                                }
                                vm.updateStrength(state.copy(pages = pages))
                                pager.scrollToPage(index + if (completed.isEmpty()) 0 else 1)
                            }
                        }) { Text(name) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { substitute = null }) { Text("Cancel") } },
        )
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
                    val updated = state.withPage(index, page.copy(rows = page.rows - row))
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
