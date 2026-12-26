package com.noop.data

import android.content.SharedPreferences
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.withTransaction
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

@Dao
interface LiftPlanDao {
    @Query("SELECT * FROM liftPlan WHERE deviceId = :owner ORDER BY updatedAt DESC, id")
    fun plans(owner: String): Flow<List<LiftPlanRow>>

    @Query("SELECT * FROM liftPlan WHERE id = :id AND deviceId = :owner")
    suspend fun plan(id: String, owner: String): LiftPlanRow?

    @Query(
        """
        SELECT p.* FROM liftProgram p JOIN liftPlanWorkout m ON m.programId = p.id
        WHERE m.planId = :planId AND p.deviceId = :owner ORDER BY m.ord
        """
    )
    fun templates(planId: String, owner: String): Flow<List<LiftProgramRow>>

    @Query("SELECT * FROM liftProgramItem WHERE programId = :id ORDER BY ord")
    suspend fun targets(id: String): List<LiftProgramItemRow>

    @Query("SELECT * FROM liftPlanWorkout WHERE planId = :id ORDER BY ord")
    suspend fun memberships(id: String): List<LiftPlanWorkoutRow>

    @Query("SELECT * FROM liftProgram WHERE id = :id AND deviceId = :owner")
    suspend fun program(id: String, owner: String): LiftProgramRow?

    @Query("SELECT name FROM liftExercise UNION SELECT exercise AS name FROM liftSet ORDER BY name COLLATE NOCASE")
    suspend fun exerciseNames(): List<String>

    @Upsert
    suspend fun putPlan(row: LiftPlanRow)

    @Upsert
    suspend fun putProgram(row: LiftProgramRow)

    @Insert
    suspend fun putMemberships(rows: List<LiftPlanWorkoutRow>)

    @Insert
    suspend fun putTargets(rows: List<LiftProgramItemRow>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun rememberExercises(rows: List<LiftExerciseRow>)

    @Query("DELETE FROM liftPlan WHERE id = :id AND deviceId = :owner")
    suspend fun deletePlan(id: String, owner: String)

    @Query("DELETE FROM liftPlanWorkout WHERE planId = :id")
    suspend fun clearMemberships(id: String)

    @Query("DELETE FROM liftProgramItem WHERE programId = :id")
    suspend fun clearTargets(id: String)

    @Query("SELECT * FROM liftSession WHERE deviceId = :owner AND endTs IS NOT NULL ORDER BY startTs DESC, id")
    fun completed(owner: String): Flow<List<LiftSessionRow>>

    @Query("""
        SELECT s.* FROM liftSession s JOIN liftSet t ON s.id = t.sessionId
        WHERE s.deviceId IN ('local-strength', 'alpha-progression') AND s.endTs IS NOT NULL
            AND t.exercise = :name AND s.startTs < :before
        GROUP BY s.id ORDER BY s.startTs DESC, s.id
    """)
    suspend fun exerciseHistory(name: String, before: Long): List<LiftSessionRow>

    @Query("SELECT * FROM liftSession WHERE id = :id")
    suspend fun session(id: String): LiftSessionRow?

    @Query("SELECT EXISTS(SELECT 1 FROM liftSession WHERE deviceId = :owner AND startTs = :start)")
    suspend fun hasStart(owner: String, start: Long): Boolean

    @Query("SELECT * FROM liftSet WHERE sessionId = :id AND deviceId = :owner ORDER BY ord")
    suspend fun actualSets(id: String, owner: String): List<LiftSetEntity>

    @Query("UPDATE liftSet SET reps = :reps, weightKg = :kg WHERE id = :id AND deviceId = :owner")
    suspend fun editActual(id: String, owner: String, reps: Int, kg: Double?): Int
}

internal class LiftPlanStore(
    private val db: WhoopDatabase,
    private val prefs: SharedPreferences,
    private val now: () -> Long = { Instant.now().epochSecond },
) {
    private val dao = db.liftPlanDao()
    private val sessions = db.liftWorkoutImportDao()

    data class Target(val exercise: String, val sets: Int, val low: Int?, val high: Int?, val kg: Double?, val rest: Int?,
        val catalogId: String? = null, val warmups: Int = 0, val alternatives: List<String> = emptyList(),
    ) {
        fun details() = JSONObject().put("catalog", catalogId).put("warmups", warmups)
            .put("alternatives", JSONArray(alternatives))
        init {
            require(exercise.isNotBlank() && sets > 0)
            require(low == null || low > 0)
            require(high == null || (low != null && high >= low))
            require(kg == null || kg.isFinite() && kg >= 0)
            require(rest == null || rest >= 0)
            require(warmups in 0..100)
        }
    }

    data class Actual(val exercise: Int, val reps: Int, val kg: Double?) {
        init {
            require(exercise >= 0 && reps > 0)
            require(kg == null || kg.isFinite() && kg >= 0)
        }
    }

    data class Draft(
        val id: String,
        val programId: String,
        val name: String,
        val started: Long,
        val targets: List<Target>,
        val actual: List<Actual>,
        val strength: StrengthState? = null,
    )

    fun plans() = dao.plans(OWNER)
    fun templates(planId: String) = dao.templates(planId, OWNER)
    fun completed() = dao.completed(OWNER)
    suspend fun exerciseNames() = dao.exerciseNames()
    data class Performance(val session: LiftSessionRow, val sets: List<LiftSetEntity>)

    private fun identity(name: String, catalogId: String?) = catalogId?.let { "catalog:$it" } ?: "local:$name"

    fun cue(name: String, catalogId: String?): String =
        prefs.getString("cue:${identity(name, catalogId)}", "").orEmpty()

    fun pinCue(name: String, catalogId: String?, value: String) {
        prefs.edit().putString("cue:${identity(name, catalogId)}", value).apply()
    }

    fun linkedNames(name: String, catalogId: String?): Set<String> =
        prefs.getStringSet("aliases:${identity(name, catalogId)}", emptySet()).orEmpty().toSet()

    fun linkName(name: String, catalogId: String?, alias: String) {
        val key = "aliases:${identity(name, catalogId)}"
        prefs.edit().putStringSet(key, linkedNames(name, catalogId) + alias).apply()
    }

    suspend fun history(name: String, catalogId: String?, before: Long): List<Performance> {
        val aliases = linkedNames(name, catalogId)
        val candidates = (aliases + name).flatMap { dao.exerciseHistory(it, before) }
            .distinctBy { it.id }.sortedWith(compareByDescending<LiftSessionRow> { it.startTs }.thenBy { it.id })
        return candidates.mapNotNull { session ->
            val matching = sessions.sets(session.id).filter {
                val id = it.strengthDetails?.let(::JSONObject)?.optString("catalog").orEmpty()
                (it.exercise == name && id == catalogId.orEmpty()) || (it.exercise in aliases && id.isEmpty())
            }
            if (matching.isEmpty()) null else Performance(session, matching)
        }
    }

    suspend fun fullSession(id: String) = sessions.sets(id)

    suspend fun actualSets(sessionId: String) = dao.actualSets(sessionId, OWNER)
    suspend fun targets(programId: String): List<Target> = dao.targets(programId).map {
        val details = it.strengthDetails?.let(::JSONObject)
        val alternatives = details?.optJSONArray("alternatives")
        Target(it.exercise, it.targetSets ?: 1, it.targetRepsLow, it.targetRepsHigh,
            it.targetWeightKg, it.restSec, details?.optString("catalog")?.ifBlank { null },
            details?.optInt("warmups") ?: 0,
            List(alternatives?.length() ?: 0) { index -> checkNotNull(alternatives).getString(index) })
    }

    suspend fun savePlan(id: String?, name: String): String = db.withTransaction {
        val title = name.trim().also { require(it.isNotBlank()) }
        val stamp = now()
        val previous = id?.let { checkNotNull(dao.plan(it, OWNER)) }
        val row = previous?.copy(name = title, updatedAt = stamp)
            ?: LiftPlanRow(newId(), OWNER, title, stamp, stamp)
        dao.putPlan(row)
        row.id
    }

    suspend fun deletePlan(id: String) = dao.deletePlan(id, OWNER)

    suspend fun saveTemplate(planId: String, programId: String?, name: String, targets: List<Target>) =
        db.withTransaction {
            val plan = checkNotNull(dao.plan(planId, OWNER))
            val title = name.trim().also { require(it.isNotBlank() && targets.isNotEmpty()) }
            val memberships = dao.memberships(planId)
            val stamp = now()
            val program = if (programId == null) {
                LiftProgramRow(newId(), OWNER, title, createdAt = stamp, updatedAt = stamp)
            } else {
                check(memberships.any { it.programId == programId })
                checkNotNull(dao.program(programId, OWNER)).copy(name = title, updatedAt = stamp)
            }
            dao.putProgram(program)
            dao.clearTargets(program.id)
            dao.putTargets(targets.mapIndexed { index, target ->
                LiftProgramItemRow(
                    newId(), OWNER, program.id, index, target.exercise.trim(), target.sets,
                    target.low, target.high, targetWeightKg = target.kg, restSec = target.rest, strengthDetails = target.details().toString(),
                )
            })
            dao.rememberExercises(targets.map { it.exercise.trim() }.distinct().map {
                LiftExerciseRow(newId(), OWNER, it, createdAt = stamp)
            })
            if (programId == null) {
                dao.putMemberships(listOf(LiftPlanWorkoutRow(planId, memberships.size, program.id)))
            }
            dao.putPlan(plan.copy(updatedAt = stamp))
        }

    suspend fun moveTemplate(planId: String, programId: String, step: Int) = db.withTransaction {
        require(step == -1 || step == 1)
        val ids = dao.memberships(planId).map { it.programId }.toMutableList()
        val from = ids.indexOf(programId)
        if (from >= 0 && from + step in ids.indices) {
            ids.add(from + step, ids.removeAt(from))
            replaceMemberships(planId, ids)
        }
    }

    suspend fun removeTemplate(planId: String, programId: String) = db.withTransaction {
        replaceMemberships(planId, dao.memberships(planId).map { it.programId }.filterNot { it == programId })
    }

    private suspend fun replaceMemberships(planId: String, ids: List<String>) {
        val plan = checkNotNull(dao.plan(planId, OWNER))
        dao.clearMemberships(planId)
        dao.putMemberships(ids.mapIndexed { index, id -> LiftPlanWorkoutRow(planId, index, id) })
        dao.putPlan(plan.copy(updatedAt = now()))
    }

    suspend fun activeDraft(): Draft? = withDraftLock { openDraft() }

    suspend fun startFreehand(): Draft = withDraftLock {
        check(openDraft() == null)
        Draft(newId(), "", "", now(), emptyList(), emptyList()).also(::writeDraft)
    }

    suspend fun start(planId: String, programId: String): Draft = withDraftLock {
        check(openDraft() == null)
        val draft = db.withTransaction {
            check(dao.plan(planId, OWNER) != null && dao.memberships(planId).any { it.programId == programId })
            val program = checkNotNull(dao.program(programId, OWNER))
            val pending = targets(programId)
            val stamp = now()
            check(pending.isNotEmpty() && !dao.hasStart(OWNER, stamp))
            Draft(newId(), programId, program.name, stamp, pending, emptyList())
        }
        writeDraft(draft)
        draft
    }

    suspend fun saveStrength(id: String, state: StrengthState): Draft = withDraftLock {
        val draft = checkNotNull(openDraft())
        check(draft.id == id)
        val targets = state.pages.mapIndexed { index, page ->
            val previous = draft.targets.getOrNull(index)?.takeIf { it.exercise == page.name }
            previous ?: Target(page.name, page.rows.size.coerceAtLeast(1), null, null, null, page.rest)
        }
        draft.copy(strength = state, targets = targets, actual = state.actuals()).also(::writeDraft)
    }

    suspend fun log(draftId: String, actual: Actual): Draft = withDraftLock {
        val draft = checkNotNull(openDraft()).also { check(it.id == draftId && actual.exercise in it.targets.indices) }
        val updated = draft.copy(actual = draft.actual + actual)
        writeDraft(updated)
        updated
    }

    suspend fun discard(draftId: String) = withDraftLock {
        val draft = checkNotNull(openDraft())
        check(draft.id == draftId)
        writeDraft(null)
    }

    suspend fun finish(draftId: String, workout: WorkoutRow? = null): LiftSessionRow = withDraftLock {
        val existing = dao.session(draftId)
        if (existing != null) {
            check(existing.deviceId == OWNER && existing.endTs != null)
            if (readDraft()?.id == draftId) writeDraft(null)
            existing
        } else {
            val draft = checkNotNull(readDraft()).also { check(it.id == draftId && it.actual.isNotEmpty()) }
            val completed = draft.strength?.pages?.flatMap { page -> page.rows.filter { it.done } }
            val row = LiftSessionRow(
                note = draft.strength?.note?.ifBlank { null },
                strengthDetails = draft.strength?.let { state ->
                    state.copy(pages = state.pages.map { page ->
                        page.copy(rows = page.rows.filter { it.done })
                    }.filter { it.rows.isNotEmpty() }, selected = 0, restUntil = 0, restOwner = "").encode().toString()
                },
                id = draft.id, deviceId = OWNER, startTs = draft.started,
                endTs = now().coerceAtLeast(draft.started), sport = "Strength",
                programId = draft.programId.ifEmpty { null }, programName = draft.name.ifEmpty { null },
                workoutDeviceId = workout?.deviceId, workoutStartTs = workout?.startTs,
                workoutSport = workout?.sport,
            )
            db.withTransaction {
                if (workout != null) db.whoopDao().upsertWorkouts(listOf(workout))
                sessions.insertSessions(listOf(row))
                val counts = mutableMapOf<Int, Int>()
                sessions.insertSets(draft.actual.mapIndexed { ordinal, actual ->
                    val count = counts.getOrDefault(actual.exercise, 0) + 1
                    counts[actual.exercise] = count
                    LiftSetEntity(
                        id = "${draft.id}:$ordinal", deviceId = OWNER, sessionId = draft.id, ord = ordinal,
                        exercise = draft.targets[actual.exercise].exercise, setIndex = count,
                        weightKg = actual.kg, reps = actual.reps,
                        isWarmup = completed?.get(ordinal)?.warmup ?: false,
                        note = draft.strength?.pages?.get(actual.exercise)?.note?.ifBlank { null },
                        strengthDetails = draft.strength?.pages?.get(actual.exercise)?.let { page ->
                            JSONObject().put("catalog", page.catalogId).put("page", page.id).toString()
                        },
                    )
                })
            }
            writeDraft(null)
            row
        }
    }

    suspend fun editActual(id: String, reps: Int, kg: Double?) {
        val actual = Actual(0, reps, kg)
        check(dao.editActual(id, OWNER, actual.reps, actual.kg) == 1)
    }

    private suspend fun openDraft(): Draft? {
        val draft = readDraft() ?: return null
        if (dao.session(draft.id) == null) return draft
        writeDraft(null)
        return null
    }

    private suspend fun <T> withDraftLock(block: suspend () -> T): T =
        withContext(Dispatchers.IO) { draftLock.withLock { block() } }

    private fun readDraft(): Draft? = prefs.getString(DRAFT, null)?.let(LiftPlanDraftCodec::decode)

    private fun writeDraft(draft: Draft?) {
        val editor = prefs.edit()
        if (draft == null) editor.remove(DRAFT) else editor.putString(DRAFT, LiftPlanDraftCodec.encode(draft))
        check(editor.commit())
    }

    private companion object {
        const val OWNER = "local-strength"
        const val DRAFT = "active"
        val draftLock = Mutex()
        fun newId() = UUID.randomUUID().toString()
    }
}

private object LiftPlanDraftCodec {
    fun encode(draft: LiftPlanStore.Draft): String = JSONObject()
        .put("strength", draft.strength?.encode())
        .put("version", 1)
        .put("id", draft.id)
        .put("program", draft.programId)
        .put("name", draft.name)
        .put("started", draft.started)
        .put("targets", JSONArray(draft.targets.map {
            JSONObject().put("exercise", it.exercise).put("sets", it.sets)
                .put("details", it.details())
                .put("low", it.low).put("high", it.high).put("kg", it.kg).put("rest", it.rest)
        }))
        .put("actual", JSONArray(draft.actual.map {
            JSONObject().put("exercise", it.exercise).put("reps", it.reps).put("kg", it.kg)
        }))
        .toString()

    fun decode(encoded: String): LiftPlanStore.Draft {
        val record = JSONObject(encoded)
        require(record.getInt("version") == 1)
        val targets = record.getJSONArray("targets")
        val actual = record.getJSONArray("actual")
        return LiftPlanStore.Draft(
            record.getString("id"), record.getString("program"), record.getString("name"), record.getLong("started"),
            List(targets.length()) { index ->
                val row = targets.getJSONObject(index)
                val details = row.optJSONObject("details")
                val alternatives = details?.optJSONArray("alternatives")
                LiftPlanStore.Target(
                    row.getString("exercise"), row.getInt("sets"),
                    if (row.isNull("low")) null else row.getInt("low"),
                    if (row.isNull("high")) null else row.getInt("high"),
                    if (row.isNull("kg")) null else row.getDouble("kg"),
                    if (row.isNull("rest")) null else row.getInt("rest"),
                    details?.optString("catalog")?.ifBlank { null }, details?.optInt("warmups") ?: 0,
                    List(alternatives?.length() ?: 0) { checkNotNull(alternatives).getString(it) },
                )
            },
            List(actual.length()) { index ->
                val row = actual.getJSONObject(index)
                LiftPlanStore.Actual(row.getInt("exercise"), row.getInt("reps"),
                    if (row.isNull("kg")) null else row.getDouble("kg"))
            },
            record.optJSONObject("strength")?.let(StrengthState::decode),
        )
    }
}
