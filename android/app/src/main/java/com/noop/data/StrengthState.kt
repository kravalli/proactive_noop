package com.noop.data

import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

internal data class StrengthRow(
    val id: String = UUID.randomUUID().toString(),
    val load: String = "",
    val reps: String = "",
    val warmup: Boolean = false,
    val done: Boolean = false,
) {
    fun actual(index: Int, factor: Double): LiftPlanStore.Actual? {
        val count = reps.toIntOrNull()?.takeIf { it > 0 } ?: return null
        val kg = if (load.isBlank()) null else {
            load.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 } ?: return null
        }
        return LiftPlanStore.Actual(index, count, kg?.div(factor))
    }
}

internal data class StrengthPage(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val rows: List<StrengthRow>,
    val rest: Int? = null,
    val note: String = "",
    val catalogId: String? = null,
    val previous: String = "",
    val alternatives: List<String> = emptyList(),
    val planned: String = "",
    val category: String = "",
    val defaultRest: Int = 90,
    val sourceId: String = id,
) {
    val restDuration: Int get() = rest ?: defaultRest
    val complete: Boolean get() = rows.isNotEmpty() && rows.all { it.done }
}

internal data class StrengthState(
    val pages: List<StrengthPage>,
    val factor: Double,
    val selected: Int = 0,
    val restUntil: Long = 0,
    val restOwner: String = "",
    val note: String = "",
) {
    val complete: Boolean get() = pages.isNotEmpty() && pages.all { it.complete }

    fun moveExercise(id: String, destination: Int): StrengthState {
        val source = pages.indexOfFirst { it.id == id }
        if (source < 0 || destination !in pages.indices || source == destination) return this
        val reordered = pages.toMutableList()
        val moving = reordered.removeAt(source)
        reordered.add(destination, moving)
        return copy(pages = reordered, selected = reordered.indexOf(pages[selected]))
    }

    fun removeExercise(id: String): StrengthState {
        val index = pages.indexOfFirst { it.id == id }
        if (index < 0) return this
        val remaining = pages.toMutableList()
        val removed = remaining.removeAt(index)
        val next = if (index < selected) selected - 1 else selected
        val changed = copy(pages = remaining, selected = next.coerceIn(0, remaining.lastIndex.coerceAtLeast(0)))
        return if (removed.rows.any { it.id == restOwner }) {
            changed.copy(restUntil = 0, restOwner = "")
        } else changed
    }

    fun restSeconds(now: Long): Long? {
        if (restUntil == 0L) return null
        val difference = restUntil - now
        return if (difference > 0) (difference + 999) / 1000 else difference / 1000
    }

    fun adjustRest(seconds: Int): StrengthState =
        if (restUntil == 0L) this else copy(restUntil = restUntil + seconds * 1000L)

    fun actuals() = pages.flatMapIndexed { index, page ->
        page.rows.filter { it.done }.map { checkNotNull(it.actual(index, factor)) }
    }

    fun edit(pageId: String, rowId: String, now: Long = System.currentTimeMillis(), change: (StrengthRow) -> StrengthRow): StrengthState {
        val page = pages.first { it.id == pageId }
        val row = page.rows.first { it.id == rowId }
        val updated = change(row)
        val changed = copy(pages = pages.map {
            if (it.id != pageId) it else it.copy(rows = it.rows.map { r -> if (r.id == rowId) updated else r })
        })
        return when {
            !row.done && updated.done && page.restDuration == 0 ->
                changed.copy(restUntil = 0, restOwner = "")
            !row.done && updated.done -> changed.copy(
                restUntil = now + page.restDuration * 1000L,
                restOwner = rowId,
            )
            else -> changed
        }
    }

    fun encode(): JSONObject = JSONObject()
        .put("factor", factor).put("selected", selected).put("until", restUntil)
        .put("owner", restOwner).put("note", note)
        .put("pages", JSONArray(pages.map { page ->
            JSONObject().put("id", page.id).put("name", page.name).put("rest", page.rest)
                .put("category", page.category).put("defaultRest", page.defaultRest)
                .put("previous", page.previous)
                .put("alternatives", JSONArray(page.alternatives)).put("planned", page.planned)
                .put("source", page.sourceId)
                .put("note", page.note).put("catalog", page.catalogId)
                .put("rows", JSONArray(page.rows.map { row ->
                    JSONObject().put("id", row.id).put("load", row.load).put("reps", row.reps)
                        .put("warmup", row.warmup).put("done", row.done)
                }))
        }))

    companion object {
        fun decode(json: JSONObject): StrengthState {
            val pages = json.getJSONArray("pages")
            return StrengthState(
                List(pages.length()) { i ->
                    val page = pages.getJSONObject(i)
                    val rows = page.getJSONArray("rows")
                    StrengthPage(
                        page.getString("id"), page.getString("name"),
                        List(rows.length()) { j ->
                            val row = rows.getJSONObject(j)
                            StrengthRow(row.getString("id"), row.getString("load"), row.getString("reps"),
                                row.getBoolean("warmup"), row.getBoolean("done"))
                        },
                        if (page.isNull("rest")) null else page.getInt("rest"),
                        page.optString("note"), page.optString("catalog").ifEmpty { null },
                        page.optString("previous"),
                        page.optJSONArray("alternatives")?.let { values ->
                            List(values.length()) { values.getString(it) }
                        }.orEmpty(), page.optString("planned"),
                        page.optString("category"), page.optInt("defaultRest", 90),
                        page.optString("source", page.getString("id")),
                    )
                },
                json.getDouble("factor"), json.getInt("selected"), json.getLong("until"),
                json.getString("owner"), json.optString("note"),
            )
        }
    }
}
