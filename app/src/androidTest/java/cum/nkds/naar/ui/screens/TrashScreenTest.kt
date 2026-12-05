package cum.nkds.naar.ui.screens

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaType
import cum.nkds.naar.ui.gallery.GalleryUiState
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class TrashScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun trashUsesTheGalleryGridAndOpensMediaInTheViewer() {
        val media = GalleryMedia(
            id = 1,
            uri = Uri.parse("content://media/external_primary/images/media/1"),
            displayName = "photo.jpg",
            dateTaken = 1,
            width = 1,
            height = 1,
            albumName = "Tests",
            albumId = "tests",
            type = MediaType.Image,
            mimeType = "image/jpeg",
            isTrashed = true,
        )
        var openedIndex: Int? = null
        compose.setContent {
            NaarTheme {
                TrashScreen(
                    uiState = GalleryUiState(hasPermission = true, trashedMedia = listOf(media)),
                    onRequestPermission = {},
                    onMediaClick = { _, index -> openedIndex = index },
                )
            }
        }

        compose.onNodeWithText("Trash").assertIsDisplayed()
        compose.onNode(hasContentDescription(media.displayName) and hasClickAction()).performClick()
        compose.runOnIdle { assertEquals(0, openedIndex) }
    }
}
