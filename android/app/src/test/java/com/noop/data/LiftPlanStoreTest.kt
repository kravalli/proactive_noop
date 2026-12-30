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
        val undone = restored.adjustRest(15).edit(page.id, warmup.id) { it.copy(done = false) }
        assertEquals(13L, undone.restSeconds(92_000))
        assertEquals(-2L, undone.restSeconds(107_000))
        assertEquals(undone, StrengthState.decode(undone.encode()))
        val checked = undone.edit(page.id, warmup.id, now = 110_000) { it.copy(done = true) }
        assertEquals(200_000L, checked.restUntil)
        assertEquals(checked.restUntil, checked.edit(page.id, warmup.id) { it.copy(done = false) }.restUntil)
        assertEquals(lastChecked.restUntil, lastChecked.edit(page.id, warmup.id) { it.copy(done = false) }.restUntil)
        val off = undone.copy(pages = listOf(undone.pages.single().copy(rest = 0)))
        assertNull(off.edit(page.id, warmup.id) { it.copy(done = true) }.restSeconds(110_000))
    }

    @Test
    fun chooserKeepsOnePositionAndSavesPerformedSetsUnderTheirOwnExercise() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, WhoopDatabase::class.java).build()
        val prefs = context.getSharedPreferences("chooser-test", 0)
        try {
            val store = LiftPlanStore(db, prefs) { 200L }
            val draft = store.startFreehand()
            val a = StrengthPage(name = "Press", note = "A", alternatives = listOf("Fly", "Row"),
                rows = List(3) { StrengthRow(load = "25", reps = "8") })
            val b = StrengthPage(name = "Fly", catalogId = "fly", note = "B",
                rows = List(3) { StrengthRow(load = "15") })
            val c = StrengthPage(name = "Row", rows = List(3) { StrengthRow(load = "30") })
            var state = StrengthState(listOf(a), 1.0)
            fun switch(choice: StrengthPage) {
                state = state.copy(pages = listOf(state.pages.single().switchTo(choice)))
            }
            switch(b)
            state = state.edit(b.id, a.rows[1].id) { it.copy(load = "16.25", reps = "9") }
            switch(c)
            switch(a)
            assertEquals(a.rows, state.pages.single().rows)
            switch(b)
            assertEquals("16.25", state.pages.single().rows[1].load)
            state = state.edit(b.id, a.rows.first().id, 1000L) { it.copy(done = true, reps = "10") }
            switch(c)
            switch(a)
            assertEquals(a.rows.drop(1), state.pages.single().rows)
            assertEquals(3, state.pages.single().allRows.size)
            assertEquals(a.rows.first().id, state.restOwner)
            assertEquals(91000L, state.restUntil)
            store.saveStrength(draft.id, state)
            state = checkNotNull(store.activeDraft()?.strength)
            assertEquals("A", state.pages.single().note)
            state = state.edit(a.id, a.rows[1].id) { it.copy(done = true) }
            switch(b)
            assertEquals(2, state.pages.single().rows.size)
            assertEquals("B", state.pages.single().note)
            state = state.edit(b.id, a.rows[2].id) { it.copy(done = true, reps = "7") }
            assertTrue(state.complete)
            store.saveStrength(draft.id, state)
            store.finish(draft.id)
            val sets = store.fullSession(draft.id)
            assertEquals(listOf("Fly", "Press", "Fly"), sets.map { it.exercise })
            assertEquals(listOf(1, 1, 2), sets.map { it.setIndex })
            assertEquals(listOf(10, 8, 7), sets.map { it.reps })
            assertEquals(listOf("B", "A", "B"), sets.map { it.note })
            assertEquals(2, store.history("Fly", "fly", 300L).single().sets.size)
            assertTrue(store.history("Fly", null, 300L).isEmpty())
        } finally {
            db.close()
            prefs.edit().clear().commit()
        }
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

    @Test
    fun duplicateExercisesKeepIdentityAcrossMovesRemovalAndReopen() = runBlocking<Unit> {
        val name = "strength-order.db"
        suspend fun <T> reopen(block: suspend (WhoopDatabase) -> T): T {
            val db = open(name)
            return try { block(db) } finally { db.close() }
        }
        val prefs = context.getSharedPreferences("$name-draft", 0)
        val first = StrengthPage(name = "Press", note = "First", rows = listOf(StrengthRow(reps = "5", done = true)))
        val second = first.copy(
            id = "second", note = "Second", planned = "Incline", alternatives = listOf("Fly"),
            rows = listOf(StrengthRow(reps = "9", done = true), StrengthRow()),
        )
        val removed = first.copy(id = "removed", rows = listOf(StrengthRow(reps = "3", done = true)))
        val initial = StrengthState(listOf(first, second, removed), 1.0, 1, 90000, first.rows.single().id)
        val moved = initial.moveExercise(second.id, 0).moveExercise(first.id, 2).moveExercise(removed.id, 0)
        assertEquals(initial.copy(pages = listOf(removed, second, first)), moved)
        val final = moved.removeExercise(removed.id)
        assertEquals(initial.copy(pages = listOf(second, first), selected = 0), final)
        assertTrue(final.pages.last().complete)
        assertTrue(!final.pages.first().complete)
        val single = final.removeExercise(first.id)
        assertEquals("", single.restOwner)
        assertEquals(0L, single.restUntil)
        assertEquals(single.copy(pages = emptyList()), single.removeExercise(second.id))
        assertEquals(first, final.removeExercise(second.id).pages.single())
        try {
            val id = reopen { db ->
                val store = LiftPlanStore(db, prefs) { 100L }
                val plan = store.savePlan(null, "Strength")
                val targets = listOf(press, press.copy(kg = 40.0), press.copy(kg = 60.0))
                store.saveTemplate(plan, null, "Upper", targets)
                val program = store.templates(plan).first().single().id
                val draft = store.start(plan, program)
                store.saveStrength(draft.id, initial)
                store.saveStrength(draft.id, moved)
                store.saveStrength(draft.id, final)
                assertEquals(targets, store.targets(program))
                draft.id
            }
            reopen { db ->
                val store = LiftPlanStore(db, prefs) { 200L }
                val draft = checkNotNull(store.activeDraft())
                assertEquals(final, draft.strength)
                assertEquals(listOf(40.0, 20.0), draft.targets.map { it.kg })
                store.finish(id)
            }
            reopen { db ->
                val store = LiftPlanStore(db, prefs) { 300L }
                val history = store.history("Press", null, 300L).single()
                assertEquals(listOf(9, 5), history.sets.map { it.reps })
                val saved = StrengthState.decode(org.json.JSONObject(checkNotNull(history.session.strengthDetails)))
                assertEquals(listOf(second.copy(rows = second.rows.take(1)), first), saved.pages)
            }
        } finally {
            prefs.edit().clear().commit()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun pickerCleanupPreservesHistoryAndRechecksLocalIdentity() = runBlocking {
        val name = "picker-cleanup.db"
        val prefs = context.getSharedPreferences(name, 0)
        val catalog = setOf("Press")
        context.deleteDatabase(name)
        prefs.edit().clear().commit()
        try {
            open(name).let { db ->
                val store = LiftPlanStore(db, prefs)
                val owner = "local-strength"
                db.liftPlanDao().rememberExercises(listOf(
                    LiftExerciseRow("one", owner, "Press", createdAt = 1),
                    LiftExerciseRow("two", owner, "press", createdAt = 1),
                    LiftExerciseRow("three", owner, "Unused", createdAt = 1),
                    LiftExerciseRow("foreign", "other", "Press", createdAt = 1),
                ))
                val history = db.liftWorkoutImportDao()
                history.insertSessions(listOf(LiftSessionRow("session", "other", 1, 2, "Strength", importKey = "import")))
                history.insertSets(listOf(LiftSetEntity("set", "other", "session", 0, "Imported", setIndex = 1)))
                val entries = store.suggestions(catalog).associateBy { it.name }
                assertTrue(!entries.getValue("Press").canDelete)
                assertTrue(store.changeSuggestion(entries.getValue("press"), catalog, null))
                val imported = entries.getValue("Imported")
                assertEquals(1, imported.imported)
                assertTrue(!store.changeSuggestion(imported, catalog, null))
                assertTrue(store.changeSuggestion(imported, catalog, true))
                val plan = store.savePlan(null, "Strength")
                store.saveTemplate(plan, null, "A", listOf(row.copy(exercise = "Imported")))
                val stale = entries.getValue("Unused")
                prefs.edit().putString("cue:local:Unused", "Keep").commit()
                assertTrue(!store.changeSuggestion(stale, catalog, null))
                db.close()
            }
            open(name).let { db ->
                val store = LiftPlanStore(db, prefs)
                val entries = store.suggestions(catalog).associateBy { it.name }
                assertEquals(setOf("Press", "Unused", "Imported"), entries.keys)
                assertTrue(entries.getValue("Unused").hasLegacyCue)
                val hidden = entries.getValue("Imported")
                assertTrue(hidden.hidden)
                assertEquals(1, hidden.templates)
                assertTrue("Imported" !in store.visibleAliasNames())
                assertTrue(store.changeSuggestion(hidden, catalog, false))
                assertTrue(store.suggestions(catalog).none { it.hidden })
                assertEquals("Imported", db.liftWorkoutImportDao().sets("session").single().exercise)
                assertEquals("foreign", db.liftPlanDao().pickerRows("other").single().id)
                db.close()
            }
        } finally {
            prefs.edit().clear().commit()
            context.deleteDatabase(name)
        }
    }

    private fun open(name: String): WhoopDatabase =
        Room.databaseBuilder(context, WhoopDatabase::class.java, name).build()
}
