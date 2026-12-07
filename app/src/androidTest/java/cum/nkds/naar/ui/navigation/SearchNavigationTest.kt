package cum.nkds.naar.ui.navigation

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaType
import cum.nkds.naar.ui.gallery.GalleryUiState
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.Rule
import org.junit.Test

class SearchNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun querySurvivesTabSwitchesAndViewerOnlyPagesThroughMatches() {
        val first = media(1, "trip-one.jpg")
        val other = media(2, "other.jpg")
        val second = media(3, "trip-two.jpg")
        showLibrary(listOf(first, other, second))
        selectTab("Search")
        compose.onNode(hasSetTextAction()).performTextInput("trip")
        compose.onNode(hasSetTextAction()).performImeAction()
        awaitThumbnail(second)

        selectTab("Albums")
        selectTab("Search")
        compose.onNode(hasSetTextAction()).assertTextContains("trip")
        awaitThumbnail(second)
        compose.onNode(hasContentDescription(second.displayName) and hasClickAction()).performClick()
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(second.displayName)
        compose.onNodeWithText("2 of 2", substring = true).assertDoesNotExist()

        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("trip")
        awaitThumbnail(first)
        compose.onNode(hasContentDescription(other.displayName) and hasClickAction()).assertDoesNotExist()
    }

    @Test
    fun restoresSearchViewerWithEncodedQueryAndItsSearchScreen() {
        val query = "ёж + 100% & #?"
        val match = media(1, "ЁЖ + 100% & #?.jpg")
        val other = media(2, "other.jpg")
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            NaarTheme {
                NaarNavigation(GalleryUiState(hasPermission = true, media = listOf(other, match)), {})
            }
        }
        selectTab("Search")
        compose.onNode(hasSetTextAction()).performTextInput(query)
        compose.onNode(hasSetTextAction()).performImeAction()
        awaitThumbnail(match)
        compose.onNode(hasContentDescription(match.displayName) and hasClickAction()).performClick()
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(match.displayName)

        restoration.emulateSavedInstanceStateRestore()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasTestTag("viewer_media") and hasContentDescription(match.displayName))
                .fetchSemanticsNodes().size == 1
        }
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(match.displayName)
        compose.onNodeWithText("1 of 1", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains(query)
        awaitThumbnail(match)
        compose.onNode(hasContentDescription(other.displayName) and hasClickAction()).assertDoesNotExist()
    }

    private fun showLibrary(media: List<GalleryMedia>) {
        compose.setContent {
            NaarTheme {
                NaarNavigation(GalleryUiState(hasPermission = true, media = media), {})
            }
        }
    }

    private fun selectTab(label: String) {
        compose.onNode((hasText(label) or hasContentDescription(label)) and hasClickAction()).performClick()
    }

    private fun awaitThumbnail(media: GalleryMedia) {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasContentDescription(media.displayName) and hasClickAction())
                .fetchSemanticsNodes().size == 1
        }
    }

    private fun media(id: Long, name: String): GalleryMedia {
        val file = compose.activity.cacheDir.resolve("search-navigation-$id.png")
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return GalleryMedia(
            id = id,
            uri = Uri.fromFile(file),
            displayName = name,
            dateTaken = 100 - id,
            width = 32,
            height = 32,
            albumName = "Tests",
            albumId = "tests",
            type = MediaType.Image,
            mimeType = "image/png",
        )
    }
}
