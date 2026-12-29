package com.noop.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun PlanUpdateDialog(vm: AppViewModel) {
    val offer by vm.planOffer.collectAsStateWithLifecycle()
    val failed by vm.planUpdateFailed.collectAsStateWithLifecycle()
    if (failed) {
        AlertDialog(
            onDismissRequest = { vm.planUpdateFailed.value = false },
            title = { Text("Workout saved") },
            text = { Text("The plan could not be updated. Check whether it was edited or removed.") },
            confirmButton = {
                Button(onClick = { vm.planUpdateFailed.value = false }) { Text("OK") }
            },
        )
    } else offer?.let { change ->
        AlertDialog(
            onDismissRequest = { vm.resolvePlanOffer(false) },
            title = { Text("Workout saved") },
            text = {
                Text(
                    "${change.name}\n" + change.summary.joinToString("\n"),
                    Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                Button(onClick = { vm.resolvePlanOffer(false) }) { Text("Keep plan") }
            },
            dismissButton = {
                TextButton(onClick = { vm.resolvePlanOffer(true) }) { Text("Update plan") }
            },
        )
    }
}
