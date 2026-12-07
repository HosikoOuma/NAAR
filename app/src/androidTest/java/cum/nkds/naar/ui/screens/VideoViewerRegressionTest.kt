package cum.nkds.naar.ui.screens

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.content.pm.PackageManager
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaType
import cum.nkds.naar.R
import cum.nkds.naar.ui.theme.NaarTheme
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

@androidx.annotation.OptIn(UnstableApi::class)
class VideoViewerRegressionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val files = mutableListOf<File>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @After fun cleanUp() { files.forEach { it.delete() } }

    @Test
    fun cancellingASwipeAcrossThePageBoundaryKeepsTheCurrentPlayer() {
        val items = showVideos()
        val originalPlayer = awaitPlayer(items[0])
        compose.onRoot().performTouchInput {
            down(Offset(width * 0.85f, height * 0.4f))
            moveTo(Offset(width * 0.2f, height * 0.4f), 500)
        }
        compose.waitForIdle()
        compose.onRoot().performTouchInput {
            moveTo(Offset(width * 0.85f, height * 0.4f), 500)
            cancel()
        }
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(items[0].displayName)
        assertSame("A cancelled swipe must not release and rebuild the video player", originalPlayer, awaitPlayer(items[0]))
        assertVisibleVideoFrame(items[0])
    }

    @Test
    fun pictureInPictureControlStaysVisibleWhileSwipingBetweenVideos() {
        assumeTrue(compose.activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE))
        val items = showVideos()
        awaitPlayer(items[0])
        val pictureInPictureButton = compose.onNodeWithContentDescription(
            compose.activity.getString(R.string.picture_in_picture),
        )
        pictureInPictureButton.assertIsDisplayed()

        compose.onRoot().performTouchInput {
            down(Offset(width * 0.85f, height * 0.4f))
            moveTo(Offset(width * 0.2f, height * 0.4f), 500)
        }

        pictureInPictureButton.assertIsDisplayed()
        compose.onRoot().performTouchInput { cancel() }
    }

    @Test
    fun pagingBetweenRealVideosAndSeekingDoesNotLosePlayback() {
        val items = showVideos()
        val firstPlayer = awaitPlayer(items[0])
        assertVisibleVideoFrame(items[0])
        compose.onNodeWithContentDescription("Video position").performTouchInput {
            swipe(Offset(width * 0.2f, centerY), Offset(width * 0.6f, centerY), 350)
        }
        compose.waitUntil(5_000) { onMain { firstPlayer.currentPosition >= 5_000L } }
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(items[0].displayName)
        val positionBeforePaging = onMain { firstPlayer.currentPosition }
        swipeVideo(left = true)
        awaitPlayer(items[1])
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(items[1].displayName)
        assertVisibleVideoFrame(items[1])
        swipeVideo(left = false)
        val restoredPlayer = awaitPlayer(items[0])
        compose.waitUntil(5_000) { onMain { restoredPlayer.currentPosition >= positionBeforePaging - 500L } }
        assertVisibleVideoFrame(items[0])
    }

    @Test
    fun informationSheetPausesAndResumesTheSameVideoPlayer() {
        val items = showVideos()
        val player = awaitPlayer(items[0])
        val position = onMain { player.currentPosition }
        compose.onNodeWithTag("viewer_media").performTouchInput {
            swipeUp(startY = height * 0.65f, endY = height * 0.30f, durationMillis = 400)
        }
        compose.onNodeWithText("Media information").assertIsDisplayed()
        compose.onNodeWithText("video/mp4").assertIsDisplayed()
        compose.onNodeWithText("Set as wallpaper").assertDoesNotExist()
        compose.waitUntil(5_000) { onMain { !player.isPlaying && !player.playWhenReady } }
        compose.onNodeWithText("Done").performClick()
        assertSame(player, awaitPlayer(items[0]))
        compose.waitUntil(5_000) { onMain { player.currentPosition >= position } }
        assertVisibleVideoFrame(items[0])
    }

    @Test
    fun repeatHasAContrastingFillInBothThemesAndUpdatesThePlayer() {
        val item = video(1, 80)
        var darkTheme by mutableStateOf(true)
        compose.setContent {
            NaarTheme(darkTheme = darkTheme) {
                ViewerScreen(listOf(item), isLoading = false, mediaIndex = 0, onBack = {})
            }
        }
        val player = awaitPlayer(item)
        val button = compose.onNodeWithContentDescription(compose.activity.getString(R.string.repeat_video))
        repeat(2) {
            button.assertIsOff()
            val inactive = button.captureToImage().toPixelMap()
            val inactiveLuminance = inactive[inactive.width / 4, inactive.height / 2].luminance()
            button.performClick().assertIsOn()
            compose.runOnIdle { assertEquals(Player.REPEAT_MODE_ONE, player.repeatMode) }

            val active = button.captureToImage().toPixelMap()
            val activeLuminance = active[active.width / 4, active.height / 2].luminance()
            assertTrue("Enabled repeat must have a visibly different fill", activeLuminance > inactiveLuminance + 0.5f)
            var darkIconPixels = 0
            for (y in active.height / 4 until active.height * 3 / 4) {
                for (x in active.width * 2 / 5 until active.width * 3 / 5) {
                    if (active[x, y].luminance() < 0.1f) darkIconPixels++
                }
            }
            assertTrue("The repeat icon must contrast with its active fill", darkIconPixels > 30)

            button.performClick().assertIsOff()
            compose.runOnIdle { assertEquals(Player.REPEAT_MODE_OFF, player.repeatMode) }
            val disabled = button.captureToImage().toPixelMap()
            val disabledLuminance = disabled[disabled.width / 4, disabled.height / 2].luminance()
            assertTrue("Disabling repeat must remove its active fill", disabledLuminance < activeLuminance - 0.5f)
            compose.runOnIdle { darkTheme = false }
        }
    }

    @Test
    fun videoControlsCanSkipTenSecondsAndChangePlaybackSpeed() {
        val item = video(1, 80)
        compose.setContent {
            NaarTheme(darkTheme = true) {
                ViewerScreen(listOf(item), isLoading = false, mediaIndex = 0, onBack = {})
            }
        }
        val player = awaitPlayer(item)
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.pause_video)).performClick()
        compose.waitUntil(5_000) { onMain { !player.isPlaying } }

        compose.onNodeWithContentDescription(compose.activity.getString(R.string.forward_10_seconds)).performClick()
        compose.waitUntil(5_000) { onMain { player.currentPosition >= 9_500L } }
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.rewind_10_seconds)).performClick()
        compose.waitUntil(5_000) { onMain { player.currentPosition <= 1_500L } }

        compose.onNodeWithContentDescription(
            compose.activity.getString(R.string.playback_speed_current, "1×"),
        ).performClick()
        compose.onNodeWithText("2×").performClick()
        compose.waitUntil(5_000) { onMain { kotlin.math.abs(player.playbackParameters.speed - 2f) < 0.01f } }
    }

    private fun showVideos(): List<GalleryMedia> {
        val items = listOf(video(1, 80), video(2, 140))
        compose.setContent {
            NaarTheme(darkTheme = true) {
                ViewerScreen(items, isLoading = false, mediaIndex = 0, onBack = {})
            }
        }
        return items
    }

    private fun swipeVideo(left: Boolean) {
        compose.onRoot().performTouchInput {
            val start = if (left) 0.85f else 0.15f
            swipe(Offset(width * start, height * 0.4f), Offset(width * (1f - start), height * 0.4f), 400)
        }
    }

    private fun awaitPlayer(media: GalleryMedia): Player {
        var result: Player? = null
        compose.waitUntil(10_000) {
            result = onMain {
                fun find(view: View): PlayerView? {
                    if (view is PlayerView && view.player?.currentMediaItem?.localConfiguration?.uri == media.uri) return view
                    if (view is ViewGroup) for (index in 0 until view.childCount) find(view.getChildAt(index))?.let { return it }
                    return null
                }
                find(compose.activity.window.decorView)?.player
            }
            onMain { result?.isPlaying == true }
        }
        return requireNotNull(result)
    }

    private fun assertVisibleVideoFrame(media: GalleryMedia) {
        val expectedRed = if (media.id == 1L) 75 else 144
        compose.waitUntil(5_000) {
            val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return@waitUntil false
            try {
                val pixel = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
                kotlin.math.abs(android.graphics.Color.red(pixel) - expectedRed) < 25
            } finally { bitmap.recycle() }
        }
    }

    private fun <T> onMain(block: () -> T): T {
        val result = AtomicReference<T>()
        instrumentation.runOnMainSync { result.set(block()) }
        return result.get()
    }

    /** Private silent clips exercise real decoding, without reading the user's library. */
    private fun video(id: Long, luma: Int): GalleryMedia {
        val file = File.createTempFile("viewer-regression-$id-", ".mp4", compose.activity.cacheDir)
        files += file
        val width = 320
        val height = 240
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, 10)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val info = MediaCodec.BufferInfo()
        val frame = ByteArray(width * height * 3 / 2) { if (it < width * height) luma.toByte() else 128.toByte() }
        var track = -1
        var started = false
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            for (index in 0..300) {
                val input = codec.dequeueInputBuffer(5_000_000)
                check(input >= 0)
                val end = index == 300
                if (!end) requireNotNull(codec.getInputBuffer(input)).apply { clear(); put(frame) }
                codec.queueInputBuffer(input, 0, if (end) 0 else frame.size, index * 100_000L,
                    if (end) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                while (true) {
                    val output = codec.dequeueOutputBuffer(info, if (end) 5_000_000 else 10_000)
                    when {
                        output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            track = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            started = true
                        }
                        output >= 0 -> {
                            if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                                muxer.writeSampleData(track, requireNotNull(codec.getOutputBuffer(output)), info)
                            }
                            val finished = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            codec.releaseOutputBuffer(output, false)
                            if (finished) break
                        }
                        output == MediaCodec.INFO_TRY_AGAIN_LATER -> { check(!end); break }
                    }
                }
            }
        } finally {
            codec.release()
            if (started) muxer.stop()
            muxer.release()
        }
        return GalleryMedia(
            id = id, uri = Uri.fromFile(file), displayName = file.name, dateTaken = id,
            width = width, height = height, albumName = "Tests", albumId = "tests",
            type = MediaType.Video, mimeType = "video/mp4", durationMs = 30_000L,
        )
    }
}
