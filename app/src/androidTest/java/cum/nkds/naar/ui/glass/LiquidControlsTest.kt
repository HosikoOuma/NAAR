package cum.nkds.naar.ui.glass

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.LayoutDirection
import cum.nkds.naar.ui.glass.components.LiquidBottomTab
import cum.nkds.naar.ui.glass.components.LiquidBottomTabs
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LiquidControlsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun switchExposesItsStateAndRespondsToExternalChanges() {
        var checked by mutableStateOf(false)
        compose.setContent {
            NaarTheme { LiquidSwitch(checked, { checked = it }, Modifier.testTag("switch")) }
        }
        compose.onNodeWithTag("switch").assertIsOff().performClick().assertIsOn()
        compose.runOnIdle { checked = false }
        compose.onNodeWithTag("switch").assertIsOff()
    }

    @Test
    fun sliderCommitsTheValueAtTheEndOfADrag() {
        var value by mutableFloatStateOf(0.1f)
        var committed: Float? = null
        compose.setContent {
            NaarTheme(darkTheme = true) {
                LiquidSlider(
                    value = value,
                    onValueChange = { value = it },
                    onValueChangeFinished = { committed = value },
                    modifier = Modifier.fillMaxWidth().testTag("seek"),
                )
            }
        }
        compose.onNodeWithTag("seek").performTouchInput {
            swipe(Offset(width * 0.2f, centerY), Offset(width * 0.8f, centerY), 300)
        }
        compose.runOnIdle {
            assertTrue(value > 0.65f && value < 0.95f)
            assertEquals(value, committed)
        }
    }

    @Test
    fun disabledGlassControlsDoNotInvokeActions() {
        var calls = 0
        compose.setContent {
            NaarTheme {
                Column {
                    LiquidButton({ calls++ }, enabled = false) { Text("Disabled") }
                    LiquidSwitch(false, { calls++ }, Modifier.testTag("switch"), enabled = false)
                    LiquidSlider(0.5f, { calls++ }, Modifier.testTag("seek"), enabled = false)
                }
            }
        }
        compose.onNodeWithText("Disabled").assertIsNotEnabled().performTouchInput { click(center) }
        compose.onNodeWithTag("switch").assertIsNotEnabled().performTouchInput { click(center) }
        compose.onNodeWithTag("seek").assertIsNotEnabled().performTouchInput {
            swipe(Offset(width * 0.2f, centerY), Offset(width * 0.8f, centerY), 200)
        }
        compose.runOnIdle { assertEquals(0, calls) }
    }

    @Test
    fun switchSupportsDraggingAndDoesNotToggleOnCancelledDrag() {
        var checked by mutableStateOf(false)
        var calls = 0
        compose.setContent {
            NaarTheme {
                LiquidSwitch(checked, { checked = it; calls++ }, Modifier.testTag("switch"))
            }
        }
        compose.onNodeWithTag("switch").performTouchInput {
            down(Offset(width * 0.1f, centerY))
            moveTo(Offset(width * 0.5f, centerY), 50)
            moveTo(Offset(width * 0.9f, centerY), 50)
            cancel()
        }.assertIsOff()
        compose.runOnIdle { assertEquals(0, calls) }
        compose.onNodeWithTag("switch").performTouchInput {
            swipe(Offset(width * 0.1f, centerY), Offset(width * 0.9f, centerY), 300)
        }.assertIsOn()
        compose.runOnIdle { assertEquals(1, calls) }
    }

    @Test
    fun sliderSupportsCustomRangeAccessibilityAndExternalValueChanges() {
        var value by mutableFloatStateOf(20f)
        var commits = 0
        compose.setContent {
            NaarTheme {
                LiquidSlider(
                    value, { value = it }, Modifier.testTag("seek"),
                    valueRange = 20f..80f,
                    onValueChangeFinished = { commits++ },
                )
            }
        }
        compose.onNodeWithTag("seek").performTouchInput { click(Offset(width * 0.75f, centerY)) }
        compose.runOnIdle {
            assertEquals(65f, value, 1f)
            assertEquals(1, commits)
        }
        compose.onNodeWithTag("seek").performSemanticsAction(SemanticsActions.SetProgress) { it(40f) }
        compose.runOnIdle {
            assertEquals(40f, value, 0f)
            assertEquals(2, commits)
            value = 80f
        }
        compose.onNodeWithTag("seek").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(80f, 20f..80f)),
        )
    }

    @Test
    fun sliderMirrorsTouchCoordinatesInRtl() {
        var value by mutableFloatStateOf(0f)
        compose.setContent {
            NaarTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    LiquidSlider(value, { value = it }, Modifier.testTag("seek"))
                }
            }
        }
        compose.onNodeWithTag("seek").performTouchInput { click(Offset(width * 0.25f, centerY)) }
        compose.runOnIdle { assertEquals(0.75f, value, 0.02f) }
    }

    @Test
    fun tabsSupportClicksDragsAndExternalSelectionWithoutDuplicateCallbacks() {
        var selected by mutableIntStateOf(0)
        var calls = 0
        compose.setContent {
            NaarTheme {
                LiquidBottomTabs(
                    selectedTabIndex = selected,
                    onTabSelected = { selected = it; calls++ },
                    backdrop = rememberLiquidBackdrop(),
                    tabsCount = 4,
                    modifier = Modifier.fillMaxWidth().testTag("tabs"),
                ) {
                    repeat(4) { index ->
                        LiquidBottomTab(
                            selected = selected == index,
                            onClick = { selected = index; calls++ },
                        ) { Text("Tab $index") }
                    }
                }
            }
        }
        compose.runOnIdle { assertEquals(0, calls) }
        compose.onNodeWithText("Tab 1").performTouchInput { click(center) }.assertIsSelected()
        compose.runOnIdle {
            assertEquals(1, calls)
            selected = 0
        }
        compose.onNodeWithText("Tab 0").assertIsSelected()
        compose.onNodeWithTag("tabs").performTouchInput {
            swipe(Offset(width * 0.125f, centerY), Offset(width * 0.875f, centerY), 400)
        }
        compose.onNodeWithText("Tab 3").assertIsSelected()
        compose.runOnIdle { assertEquals(2, calls) }
    }
}
