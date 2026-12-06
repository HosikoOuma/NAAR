package cum.nkds.naar.ui.glass

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.ui.browse.MediaBrowseState
import cum.nkds.naar.ui.browse.MediaKind
import cum.nkds.naar.ui.browse.MediaSort
import cum.nkds.naar.ui.components.MediaBrowseTopBar
import cum.nkds.naar.ui.components.rememberBrowseScrollBehavior
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LiquidMenusTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun sortAndFilterRetainSelectionAndCanOpenTheDatePicker() {
        val state = MediaBrowseState()
        compose.setContent {
            NaarTheme {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    MediaBrowseTopBar("Library", state, true, rememberBrowseScrollBehavior())
                }
            }
        }
        compose.onNodeWithContentDescription("Sort and filter").performClick()
        compose.onNodeWithText("Date taken").assertIsSelected()
        compose.onNodeWithText("Name").performClick()
        compose.runOnIdle { assertEquals(MediaSort.Name, state.options.sort) }
        compose.onNodeWithText("Sort by").assertDoesNotExist()

        compose.onNodeWithContentDescription("Sort and filter").performClick()
        compose.onNodeWithText("Name").assertIsSelected()
        compose.onNodeWithText("Photos only").performClick()
        compose.runOnIdle { assertEquals(MediaKind.Photos, state.options.kind) }

        compose.onNodeWithContentDescription("Sort and filter").performClick()
        compose.onNodeWithText("Photos only").assertIsSelected()
        capture("liquid-sort-menu")
        compose.onNodeWithText("Filter by date").performClick()
        compose.onNodeWithText("Apply").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
    }

    @Test
    fun popupSamplesTheSceneAtItsScreenPositionInBothThemes() {
        var dark by mutableStateOf(true)
        compose.setContent {
            NaarTheme(darkTheme = dark) {
                Box(
                    Modifier.fillMaxSize().drawBehind {
                        drawRect(Color.Blue)
                        drawRect(Color.Red, size = Size(size.width, size.height / 2))
                    },
                ) {
                    Box(Modifier.align(Alignment.Center)) {
                        var expanded by remember { mutableStateOf(false) }
                        LiquidButton(onClick = { expanded = true }) { Text("Open menu") }
                        LiquidDropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                            modifier = Modifier.testTag("menu"),
                        ) {
                            LiquidDropdownMenuItem(text = { Text("Selected option") }, onClick = {}, selected = true)
                            LiquidDropdownMenuItem(text = { Text("Another option") }, onClick = {})
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("Open menu").performClick()
        repeat(2) {
            val pixels = compose.onNodeWithTag("menu").captureToImage().toPixelMap()
            val background = pixels[pixels.width * 3 / 4, pixels.height / 2]
            assertTrue(
                "The popup below the scene's midpoint must sample its blue half: $background",
                background.blue > background.red + 0.08f,
            )
            capture(if (dark) "liquid-menu-dark" else "liquid-menu-light")
            compose.runOnIdle { dark = false }
        }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            instrumentation.targetContext.cacheDir.resolve("$name.png").outputStream().use {
                screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        } finally {
            screenshot.recycle()
        }
    }
}
