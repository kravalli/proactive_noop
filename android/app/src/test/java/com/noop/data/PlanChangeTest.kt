package com.noop.data

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34], manifest = org.robolectric.annotation.Config.NONE)
class PlanChangeTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val press = LiftPlanStore.Target("Press", 2, 8, 10, 25.0, 90, "press", 1, listOf("Fly"))
    private val row = LiftPlanStore.Target("Row", 1, null, null, null, null)
    private val first = StrengthPage(id = "a", name = "Press", rows = listOf(
        StrengthRow(warmup = true), StrengthRow(reps = "10", done = true), StrengthRow(),
    ))
    private val second = StrengthPage(id = "b", name = "Row", rows = listOf(StrengthRow()))

    @Test
    fun onlyStructuralChangesCount() {
        val draft = LiftPlanStore.Draft("session", "program", "Upper", 1, listOf(press, row), emptyList(),
            planId = "plan", original = linkedMapOf("a" to press, "b" to row))
        fun change(vararg pages: StrengthPage) =
            draft.copy(strength = StrengthState(pages.toList(), 1.0, note = "Workout")).planChange()
        val logged = first.copy(note = "Note", rows = first.rows.map { it.copy(load = "80", reps = "9") })
        assertNull(change(logged, second))
        val substitute = logged.copy(id = "c", name = "Fly", planned = "Press", rows = logged.rows.drop(2))
        assertNull(change(logged.copy(rows = logged.rows.take(2)), substitute, second))
        assertNull(change(substitute.copy(rows = logged.rows), second))
        assertEquals(listOf(row, press), change(second, first)?.after)
        assertEquals(listOf(press), change(first)?.after)
        assertEquals(listOf(press.copy(warmups = 0), row), change(first.copy(rows = first.rows.drop(1)), second)?.after)
        val duplicate = second.copy(id = "d", sourceId = "d")
        assertEquals(listOf(press, row, row), change(first, second, duplicate)?.after)
        val addedSubstitute = substitute.copy(sourceId = "d", rows = second.rows)
        val edited = draft.copy(added = mapOf("d" to row),
            strength = StrengthState(listOf(second, addedSubstitute, first), 1.0))
        assertEquals(listOf(row, row, press), edited.planChange()?.after)
        assertTrue(edited.planChange()!!.summary.any { it.label.startsWith("+ 2.") })
        assertNull(draft.copy(planId = null, strength = StrengthState(listOf(first), 1.0)).planChange())
        assertNull(draft.copy(original = emptyMap(), strength = StrengthState(listOf(first), 1.0)).planChange())
    }

    @Test
    fun restartKeepUpdateConflictAndRollback() = runBlocking {
        val prefs = context.getSharedPreferences("plan-change-test", 0)
        val db = Room.inMemoryDatabaseBuilder(context, WhoopDatabase::class.java).build()
        try {
            val store = LiftPlanStore(db, prefs)
            val plan = store.savePlan(null, "Strength")
            store.saveTemplate(plan, null, "Upper", listOf(press, row))
            val program = store.templates(plan).first().single().id
            val hrOnly = store.start(plan, program)
            val pending = first.copy(rows = first.rows.map { it.copy(done = false) })
            store.saveStrength(hrOnly.id, StrengthState(listOf(pending, second), 1.0))
            val reordered = store.saveStrength(hrOnly.id, StrengthState(listOf(second, pending), 1.0))
            assertTrue(reordered.actual.isEmpty())
            store.discard(hrOnly.id)
            assertEquals(listOf(row, press), store.offer(reordered)?.after)
            assertEquals(listOf(press, row), store.targets(program))

            val draft = store.start(plan, program)
            store.saveStrength(draft.id, StrengthState(listOf(first, second), 1.0))
            val changed = first.copy(rows = first.rows + StrengthRow())
            store.saveStrength(draft.id, StrengthState(listOf(second, changed), 1.0))
            val restored = checkNotNull(LiftPlanStore(db, prefs).activeDraft())
            val saved = store.finish(draft.id)
            assertEquals(saved, store.finish(draft.id))
            val offer = checkNotNull(store.offer(restored))
            assertEquals(listOf(press, row), store.targets(program))
            assertEquals(listOf(row, press.copy(sets = 3)), offer.after)
            db.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER reject_update BEFORE INSERT ON liftProgramItem BEGIN SELECT RAISE(ABORT, 'failed'); END"
            )
            assertTrue(runCatching { store.updatePlan(offer) }.isFailure)
            assertEquals(listOf(press, row), store.targets(program))
            assertEquals(1, store.actualSets(saved.id).size)
            db.openHelper.writableDatabase.execSQL("DROP TRIGGER reject_update")
            assertTrue(store.updatePlan(offer))
            assertEquals(offer.after, store.targets(program))
            assertFalse(store.updatePlan(offer))
            assertNull(store.offer(restored))
            store.deletePlan(plan)
            assertFalse(store.updatePlan(offer))
            assertEquals(1, store.actualSets(saved.id).size)
        } finally {
            db.close()
            prefs.edit().clear().commit()
        }
    }
}
