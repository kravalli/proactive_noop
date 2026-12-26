package com.noop.data

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class LiftPlanStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val press = LiftPlanStore.Target("Press", 3, 8, 10, 20.0, 90)
    private val row = LiftPlanStore.Target("Custom row", 2, 6, 6, null, null)

    @Test
    fun exerciseCompletionAndOvertimeFollowTheSavedRowsAndDeadline() {
        val warmup = StrengthRow(warmup = true, reps = "10", done = true)
        val working = StrengthRow(reps = "8")
        val page = StrengthPage(name = "Press", rows = listOf(warmup, working))
        val state = StrengthState(listOf(page), 1.0, restUntil = 90_000, restOwner = warmup.id)
        assertTrue(!page.complete && !page.copy(rows = emptyList()).complete)
        val completed = state.edit(page.id, working.id) { it.copy(done = true) }
        assertTrue(completed.pages.single().complete)
        assertTrue(completed.complete)
        assertTrue(!completed.copy(pages = emptyList()).complete)
        val next = StrengthPage(name = "Row", rows = listOf(StrengthRow(reps = "12")))
        val twoExercises = completed.copy(pages = listOf(completed.pages.single(), next))
        assertTrue(!twoExercises.complete)
        val lastChecked = twoExercises.edit(next.id, next.rows.single().id) { it.copy(done = true) }
        assertTrue(lastChecked.complete)
        assertTrue(!lastChecked.edit(page.id, warmup.id) { it.copy(done = false) }.complete)
        assertTrue(!completed.edit(page.id, working.id) { it.copy(done = false) }.pages.single().complete)
        val finished = completed.pages.single()
        assertTrue(!finished.copy(rows = finished.rows + StrengthRow()).complete)
        val restored = StrengthState.decode(state.encode())
        assertEquals(1L, restored.restSeconds(89_999))
        assertEquals(0L, restored.restSeconds(90_000))
        assertEquals(-1L, restored.restSeconds(91_000))
        assertEquals(-2L, restored.restSeconds(92_000))
        assertEquals(13L, restored.adjustRest(15).restSeconds(92_000))
        assertEquals(-17L, restored.adjustRest(-15).restSeconds(92_000))
        assertNull(restored.edit(page.id, warmup.id) { it.copy(done = false) }.restSeconds(92_000))
    }

    @Test
    fun planNamesTemplatePositionsAndExerciseTargetsPersist() = runBlocking {
        val name = "lift-plan-persistence-test.db"
        context.deleteDatabase(name)
        try {
            var id = ""
            val prefs = context.getSharedPreferences("$name-draft", 0)
            open(name).let { db ->
                try {
                    val store = LiftPlanStore(db, prefs)
                    id = store.savePlan(null, "Strength")
                    store.saveTemplate(id, null, "Upper A", listOf(press, row))
                    store.saveTemplate(id, null, "Upper B", listOf(row.copy(low = null, high = null)))
                    val templates = store.templates(id).first()
                    store.moveTemplate(id, templates[1].id, -1)
                    store.saveTemplate(id, templates[0].id, "Upper A", listOf(row, press))
                    store.savePlan(id, "New strength")
                } finally {
                    db.close()
                }
            }
            open(name).let { db ->
                try {
                    val store = LiftPlanStore(db, prefs)
                    assertEquals("New strength", store.plans().first().single().name)
                    val templates = store.templates(id).first()
                    assertEquals(listOf("Upper B", "Upper A"), templates.map { it.name })
                    assertEquals(listOf(row.copy(low = null, high = null)), store.targets(templates[0].id))
                    assertEquals(listOf(row, press), store.targets(templates[1].id))
                    assertEquals(listOf("Custom row", "Press"), store.exerciseNames())
                    store.removeTemplate(id, templates[0].id)
                    assertEquals(listOf("Upper A"), store.templates(id).first().map { it.name })
                } finally {
                    db.close()
                }
            }
        } finally {
            context.deleteDatabase(name)
        }
        Unit
    }

    @Test
    fun draftAndSavedPerformanceStayIndependentOfTemplateChanges() = runBlocking {
        val name = "lift-plan-draft-test.db"
        context.deleteDatabase(name)
        val prefs = context.getSharedPreferences("$name-draft", 0)
        check(prefs.edit().clear().commit())
        var time = 600L
        var planId = ""
        var programId = ""
        var draftId = ""
        try {
            open(name).let { db ->
                try {
                    val store = LiftPlanStore(db, prefs) { time }
                    planId = store.savePlan(null, "Strength")
                    store.saveTemplate(planId, null, "Upper A", listOf(press, row))
                    programId = store.templates(planId).first().single().id
                    val draft = store.start(planId, programId)
                    draftId = draft.id
                    store.log(draftId, LiftPlanStore.Actual(0, 7, 17.5))
                    store.log(draftId, LiftPlanStore.Actual(1, 5, null))
                    store.saveTemplate(planId, programId, "Renamed", listOf(row, press))
                    assertTrue(store.completed().first().isEmpty())
                } finally {
                    db.close()
                }
            }
            open(name).let { db ->
                try {
                    val store = LiftPlanStore(db, prefs) { time }
                    val restored = checkNotNull(store.activeDraft())
                    assertEquals(draftId, restored.id)
                    assertEquals("Upper A", restored.name)
                    assertEquals(listOf(press, row), restored.targets)
                    assertEquals(listOf(row, press), store.targets(programId))
                    time += 90
                    val first = async { store.finish(draftId) }
                    val second = async { store.finish(draftId) }
                    assertEquals(first.await(), second.await())
                    assertNull(store.activeDraft())
                    val saved = store.completed().first().single()
                    assertNull(saved.workoutDeviceId)
                    assertEquals(0, db.whoopDao().workoutsCount("my-whoop", 0, Long.MAX_VALUE))
                    assertEquals("Upper A", saved.programName)
                    val sets = store.actualSets(saved.id)
                    assertEquals(listOf("Press", "Custom row"), sets.map { it.exercise })
                    assertEquals(listOf(7, 5), sets.map { it.reps })
                    assertEquals(listOf(17.5, null), sets.map { it.weightKg })
                    store.editActual(sets[0].id, 9, 18.0)
                    assertEquals(9, store.actualSets(saved.id).first().reps)
                    assertEquals(listOf(row, press), store.targets(programId))
                    val discarded = store.start(planId, programId)
                    assertNotEquals(draftId, discarded.id)
                    store.log(discarded.id, LiftPlanStore.Actual(0, 3, null))
                    store.discard(discarded.id)
                    store.deletePlan(planId)
                    assertTrue(store.plans().first().isEmpty())
                    assertTrue(store.templates(planId).first().isEmpty())
                    assertEquals(saved, store.completed().first().single())
                    assertEquals(2, store.actualSets(saved.id).size)
                } finally {
                    db.close()
                }
            }
            open(name).let { db ->
                try {
                    val store = LiftPlanStore(db, prefs) { time }
                    assertNull(store.activeDraft())
                    assertTrue(store.plans().first().isEmpty())
                    val saved = store.completed().first().single()
                    assertEquals(draftId, saved.id)
                    assertNull(saved.workoutDeviceId)
                    assertEquals(0, db.whoopDao().workoutsCount("my-whoop", 0, Long.MAX_VALUE))
                    assertEquals("Upper A", saved.programName)
                    assertEquals(listOf(9, 5), store.actualSets(saved.id).map { it.reps })
                } finally {
                    db.close()
                }
            }
        } finally {
            check(prefs.edit().clear().commit())
            context.deleteDatabase(name)
        }
        Unit
    }

    @Test
    fun liveDraftRecoversAndLinkedWorkoutCountsOnce() = runBlocking {
        val name = "strength-recovery.db"
        val prefs = context.getSharedPreferences("$name-draft", 0)
        val start = 1700000000L
        val workout = WorkoutRow("my-whoop", start, start + 120, "Strength", "manual")
        try {
            val draft = open(name).let { db ->
                try {
                    val store = LiftPlanStore(db, prefs) { start }
                    val initial = store.startFreehand()
                    val warm = StrengthRow(load = "0", reps = "8", warmup = true, done = true)
                    val page = StrengthPage(name = "Press", rows = listOf(warm, StrengthRow(load = "12.")))
                    val state = StrengthState(listOf(page), 1.0, restUntil = start * 1000 + 30000, restOwner = warm.id)
                    store.saveStrength(initial.id, state)
                } finally { db.close() }
            }
            open(name).let { db ->
                try {
                    val store = LiftPlanStore(db, prefs) { start + 120 }
                    assertEquals(draft, store.activeDraft())
                    val saved = store.finish(draft.id, workout)
                    assertEquals(saved, store.finish(draft.id, workout))
                    assertEquals(workout.deviceId, saved.workoutDeviceId)
                    assertEquals(workout.startTs, saved.workoutStartTs)
                    assertEquals(workout.sport, saved.workoutSport)
                    assertTrue(store.actualSets(saved.id).single().isWarmup)
                    assertTrue(store.history("Press", "catalog-press", start + 180).isEmpty())
                    store.linkName("Press", "catalog-press", "Press")
                    assertEquals(saved.id, store.history("Press", "catalog-press", start + 180).single().session.id)
                    store.pinCue("Press", "catalog-press", "Brace")
                    assertEquals("Brace", store.cue("Press", "catalog-press"))
                    assertEquals("", store.cue("Press", null))
                    assertNull(store.activeDraft())
                    val history = db.whoopDao().workouts(workout.deviceId, 0, Long.MAX_VALUE, 10)
                    val now = java.time.Instant.ofEpochSecond(start + 180)
                    val week = weekAt(now, java.time.ZoneId.of("UTC"))
                    val goal = TrackedWorkoutGoal(
                        WorkoutGoal(1, 0, "UTC"), listOf(WorkoutGoalTarget(1, 0, 1)),
                        listOf(WorkoutGoalInterval(1, 0, null)),
                    )
                    assertEquals(1, goal.progress(week, now, history).observed)
                } finally { db.close() }
            }
        } finally {
            prefs.edit().clear().commit()
            context.deleteDatabase(name)
        }
        Unit
    }

    private fun open(name: String): WhoopDatabase =
        Room.databaseBuilder(context, WhoopDatabase::class.java, name).build()
}
