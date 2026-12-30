package com.noop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.ui.Alignment
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.noop.R
import com.noop.data.LiftPlanStore
import com.noop.data.LocalSuggestion
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

internal data class ExerciseChoice(
    val name: String,
    val id: String? = null,
    val muscles: List<String> = emptyList(),
    val equipment: String = "",
    val instructions: List<String> = emptyList(),
    val local: LocalSuggestion? = null,
)

private fun JSONArray.strings() = List(length()) { getString(it) }

internal fun parseExercises(json: String): List<ExerciseChoice> {
    val items = JSONArray(json)
    return List(items.length()) { index ->
        val item = items.getJSONObject(index)
        ExerciseChoice(
            item.getString("name"), item.getString("id"),
            item.getJSONArray("primaryMuscles").strings() + item.getJSONArray("secondaryMuscles").strings(),
            if (item.isNull("equipment")) "" else item.getString("equipment"),
            item.getJSONArray("instructions").strings(),
        )
    }
}

internal fun loadExercises(context: android.content.Context): List<ExerciseChoice> = try {
    context.assets.open("exercises.json").bufferedReader().use { parseExercises(it.readText()) }
} catch (_: java.io.IOException) {
    emptyList()
} catch (_: org.json.JSONException) {
    emptyList()
}

@Composable
internal fun ExercisePicker(
    store: LiftPlanStore,
    close: () -> Unit,
    nameOnly: Boolean = false,
    exactName: String? = null,
    select: (ExerciseChoice) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var revision by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf(false) }
    var review by remember { mutableStateOf<LocalSuggestion?>(null) }
    var showHidden by remember { mutableStateOf(false) }
    val catalog by produceState<List<ExerciseChoice>?>(null) {
        value = withContext(Dispatchers.IO) { loadExercises(context) }
    }
    val names = remember(catalog) { catalog.orEmpty().map { it.name }.toSet() }
    val loaded by produceState<List<LocalSuggestion>?>(null, revision, catalog) {
        value = null
        if (catalog != null) {
            try {
                value = store.suggestions(names)
            } catch (failure: Exception) {
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                error = true
            }
        }
    }
    val entries = loaded.orEmpty()
    val choices = remember(loaded, catalog, showHidden, nameOnly) {
        val local = entries.filter { it.hidden == showHidden }.map { ExerciseChoice(it.name, local = it) }
        if (loaded == null) emptyList() else if (showHidden) local else local + catalog.orEmpty().filterNot { choice ->
            nameOnly && entries.any { it.hidden && it.name == choice.name }
        }
    }
    var query by remember { mutableStateOf("") }
    var muscle by remember { mutableStateOf("") }
    var equipment by remember { mutableStateOf("") }
    var details by remember { mutableStateOf<ExerciseChoice?>(null) }
    val filtered = remember(query, muscle, equipment, choices, exactName) {
        choices.filter {
            (exactName == null || it.name == exactName) && it.name.contains(query.trim(), true) && (muscle.isEmpty() || muscle in it.muscles) &&
                (equipment.isEmpty() || it.equipment == equipment)
        }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(exactName ?: "Add exercise") },
        text = {
            Column {
                if (exactName == null) OutlinedTextField(query, { query = it }, label = { Text("Search exercises") }, singleLine = true)
                if (catalog?.isEmpty() == true) Text(stringResource(R.string.strength_catalog_unavailable))
                if (error) Text(stringResource(R.string.strength_picker_failed))
                if (exactName == null && entries.any { it.hidden }) {
                    TextButton(onClick = {
                        showHidden = !showHidden
                        muscle = ""
                        equipment = ""
                        query = ""
                    }) { Text(if (showHidden) stringResource(R.string.strength_back_exercises) else stringResource(R.string.strength_hidden_exercises)) }
                }
                if (exactName == null && !showHidden) Row {
                    ExerciseFilter("Muscle", muscle, choices.flatMap { it.muscles }) { muscle = it }
                    ExerciseFilter("Equipment", equipment, choices.map { it.equipment }) { equipment = it }
                }
                if (loaded != null && !showHidden && query.isNotBlank() &&
                    (!nameOnly || query.trim() !in names) && entries.none { it.hidden && it.name == query.trim() }
                ) {
                    TextButton(onClick = { select(ExerciseChoice(query.trim())) }) { Text("Use custom name") }
                }
                if (exactName != null && loaded != null && entries.none { it.name == exactName } &&
                    (catalog.isNullOrEmpty() || exactName !in names)
                ) {
                    TextButton(onClick = { select(ExerciseChoice(exactName)) }) { Text("Use custom name") }
                }
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    items(filtered) { item ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            val local = item.local
                            val source = when {
                                local == null -> stringResource(R.string.strength_catalog)
                                local.ambiguous -> stringResource(R.string.strength_shared_name)
                                local.rowId != null -> stringResource(R.string.strength_local)
                                local.imported > 0 -> stringResource(R.string.strength_imported_history)
                                else -> stringResource(R.string.strength_history)
                            }
                            TextButton(onClick = { if (showHidden) review = local else select(item) },
                                modifier = Modifier.weight(1f)) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text(item.name, style = NoopType.body)
                                    Text(source, style = NoopType.caption, color = Palette.textSecondary)
                                }
                            }
                            if (local != null) {
                                TextButton(onClick = { review = local }) {
                                    Text(if (showHidden) stringResource(R.string.strength_restore) else stringResource(R.string.strength_manage))
                                }
                            }
                            if (item.id != null) {
                                IconButton(
                                    onClick = { details = item },
                                    modifier = Modifier.size(Metrics.minTouchTarget),
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.MenuBook,
                                        contentDescription = stringResource(R.string.strength_instructions),
                                        tint = Palette.accent,
                                        modifier = Modifier.size(Metrics.iconButton + Metrics.space4)
                                            .background(Palette.accentMuted, RoundedCornerShape(Metrics.actionRadius))
                                            .padding(Metrics.space8),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Cancel") } },
    )
    review?.let { entry ->
        fun change(hide: Boolean?) {
            review = null
            scope.launch {
                try {
                    error = !store.changeSuggestion(entry, names, hide)
                } catch (failure: Exception) {
                    if (failure is kotlinx.coroutines.CancellationException) throw failure
                    error = true
                }
                revision++
                showHidden = false
            }
        }
        AlertDialog(
            onDismissRequest = { review = null },
            title = { Text(entry.name) },
            text = {
                LazyColumn {
                    item { Text(stringResource(R.string.strength_picker_refs, entry.sets, entry.imported, entry.templates)) }
                    if (entry.draft) item { Text(stringResource(R.string.strength_active_draft)) }
                    if (entry.aliases) item { Text(stringResource(R.string.strength_linked_names)) }
                    if (entry.ambiguous) item { Text(stringResource(R.string.strength_shared_details)) }
                    item { Text(stringResource(R.string.strength_hide_help)) }
                }
            },
            confirmButton = {
                TextButton(onClick = { change(!entry.hidden) }) { Text(if (entry.hidden) stringResource(R.string.strength_restore) else stringResource(R.string.strength_hide)) }
            },
            dismissButton = {
                TextButton(onClick = { review = null }) { Text("Cancel") }
                if (entry.canDelete && !entry.hidden && names.isNotEmpty()) TextButton(onClick = { change(null) }) { Text(stringResource(R.string.strength_delete_local)) }
            },
        )
    }
    details?.let { ExerciseInstructions(it) { details = null } }
}

@Composable
internal fun ExerciseInstructions(item: ExerciseChoice, close: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text(item.name) },
        text = {
            LazyColumn {
                if (item.instructions.isEmpty()) item { Text("Instructions unavailable") }
                items(item.instructions) { Text(it) }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Close") } },
    )
}

@Composable
private fun ExerciseFilter(label: String, current: String, values: List<String>, select: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) { Text(current.ifEmpty { label }) }
        DropdownMenu(expanded, { expanded = false }) {
            for (choice in listOf("") + values.filter { it.isNotBlank() }.distinct().sorted()) {
                DropdownMenuItem(text = { Text(choice.ifEmpty { "All" }) }, onClick = {
                    select(choice)
                    expanded = false
                })
            }
        }
    }
}
