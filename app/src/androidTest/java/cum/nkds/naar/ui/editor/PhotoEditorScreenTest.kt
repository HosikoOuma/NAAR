package cum.nkds.naar.ui.editor

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.ViewModelProvider
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.PhotoEditorActivity
import cum.nkds.naar.ExternalMediaActivity
import cum.nkds.naar.R
import cum.nkds.naar.localization.localizedString
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PhotoEditorScreenTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int, vararg arguments: Any) = context.localizedString(id, *arguments)

    private fun fixture() = File.createTempFile("editor-ui-", ".png", context.cacheDir).also { file ->
        val bitmap = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(Color.rgb(28, 64, 82))
            drawCircle(220f, 70f, 40f, Paint().apply { color = Color.rgb(255, 192, 70) })
            drawRect(0f, 160f, 320f, 240f, Paint().apply { color = Color.rgb(70, 135, 115) })
        }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    private fun intent(file: File) = Intent(context, PhotoEditorActivity::class.java)
        .putExtra(PhotoEditorViewModel.SOURCE_URI, Uri.fromFile(file).toString())
        .putExtra(PhotoEditorViewModel.SOURCE_NAME, file.name)

    private fun awaitPhoto() {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("photo_editor_canvas").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun cropDrawingUndoCompareAndActivityRecreationKeepTheEdit() {
        val file = fixture()
        try {
            ActivityScenario.launch<PhotoEditorActivity>(intent(file)).use { scenario ->
                lateinit var model: PhotoEditorViewModel
                scenario.onActivity { model = ViewModelProvider(it)[PhotoEditorViewModel::class.java] }
                awaitPhoto()
                compose.onNodeWithText(text(R.string.editor_crop)).performClick()
                compose.onNodeWithText("1:1").performClick()
                assertEquals(.75f, model.uiState.value.edit.crop.width, .0001f)
                scenario.recreate()
                awaitPhoto()
                assertEquals(.75f, model.uiState.value.edit.crop.width, .0001f)
                compose.onNodeWithText(text(R.string.editor_draw)).performClick()
                compose.onNodeWithTag("photo_editor_canvas").performTouchInput {
                    swipe(Offset(width * .4f, height * .4f), Offset(width * .6f, height * .6f))
                }
                assertEquals(1, model.uiState.value.edit.strokes.size)
                compose.onNodeWithContentDescription(text(R.string.editor_undo)).performClick()
                assertTrue(model.uiState.value.edit.strokes.isEmpty())
                compose.onNodeWithContentDescription(text(R.string.editor_redo)).performClick()
                assertEquals(1, model.uiState.value.edit.strokes.size)
                compose.onNodeWithText(text(R.string.editor_compare)).performClick()
                compose.onNodeWithText(text(R.string.editor_original)).assertIsDisplayed()
                compose.onNodeWithText(text(R.string.editor_compare)).performClick()
                compose.onNodeWithText(text(R.string.editor_original)).assertDoesNotExist()
                val screenshot = compose.onRoot().captureToImage().asAndroidBitmap()
                val reviewDirectory = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
                    ?.let(::File)?.apply { mkdirs() } ?: context.cacheDir
                try { reviewDirectory.resolve("photo-editor-review.png").outputStream().use {
                    screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)
                } } finally { screenshot.recycle() }
                compose.onNodeWithContentDescription(text(R.string.back)).performClick()
                compose.onNodeWithText(text(R.string.editor_discard_title)).assertIsDisplayed()
                compose.onNodeWithText(text(R.string.cancel)).performClick()
                compose.onNodeWithTag("photo_editor_canvas").assertIsDisplayed()
            }
        } finally { file.delete() }
    }

    @Test fun saveDialogExportsTheChosenSizeAsANewPngAndClosesTheEditor() {
        val file = fixture()
        val original = file.readBytes()
        var model: PhotoEditorViewModel? = null
        try {
            ActivityScenario.launch<PhotoEditorActivity>(intent(file)).use { scenario ->
                scenario.onActivity { model = ViewModelProvider(it)[PhotoEditorViewModel::class.java] }
                awaitPhoto()
                compose.onNodeWithText(text(R.string.editor_crop)).performClick()
                compose.onNodeWithText("1:1").performClick()
                compose.onNodeWithContentDescription(text(R.string.editor_save_copy)).performClick()
                compose.onNodeWithText("PNG").performClick()
                compose.onNodeWithText("75%").performClick()
                compose.onNodeWithText(text(R.string.media_info_pixels, 180, 180)).assertIsDisplayed()
                compose.onNodeWithText(text(R.string.editor_save)).performClick()
                compose.waitUntil(15_000) { model?.uiState?.value?.savedUri != null }
                assertTrue(original.contentEquals(file.readBytes()))
                val uri = model!!.uiState.value.savedUri!!
                context.contentResolver.openInputStream(uri)!!.use { input ->
                    val output = android.graphics.BitmapFactory.decodeStream(input)!!
                    try { assertEquals(180, output.width); assertEquals(180, output.height) } finally { output.recycle() }
                }
            }
        } finally {
            model?.uiState?.value?.savedUri?.let { context.contentResolver.delete(it, null, null) }
            file.delete()
        }
    }

    @Test fun viewerEditActionOpensTheEditorAndBackReturnsToThePhoto() {
        val original = fixture()
        val directory = context.cacheDir.resolve("updates").apply { mkdirs() }
        val file = File.createTempFile("editor-viewer-", ".png", directory)
        original.copyTo(file, overwrite = true)
        original.delete()
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
            val request = Intent(context, ExternalMediaActivity::class.java).apply {
                action = Intent.ACTION_SEND
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ActivityScenario.launch<ExternalMediaActivity>(request).use {
                compose.waitUntil(10_000) {
                    compose.onAllNodesWithTag("viewer_media").fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithContentDescription(text(R.string.editor_edit_photo)).assertDoesNotExist()
                compose.onNodeWithTag("viewer_media").performTouchInput {
                    swipeUp(startY = height * .65f, endY = height * .30f)
                }
                val wallpaper = compose.onNodeWithText(text(R.string.set_as_wallpaper)).assertIsDisplayed()
                val edit = compose.onNodeWithContentDescription(text(R.string.editor_edit_photo)).assertIsDisplayed()
                val wallpaperBounds = wallpaper.fetchSemanticsNode().boundsInRoot
                val editBounds = edit.fetchSemanticsNode().boundsInRoot
                assertTrue(editBounds.left >= wallpaperBounds.right)
                assertEquals(wallpaperBounds.center.y, editBounds.center.y, 1f)
                edit.performClick()
                awaitPhoto()
                compose.onNodeWithContentDescription(text(R.string.back)).performClick()
                compose.onNodeWithTag("viewer_media").assertIsDisplayed()
                compose.onNodeWithTag("media_details_sheet").assertDoesNotExist()
            }
        } finally { file.delete() }
    }
}
