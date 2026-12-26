package com.noop.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

internal data class ExerciseChoice(
    val name: String,
    val id: String? = null,
    val muscles: List<String> = emptyList(),
    val equipment: String = "",
    val instructions: List<String> = emptyList(),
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
internal fun ExercisePicker(local: List<String>, close: () -> Unit, select: (ExerciseChoice) -> Unit) {
    val context = LocalContext.current
    val choices by produceState(emptyList<ExerciseChoice>(), local) {
        value = withContext(Dispatchers.IO) {
            val catalog = loadExercises(context)
            local.distinct().map { ExerciseChoice(it) } + catalog
        }
    }
    var query by remember { mutableStateOf("") }
    var muscle by remember { mutableStateOf("") }
    var equipment by remember { mutableStateOf("") }
    var details by remember { mutableStateOf<ExerciseChoice?>(null) }
    val filtered = remember(query, muscle, equipment, choices) {
        choices.filter {
            it.name.contains(query.trim(), true) && (muscle.isEmpty() || muscle in it.muscles) &&
                (equipment.isEmpty() || it.equipment == equipment)
        }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Add exercise") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, label = { Text("Search exercises") }, singleLine = true)
                Row {
                    ExerciseFilter("Muscle", muscle, choices.flatMap { it.muscles }) { muscle = it }
                    ExerciseFilter("Equipment", equipment, choices.map { it.equipment }) { equipment = it }
                }
                if (query.isNotBlank()) {
                    TextButton(onClick = { select(ExerciseChoice(query.trim())) }) { Text("Use custom name") }
                }
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    items(filtered) { item ->
                        Row {
                            TextButton(onClick = { select(item) }, modifier = Modifier.weight(1f)) {
                                Text(item.name + if (item.id == null) " · Local" else "")
                            }
                            if (item.id != null) {
                                TextButton(onClick = { details = item }) { Text("Instructions") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Cancel") } },
    )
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
