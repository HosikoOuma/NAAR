package cum.nkds.naar.ui.screens

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaType
import cum.nkds.naar.ui.gallery.GalleryUiState
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SearchScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun searchesPhotoAndVideoFilenamesAcrossTheLibraryAndClearsResults() {
        val photo = media(1, "Поездка.jpg")
        val video = media(2, "Моя ПОЕЗДКА.mp4", video = true)
        val other = media(3, "other.jpg").copy(albumName = "Поездка")
        val trash = media(4, "Поездка deleted.jpg").copy(isTrashed = true)
        var opened: Pair<List<GalleryMedia>, Int>? = null
        compose.setContent {
            var query by rememberSaveable { mutableStateOf("") }
            NaarTheme {
                SearchScreen(
                    uiState = GalleryUiState(
                        hasPermission = true,
                        media = listOf(other, photo, video),
                        trashedMedia = listOf(trash),
                        selectedTagId = "filtered-tag",
                        visibleMedia = emptyList(),
                    ),
                    query = query,
                    onQueryChange = { query = it },
                    onRequestPermission = {},
                    onMediaClick = { results, index -> opened = results to index },
                )
            }
        }

        compose.onNodeWithText("Find photos and videos").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("  пОеЗдКа  ")
        compose.onNode(hasSetTextAction()).performImeAction()
        awaitThumbnail(video)
        compose.onNodeWithText("2 items").assertIsDisplayed()
        thumbnail(photo).assertIsDisplayed()
        thumbnail(other).assertDoesNotExist()
        thumbnail(trash).assertDoesNotExist()
        thumbnail(video).performClick()
        compose.runOnIdle { assertEquals(listOf(video, photo) to 0, opened) }

        compose.onNodeWithContentDescription("Clear search").performClick()
        compose.onNodeWithText("Find photos and videos").assertIsDisplayed()
        thumbnail(photo).assertDoesNotExist()
        thumbnail(video).assertDoesNotExist()
    }

    @Test
    fun treatsFilenameCharactersLiterallyAndShowsEmptyStates() {
        val literal = media(1, "holiday_100%[1].jpg")
        val other = media(2, "holiday_1001.jpg")
        showSearch(GalleryUiState(hasPermission = true, media = listOf(literal, other)))

        compose.onNode(hasSetTextAction()).performTextInput("holiday")
        awaitThumbnail(other)
        compose.onNode(hasSetTextAction()).performTextReplacement("%[1]")
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasContentDescription(other.displayName) and hasClickAction())
                .fetchSemanticsNodes().isEmpty() &&
                compose.onAllNodes(hasContentDescription(literal.displayName) and hasClickAction())
                    .fetchSemanticsNodes().size == 1
        }
        compose.onNodeWithText("1 item").assertIsDisplayed()

        compose.onNode(hasSetTextAction()).performTextReplacement("missing")
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("No matching media"))
                .fetchSemanticsNodes().size == 1
        }
        compose.onNodeWithText("No matching media").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextReplacement("   ")
        compose.onNodeWithText("Find photos and videos").assertIsDisplayed()
        thumbnail(literal).assertDoesNotExist()
    }

    @Test
    fun followsCatalogueChangesAndRevokedMediaAccess() {
        val first = media(1, "lake.jpg")
        val replacement = media(2, "lake-new.jpg")
        var state by mutableStateOf(GalleryUiState(hasPermission = true, media = listOf(first)))
        var permissionRequests = 0
        compose.setContent {
            var query by rememberSaveable { mutableStateOf("") }
            NaarTheme {
                SearchScreen(
                    uiState = state,
                    query = query,
                    onQueryChange = { query = it },
                    onRequestPermission = { permissionRequests++ },
                    onMediaClick = { _, _ -> },
                )
            }
        }

        compose.onNode(hasSetTextAction()).performTextInput("lake")
        awaitThumbnail(first)
        compose.runOnIdle { state = state.copy(media = listOf(replacement)) }
        awaitThumbnail(replacement)
        thumbnail(first).assertDoesNotExist()

        compose.runOnIdle { state = state.copy(hasPermission = false) }
        thumbnail(replacement).assertDoesNotExist()
        compose.onNodeWithText("Search by filename").assertIsNotEnabled()
        compose.onNodeWithText("Allow photo and video access").performClick()
        compose.runOnIdle { assertEquals(1, permissionRequests) }
    }

    private fun showSearch(state: GalleryUiState) {
        compose.setContent {
            var query by rememberSaveable { mutableStateOf("") }
            NaarTheme {
                SearchScreen(state, query, { query = it }, {}, { _, _ -> })
            }
        }
    }

    private fun thumbnail(media: GalleryMedia) =
        compose.onNode(hasContentDescription(media.displayName) and hasClickAction())

    private fun awaitThumbnail(media: GalleryMedia) {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasContentDescription(media.displayName) and hasClickAction())
                .fetchSemanticsNodes().size == 1
        }
    }

    private fun media(id: Long, name: String, video: Boolean = false) = GalleryMedia(
        id = id,
        uri = Uri.parse("content://cum.nkds.naar.search-test/media/$id"),
        displayName = name,
        dateTaken = id,
        width = 32,
        height = 32,
        albumName = "Tests",
        albumId = "tests",
        type = if (video) MediaType.Video else MediaType.Image,
        mimeType = if (video) "video/mp4" else "image/jpeg",
    )
}
