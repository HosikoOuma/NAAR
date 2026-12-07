package cum.nkds.naar.ui.components

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso.pressBack
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.data.tags.Tag
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TagDialogTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun tagsCanBeAssignedAndCreatedWithoutDeleteActions() {
        val tag = Tag(name = "Saved", displayOrder = 0)
        var assigned by mutableStateOf(emptySet<String>())
        var created: String? = null
        compose.setContent {
            NaarTheme {
                TagDialog(
                    tags = listOf(tag), onCreate = { created = it }, onDismiss = {},
                    assigned = assigned,
                    onSetTag = { id, checked -> assigned = if (checked) assigned + id else assigned - id },
                )
            }
        }
        compose.onNodeWithContentDescription("Delete tag Saved").assertDoesNotExist()
        compose.onNodeWithText("Saved").assertIsOff().performClick().assertIsOn()
        compose.runOnIdle { assertEquals(setOf(tag.id), assigned) }
        compose.onNodeWithText("Saved").performClick().assertIsOff()
        compose.onNode(hasSetTextAction()).performTextInput("Holiday")
        compose.onNodeWithText("Create tag").performClick()
        compose.runOnIdle { assertEquals("Holiday", created) }
        compose.onNodeWithText("Saved").assertIsDisplayed()
    }

    @Test
    fun dialogAnimatesInAndClosesPromptlyEvenWhileOpening() {
        var visible by mutableStateOf(true)
        var dismissals = 0
        compose.mainClock.autoAdvance = false
        try {
            compose.setContent {
                NaarTheme(darkTheme = true) {
                    if (visible) TagDialog(
                        tags = listOf(Tag(name = "Saved", displayOrder = 0), Tag(name = "Holiday", displayOrder = 1)),
                        assigned = emptySet(),
                        onCreate = {},
                        onDismiss = { dismissals++; visible = false },
                    )
                }
            }
            compose.mainClock.advanceTimeBy(64)
            val openingWidth = compose.onNodeWithText("Tags").fetchSemanticsNode().boundsInRoot.width
            saveScreenshot("tag-dialog-opening.png")
            compose.mainClock.advanceTimeBy(1_000)
            val settledWidth = compose.onNodeWithText("Tags").fetchSemanticsNode().boundsInRoot.width
            assertTrue("The dialog should expand while appearing", settledWidth > openingWidth)
            saveScreenshot("tag-dialog-open.png")

            compose.onNodeWithText("Done").performClick()
            compose.runOnIdle { assertEquals("Dismissal must wait for the exit animation", 0, dismissals) }
            compose.mainClock.advanceTimeBy(32)
            compose.onNodeWithText("Tag name").assertExists()
            compose.mainClock.advanceTimeBy(168)
            compose.onNodeWithText("Tag name").assertDoesNotExist()
            compose.runOnIdle { assertEquals(1, dismissals); visible = true }
            compose.mainClock.advanceTimeBy(64)
            compose.onNodeWithText("Saved").assertIsDisplayed()
            compose.onNodeWithText("Done").performClick()
            compose.mainClock.advanceTimeBy(200)
            compose.onNodeWithText("Tag name").assertDoesNotExist()
            compose.runOnIdle { assertEquals(2, dismissals) }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun backClosesTheAnimatedDialogOnce() {
        var visible by mutableStateOf(true)
        var dismissals = 0
        compose.setContent {
            NaarTheme {
                if (visible) TagDialog(
                    tags = emptyList(), onCreate = {},
                    onDismiss = { dismissals++; visible = false },
                )
            }
        }
        compose.onNodeWithText("Tag name").assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("Tag name").assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, dismissals) }
    }

    private fun saveScreenshot(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            instrumentation.targetContext.cacheDir.resolve(name).outputStream().use {
                screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        } finally {
            screenshot.recycle()
        }
    }
}
