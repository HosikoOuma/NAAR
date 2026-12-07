package cum.nkds.naar.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewConfiguration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaType
import cum.nkds.naar.ui.gallery.GalleryUiState
import cum.nkds.naar.ui.navigation.NaarNavigation
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ViewerInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun fixture(video: Boolean = false, id: Long = 1L): GalleryMedia {
        val extension = if (video) "mp4" else "png"
        val file = compose.activity.cacheDir.resolve("viewer-test-$id.$extension")
        if (!video) {
            val bitmap = Bitmap.createBitmap(32, 48, Bitmap.Config.ARGB_8888)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        return GalleryMedia(
            id = id,
            uri = Uri.fromFile(file),
            displayName = file.name,
            // Keep gallery's newest-first ordering aligned with this fixture's ascending IDs.
            dateTaken = 1_700_000_000_000L - id,
            width = 32,
            height = 48,
            albumName = "Tests",
            albumId = "tests",
            type = if (video) MediaType.Video else MediaType.Image,
            mimeType = if (video) "video/mp4" else "image/png",
        )
    }

    private fun awaitSystemBars(visible: Boolean) {
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.runOnIdle {
                val insets = ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                insets != null &&
                    insets.isVisible(WindowInsetsCompat.Type.statusBars()) == visible &&
                    insets.isVisible(WindowInsetsCompat.Type.navigationBars()) == visible
            }
        }
    }

    private fun tapMedia() {
        compose.onRoot().performTouchInput { click(Offset(centerX, height * 0.35f)) }
        // The single-tap action waits to rule out the double-tap zoom gesture.
        compose.mainClock.advanceTimeBy(ViewConfiguration.getDoubleTapTimeout().toLong() + 1)
        compose.waitForIdle()
    }

    private fun showLibrary(media: GalleryMedia) {
        compose.activityRule.scenario.onActivity { it.enableEdgeToEdge() }
        compose.setContent {
            NaarTheme {
                NaarNavigation(GalleryUiState(hasPermission = true, media = listOf(media)), {})
            }
        }
    }

    private fun assertStableViewerTransition(media: GalleryMedia) {
        val thumbnail = compose.onNode(hasContentDescription(media.displayName) and hasClickAction())
        val thumbnailTop = thumbnail.fetchSemanticsNode().positionInRoot.y
        compose.mainClock.autoAdvance = false
        try {
            thumbnail.performTouchInput { click(center) }
            compose.mainClock.advanceTimeByFrame()
            assertEquals(
                "Opening the viewer must not move the outgoing grid vertically",
                thumbnailTop,
                thumbnail.fetchSemanticsNode().positionInRoot.y,
                0.5f,
            )
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(media.displayName)
        val viewer = compose.onNodeWithTag("viewer_media")
        val viewerNode = viewer.fetchSemanticsNode()
        val viewerHeight = viewerNode.size.height
        val viewerTop = viewerNode.positionInRoot.y
        tapMedia()
        awaitSystemBars(visible = false)

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
            repeat(6) {
                compose.mainClock.advanceTimeBy(32)
                val returningThumbnail = thumbnail.fetchSemanticsNode()
                val gridScale = returningThumbnail.boundsInRoot.width / returningThumbnail.size.width
                // Navigation scales destinations around the window center; compare their insets at that scale.
                val windowCenterY = viewerHeight / 2f
                assertEquals(
                    "The returning grid must retain its top inset throughout the transition",
                    windowCenterY + (thumbnailTop - windowCenterY) * gridScale,
                    returningThumbnail.positionInRoot.y,
                    0.5f,
                )
                val exitingViewer = viewer.fetchSemanticsNode()
                val viewerScale = exitingViewer.boundsInRoot.width / exitingViewer.size.width
                assertEquals("The outgoing viewer must retain its full height", viewerHeight, exitingViewer.size.height)
                assertEquals(
                    "The outgoing viewer must retain its top inset throughout the transition",
                    windowCenterY + (viewerTop - windowCenterY) * viewerScale,
                    exitingViewer.positionInRoot.y,
                    0.5f,
                )
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        awaitSystemBars(visible = true)
        assertEquals(thumbnailTop, thumbnail.fetchSemanticsNode().positionInRoot.y, 0.5f)
    }

    @Test
    fun galleryAndViewerKeepTheirVerticalBoundsDuringNavigation() {
        val media = fixture()
        showLibrary(media)
        assertStableViewerTransition(media)
    }

    @Test
    fun albumAndViewerKeepTheirVerticalBoundsDuringNavigation() {
        val media = fixture()
        showLibrary(media)
        compose.onNodeWithText("Albums").performTouchInput { click(center) }
        compose.onNodeWithText("Tests").performTouchInput { click(center) }
        assertStableViewerTransition(media)
    }

    @Test
    fun imageTapHidesAndRestoresChromeAndSystemBarsAndBackRestoresGallery() {
        val media = fixture()
        compose.activityRule.scenario.onActivity { it.enableEdgeToEdge() }
        compose.setContent {
            NaarTheme {
                NaarNavigation(GalleryUiState(hasPermission = true, media = listOf(media)), {})
            }
        }
        compose.onNodeWithContentDescription(media.displayName).performTouchInput { click(center) }
        compose.onNodeWithText(media.displayName).assertDoesNotExist()
        val viewer = compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(media.displayName)
        val bounds = viewer.fetchSemanticsNode().boundsInRoot
        val tagButton = compose.onNodeWithContentDescription("Tags").assertIsDisplayed()
        val tagBounds = tagButton.fetchSemanticsNode().boundsInRoot
        assertTrue("The Tags button belongs at the top", tagBounds.bottom < bounds.height / 4)
        tagButton.performClick()
        compose.onNodeWithText("Tag name").assertIsDisplayed()
        compose.onNodeWithText("Done").performClick()
        awaitSystemBars(visible = true)

        tapMedia()
        compose.onNodeWithContentDescription("Tags").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").assertDoesNotExist()
        awaitSystemBars(visible = false)
        assertEquals(bounds, viewer.fetchSemanticsNode().boundsInRoot)

        tapMedia()
        compose.onNodeWithContentDescription("Tags").assertIsDisplayed()
        awaitSystemBars(visible = true)

        tapMedia()
        awaitSystemBars(visible = false)
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNode(hasText("Media") and hasClickAction()).assertIsDisplayed()
        awaitSystemBars(visible = true)
    }

    @Test
    fun videoTapTogglesControlsEvenWhenMediaIsUnavailable() {
        val media = fixture(video = true)
        compose.activityRule.scenario.onActivity { it.enableEdgeToEdge() }
        compose.setContent {
            NaarTheme(darkTheme = true) {
                ViewerScreen(listOf(media), isLoading = false, mediaIndex = 0, onBack = {})
            }
        }
        compose.onNodeWithContentDescription("Video position").assertIsDisplayed()
        compose.onRoot().performTouchInput { doubleClick(Offset(centerX, height * 0.35f)) }
        compose.onNodeWithContentDescription("Tags").assertIsDisplayed()
        compose.onNodeWithContentDescription("Video position").assertIsDisplayed()

        tapMedia()
        compose.onNodeWithContentDescription("Tags").assertDoesNotExist()
        compose.onNodeWithContentDescription("Video position").assertDoesNotExist()
        awaitSystemBars(visible = false)

        tapMedia()
        compose.onNodeWithContentDescription("Tags").assertIsDisplayed()
        compose.onNodeWithContentDescription("Video position").assertIsDisplayed()
        awaitSystemBars(visible = true)
    }

    @Test
    fun swipingUpOpensInformationAndKeepsTheWallpaperActionVisible() {
        val media = fixture()
        compose.setContent {
            NaarTheme(darkTheme = true) {
                ViewerScreen(listOf(media), isLoading = false, mediaIndex = 0, onBack = {})
            }
        }
        compose.onNodeWithContentDescription("Media information").assertDoesNotExist()
        val viewerHeight = compose.onNodeWithTag("viewer_media").fetchSemanticsNode().boundsInRoot.height
        swipeUpForInformation()
        compose.onNodeWithText("Media information").assertIsDisplayed()
        assertTrue(
            "The sheet must open from the bottom with media still visible above it",
            compose.onNodeWithText("Media information").fetchSemanticsNode().boundsInRoot.top > viewerHeight * 0.15f,
        )
        compose.onNodeWithText("Set as wallpaper").assertIsDisplayed()
        compose.onNodeWithText("image/png").assertIsDisplayed()
        compose.onNodeWithText("32 × 48 px").assertIsDisplayed()
        compose.onNodeWithText("File size").assertIsDisplayed()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            instrumentation.targetContext.cacheDir.resolve("viewer-information-sheet.png").outputStream().use {
                screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        } finally { screenshot.recycle() }
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Media information").assertDoesNotExist()
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(media.displayName)
    }

    private fun swipeUpForInformation() {
        compose.onNodeWithTag("viewer_media").performTouchInput {
            swipeUp(startY = height * 0.65f, endY = height * 0.30f, durationMillis = 400)
        }
    }

    @Test
    fun informationCanOpenWithHiddenControlsAndRestoresThemOnDismissal() {
        val media = fixture()
        compose.activityRule.scenario.onActivity { it.enableEdgeToEdge() }
        compose.setContent {
            NaarTheme(darkTheme = true) { ViewerScreen(listOf(media), false, 0, onBack = {}) }
        }
        tapMedia()
        awaitSystemBars(visible = false)
        swipeUpForInformation()
        compose.onNodeWithText("Media information").assertIsDisplayed()
        compose.onNodeWithText("Set as wallpaper").assertIsDisplayed()
        awaitSystemBars(visible = true)
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Media information").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").assertDoesNotExist()
        awaitSystemBars(visible = false)
    }

    @Test
    fun horizontalPagingThenSwipingUpShowsTheNewMediaInformation() {
        val first = fixture()
        val second = fixture(id = 2).copy(mimeType = "image/jpeg")
        compose.setContent {
            NaarTheme { ViewerScreen(listOf(first, second), false, 0, onBack = {}) }
        }
        compose.onNodeWithTag("viewer_media").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(second.displayName)
        compose.onNodeWithText("Media information").assertDoesNotExist()
        swipeUpForInformation()
        compose.onNodeWithText("image/jpeg").assertIsDisplayed()
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(second.displayName)
    }

    @Test
    fun draggingTheInformationSheetDownKeepsTheViewerOpen() {
        val media = fixture()
        var backCalls = 0
        compose.setContent {
            NaarTheme { ViewerScreen(listOf(media), false, 0, onBack = { backCalls++ }) }
        }
        swipeUpForInformation()
        compose.onNodeWithTag("media_details_sheet").performTouchInput {
            swipeDown(startY = height * 0.08f, endY = height * 0.82f, durationMillis = 400)
        }
        compose.onNodeWithText("Media information").assertDoesNotExist()
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(media.displayName)
        compose.runOnIdle { assertEquals(0, backCalls) }
    }

    @Test
    fun movingMediaToTrashRequiresConfirmation() {
        val media = fixture()
        var trashed: GalleryMedia? = null
        compose.setContent {
            NaarTheme(darkTheme = true) {
                ViewerScreen(
                    media = listOf(media),
                    isLoading = false,
                    mediaIndex = 0,
                    onBack = {},
                    onMoveToTrash = { trashed = it },
                )
            }
        }

        compose.onNodeWithContentDescription("Delete").performTouchInput { click(center) }
        compose.onNodeWithText(
            "Move “${media.displayName}” to the trash? You can restore it later from the Trash tab.",
        ).assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertNull(trashed) }

        compose.onNodeWithContentDescription("Delete").performTouchInput { click(center) }
        compose.onNodeWithText("Move").performClick()
        compose.runOnIdle { assertEquals(media, trashed) }
    }

    @Test
    fun trashedMediaOffersRestoreAndConfirmedPermanentDeletion() {
        val media = fixture().copy(isTrashed = true)
        var restored: GalleryMedia? = null
        var permanentlyDeleted: GalleryMedia? = null
        compose.setContent {
            NaarTheme(darkTheme = true) {
                ViewerScreen(
                    media = listOf(media),
                    isLoading = false,
                    mediaIndex = 0,
                    onBack = {},
                    onRestoreFromTrash = { restored = it },
                    onDeleteTrashedMedia = { permanentlyDeleted = it },
                )
            }
        }

        compose.onNodeWithContentDescription("Restore").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(media, restored) }

        compose.onNodeWithContentDescription("Delete").performClick()
        compose.onNodeWithText(
            "“${media.displayName}” will be permanently deleted and cannot be restored.",
        ).assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertNull(permanentlyDeleted) }

        compose.onNodeWithContentDescription("Delete").performClick()
        compose.onNodeWithText("Delete permanently").performClick()
        compose.runOnIdle { assertEquals(media, permanentlyDeleted) }
    }

    @Test
    fun deletingViewedMediaAdvancesToTheNextItem() {
        val first = fixture(id = 1L).copy(isTrashed = true)
        val next = fixture(id = 2L).copy(isTrashed = true)
        var media by mutableStateOf(listOf(first, next))
        compose.setContent {
            NaarTheme(darkTheme = true) {
                ViewerScreen(
                    media = media,
                    isLoading = false,
                    mediaIndex = 0,
                    onBack = {},
                    onDeleteTrashedMedia = { deleted -> media = media.filterNot { it.key == deleted.key } },
                )
            }
        }

        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(first.displayName)
        compose.onNodeWithContentDescription("Delete").performClick()
        compose.onNodeWithText("Delete permanently").performClick()
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(next.displayName)
    }

    @Test
    fun deletingTheLastViewedItemMovesBackToThePreviousItem() {
        val previous = fixture(id = 1L).copy(isTrashed = true)
        val last = fixture(id = 2L).copy(isTrashed = true)
        var media by mutableStateOf(listOf(previous, last))
        compose.setContent {
            NaarTheme(darkTheme = true) {
                ViewerScreen(
                    media = media,
                    isLoading = false,
                    mediaIndex = 1,
                    onBack = {},
                    onDeleteTrashedMedia = { deleted -> media = media.filterNot { it.key == deleted.key } },
                )
            }
        }

        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(last.displayName)
        compose.onNodeWithContentDescription("Delete").performClick()
        compose.onNodeWithText("Delete permanently").performClick()
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(previous.displayName)
    }

    private fun assertMovingToTrashAdvances(openedIndex: Int, expectedIndex: Int) {
        val items = (1L..3L).map { fixture(id = it) }
        val selected = items[openedIndex]
        var state by mutableStateOf(GalleryUiState(hasPermission = true, media = items))
        var requestedMedia: GalleryMedia? = null
        compose.setContent {
            NaarTheme {
                NaarNavigation(
                    uiState = state,
                    onRequestPermission = {},
                    onTrashMedia = { requestedMedia = it },
                )
            }
        }

        compose.onNode(hasContentDescription(selected.displayName) and hasClickAction()).performClick()
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(selected.displayName)
        compose.onNodeWithContentDescription("Delete").performClick()
        compose.onNodeWithText("Move").performClick()
        compose.runOnIdle { assertEquals(selected, requestedMedia) }
        // A request alone must not change pages: Android can still cancel it.
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(selected.displayName)

        // Apply the catalogue refresh that follows successful system confirmation.
        compose.runOnIdle {
            state = GalleryUiState(
                hasPermission = true,
                media = items.filterNot { it.key == selected.key },
                trashedMedia = listOf(selected.copy(isTrashed = true)),
            )
        }

        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(items[expectedIndex].displayName)
        compose.onNodeWithContentDescription("Restore").assertDoesNotExist()
    }

    @Test
    fun movingAMiddleItemToTrashOpensTheNextItemInTheGallery() {
        assertMovingToTrashAdvances(openedIndex = 1, expectedIndex = 2)
    }

    @Test
    fun movingTheLastItemToTrashOpensThePreviousItemInTheGallery() {
        assertMovingToTrashAdvances(openedIndex = 2, expectedIndex = 1)
    }

    @Test
    fun movingTheOnlyItemToTrashReturnsToTheGallery() {
        val item = fixture()
        var state by mutableStateOf(GalleryUiState(hasPermission = true, media = listOf(item)))
        compose.setContent {
            NaarTheme {
                NaarNavigation(
                    uiState = state,
                    onRequestPermission = {},
                    onTrashMedia = { selected ->
                        state = GalleryUiState(
                            hasPermission = true,
                            trashedMedia = listOf(selected.copy(isTrashed = true)),
                        )
                    },
                )
            }
        }

        compose.onNode(hasContentDescription(item.displayName) and hasClickAction()).performClick()
        compose.onNodeWithContentDescription("Delete").performClick()
        compose.onNodeWithText("Move").performClick()
        compose.onNodeWithText("No photos or videos yet").assertIsDisplayed()
        compose.onNode(hasText("Media") and hasClickAction()).assertIsDisplayed()
    }
}
