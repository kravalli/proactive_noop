package com.noop.ui

import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.platform.app.InstrumentationRegistry
import com.noop.BuildConfig
import com.noop.analytics.WorkoutSport
import com.noop.data.StrengthPage
import com.noop.data.StrengthRow
import com.noop.data.StrengthState
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class StrengthLoggerDemoTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun pausedChartKeepsRecordedTraceSeparateFromLiveReading() {
        assumeTrue(BuildConfig.ENABLE_DEMO)
        val now = System.currentTimeMillis()
        val start = now - 60_000
        val workout = AppViewModel.ActiveWorkout(
            startMs = start,
            sport = WorkoutSport.all.first { it.name == "Strength" },
            gpsEnabled = false,
            strengthDraftId = "chart",
            pausedAtMs = now - 10_000,
            completedPauses = listOf((start + 20_000)..(start + 30_000)),
            samples = (0..49).filter { it !in 20..29 && it !in 35..40 }.map {
                com.noop.data.HrSample("demo", start / 1000 + it, 100 + it)
            },
        )
        compose.setContent {
            NoopTheme {
                StrengthHrSheet(
                    workout, now, com.noop.analytics.HrZones.zones(maxHR = 190.0),
                    "165 bpm · Zone 4", Palette.hrZoneColor(4),
                ) {}
            }
        }
        compose.onNodeWithText("Live · 165 bpm · Zone 4").assertIsDisplayed()
        compose.onNodeWithText("Recorded · 100–149 bpm").assertIsDisplayed()
        compose.onNodeWithText("Paused · Live readings are excluded from the chart.").assertIsDisplayed()
        capture("hr-paused")
    }

    @Test
    fun seededLogger() {
        assumeTrue(BuildConfig.ENABLE_DEMO)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val quiet = NoopPrefs.quietMotion(context)
        lateinit var vm: AppViewModel
        var draftId: String? = null
        var now by mutableLongStateOf(System.currentTimeMillis())
        var screen by mutableIntStateOf(0)
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        compose.runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        compose.setContent {
            vm = viewModel()
            var ready by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                check(vm.activeWorkout.value == null && vm.strengthStore.activeDraft() == null)
                val draft = vm.strengthStore.startFreehand()
                draftId = draft.id
                val pages = List(9) { index ->
                    StrengthPage(
                        name = if (index == 6) "Triceps Pushdown mit Seil am Kabelzug" else "Exercise $index",
                        rows = List(15) { StrengthRow(load = "77,5", reps = "8") },
                        note = if (index == 6) "Ellenbogen ruhig halten" else "",
                        category = if (index == 6) "Heavy" else "",
                        rest = if (index == 6) 10 else null,
                    )
                }
                vm.strengthStore.saveStrength(draft.id, StrengthState(pages, 1.0, 6, note = "Oberkörper"))
                vm.startStrength(draft, WorkoutSport.all.first { it.name == "Strength" })
                ready = true
            }
            NoopTheme {
                if (ready) vm.activeWorkout.collectAsState().value?.let {
                    CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                        key(screen) { StrengthLive(vm, it, "1:23:45", null, 0, now, com.noop.analytics.HrZones.zones(maxHR = 190.0)) }
                    }
                }
            }
        }
        try {
            NoopPrefs.setQuietMotion(context, false)
            compose.waitUntil(15000) { vm.strengthState.value != null }
            compose.onNodeWithText("7/9").assertIsDisplayed()
            compose.onNodeWithText("Oberkörper").assertDoesNotExist()
            compose.onNodeWithText("Note").assertIsDisplayed()
            compose.onNodeWithText("Ellenbogen ruhig halten").assertExists()
            compose.onNodeWithText("Heavy · Override · 10 s").assertIsDisplayed().performClick()
            compose.onNodeWithText("✓ Heavy").assertExists()
            compose.onNodeWithText("Cancel").performClick()
            capture("header")
            compose.onNodeWithText("HR unavailable").assertHasClickAction().performClick()
            compose.onNodeWithText("No heart rate recorded for this workout yet.").assertIsDisplayed()
            capture("hr-empty")
            compose.onNodeWithText("Close").performClick()
            compose.onNodeWithText("7/9").assertIsDisplayed()
            check(vm.activeWorkout.value?.strengthDraftId == draftId)
            check(vm.strengthState.value?.selected == 6)
            compose.onNodeWithContentDescription("Workout options").performClick()
            compose.onNodeWithText("Add exercise").performClick()
            compose.waitUntil(15000) { compose.onAllNodesWithText("3/4 Sit-Up").fetchSemanticsNodes().isNotEmpty() }
            val longName = "Kneeling Cable Crunch With Alternating Oblique Twists"
            compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement(longName)
            compose.waitUntil(15000) { compose.onAllNodesWithText(longName).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(hasText(longName) and hasText("Catalog")).assertIsDisplayed()
            capture("long-picker")
            compose.onNodeWithContentDescription("Instructions").assertIsDisplayed().performClick()
            compose.onNodeWithText("Close").assertIsDisplayed().performClick()
            compose.onNode(hasText(longName) and hasText("Catalog")).assertIsDisplayed()
            compose.runOnIdle { check(vm.strengthState.value!!.pages.size == 9) }
            compose.onNodeWithText("Cancel").performClick()
            val chooser = compose.onNodeWithTag("strength-chooser")
            val choiceRole = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
            compose.onNodeWithText("Cue").assertDoesNotExist()
            compose.onNodeWithText("Alternatives").assertDoesNotExist()
            compose.onNodeWithContentDescription("Alternatives").performClick()
            chooser.performScrollToNode(hasText("Add alternative"))
            compose.onNodeWithText("Add alternative").performScrollTo().performClick()
            compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement("Cable Test Alternative")
            compose.onNodeWithText("Use custom name").performClick()
            val alternative = hasText("Cable Test Alternative") and choiceRole
            chooser.performScrollToNode(alternative)
            compose.waitUntil(15000) { compose.onAllNodes(alternative and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(alternative).assertIsDisplayed()
            capture("chooser")
            compose.onNode(alternative).performClick()
            compose.waitUntil(15000) { vm.strengthState.value?.pages?.get(6)?.name == "Cable Test Alternative" }
            compose.onNodeWithContentDescription("Alternatives").performClick()
            compose.onNode(hasText("Triceps Pushdown mit Seil am Kabelzug") and choiceRole).performScrollTo().performClick()
            compose.waitUntil(15000) { vm.strengthState.value?.pages?.get(6)?.name == "Triceps Pushdown mit Seil am Kabelzug" }
            compose.onNodeWithContentDescription("Alternatives").performClick()
            compose.runOnIdle {
                check(vm.strengthState.value!!.pages[6].alternatives == listOf("Cable Test Alternative"))
            }
            val trash = hasContentDescription("Remove · Cable Test Alternative") and isEnabled()
            chooser.performScrollToNode(trash)
            compose.onNodeWithText("Remove").assertDoesNotExist()
            compose.onNode(trash).performClick()
            chooser.performScrollToNode(hasText("Close"))
            compose.onNodeWithText("Close").performScrollTo().performClick()
            compose.runOnIdle { check(vm.strengthState.value!!.pages[6].alternatives.isEmpty()) }
            val weight = compose.onNodeWithContentDescription("Set 1 weight")
            weight.performScrollTo().performTouchInput { click() }
            weight.performTextInput("16.25")
            compose.runOnIdle { check(vm.strengthState.value!!.pages[6].rows.first().load == "16.25") }
            compose.onNodeWithText("1:23:45").performTouchInput { click() }
            weight.assertIsNotFocused()
            weight.performTouchInput { click() }
            weight.performTouchInput { click() }
            check(weight.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange].collapsed)
            weight.performTextReplacement("77,5")
            weight.assertIsFocused()
            capture("weight")
            compose.onNodeWithContentDescription("Set 1 reps").performScrollTo().performClick().assertIsFocused()
            capture("reps")
            val pageTag = "strength-sets-${vm.strengthState.value!!.pages[6].id}"
            val currentPage = hasAnyAncestor(hasTestTag(pageTag))
            val completion = hasContentDescription("Set 1") and currentPage
            compose.onNode(completion and SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Pending"))
                .performScrollTo().performClick()
            compose.onNodeWithContentDescription("Set 1 reps").assertIsNotFocused()
            compose.onNode(completion and SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Completed"))
                .assertExists()
            var deadline = vm.strengthState.value!!.restUntil
            compose.runOnIdle { now = deadline - 10_000 }
            capture("complete")
            compose.onNode(completion and SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Completed"))
                .performClick()
            check(vm.strengthState.value!!.restUntil == deadline)
            compose.runOnIdle { vm.toggleWorkoutPause() }
            compose.onNodeWithText("Paused").assertIsDisplayed()
            compose.onNodeWithText("Resume").assertIsDisplayed()
            compose.onNodeWithText("HR unavailable").performClick()
            compose.onNodeWithText("Close").performClick()
            compose.runOnIdle { check(vm.strengthState.value!!.restUntil == deadline) }
            compose.onNodeWithText("Rest").assertDoesNotExist()
            compose.onNodeWithText("Resume").performClick()
            compose.runOnIdle {
                deadline = vm.strengthState.value!!.restUntil
                now = deadline - 10000
            }
            val tab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
            compose.onNode(hasText("Exercise 7") and tab).performClick()
            compose.onNodeWithText("General · 90 s").assertIsDisplayed()
            compose.onNodeWithText("Rest").assertIsDisplayed()
            compose.onNode(hasText("Triceps Pushdown mit Seil am Kabelzug") and tab).performClick()
            compose.onNodeWithText("Heavy · Override · 10 s").assertIsDisplayed()
            compose.onNodeWithText("Rest").performClick()
            compose.onNodeWithText("−15 s").performClick()
            compose.onNodeWithText("Overtime").assertIsDisplayed()
            capture("overtime")
            compose.onNodeWithText("Overtime").performClick()
            compose.onNodeWithText("+15 s").performClick()
            compose.onNodeWithText("Rest").assertIsDisplayed()
            compose.mainClock.autoAdvance = false
            compose.runOnIdle {
                check(vm.strengthState.value!!.restUntil == deadline)
                now = deadline + 1000
            }
            compose.mainClock.advanceTimeBy(80)
            compose.onNodeWithText("Overtime").assertIsDisplayed()
            if (!systemMotionReduced(context)) {
                compose.onNodeWithTag("rest-expiry").assertExists()
            } else {
                compose.onNodeWithTag("rest-expiry").assertDoesNotExist()
            }
            capture("expiry")
            compose.mainClock.advanceTimeBy(500)
            compose.onNodeWithTag("rest-expiry").assertDoesNotExist()
            compose.mainClock.autoAdvance = true
            compose.runOnIdle { screen++ }
            compose.waitUntil(15000) { compose.onAllNodesWithText("Overtime").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("rest-expiry").assertDoesNotExist()
            compose.onNodeWithText("Overtime").performClick()
            compose.onNodeWithText("+15 s").performClick()
            compose.runOnIdle { owner.lifecycle.currentState = Lifecycle.State.CREATED }
            compose.runOnIdle { now = deadline + 16_000 }
            compose.runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
            compose.onNodeWithText("Overtime").assertIsDisplayed()
            compose.onNodeWithTag("rest-expiry").assertDoesNotExist()
            NoopPrefs.setQuietMotion(context, true)
            compose.waitForIdle()
            compose.onNodeWithText("Overtime").performClick()
            compose.onNodeWithText("+15 s").performClick()
            compose.onNodeWithText("Rest").performClick()
            compose.onNodeWithText("−15 s").performClick()
            compose.onNodeWithText("Overtime").assertIsDisplayed()
            compose.onNodeWithTag("rest-expiry").assertDoesNotExist()
            capture("quiet")
            compose.runOnIdle { vm.toggleWorkoutPause() }
            val sets = compose.onNodeWithTag(pageTag)
            sets.performScrollToIndex(15)
            compose.onNode(hasContentDescription("Set 15 weight") and currentPage).assertIsDisplayed()
            sets.performScrollToIndex(0)
            compose.onNode(completion and SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Pending"))
                .performClick()
            compose.runOnIdle {
                check(vm.activeWorkout.value?.pausedAtMs == null)
                val nextDeadline = vm.strengthState.value!!.restUntil
                check(nextDeadline != deadline)
                now = nextDeadline - 10_000
            }
            compose.onNodeWithText("Rest").assertIsDisplayed()
            compose.onNode(completion and !SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription))
                .performClick()
            compose.onNodeWithText("Remove").performClick()
            compose.onNodeWithText("Remove").performClick()
            compose.onNodeWithText("Rest").assertDoesNotExist()
            val note = "Ellenbogen ruhig halten"
            compose.onNode(hasText(note) and currentPage).performScrollTo().performClick()
            compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextClearance()
            compose.onNodeWithText("Save").performClick()
            compose.onNode(hasText(note) and currentPage).assertDoesNotExist()
            check(vm.strengthState.value!!.note == "Oberkörper")
            // The timer removal case deleted the completed row. Mark the new first row
            // complete before testing that reordering preserves it and its countdown.
            compose.onNode(completion and SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Pending"))
                .performScrollTo().performClick()
            val ownerBeforeMove = vm.strengthState.value!!.restOwner
            check(ownerBeforeMove.isNotEmpty())
            val rail = compose.onNode(hasAnyDescendant(SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)) and hasScrollToIndexAction() and
                SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange))
            rail.performScrollToIndex(0)
            val first = compose.onNodeWithText("Exercise 0")
            val second = compose.onNodeWithText("Exercise 1")
            val distance = second.fetchSemanticsNode().boundsInRoot.center.x -
                first.fetchSemanticsNode().boundsInRoot.center.x
            first.performTouchInput { down(center) }
            compose.mainClock.advanceTimeBy(700)
            compose.waitForIdle()
            first.performTouchInput {
                advanceEventTime(700)
                moveBy(androidx.compose.ui.geometry.Offset(distance, 0f))
                cancel()
            }
            compose.runOnIdle { check(vm.strengthState.value!!.pages.first().name == "Exercise 0") }
            first.performTouchInput { down(center) }
            compose.mainClock.advanceTimeBy(700)
            compose.waitForIdle()
            first.performTouchInput {
                advanceEventTime(700)
                moveBy(androidx.compose.ui.geometry.Offset(distance, 0f))
                up()
            }
            compose.runOnIdle {
                val state = vm.strengthState.value!!
                check(state.pages[1].name == "Exercise 0") { "distance=$distance order=${state.pages.map { it.name }}" }
                check(state.selected == 6 && state.pages[6].rows.first().done)
                check(state.restOwner == ownerBeforeMove)
            }
            capture("exercise-order")
            rail.performScrollToIndex(1)
            first.performTouchInput { click() }
            compose.onNodeWithText("2/9").assertIsDisplayed()
            compose.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText("Exercise 0")) and
                SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
                .performTouchInput { swipeLeft() }
            compose.onNodeWithText("3/9").assertIsDisplayed()
            rail.performScrollToIndex(0)
            rail.performTouchInput { swipeLeft() }
            compose.onNodeWithText("Exercise 1").assertIsNotDisplayed()
            compose.onNodeWithText("3/9").assertIsDisplayed()
            compose.onNodeWithText("3/9").performClick()
            compose.onAllNodesWithText("Move down")[0].performClick()
            compose.onNodeWithText("Close").performClick()
            compose.onNodeWithText("3/9").assertIsDisplayed()
            rail.performScrollToIndex(6)
            compose.onNodeWithText("Triceps Pushdown mit Seil am Kabelzug").performClick()
            compose.onNode(hasContentDescription("Workout options") and
                hasAnyAncestor(hasAnyChild(hasText("Triceps Pushdown mit Seil am Kabelzug")))).performClick()
            compose.onNodeWithText("Remove exercise").performClick()
            compose.onNodeWithText("won’t appear in history", substring = true).assertIsDisplayed()
            capture("exercise-removal")
            compose.onNodeWithText("Cancel").performClick()
            compose.onNodeWithText("7/9").assertIsDisplayed()
            compose.onNode(hasContentDescription("Workout options") and
                hasAnyAncestor(hasAnyChild(hasText("Triceps Pushdown mit Seil am Kabelzug")))).performClick()
            compose.onNodeWithText("Remove exercise").performClick()
            compose.onNodeWithText("Remove").performClick()
            compose.onNodeWithText("7/8").assertIsDisplayed()
            compose.runOnIdle { check(vm.strengthState.value!!.restOwner.isEmpty()) }
            for (count in 8 downTo 1) {
                val position = maxOf(1, count - 1)
                compose.onNodeWithText("$position/$count").performClick()
                compose.onAllNodesWithText("Remove")[0].performClick()
                compose.onNodeWithText("Remove").performClick()
            }
            compose.onNodeWithText("Add exercise").assertIsDisplayed()
            compose.runOnIdle {
                val empty = vm.strengthState.value!!
                check(empty.pages.isEmpty() && empty.selected == 0)
            }
            capture("exercise-empty")
        } finally {
            NoopPrefs.setQuietMotion(context, quiet)
            compose.runOnIdle { owner.lifecycle.currentState = Lifecycle.State.DESTROYED }
            compose.mainClock.autoAdvance = true
            val id = draftId
            if (id != null) {
                compose.runOnIdle { if (vm.activeWorkout.value?.strengthDraftId == id) vm.discardWorkout() }
                compose.waitUntil(15000) { vm.activeWorkout.value?.strengthDraftId != id }
            }
        }
    }

    @Test
    fun pickerHidesAndRestoresLocalSuggestion() {
        assumeTrue(BuildConfig.ENABLE_DEMO)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = androidx.room.Room.inMemoryDatabaseBuilder(context, com.noop.data.WhoopDatabase::class.java).build()
        val prefs = context.getSharedPreferences("picker-test", 0)
        val store = com.noop.data.LiftPlanStore(db, prefs)
        val name = "3/4 Sit-Up"
        try {
            kotlinx.coroutines.runBlocking {
                val plan = store.savePlan(null, "Fixture")
                store.saveTemplate(plan, null, "A", listOf(
                    com.noop.data.LiftPlanStore.Target(name, 2, null, null, null, null),
                ))
            }
            var alternative by mutableStateOf(false)
            compose.setContent {
                NoopTheme { ExercisePicker(store, {}, nameOnly = alternative) {} }
            }
            fun waitFor(label: String) {
                compose.waitUntil(15000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
            }
            val shared = hasText(name) and hasText("Shared name")
            val catalog = hasText(name) and hasText("Catalog")
            compose.waitUntil(15000) { compose.onAllNodes(shared).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Manage").performClick()
            compose.onNodeWithText("0 sets (0 imported) · Template references: 1").assertExists()
            compose.onNodeWithText("Delete local entry").assertDoesNotExist()
            capture("picker-review")
            compose.onNodeWithText("Hide").performClick()
            waitFor("Hidden exercises")
            compose.onNode(shared).assertDoesNotExist()
            compose.onNode(hasSetTextAction()).performTextInput(name)
            compose.onNodeWithText("Use custom name").assertDoesNotExist()
            compose.onNode(catalog).assertExists()
            compose.runOnIdle { alternative = true }
            compose.onNode(catalog).assertDoesNotExist()
            compose.onNodeWithText("Hidden exercises").performClick()
            capture("picker-hidden")
            compose.onNodeWithText("Restore").performClick()
            compose.onAllNodesWithText("Restore").onLast().performClick()
            compose.waitUntil(15000) { compose.onAllNodes(shared).fetchSemanticsNodes().isNotEmpty() }
            capture("picker-restored")
        } finally {
            db.close()
            prefs.edit().clear().commit()
        }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        android.os.ParcelFileDescriptor.AutoCloseInputStream(
            automation.executeShellCommand("screencap -p /sdcard/Download/007-$name.png"),
        ).use { it.readBytes() }
    }
}
