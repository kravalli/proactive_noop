package com.noop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import com.noop.R
import com.noop.data.LiftPlanStore
import com.noop.data.StrengthPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class ChoicePreview(
    val page: StrengthPage? = null,
    val history: LiftPlanStore.Performance? = null,
    val target: LiftPlanStore.Target? = null,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun StrengthChooser(
    vm: AppViewModel,
    page: StrengthPage,
    started: Long,
    factor: Double,
    onClose: () -> Unit,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
    onResolve: (String) -> Unit,
    onSwitch: (StrengthPage) -> Unit,
) {
    val context = LocalContext.current
    val names = (listOf(page.originalName) + page.alternatives + page.name).distinct()
    val previews by produceState<Map<String, ChoicePreview>?>(null, page) {
        value = null
        try {
            val catalog = withContext(Dispatchers.IO) { loadExercises(context) }
            val locals = vm.strengthStore.suggestions(catalog.map { it.name }.toSet()).map { it.name }.toSet()
            val draft = vm.strengthStore.activeDraft()
            val target = draft?.original?.get(page.sourceId) ?: draft?.added?.get(page.sourceId)
            value = names.associateWith { name ->
                val saved = (page.inactive + page).firstOrNull { it.name == name }
                val matches = catalog.filter { it.name == name }
                val needsChoice = saved == null && (catalog.isEmpty() || matches.size > 1 ||
                    (matches.isNotEmpty() && name in locals))
                if (needsChoice) {
                    ChoicePreview()
                } else {
                    val catalogId = if (saved != null) saved.catalogId else matches.singleOrNull()?.id
                    val history = vm.strengthStore.history(name, catalogId, started).firstOrNull()
                    val choice = saved ?: vm.strengthPageFromHistory(
                        name, catalogId, factor, history,
                        setCount = page.rows.count { !it.done && !it.warmup },
                        target = target.takeIf { name == page.originalName },
                    )
                    ChoicePreview(choice, history, target.takeIf { name == page.originalName })
                }
            }
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            value = emptyMap()
        }
    }
    val units = if (factor == 1.0) UnitSystem.METRIC else UnitSystem.IMPERIAL
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Palette.surfaceRaised,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().testTag("strength-chooser")
                .padding(horizontal = Metrics.space16).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Metrics.space12),
        ) {
            item {
                Text(stringResource(R.string.strength_choose_exercise), style = NoopType.title1)
                Text(stringResource(R.string.strength_alternatives_scope), color = Palette.textSecondary)
            }
            itemsIndexed(names) { index, name ->
                val preview = previews?.get(name)
                val choice = preview?.page ?: (page.inactive + page).firstOrNull { it.name == name }
                val active = choice?.id == page.id
                val label = when {
                    index == 0 -> stringResource(R.string.strength_original)
                    else -> stringResource(R.string.strength_alternative)
                }
                val letter = if (index < 26) ('A' + index).toString() else (index + 1).toString()
                Column(
                    Modifier.fillMaxWidth()
                        .background(if (active) Palette.accentMuted else Palette.surfaceBase,
                            RoundedCornerShape(Metrics.cardRadius))
                        .selectable(selected = active, enabled = choice != null || previews != null, role = Role.RadioButton) {
                            if (active) onClose() else if (choice != null) onSwitch(choice) else onResolve(name)
                        }
                        .padding(Metrics.space12),
                    verticalArrangement = Arrangement.spacedBy(Metrics.space4),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.strength_choice_label, letter, label), color = Palette.accent, modifier = Modifier.weight(1f))
                        if (active) {
                            Icon(Icons.Default.Check, stringResource(R.string.strength_active), tint = Palette.accent)
                        }
                        val removable = index > 0 && !active && choice?.rows?.any { it.done } != true
                        IconButton(
                            onClick = { onRemove(name) },
                            enabled = removable,
                            modifier = Modifier.size(Metrics.minTouchTarget),
                        ) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = stringResource(
                                    R.string.strength_choice_label, stringResource(R.string.lift_plans_remove), name,
                                ),
                                tint = if (removable) Palette.active.keyMetricRed else Palette.textSecondary.copy(alpha = 0.4f),
                            )
                        }
                    }
                    Text(name, style = NoopType.title2, color = Palette.textPrimary)
                    val rows = when {
                        choice == null -> emptyList()
                        active -> page.rows
                        else -> {
                            val current = page.switchTo(choice).rows.associateBy { it.id }
                            val previous = choice.rows.associateBy { it.id }
                            page.allRows.mapNotNull { current[it.id] ?: previous[it.id] }
                        }
                    }
                    if (choice != null) {
                        Text(
                            stringResource(R.string.lift_plans_progress, rows.count { it.done }, rows.size),
                            color = Palette.textSecondary,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Metrics.space12)) {
                            rows.forEachIndexed { pos, row ->
                                val number = if (row.warmup) "W" else rows.take(pos + 1).count { !it.warmup }.toString()
                                val load = row.load.replace(',', '.')
                                val weight = if (load.isBlank()) "" else "$load ${if (factor == 1.0) "kg" else "lb"}"
                                val entry = listOf(weight, row.reps).filter { it.isNotBlank() }.joinToString(" × ")
                                Row(horizontalArrangement = Arrangement.spacedBy(Metrics.space4)) {
                                    Text(number, color = Palette.textSecondary)
                                    Text(entry, color = Palette.textPrimary)
                                }
                            }
                        }
                    }
                    preview?.target?.let { target ->
                        val weight = target.kg?.let { UnitFormatter.massFromKilograms(it, units) }.orEmpty()
                        val reps = listOfNotNull(target.low, target.high).distinct().joinToString("–")
                        Text(
                            stringResource(R.string.lift_plans_target_summary, target.sets, reps) + "  " + weight,
                            color = Palette.textSecondary,
                        )
                    }
                    preview?.history?.let { prior ->
                        Text(stringResource(R.string.strength_history), color = Palette.textSecondary)
                        prior.sets.forEach { set ->
                            val weight = set.weightKg?.let { UnitFormatter.massFromKilograms(it, units) }.orEmpty()
                            val entry = listOf(weight, set.reps?.toString().orEmpty()).filter { it.isNotBlank() }
                            Text(entry.joinToString(" × "), color = Palette.textSecondary)
                        }
                    }
                }
            }
            item {
                FlowRow {
                    TextButton(onClick = onAdd) { Text(stringResource(R.string.strength_add_alternative)) }
                    TextButton(onClick = onClose) { Text(stringResource(R.string.strength_hr_close)) }
                }
            }
        }
    }
}
