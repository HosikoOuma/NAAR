package cum.nkds.naar.ui.screens

import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Gainmap
import android.net.Uri
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import coil.imageLoader
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaType
import cum.nkds.naar.ui.gallery.GalleryUiState
import cum.nkds.naar.ui.navigation.NaarNavigation
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class ViewerHdrTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun firstUncachedHdrPhotoEnablesHdrWithoutPagingAndRestoresSdrOnExit() {
        assumeTrue(Build.VERSION.SDK_INT >= 34)
        val hdr = fixture(hdr = true)
        val sdr = fixture(hdr = false)
        val items = listOf(hdr, sdr)
        val originalMode = compose.activity.window.colorMode
        compose.activity.imageLoader.memoryCache?.clear()
        try {
            compose.setContent {
                NaarTheme {
                    NaarNavigation(GalleryUiState(hasPermission = true, media = items), {})
                }
            }
            compose.onNode(hasContentDescription(hdr.displayName) and hasClickAction()).performClick()
            awaitMode(ActivityInfo.COLOR_MODE_HDR)
            compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(hdr.displayName)

            compose.onNodeWithTag("viewer_media")
                .performTouchInput { swipeLeft() }
            compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(sdr.displayName)
            awaitMode(originalMode)
            compose.onNodeWithTag("viewer_media")
                .performTouchInput { swipeRight() }
            compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(hdr.displayName)
            awaitMode(ActivityInfo.COLOR_MODE_HDR)

            compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
            awaitMode(originalMode)
        } finally {
            items.forEach { File(requireNotNull(it.uri.path)).delete() }
        }
    }

    private fun awaitMode(mode: Int) {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.runOnIdle { compose.activity.window.colorMode == mode }
        }
        compose.runOnIdle { assertEquals(mode, compose.activity.window.colorMode) }
    }

    private fun fixture(hdr: Boolean): GalleryMedia {
        val file = File.createTempFile(if (hdr) "hdr-first-open-" else "sdr-first-open-", ".jpg", compose.activity.cacheDir)
        val bitmap = Bitmap.createBitmap(64, 96, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }
        val gainmap = Bitmap.createBitmap(32, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        try {
            if (hdr) bitmap.gainmap = Gainmap(gainmap).apply {
                setRatioMin(1f, 1f, 1f)
                setRatioMax(4f, 4f, 4f)
                setDisplayRatioForFullHdr(4f)
            }
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        } finally {
            bitmap.recycle()
            gainmap.recycle()
        }
        return GalleryMedia(
            id = if (hdr) 1 else 2, uri = Uri.fromFile(file), displayName = file.name,
            dateTaken = if (hdr) 2 else 1, width = 64, height = 96, albumName = "Tests", albumId = "tests",
            type = MediaType.Image, mimeType = "image/jpeg",
        )
    }
}
