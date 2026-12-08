package cum.nkds.naar.ui.editor

import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.core.content.FileProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.Lifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.ExternalMediaActivity
import cum.nkds.naar.R
import cum.nkds.naar.VideoEditorActivity
import cum.nkds.naar.data.editor.PhotoFilter
import cum.nkds.naar.data.editor.PhotoCrop
import cum.nkds.naar.data.editor.VideoEditorRepository
import kotlinx.coroutines.runBlocking
import cum.nkds.naar.data.editor.VideoEdit
import cum.nkds.naar.data.editor.createEditorVideo
import cum.nkds.naar.localization.localizedString
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@androidx.annotation.OptIn(UnstableApi::class)
class VideoEditorScreenTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private fun text(id: Int, vararg arguments: Any) = context.localizedString(id, *arguments)

    private fun intent(file: File) = Intent(context, VideoEditorActivity::class.java)
        .putExtra(VideoEditorViewModel.SOURCE_URI, Uri.fromFile(file).toString())
        .putExtra(VideoEditorViewModel.SOURCE_NAME, file.name)

    private fun awaitVideo() {
        compose.waitUntil(10_000L) { compose.onAllNodesWithTag("video_editor_preview").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun trimGestureCanBeUndoneAndEditsSurviveRecreationWithDiscardConfirmation() {
        val file = createEditorVideo(context)
        try {
            ActivityScenario.launch<VideoEditorActivity>(intent(file)).use { scenario ->
                lateinit var model: VideoEditorViewModel
                scenario.onActivity { model = ViewModelProvider(it)[VideoEditorViewModel::class.java] }
                awaitVideo()
                compose.onNodeWithTag("video_editor_trim_range").performTouchInput {
                    swipe(Offset(10f, centerY), Offset(width * .25f, centerY), 500L)
                }
                compose.waitUntil(5000L) { model.uiState.value.edit.startMs > 100L && model.uiState.value.canUndo }
                val trimmed = model.uiState.value.edit
                compose.onNodeWithContentDescription(text(R.string.editor_undo)).performClick()
                assertEquals(VideoEdit(), model.uiState.value.edit)
                compose.onNodeWithContentDescription(text(R.string.editor_redo)).performClick()
                assertEquals(trimmed, model.uiState.value.edit)
                compose.onNodeWithText(text(R.string.video_editor_crop)).performClick()
                compose.onNodeWithContentDescription(text(R.string.editor_rotate)).performClick()
                compose.onNodeWithContentDescription(text(R.string.editor_flip_horizontal)).performClick()
                val changed = model.uiState.value.edit
                scenario.recreate()
                awaitVideo()
                assertEquals(changed, model.uiState.value.edit)
                compose.onNodeWithText(text(R.string.editor_compare)).performClick()
                compose.onNodeWithTag("video_editor_original").assertIsDisplayed()
                compose.onNodeWithText(text(R.string.editor_compare)).performClick()
                saveScreenshot("video-editor-review.png")
                compose.onNodeWithContentDescription(text(R.string.back)).performClick()
                compose.onNodeWithText(text(R.string.editor_discard_title)).assertIsDisplayed()
                compose.onNodeWithText(text(R.string.cancel)).performClick()
                compose.onNodeWithTag("video_editor_preview").assertIsDisplayed()
            }
        } finally { file.delete() }
    }

    @Test fun speedSoundAndFiltersAffectTheEditAndSaveExportsACopy() {
        val file = createEditorVideo(context)
        val original = file.readBytes()
        var model: VideoEditorViewModel? = null
        try {
            ActivityScenario.launch<VideoEditorActivity>(intent(file)).use { scenario ->
                scenario.onActivity { model = ViewModelProvider(it)[VideoEditorViewModel::class.java] }
                awaitVideo()
                compose.onNodeWithText(text(R.string.video_editor_playback)).performClick()
                val locale = ContextCompat.getContextForLanguage(context).resources.configuration.locales[0]
                compose.onNodeWithText("${java.text.NumberFormat.getNumberInstance(locale).format(.5f)}×").performClick()
                assertEquals(.5f, model!!.uiState.value.edit.speed)
                compose.onNodeWithContentDescription(text(R.string.video_editor_remove_audio)).performClick()
                assertTrue(model!!.uiState.value.edit.muted)
                compose.onNodeWithText(text(R.string.editor_filters)).performClick()
                compose.onNodeWithText(text(R.string.editor_filter_mono)).performClick()
                assertEquals(PhotoFilter.Mono, model!!.uiState.value.edit.filter)
                compose.onNodeWithContentDescription(text(R.string.editor_save_copy)).performClick()
                compose.onNodeWithText(text(R.string.video_editor_export_note)).assertIsDisplayed()
                compose.onNodeWithText(text(R.string.editor_save)).performClick()
                compose.waitUntil(45_000L) { model!!.uiState.value.savedUri != null || model!!.uiState.value.error != null }
                assertEquals(null, model!!.uiState.value.error)
                assertTrue(model!!.uiState.value.savedUri != null)
                assertTrue(original.contentEquals(file.readBytes()))
            }
        } finally {
            model?.uiState?.value?.savedUri?.let { context.contentResolver.delete(it, null, null) }
            file.delete()
        }
    }

    @Test fun externalVideoInformationOpensTheEditorAndBackReturnsToTheViewer() {
        val directory = context.cacheDir.resolve("updates").apply { mkdirs() }
        val file = createEditorVideo(context, withAudio = false, directory = directory)
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
            val request = Intent(context, ExternalMediaActivity::class.java).apply {
                action = Intent.ACTION_SEND
                type = "video/mp4"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ActivityScenario.launch<ExternalMediaActivity>(request).use {
                compose.waitUntil(10_000L) { compose.onAllNodesWithTag("viewer_media").fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithTag("viewer_media").performTouchInput {
                    swipeUp(startY = height * .65f, endY = height * .30f)
                }
                compose.onNodeWithText(text(R.string.video_editor_edit)).assertIsDisplayed().performClick()
                awaitVideo()
                compose.onNodeWithContentDescription(text(R.string.back)).performClick()
                compose.onNodeWithTag("viewer_media").assertIsDisplayed()
                compose.onNodeWithTag("media_details_sheet").assertDoesNotExist()
            }
        } finally { file.delete() }
    }

    @Test fun pausedPreviewRedrawsFiltersAndPlaybackStopsInTheBackground() {
        val file = createEditorVideo(context)
        try {
            ActivityScenario.launch<VideoEditorActivity>(intent(file)).use { scenario ->
                awaitVideo()
                lateinit var player: Player
                var sampleX = 0
                var sampleY = 0
                scenario.onActivity { activity ->
                    fun find(view: View): PlayerView? {
                        if (view is PlayerView) return view
                        if (view is ViewGroup) for (index in 0 until view.childCount) find(view.getChildAt(index))?.let { return it }
                        return null
                    }
                    val view = requireNotNull(find(activity.window.decorView))
                    player = requireNotNull(view.player)
                    val location = IntArray(2)
                    view.getLocationOnScreen(location)
                    sampleX = location[0] + view.width * 2 / 5
                    sampleY = location[1] + view.height / 2
                }
                fun frameMatches(monochrome: Boolean): Boolean {
                    val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return false
                    try {
                        val pixel = bitmap.getPixel(sampleX, sampleY)
                        val channels = listOf(android.graphics.Color.red(pixel), android.graphics.Color.green(pixel), android.graphics.Color.blue(pixel))
                        return channels.max() > 30 && if (monochrome) channels.max() - channels.min() < 15
                            else channels.max() - channels.min() > 40
                    } finally { bitmap.recycle() }
                }
                compose.waitUntil(10_000L) { frameMatches(monochrome = false) }
                compose.onNodeWithText(text(R.string.editor_filters)).performClick()
                compose.onNodeWithText(text(R.string.editor_filter_mono)).performClick()
                try { compose.waitUntil(10_000L) { frameMatches(monochrome = true) } }
                catch (error: AssertionError) { saveScreenshot("video-editor-preview-failure.png"); throw error }
                instrumentation.runOnMainSync { assertEquals(null, player.playerError) }
                saveScreenshot("video-editor-filters-review.png")
                compose.onNodeWithContentDescription(text(R.string.play_video)).performClick()
                compose.waitUntil(5000L) {
                    var playing = false
                    instrumentation.runOnMainSync { playing = player.isPlaying }
                    playing
                }
                scenario.moveToState(Lifecycle.State.CREATED)
                instrumentation.runOnMainSync { assertTrue(!player.isPlaying && !player.playWhenReady) }
            }
        } finally { file.delete() }
    }

    @Test fun cropCanBeResizedMovedUndoneRestoredAndExportedAsASquare() {
        val file = createEditorVideo(context, withAudio = false)
        var model: VideoEditorViewModel? = null
        try {
            ActivityScenario.launch<VideoEditorActivity>(intent(file)).use { scenario ->
                scenario.onActivity { model = ViewModelProvider(it)[VideoEditorViewModel::class.java] }
                awaitVideo()
                compose.onNodeWithText(text(R.string.video_editor_crop)).performClick()
                compose.onNodeWithText("1:1").performClick()
                val square = model!!.uiState.value.edit.crop
                assertEquals(PhotoCrop(.125f, 0f, .875f, 1f), square)
                compose.onNodeWithTag("video_editor_crop_frame").performTouchInput {
                    swipe(Offset(width * .125f + 2f, height * .02f), Offset(width * .25f, height * .16f), 500L)
                }
                val resized = model!!.uiState.value.edit.crop
                assertTrue(resized.width < square.width && resized.height < square.height)
                assertEquals(1f, 320f * resized.width / (240f * resized.height), .01f)
                compose.onNodeWithTag("video_editor_crop_frame").performTouchInput {
                    val x = (resized.left + resized.right) / 2f * width
                    val y = (resized.top + resized.bottom) / 2f * height
                    swipe(Offset(x, y), Offset(x + width * .07f, y + height * .05f), 500L)
                }
                val moved = model!!.uiState.value.edit.crop
                assertTrue(moved.left > resized.left + .02f)
                assertEquals(resized.width, moved.width, .0001f)
                assertEquals(resized.height, moved.height, .0001f)
                compose.onNodeWithContentDescription(text(R.string.editor_undo)).performClick()
                assertEquals(resized, model!!.uiState.value.edit.crop)
                compose.onNodeWithContentDescription(text(R.string.editor_redo)).performClick()
                assertEquals(moved, model!!.uiState.value.edit.crop)
                scenario.recreate()
                awaitVideo()
                assertEquals(moved, model!!.uiState.value.edit.crop)
                compose.onNodeWithTag("video_editor_crop_frame").assertIsDisplayed()
                saveScreenshot("video-editor-crop-review.png")
                compose.onNodeWithContentDescription(text(R.string.editor_reset_crop)).performClick()
                assertEquals(PhotoCrop(), model!!.uiState.value.edit.crop)
                compose.onNodeWithContentDescription(text(R.string.editor_undo)).performClick()
                assertEquals(moved, model!!.uiState.value.edit.crop)
                compose.onNodeWithText("1:1").performClick()
                compose.onNodeWithText(text(R.string.editor_filters)).performClick()
                compose.onNodeWithTag("video_editor_crop_frame").assertDoesNotExist()
                val frame = compose.onNodeWithTag("video_editor_frame").fetchSemanticsNode().boundsInRoot
                assertEquals(frame.width, frame.height, 1f)
                compose.onNodeWithContentDescription(text(R.string.editor_save_copy)).performClick()
                compose.onNodeWithText(text(R.string.media_info_pixels, 240, 240)).assertIsDisplayed()
                compose.onNodeWithText(text(R.string.editor_save)).performClick()
                compose.waitUntil(45_000L) { model!!.uiState.value.savedUri != null || model!!.uiState.value.error != null }
                assertEquals(null, model!!.uiState.value.error)
                val uri = requireNotNull(model!!.uiState.value.savedUri)
                val output = runBlocking { VideoEditorRepository(context).load(uri) }
                assertEquals(240, output.width)
                assertEquals(240, output.height)
            }
        } finally {
            model?.uiState?.value?.savedUri?.let { context.contentResolver.delete(it, null, null) }
            file.delete()
        }
    }

    @Test fun pausedCropPreviewShowsTheSelectedPixels() {
        val file = createEditorVideo(context, withAudio = false)
        val crop = PhotoCrop(.5f, .25f, 1f, .75f)
        val source = MediaMetadataRetriever().use { retriever ->
            retriever.setDataSource(context, Uri.fromFile(file))
            requireNotNull(retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST))
        }
        try {
            ActivityScenario.launch<VideoEditorActivity>(intent(file)).use { scenario ->
                awaitVideo()
                scenario.onActivity { ViewModelProvider(it)[VideoEditorViewModel::class.java].commit(VideoEdit(crop = crop)) }
                compose.waitForIdle()
                val bounds = compose.onNodeWithTag("video_editor_frame").fetchSemanticsNode().boundsInRoot
                compose.waitUntil(10_000L) {
                    val screenshot = instrumentation.uiAutomation.takeScreenshot() ?: return@waitUntil false
                    try {
                        listOf(.21f, .43f, .79f).all { x -> listOf(.21f, .43f, .79f).all { y ->
                            val expected = source.getPixel(((crop.left + x * crop.width) * source.width).toInt(),
                                ((crop.top + y * crop.height) * source.height).toInt())
                            val actual = screenshot.getPixel((bounds.left + x * bounds.width).toInt(), (bounds.top + y * bounds.height).toInt())
                            listOf<(Int) -> Int>(android.graphics.Color::red, android.graphics.Color::green, android.graphics.Color::blue)
                                .all { channel -> kotlin.math.abs(channel(expected) - channel(actual)) < 30 }
                        } }
                    } finally { screenshot.recycle() }
                }
                saveScreenshot("video-editor-cropped-preview-review.png")
            }
        } finally { source.recycle(); file.delete() }
    }

    private fun saveScreenshot(name: String) {
        compose.waitForIdle()
        val directory = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
            ?.let(::File)?.apply { mkdirs() } ?: context.cacheDir
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        try {
            directory.resolve(name).outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        } finally { bitmap.recycle() }
    }
}
