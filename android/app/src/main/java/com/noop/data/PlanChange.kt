package com.noop.data

import com.noop.data.LiftPlanStore.Target

internal data class PlanChange(
    val planId: String,
    val programId: String,
    val name: String,
    val before: List<Target>,
    val after: List<Target>,
    val summary: List<String>,
)

internal fun LiftPlanStore.Draft.planChange(): PlanChange? {
    val plan = planId ?: return null
    if (original.isEmpty() || programId.isBlank()) return null
    val pages = strength?.pages.orEmpty().groupBy { it.sourceId }
    val after = mutableListOf<Target>()
    val summary = mutableListOf<String>()
    val retained = pages.keys.filter { it in original }
    if (retained != original.keys.filter { it in pages }) {
        val positions = original.keys.withIndex().associate { it.value to it.index + 1 }
        summary += "Order: " + retained.joinToString(" → ") { id ->
            "${positions.getValue(id)}. ${original.getValue(id).exercise}"
        }
    }
    for ((index, entry) in original.entries.withIndex()) {
        if (entry.key !in pages) summary += "− ${index + 1}. ${entry.value.exercise}"
    }
    for ((id, parts) in pages) {
        val page = parts.first()
        val rows = parts.flatMap { it.rows }
        val warmups = rows.count { it.warmup }
        val sets = rows.size - warmups
        if (sets == 0 || warmups > 100) return null
        val old = original[id]
        if (old == null) {
            val target = added[id] ?: if (page.planned.isBlank()) {
                Target(page.name, sets, null, null, null, page.rest, page.catalogId, warmups, page.alternatives)
            } else continue
            after += target.copy(sets = sets, warmups = warmups)
            summary += "+ ${after.size}. ${target.exercise} · $sets sets, $warmups warm-ups"
        } else {
            after += old.copy(sets = sets, warmups = warmups)
            if (old.sets != sets || old.warmups != warmups) {
                val counts = buildList {
                    if (old.sets != sets) add("${old.sets} → $sets sets")
                    if (old.warmups != warmups) add("${old.warmups} → $warmups warm-ups")
                }
                summary += "${after.size}. ${old.exercise} · " + counts.joinToString(", ")
            }
        }
    }
    if (after.isEmpty() || after == original.values.toList()) return null
    return PlanChange(plan, programId, name, original.values.toList(), after, summary)
}
