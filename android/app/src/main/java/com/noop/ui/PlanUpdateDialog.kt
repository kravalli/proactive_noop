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
import androidx.compose.ui.res.stringResource
import com.noop.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun PlanUpdateDialog(vm: AppViewModel) {
    val offer by vm.planOffer.collectAsStateWithLifecycle()
    val failed by vm.planUpdateFailed.collectAsStateWithLifecycle()
    if (failed) {
        AlertDialog(
            onDismissRequest = { vm.planUpdateFailed.value = false },
            title = { Text(stringResource(R.string.strength_workout_saved)) },
            text = { Text(stringResource(R.string.strength_update_failed)) },
            confirmButton = {
                Button(onClick = { vm.planUpdateFailed.value = false }) { Text("OK") }
            },
        )
    } else offer?.let { change ->
        AlertDialog(
            onDismissRequest = { vm.resolvePlanOffer(false) },
            title = { Text(stringResource(R.string.strength_workout_saved)) },
            text = {
                val lines = change.summary.map { line ->
                    if (line.order) {
                        stringResource(R.string.strength_change_order, line.label)
                    } else {
                        val counts = listOfNotNull(
                            line.sets?.let { stringResource(R.string.strength_change_sets, it) },
                            line.warmups?.let { stringResource(R.string.strength_change_warmups, it) },
                        )
                        if (counts.isEmpty()) line.label else line.label + " · " + counts.joinToString(", ")
                    }
                }
                val summary = (listOf(change.name) + lines).joinToString("\n")
                Text(
                    summary,
                    Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                Button(onClick = { vm.resolvePlanOffer(false) }) { Text(stringResource(R.string.strength_keep_plan)) }
            },
            dismissButton = {
                TextButton(onClick = { vm.resolvePlanOffer(true) }) { Text(stringResource(R.string.strength_update_plan)) }
            },
        )
    }
}
