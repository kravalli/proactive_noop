package com.noop.ui

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import com.noop.data.LiftPlanStore
import com.noop.data.StrengthPage
import java.time.Instant
import java.time.ZoneId

@Composable
internal fun StrengthHistory(
    vm: AppViewModel,
    page: StrengthPage,
    before: Long,
    factor: Double,
    close: () -> Unit,
) {
    var alias by remember { mutableStateOf<String?>(null) }
    var chooseAlias by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    val history by produceState(emptyList<LiftPlanStore.Performance>(), page.id, revision) {
        value = vm.strengthStore.history(page.name, page.catalogId, before)
    }
    var selected by remember { mutableStateOf<LiftPlanStore.Performance?>(null) }
    val session = selected
    val full by produceState(emptyList<com.noop.data.LiftSetEntity>(), session) {
        value = session?.let { vm.strengthStore.fullSession(it.session.id) }.orEmpty()
    }
    val unit = if (factor == 1.0) UnitSystem.METRIC else UnitSystem.IMPERIAL
    AlertDialog(
        onDismissRequest = close,
        title = { Text(session?.session?.programName ?: page.name) },
        text = {
            LazyColumn {
                if (history.isEmpty()) item { Text("No previous sessions") }
                for (entry in listOfNotNull(session).ifEmpty { history }) {
                    val date = Instant.ofEpochSecond(entry.session.startTs).atZone(ZoneId.systemDefault()).toLocalDate()
                    val source = if (entry.session.importKey.isEmpty()) "NOOP" else "Alpha Progression"
                    item {
                        Text("$date · $source")
                        entry.session.note?.let { Text(it) }
                    }
                    items(if (session == null) entry.sets else full) { set ->
                        val weight = set.weightKg?.let { UnitFormatter.massFromKilograms(it, unit) }.orEmpty()
                        val label = if (set.isWarmup) "Warm-up" else set.setIndex.toString()
                        Text("${set.exercise} · $label · $weight × ${set.reps ?: "—"}")
                        set.note?.let { Text(it) }
                    }
                    if (session == null) item {
                        TextButton(onClick = { selected = entry }) { Text("Full workout") }
                    }
                }
            }
        },
        dismissButton = {
            if (session == null) TextButton(onClick = { chooseAlias = true }) { Text("Link name") }
        },
        confirmButton = {
            TextButton(onClick = { if (session == null) close() else selected = null }) {
                Text(if (session == null) "Close" else "Back")
            }
        },
    )
    if (chooseAlias) {
        val names by produceState(emptyList<String>()) { value = vm.strengthStore.visibleAliasNames() }
        AlertDialog(
            onDismissRequest = { chooseAlias = false },
            title = { Text("Link local or imported name") },
            text = {
                LazyColumn {
                    items(names.filter { it != page.name || page.catalogId != null }) { name ->
                        TextButton(onClick = { alias = name; chooseAlias = false }) { Text(name) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { chooseAlias = false }) { Text("Cancel") } },
        )
    }
    alias?.let { name ->
        AlertDialog(
            onDismissRequest = { alias = null },
            title = { Text("Link $name to ${page.name}?") },
            text = { Text("Include local and imported sets under this exact name in exercise history and load suggestions.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.strengthStore.linkName(page.name, page.catalogId, name)
                    revision++
                    alias = null
                }) { Text("Link") }
            },
            dismissButton = { TextButton(onClick = { alias = null }) { Text("Cancel") } },
        )
    }
}