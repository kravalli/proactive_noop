package com.noop.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.noop.analytics.Sport
import com.noop.data.LiftPlanStore
import kotlinx.coroutines.launch

@Composable
internal fun StrengthStart(vm: AppViewModel, sport: Sport, cancel: () -> Unit, started: () -> Unit) {
    val store = vm.strengthStore
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf<LiftPlanStore.Draft?>(null) }
    var ready by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var choosePlan by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf<Pair<String, String>?>(null) }
    var count by remember { mutableStateOf(0) }
    val plans by store.plans().collectAsState(emptyList())
    LaunchedEffect(store) {
        draft = store.activeDraft()
        ready = true
    }
    LaunchedEffect(selection) {
        count = selection?.let { store.targets(it.second).size } ?: 0
    }
    AlertDialog(
        onDismissRequest = { if (!busy) cancel() },
        title = { Text("Strength") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val existing = draft
                if (existing != null) {
                    Text(existing.name)
                    Text("${existing.targets.size} exercises")
                } else if (ready) {
                    TextButton(onClick = { choosePlan = false; selection = null }) { Text("No plan") }
                    TextButton(onClick = { choosePlan = true }) { Text("Choose plan") }
                    if (choosePlan) {
                        plans.forEach { plan ->
                            Text(plan.name)
                            val options by remember(plan.id) { store.templates(plan.id) }.collectAsState(emptyList())
                            options.forEach { template ->
                                val key = plan.id to template.id
                                TextButton(onClick = { selection = key }) {
                                    Text(template.name + if (selection == key) " · $count exercises" else "")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = ready && !busy && (draft != null || !choosePlan || selection != null),
                onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val current = draft ?: selection?.let { store.start(it.first, it.second) }
                                ?: store.startFreehand()
                            vm.startStrength(current, sport)
                            started()
                        } finally {
                            busy = false
                        }
                    }
                },
            ) { Text(if (draft == null) "Start" else "Resume") }
        },
        dismissButton = { TextButton(onClick = cancel, enabled = !busy) { Text("Cancel") } },
    )
}
