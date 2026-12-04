package cum.nkds.naar.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import cum.nkds.naar.data.tags.Tag
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class TagDialogTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun deletingRequiresConfirmationAndCancelKeepsTheTag() {
        val tag = Tag(name = "Saved", displayOrder = 0)
        var tags by mutableStateOf(listOf(tag))
        var deleted: String? = null
        compose.setContent {
            NaarTheme {
                TagDialog(
                    tags, onCreate = {}, onDismiss = {},
                    onDelete = { deleted = it; tags = emptyList() },
                )
            }
        }
        compose.onNodeWithContentDescription("Delete tag Saved").performClick()
        compose.onNodeWithText("Delete “Saved” and remove it from all photos and videos?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertNull(deleted) }
        compose.onNodeWithText("Saved").assertIsDisplayed()
        compose.onNodeWithContentDescription("Delete tag Saved").performClick()
        compose.onNode(hasText("Delete tag") and hasClickAction()).performClick()
        compose.runOnIdle { assertEquals(tag.id, deleted) }
        compose.onNodeWithText("Saved").assertDoesNotExist()
    }
}
