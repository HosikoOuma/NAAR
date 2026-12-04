package cum.nkds.naar.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewConfiguration
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaType
import cum.nkds.naar.ui.gallery.GalleryUiState
import cum.nkds.naar.ui.navigation.NaarNavigation
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ViewerInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun fixture(video: Boolean = false): GalleryMedia {
        val file = compose.activity.cacheDir.resolve(if (video) "viewer-test.mp4" else "viewer-test.png")
        if (!video) {
            val bitmap = Bitmap.createBitmap(32, 48, Bitmap.Config.ARGB_8888)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        return GalleryMedia(
            id = 1L,
            uri = Uri.fromFile(file),
            displayName = file.name,
            dateTaken = 1_700_000_000_000L,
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
        compose.onNodeWithText(media.displayName).assertIsDisplayed()
        val viewer = compose.onNode(hasContentDescription(media.displayName) and !hasClickAction())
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
                assertEquals(
                    "The returning grid must retain its top inset throughout the transition",
                    thumbnailTop,
                    thumbnail.fetchSemanticsNode().positionInRoot.y,
                    0.5f,
                )
                val exitingViewer = viewer.fetchSemanticsNode()
                assertEquals("The outgoing viewer must retain its full height", viewerHeight, exitingViewer.size.height)
                assertEquals("The outgoing viewer must not move vertically", viewerTop, exitingViewer.positionInRoot.y, 0.5f)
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
        compose.onNodeWithText(media.displayName).assertIsDisplayed()
        val bounds = compose.onNodeWithContentDescription(media.displayName).fetchSemanticsNode().boundsInRoot
        val titleBounds = compose.onNodeWithText(media.displayName).fetchSemanticsNode().boundsInRoot
        assertTrue("The filename belongs at the top", titleBounds.bottom < bounds.height / 4)
        awaitSystemBars(visible = true)

        tapMedia()
        compose.onNodeWithText(media.displayName).assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").assertDoesNotExist()
        awaitSystemBars(visible = false)
        assertEquals(bounds, compose.onNodeWithContentDescription(media.displayName).fetchSemanticsNode().boundsInRoot)

        tapMedia()
        compose.onNodeWithText(media.displayName).assertIsDisplayed()
        awaitSystemBars(visible = true)

        tapMedia()
        awaitSystemBars(visible = false)
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Gallery").assertIsDisplayed()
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
        compose.onNodeWithText(media.displayName).assertIsDisplayed()
        compose.onNodeWithContentDescription("Video position").assertIsDisplayed()

        tapMedia()
        compose.onNodeWithText(media.displayName).assertDoesNotExist()
        compose.onNodeWithContentDescription("Video position").assertDoesNotExist()
        awaitSystemBars(visible = false)

        tapMedia()
        compose.onNodeWithText(media.displayName).assertIsDisplayed()
        compose.onNodeWithContentDescription("Video position").assertIsDisplayed()
        awaitSystemBars(visible = true)
    }
}
