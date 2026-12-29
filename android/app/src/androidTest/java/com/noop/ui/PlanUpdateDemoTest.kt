package com.noop.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noop.BuildConfig
import com.noop.analytics.WorkoutSport
import com.noop.data.LiftPlanStore
import com.noop.data.StrengthPage
import com.noop.data.StrengthRow
import com.noop.data.StrengthState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class PlanUpdateDemoTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun keepThenUpdateAfterSavingOnce() {
        assumeTrue(BuildConfig.ENABLE_DEMO)
        lateinit var vm: AppViewModel
        lateinit var plan: String
        var program = ""
        val target = LiftPlanStore.Target("Press", 1, 8, 10, 25.0, 90)
        compose.setContent {
            vm = viewModel()
            NoopTheme { PlanUpdateDialog(vm) }
            vm.activeWorkout.collectAsState().value?.let {
                StrengthLive(vm, it, "1:23", null, 0, System.currentTimeMillis(), com.noop.analytics.HrZones.zones(maxHR = 190.0))
            }
            LaunchedEffect(Unit) {
                val store = vm.strengthStore
                check(vm.activeWorkout.value == null && store.activeDraft() == null)
                plan = store.savePlan(null, "Plan update test")
                store.saveTemplate(plan, null, "Upper", listOf(target))
                program = store.templates(plan).first().single().id
            }
        }
        compose.waitUntil(15000) { program.isNotEmpty() }
        val store = vm.strengthStore
        try {
            for (choice in listOf("Dismiss", "Keep plan", "Update plan")) {
                val draft = runBlocking {
                    val initial = store.start(plan, program)
                    val page = StrengthPage(name = "Press", rows = listOf(StrengthRow(reps = "8", done = true)))
                    store.saveStrength(initial.id, StrengthState(listOf(page), 1.0))
                    store.saveStrength(initial.id, StrengthState(listOf(page.copy(rows = page.rows + StrengthRow())), 1.0))
                }
                compose.runOnIdle {
                    vm.startStrength(draft, WorkoutSport.all.first { it.name == "Strength" })
                    vm.strengthState.value = draft.strength
                }
                compose.onNodeWithContentDescription("Workout options").performClick()
                compose.onNodeWithText("Finish").performClick()
                compose.onNodeWithText("Cancel").performClick()
                assertEquals(draft.id, vm.activeWorkout.value?.strengthDraftId)
                assertEquals(null, vm.planOffer.value)
                compose.runOnIdle {
                    vm.endWorkout()
                    vm.endWorkout()
                }
                compose.waitUntil(15000) { vm.planOffer.value != null }
                assertEquals(1, runBlocking { store.actualSets(draft.id).size })
                assertEquals(listOf(target), runBlocking { store.targets(program) })
                compose.waitForIdle()
                compose.onNodeWithText("1. Press · 1 → 2 sets", substring = true).assertExists()
                if (choice == "Dismiss") {
                    InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
                } else {
                    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
                    val path = "/sdcard/Download/007-plan-${choice.substringBefore(" ")}.png"
                    android.os.ParcelFileDescriptor.AutoCloseInputStream(
                        automation.executeShellCommand("screencap -p $path"),
                    ).use { it.readBytes() }
                    compose.onNodeWithText(choice).performClick()
                }
                compose.waitUntil(15000) { vm.planOffer.value == null }
                if (choice == "Update plan") {
                    compose.waitUntil(15000) { runBlocking { store.targets(program).single().sets == 2 } }
                    assertEquals(listOf(target.copy(sets = 2)), runBlocking { store.targets(program) })
                } else {
                    assertEquals(listOf(target), runBlocking { store.targets(program) })
                }
            }
        } finally {
            runBlocking { store.deletePlan(plan) }
        }
    }
}
