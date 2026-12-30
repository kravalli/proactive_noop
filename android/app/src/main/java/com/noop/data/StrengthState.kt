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

internal fun addAlternative(name: String, alternatives: List<String>, candidate: String): List<String> {
    val choice = candidate.trim()
    if (choice.isEmpty() || choice.equals(name.trim(), ignoreCase = true) ||
        alternatives.any { it.trim().equals(choice, ignoreCase = true) }
    ) return alternatives
    return alternatives + choice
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
    // Pending inputs in inactive choices are snapshots, not additional sets.
    val inactive: List<StrengthPage> = emptyList(),
    val performed: List<String> = emptyList(),
) {
    val restDuration: Int get() = rest ?: defaultRest
    val complete: Boolean get() = allRows.isNotEmpty() && rows.all { it.done }
    val allRows: List<StrengthRow> get() = inactive.flatMap { it.rows.filter(StrengthRow::done) } + rows
    val originalName: String get() = planned.ifBlank { name }

    fun switchTo(choice: StrengthPage): StrengthPage {
        if (choice.id == id) return this
        val pending = rows.filterNot { it.done }
        val saved = inactive.firstOrNull { it.id == choice.id } ?: choice
        val inputs = saved.rows.associateBy { it.id }
        var workingIndex = 0
        val remaining = pending.map { row ->
            val weight = if (row.warmup) "" else choice.rows.getOrNull(workingIndex++)?.load.orEmpty()
            inputs[row.id] ?: row.copy(load = weight, reps = "")
        }
        val prior = copy(inactive = emptyList(), performed = emptyList())
        val others = inactive.filterNot { it.id == choice.id } + prior
        val retainedIds = allRows.map { it.id }.toSet()
        return saved.copy(
            rows = saved.rows.filter { it.done } + remaining,
            sourceId = sourceId,
            planned = if (saved.name == originalName) "" else originalName,
            alternatives = if (planned.isNotBlank() && name !in alternatives) alternatives + name else alternatives,
            inactive = others.map { other ->
                other.copy(rows = other.rows.filter { it.done || it.id in retainedIds })
            },
            performed = (performed + rows.filter { it.done }.map { it.id }).distinct(),
        )
    }

    // Expand the single workout position into history entries in performed order.
    fun recordingPages(): List<StrengthPage> {
        if (inactive.isEmpty()) return listOf(this)
        val choices = inactive + copy(inactive = emptyList(), performed = emptyList())
        val byId = choices.flatMap { choice ->
            choice.rows.filter { it.done }.map { it.id to (choice to it) }
        }.toMap()
        val result = mutableListOf<StrengthPage>()
        for (rowId in (performed + byId.keys).distinct()) {
            val (choice, row) = byId[rowId] ?: continue
            val last = result.lastOrNull()
            if (last?.id == choice.id) {
                result[result.lastIndex] = last.copy(rows = last.rows + row)
            } else {
                result += choice.copy(rows = listOf(row))
            }
        }
        val pending = rows.filterNot { it.done }
        if (pending.isNotEmpty()) result += choices.last().copy(rows = pending)
        return result
    }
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
        return if (removed.allRows.any { it.id == restOwner }) {
            changed.copy(restUntil = 0, restOwner = "")
        } else changed
    }

    fun resumeRest(pausedAt: Long, resumedAt: Long): StrengthState {
        if (restUntil == 0L || resumedAt <= pausedAt) return this
        return copy(restUntil = restUntil + (resumedAt - pausedAt))
    }

    fun restSeconds(now: Long): Long? {
        if (restUntil == 0L) return null
        val difference = restUntil - now
        return if (difference > 0) (difference + 999) / 1000 else difference / 1000
    }

    fun adjustRest(seconds: Int): StrengthState =
        if (restUntil == 0L) this else copy(restUntil = restUntil + seconds * 1000L)

    fun recordingPages() = pages.flatMap { it.recordingPages() }

    fun actuals() = recordingPages().flatMapIndexed { index, page ->
        page.rows.filter { it.done }.map { checkNotNull(it.actual(index, factor)) }
    }

    fun edit(pageId: String, rowId: String, now: Long = System.currentTimeMillis(), change: (StrengthRow) -> StrengthRow): StrengthState {
        val page = pages.first { it.id == pageId }
        val row = page.rows.first { it.id == rowId }
        val updated = change(row)
        val changed = copy(pages = pages.map {
            if (it.id != pageId) it else it.copy(
                rows = it.rows.map { r -> if (r.id == rowId) updated else r },
                performed = when {
                    it.inactive.isEmpty() && it.alternatives.isEmpty() -> it.performed
                    !row.done && updated.done -> it.performed + rowId
                    !updated.done -> it.performed - rowId
                    else -> it.performed
                },
            )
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
        .put("pages", JSONArray(pages.map { encodePage(it) }))

    companion object {
        private fun encodePage(page: StrengthPage): JSONObject =
            JSONObject().put("id", page.id).put("name", page.name).put("rest", page.rest)
                .put("category", page.category).put("defaultRest", page.defaultRest)
                .put("previous", page.previous)
                .put("alternatives", JSONArray(page.alternatives)).put("planned", page.planned)
                .put("source", page.sourceId)
                .put("note", page.note).put("catalog", page.catalogId)
                .put("rows", JSONArray(page.rows.map { row ->
                    JSONObject().put("id", row.id).put("load", row.load).put("reps", row.reps)
                        .put("warmup", row.warmup).put("done", row.done)
                })).apply {
                    if (page.inactive.isNotEmpty()) put("inactive", JSONArray(page.inactive.map { encodePage(it) }))
                    if (page.performed.isNotEmpty()) put("performed", JSONArray(page.performed))
                }

        private fun decodePage(page: JSONObject): StrengthPage {
            val rows = page.getJSONArray("rows")
            val inactive = page.optJSONArray("inactive")
            val performed = page.optJSONArray("performed")
            return StrengthPage(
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
                inactive?.let { List(it.length()) { i -> decodePage(it.getJSONObject(i)) } }.orEmpty(),
                performed?.let { List(it.length()) { i -> it.getString(i) } }.orEmpty(),
            )
        }

        fun decode(json: JSONObject): StrengthState {
            val pages = json.getJSONArray("pages")
            return StrengthState(
                List(pages.length()) { i -> decodePage(pages.getJSONObject(i)) },
                json.getDouble("factor"), json.getInt("selected"), json.getLong("until"),
                json.getString("owner"), json.optString("note"),
            )
        }
    }
}
