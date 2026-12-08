package cum.nkds.naar.ui.components

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaType
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.Test

class MediaDetailsSheetTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
    private val createdUris = mutableListOf<Uri>()

    @After
    fun deleteFixtures() {
        createdUris.forEach { resolver.delete(it, null, null) }
    }

    private fun photo(): GalleryMedia {
        val name = "wallpaper-test-${System.nanoTime()}.png"
        val uri = requireNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/NAAR tests/")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }))
        createdUris += uri
        val bitmap = Bitmap.createBitmap(32, 48, Bitmap.Config.ARGB_8888)
        try {
            requireNotNull(resolver.openOutputStream(uri)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
        resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        return GalleryMedia(
            id = 1, uri = uri, displayName = name, dateTaken = 1_700_000_000_000L,
            width = 32, height = 48, albumName = "Tests", albumId = "tests",
            type = MediaType.Image, mimeType = "image/png",
        )
    }

    private fun requireWallpaperEditor(photo: GalleryMedia) {
        assumeNotNull(runCatching {
            WallpaperManager.getInstance(compose.activity).getCropAndSetWallpaperIntent(photo.uri)
        }.getOrNull())
    }

    @Test
    fun topActionOpensThePhotoInTheWallpaperEditorWithReadAccess() {
        val photo = photo()
        requireWallpaperEditor(photo)
        var launched: Intent? = null
        var showSheet by mutableStateOf(true)
        val context = object : ContextWrapper(compose.activity) {
            override fun startActivity(intent: Intent) { launched = intent }
        }
        compose.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                NaarTheme {
                    if (showSheet) MediaDetailsSheet(photo, onDismiss = { showSheet = false })
                }
            }
        }

        val action = compose.onNodeWithText("Set as wallpaper").assertIsDisplayed()
        assertTrue(action.fetchSemanticsNode().boundsInRoot.bottom < compose.onNodeWithText("Name").fetchSemanticsNode().boundsInRoot.top)
        compose.onNodeWithText("Location").performScrollTo()
        action.assertIsDisplayed().performClick()
        compose.runOnIdle {
            val intent = requireNotNull(launched)
            assertEquals(WallpaperManager.ACTION_CROP_AND_SET_WALLPAPER, intent.action)
            assertEquals(photo.uri, intent.data)
            assertEquals(photo.uri, intent.clipData!!.getItemAt(0).uri)
            assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            assertFalse(showSheet)
        }
        compose.onNodeWithText("Media information").assertDoesNotExist()
    }

    @Test
    fun anUnavailableWallpaperEditorKeepsTheInformationSheetOpen() {
        val photo = photo()
        requireWallpaperEditor(photo)
        var attempted = false
        var dismissed = false
        val context = object : ContextWrapper(compose.activity) {
            override fun startActivity(intent: Intent) {
                attempted = true
                throw ActivityNotFoundException("Wallpaper editor unavailable")
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                NaarTheme { MediaDetailsSheet(photo, onDismiss = { dismissed = true }) }
            }
        }

        compose.onNodeWithText("Set as wallpaper").performClick()
        compose.onNodeWithText("Media information").assertIsDisplayed()
        compose.runOnIdle {
            assertTrue(attempted)
            assertFalse(dismissed)
        }
    }

    @Test
    fun videosAndTrashedPhotosDoNotOfferWallpaperInstallation() {
        val photo = photo()
        var media by mutableStateOf(photo.copy(type = MediaType.Video, mimeType = "video/mp4"))
        compose.setContent { NaarTheme { MediaDetailsSheet(media, onDismiss = {}) } }
        compose.onNodeWithText("Media information").assertIsDisplayed()
        compose.onNodeWithText("Set as wallpaper").assertDoesNotExist()
        compose.onNodeWithContentDescription("Edit photo").assertDoesNotExist()
        compose.onNodeWithText("Edit video").assertIsDisplayed()

        compose.runOnIdle { media = photo.copy(isTrashed = true) }
        compose.onNodeWithText("Media information").assertIsDisplayed()
        compose.onNodeWithText("Set as wallpaper").assertDoesNotExist()
        compose.onNodeWithContentDescription("Edit photo").assertDoesNotExist()
        compose.onNodeWithText("Edit video").assertDoesNotExist()
        compose.runOnIdle { media = photo.copy(type = MediaType.Video, mimeType = "video/mp4", isTrashed = true) }
        compose.onNodeWithText("Edit video").assertDoesNotExist()
    }
}
