package com.noop.data

import com.noop.data.LiftPlanStore.Target

internal data class PlanChange(
    val planId: String,
    val programId: String,
    val name: String,
    val before: List<Target>,
    val after: List<Target>,
    val summary: List<PlanChangeLine>,
)

internal data class PlanChangeLine(
    val label: String,
    val order: Boolean = false,
    val sets: String? = null,
    val warmups: String? = null,
)

internal fun LiftPlanStore.Draft.planChange(): PlanChange? {
    val plan = planId ?: return null
    if (original.isEmpty() || programId.isBlank()) return null
    val pages = strength?.pages.orEmpty().groupBy { it.sourceId }
    val after = mutableListOf<Target>()
    val summary = mutableListOf<PlanChangeLine>()
    val retained = pages.keys.filter { it in original }
    if (retained != original.keys.filter { it in pages }) {
        val positions = original.keys.withIndex().associate { it.value to it.index + 1 }
        val order = retained.joinToString(" → ") { id ->
            "${positions.getValue(id)}. ${original.getValue(id).exercise}"
        }
        summary += PlanChangeLine(order, order = true)
    }
    for ((index, entry) in original.entries.withIndex()) {
        if (entry.key !in pages) summary += PlanChangeLine("− ${index + 1}. ${entry.value.exercise}")
    }
    for ((id, parts) in pages) {
        val page = parts.first()
        val rows = parts.flatMap { it.allRows }
        val warmups = rows.count { it.warmup }
        val sets = rows.size - warmups
        if (sets == 0 || warmups > 100) return null
        val old = original[id]
        if (old == null) {
            val target = added[id] ?: if (page.planned.isBlank()) {
                Target(page.name, sets, null, null, null, page.rest, page.catalogId, warmups, page.alternatives)
            } else continue
            after += target.copy(sets = sets, warmups = warmups)
            summary += PlanChangeLine("+ ${after.size}. ${target.exercise}", sets = sets.toString(), warmups = warmups.toString())
        } else {
            after += old.copy(sets = sets, warmups = warmups)
            if (old.sets != sets || old.warmups != warmups) {
                summary += PlanChangeLine(
                    "${after.size}. ${old.exercise}",
                    sets = if (old.sets != sets) "${old.sets} → $sets" else null,
                    warmups = if (old.warmups != warmups) "${old.warmups} → $warmups" else null,
                )
            }
        }
    }
    if (after.isEmpty() || after == original.values.toList()) return null
    return PlanChange(plan, programId, name, original.values.toList(), after, summary)
}
