package com.noop.ui

import android.view.KeyEvent
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MetricExplanationSheetTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun closeAndBackRestoreTheActualOpener() {
        composeRule.setContent {
            NoopTheme {
                val state = rememberMetricExplanationState()
                Column {
                    MetricExplanationAction(
                        MetricId.Hrv,
                        MetricExplanationContext(availability = MetricAvailability.Missing),
                        state,
                        Modifier.testTag("missing"),
                    )
                    MetricExplanationAction(
                        MetricId.Hrv,
                        MetricExplanationContext(
                            evidence = MetricMethodEvidence.AppleExportSdnn,
                            stale = true,
                        ),
                        state,
                        Modifier.testTag("imported"),
                    )
                }
                MetricExplanationSheet(state)
            }
        }
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_TAB)
        val imported = composeRule.onNodeWithTag("imported")
        imported.assertHeightIsAtLeast(Metrics.minTouchTarget)
            .assertWidthIsAtLeast(Metrics.minTouchTarget)
            .performClick()
        composeRule.onNodeWithText("Heart rate variability").assertExists()
        composeRule.onNodeWithText("Imported").assertExists()
        composeRule.onNodeWithText("This reading is stale.").assertExists()
        composeRule.onNodeWithText("Close").performClick()
        imported.assertIsFocused()

        val missing = composeRule.onNodeWithTag("missing")
        missing.performClick()
        composeRule.onNodeWithText("No reading available.").assertExists()
        pressBack()
        composeRule.onNodeWithText("Heart rate variability").assertDoesNotExist()
        missing.assertIsFocused()
    }
}
