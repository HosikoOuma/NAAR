package cum.nkds.naar.ui.navigation

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.NaarApplication
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaType
import cum.nkds.naar.data.tags.Tag
import cum.nkds.naar.ui.gallery.GalleryUiState
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class ShuffleNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val preferences = (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as NaarApplication)
        .galleryPreferences
    private var originalShowShuffle = true

    @Before
    fun enableShuffle() {
        originalShowShuffle = preferences.showShuffleButton.value
        preferences.setShowShuffleButton(true)
    }

    @After
    fun restorePreferences() {
        preferences.setShowShuffleButton(originalShowShuffle)
    }

    @Test
    fun galleryShuffleIncludesOnlyFilteredTaggedMediaAndRestoresItsOrder() {
        val photos = (1L..5L).map { media(it, "saved-$it.jpg") }
        val video = media(6, "saved-video.mp4").copy(type = MediaType.Video, mimeType = "video/mp4")
        val tagged = photos + video
        val restoration = StateRestorationTester(compose)
        showLibrary(
            GalleryUiState(
                hasPermission = true,
                media = tagged + media(7, "outside.jpg"),
                visibleMedia = tagged,
                tags = listOf(Tag("saved", "Saved", 0)),
                selectedTagId = "saved",
                mediaTags = tagged.associate { it.key to setOf("saved") },
            ),
            restoration,
        )
        compose.onNodeWithContentDescription("Sort and filter").performClick()
        compose.onNode(hasText("Photos only") and hasClickAction()).performClick()
        openShuffle()

        val order = readViewerOrder(photos.size)
        assertEquals(photos.map { it.displayName }.toSet(), order.toSet())
        restoration.emulateSavedInstanceStateRestore()
        awaitPosition(photos.size, photos.size)
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(order.last())
        for (index in order.lastIndex - 1 downTo 0) {
            swipeViewer(forward = false)
            awaitPosition(index + 1, photos.size)
            compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(order[index])
        }

        compose.onNodeWithContentDescription("Back").performClick()
        awaitShuffleButton()
        compose.onNode(hasContentDescription(photos[1].displayName) and hasClickAction()).performClick()
        awaitPosition(2, photos.size)
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(photos[1].displayName)
    }

    @Test
    fun folderShuffleStaysWithinTheFolderAfterRestoration() {
        val photos = listOf(media(1, "folder-one.jpg"), media(2, "folder-two.jpg"))
        val outside = media(3, "outside.jpg").copy(albumId = "other", albumName = "Other")
        val restoration = StateRestorationTester(compose)
        showLibrary(GalleryUiState(hasPermission = true, media = photos + outside), restoration)
        selectTab("Albums")
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Camera")).fetchSemanticsNodes().size == 1 }
        compose.onNodeWithText("Camera").performClick()
        openShuffle()
        val order = readViewerOrder(photos.size)
        assertEquals(photos.map { it.displayName }.toSet(), order.toSet())
        restoration.emulateSavedInstanceStateRestore()
        awaitPosition(2, 2)
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(order.last())
        swipeViewer(forward = false)
        awaitPosition(1, 2)
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(order.first())
    }

    @Test
    fun searchAndTrashShuffleUseTheirOwnCollections() {
        val matches = listOf(media(1, "trip-one.jpg"), media(2, "trip-two.jpg"))
        val trash = listOf(media(4, "trash-one.jpg"), media(5, "trash-two.jpg")).map { it.copy(isTrashed = true) }
        val restoration = StateRestorationTester(compose)
        showLibrary(GalleryUiState(hasPermission = true, media = matches + media(3, "outside.jpg"), trashedMedia = trash), restoration)
        selectTab("Search")
        compose.onNodeWithContentDescription("Shuffle media").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextInput("trip")
        compose.onNode(hasSetTextAction()).performImeAction()
        openShuffle()
        val order = readViewerOrder(matches.size)
        assertEquals(matches.map { it.displayName }.toSet(), order.toSet())
        restoration.emulateSavedInstanceStateRestore()
        awaitPosition(2, 2)
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(order.last())
        compose.onNodeWithContentDescription("Back").performClick()
        selectTab("Trash")
        openShuffle()
        assertEquals(trash.map { it.displayName }.toSet(), readViewerOrder(trash.size).toSet())
        compose.onNodeWithContentDescription("Restore").assertIsDisplayed()
    }

    @Test
    fun shuffleButtonHidesDuringSelectionAndCanBeDisabledInSettings() {
        val photo = media(1, "photo.jpg")
        val restoration = StateRestorationTester(compose)
        showLibrary(GalleryUiState(hasPermission = true, media = listOf(photo)), restoration)
        awaitShuffleButton()
        compose.onNode(hasContentDescription(photo.displayName) and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnLongClick) { it() }
        compose.onNodeWithContentDescription("Shuffle media").assertDoesNotExist()
        compose.onNodeWithContentDescription("Clear selection").performClick()
        awaitShuffleButton()

        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Show shuffle button").performClick()
        compose.runOnIdle { assertEquals(false, preferences.showShuffleButton.value) }
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithContentDescription("Shuffle media").assertDoesNotExist()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithContentDescription("Shuffle media").assertDoesNotExist()
        selectTab("Albums")
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Camera")).fetchSemanticsNodes().size == 1 }
        compose.onNodeWithText("Camera").performClick()
        compose.onNodeWithContentDescription("Shuffle media").assertDoesNotExist()

        compose.runOnIdle { preferences.setShowShuffleButton(true) }
        awaitShuffleButton()
    }

    @Test
    fun emptyGalleryDoesNotShowShuffleButton() {
        showLibrary(GalleryUiState(hasPermission = true))
        compose.onNodeWithContentDescription("Shuffle media").assertDoesNotExist()
    }

    private fun showLibrary(state: GalleryUiState, restoration: StateRestorationTester? = null) {
        val content: @Composable () -> Unit = { NaarTheme { NaarNavigation(state, {}) } }
        if (restoration == null) compose.setContent(content) else restoration.setContent(content)
    }

    private fun selectTab(name: String) = compose.onNode((hasText(name) or hasContentDescription(name)) and hasClickAction()).performClick()

    private fun awaitShuffleButton() {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasContentDescription("Shuffle media")).fetchSemanticsNodes().size == 1
        }
        compose.onNodeWithContentDescription("Shuffle media").assertIsDisplayed()
    }

    private fun openShuffle() {
        awaitShuffleButton()
        compose.onNodeWithContentDescription("Shuffle media").performClick()
    }

    private fun awaitPosition(index: Int, count: Int) {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("$index of $count", substring = true)).fetchSemanticsNodes().size == 1
        }
    }

    private fun readViewerOrder(count: Int): List<String> = (1..count).map { index ->
        if (index > 1) swipeViewer(forward = true)
        awaitPosition(index, count)
        compose.onNodeWithTag("viewer_media").fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription].single()
    }

    private fun swipeViewer(forward: Boolean) {
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange))
            .performTouchInput { if (forward) swipeLeft() else swipeRight() }
    }

    private fun media(id: Long, name: String): GalleryMedia {
        val file = compose.activity.cacheDir.resolve("shuffle-$id.png")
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
            albumName = "Camera",
            albumId = "camera",
            type = MediaType.Image,
            mimeType = "image/png",
        )
    }
}
