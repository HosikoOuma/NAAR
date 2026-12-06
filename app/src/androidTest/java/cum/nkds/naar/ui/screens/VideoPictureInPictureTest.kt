package cum.nkds.naar.ui.screens

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.MainActivity
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaType
import cum.nkds.naar.ui.components.VideoPictureInPictureState
import cum.nkds.naar.ui.theme.NaarTheme
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@androidx.annotation.OptIn(UnstableApi::class)
class VideoPictureInPictureTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private var videoFile: File? = null
    private var originalAccessibilityFlags: Int? = null
    private var fullscreenWidth = 0
    private var fullscreenHeight = 0

    @Before
    fun showVideo() {
        assumeTrue(compose.activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE))
        val automation = instrumentation.uiAutomation
        automation.serviceInfo = automation.serviceInfo.apply {
            originalAccessibilityFlags = flags
            flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        }
        val file = File.createTempFile("pip-test-", ".mp4", compose.activity.cacheDir)
        videoFile = file
        writeVideo(file)
        val media = GalleryMedia(
            id = 1L,
            uri = Uri.fromFile(file),
            displayName = file.name,
            dateTaken = 0L,
            width = 320,
            height = 240,
            albumName = "Tests",
            albumId = "tests",
            type = MediaType.Video,
            mimeType = "video/mp4",
            durationMs = 10_000L,
        )
        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                NaarTheme(darkTheme = true) {
                    ViewerScreen(listOf(media), isLoading = false, mediaIndex = 0, onBack = {})
                }
            }
        }
        val player = videoPlayer()
        compose.waitUntil(10_000) { onMain { player.isPlaying } }
        onMain {
            fullscreenWidth = compose.activity.window.decorView.width
            fullscreenHeight = compose.activity.window.decorView.height
        }
    }

    @After
    fun deleteVideo() {
        videoFile?.delete()
        originalAccessibilityFlags?.let { previous ->
            instrumentation.uiAutomation.serviceInfo = instrumentation.uiAutomation.serviceInfo.apply { flags = previous }
        }
    }

    @Test
    fun pictureInPictureKeepsPlayingSupportsPauseAndExpandsWithTheSamePlayer() {
        val player = videoPlayer()
        compose.onNodeWithContentDescription("Repeat").performClick()
        compose.onNodeWithContentDescription("Mute").performClick()
        compose.waitUntil(5_000) { onMain { player.repeatMode == Player.REPEAT_MODE_ONE && player.volume == 0f } }
        val position = onMain { player.currentPosition }

        compose.onNodeWithContentDescription("Picture in picture").performClick()
        awaitPictureInPicture(true)
        compose.onNodeWithContentDescription("Back").assertDoesNotExist()
        compose.onNodeWithContentDescription("Video position").assertDoesNotExist()
        compose.waitUntil(5_000) { onMain { player.isPlaying && player.currentPosition > position + 250 } }

        clickPictureInPictureAction("Pause")
        compose.waitUntil(5_000) { onMain { !player.playWhenReady && !player.isPlaying } }
        clickPictureInPictureAction("Play")
        compose.waitUntil(5_000) { onMain { player.isPlaying } }

        expandPlayer()
        compose.onNodeWithContentDescription("Back").assertIsDisplayed()
        compose.onNodeWithContentDescription("Video position").assertIsDisplayed()
        assertSame(player, videoPlayer())
        onMain {
            assertTrue(player.isPlaying)
            assertEquals(Player.REPEAT_MODE_ONE, player.repeatMode)
            assertEquals(0f, player.volume, 0f)
        }
    }

    @Test
    fun pausedVideoStaysPausedWhenEnteringAndExpandingPictureInPicture() {
        val player = videoPlayer()
        compose.onNodeWithContentDescription("Pause").performClick()
        compose.waitUntil(5_000) { onMain { !player.playWhenReady } }
        val position = onMain { player.currentPosition }

        compose.onNodeWithContentDescription("Picture in picture").performClick()
        awaitPictureInPicture(true)
        onMain { assertFalse(player.isPlaying) }
        expandPlayer()

        compose.onNodeWithContentDescription("Play").assertIsDisplayed()
        onMain {
            assertFalse(player.playWhenReady)
            assertEquals(position, player.currentPosition)
        }
    }

    @Test
    fun backgroundingWithoutPictureInPicturePausesVideo() {
        val player = videoPlayer()
        onMain { compose.activity.moveTaskToBack(true) }
        compose.waitUntil(5_000) {
            onMain {
                !compose.activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && !player.isPlaying
            }
        }
        onMain { assertFalse(compose.activity.isInPictureInPictureMode) }
        expandPlayer()
        compose.waitUntil(5_000) { onMain { player.isPlaying } }
    }

    @Test
    fun closingPictureInPictureStopsPlayback() {
        val player = videoPlayer()
        compose.onNodeWithContentDescription("Picture in picture").performClick()
        awaitPictureInPicture(true)
        showPictureInPictureMenu()
        assertTrue(requireNotNull(systemPictureInPictureButton("dismiss")).performAction(AccessibilityNodeInfo.ACTION_CLICK))
        compose.waitUntil(5_000) { onMain { !player.isPlaying } }
    }

    @Test
    fun extremeVideoRatiosCanEnterPictureInPicture() {
        val activity = compose.activity
        val state = onMain { VideoPictureInPictureState(activity) }
        for (ratio in listOf(0.01f, 100f)) {
            onMain {
                state.updatePlayback(ratio, null, wantsToPlay = true, onPlayPause = {})
                assertTrue(state.enter())
            }
            awaitPictureInPicture(true)
            expandPlayer()
            onMain { state.onModeChanged(false) }
        }
    }

    private fun clickPictureInPictureAction(label: String) {
        showPictureInPictureMenu()
        var action: AccessibilityNodeInfo? = null
        compose.waitUntil(5_000) {
            fun findAction(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
                if (node.contentDescription?.toString() == label && node.isClickable && node.isVisibleToUser) return node
                for (index in 0 until node.childCount) node.getChild(index)?.let { findAction(it) }?.let { return it }
                return null
            }
            action = instrumentation.uiAutomation.windows.firstNotNullOfOrNull { window -> window.root?.let(::findAction) }
            action != null
        }
        assertTrue(requireNotNull(action).performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }

    private fun expandPlayer() {
        if (onMain { compose.activity.isInPictureInPictureMode }) {
            showPictureInPictureMenu()
            assertTrue(requireNotNull(systemPictureInPictureButton("expand_button")).performAction(AccessibilityNodeInfo.ACTION_CLICK))
        } else {
            val context = instrumentation.targetContext
            context.startActivity(
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            )
        }
        awaitPictureInPicture(false)
        compose.waitUntil(5_000) { onMain { compose.activity.lifecycle.currentState == Lifecycle.State.RESUMED } }
    }

    private fun showPictureInPictureMenu() {
        if (systemPictureInPictureButton("expand_button") != null) return
        val automation = instrumentation.uiAutomation
        // PiP replaces the app's accessibility actions with Android's menu action.
        // Use that action so a moving window cannot invalidate screen coordinates.
        var root: AccessibilityNodeInfo? = null
        compose.waitUntil(5_000) {
            root = automation.windows.firstOrNull { it.isInPictureInPictureMode }?.root
            root?.actionList?.any { it.id == AccessibilityNodeInfo.ACTION_CLICK } == true
        }
        assertTrue(requireNotNull(root).performAction(AccessibilityNodeInfo.ACTION_CLICK))
        try {
            compose.waitUntil(5_000) { systemPictureInPictureButton("expand_button") != null }
        } catch (failure: ComposeTimeoutException) {
            Log.e("PipTest", onMain {
                "mode=${compose.activity.isInPictureInPictureMode}, lifecycle=${compose.activity.lifecycle.currentState}, " +
                    "view=${compose.activity.window.decorView.width}x${compose.activity.window.decorView.height}"
            })
            fun dump(node: AccessibilityNodeInfo, depth: Int = 0) {
                Log.e("PipTest", "${" ".repeat(depth)}id=${node.viewIdResourceName}, description=${node.contentDescription}, " +
                    "visible=${node.isVisibleToUser}, actions=${node.actionList}")
                if (depth < 6) for (index in 0 until node.childCount) node.getChild(index)?.let { dump(it, depth + 1) }
            }
            automation.windows.forEach { window ->
                Log.e("PipTest", window.toString())
                window.root?.let { dump(it) }
            }
            throw failure
        }
    }

    private fun systemPictureInPictureButton(id: String): AccessibilityNodeInfo? =
        instrumentation.uiAutomation.windows.firstNotNullOfOrNull { window ->
            window.root?.findAccessibilityNodeInfosByViewId("com.android.systemui:id/$id")
                ?.firstOrNull { it.isVisibleToUser }
        }

    private fun awaitPictureInPicture(expected: Boolean) {
        compose.waitUntil(5_000) { onMain { compose.activity.isInPictureInPictureMode == expected } }
        // The mode flag changes before the native window finishes entering or leaving PiP.
        compose.waitUntil(5_000) {
            onMain {
                val view = compose.activity.window.decorView
                if (expected) view.width in 1 until fullscreenWidth && view.height in 1 until fullscreenHeight
                else view.width == fullscreenWidth && view.height == fullscreenHeight
            }
        }
    }

    private fun videoPlayer(): Player {
        compose.waitForIdle()
        return onMain {
            fun findPlayer(view: View): PlayerView? {
                if (view is PlayerView) return view
                if (view is ViewGroup) {
                    for (index in 0 until view.childCount) findPlayer(view.getChildAt(index))?.let { return it }
                }
                return null
            }
            requireNotNull(findPlayer(compose.activity.window.decorView)?.player)
        }
    }

    private fun <T> onMain(block: () -> T): T {
        val result = AtomicReference<T>()
        instrumentation.runOnMainSync { result.set(block()) }
        return result.get()
    }

    // Generate a private, silent H.264 clip without accessing the user's media library.
    private fun writeVideo(file: File) {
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
        val frame = ByteArray(width * height * 3 / 2) { if (it < width * height) 80 else 128.toByte() }
        var track = -1
        var muxerStarted = false
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            for (index in 0..100) {
                val input = codec.dequeueInputBuffer(5_000_000)
                check(input >= 0) { "Video encoder did not accept a frame" }
                val end = index == 100
                if (!end) {
                    requireNotNull(codec.getInputBuffer(input)).apply {
                        clear()
                        put(frame)
                    }
                }
                codec.queueInputBuffer(
                    input, 0, if (end) 0 else frame.size, index * 100_000L,
                    if (end) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0,
                )
                var outputEnded = false
                do {
                    val output = codec.dequeueOutputBuffer(info, if (end) 5_000_000 else 10_000)
                    when {
                        output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            track = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                        output >= 0 -> {
                            if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                                muxer.writeSampleData(track, requireNotNull(codec.getOutputBuffer(output)), info)
                            }
                            outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            codec.releaseOutputBuffer(output, false)
                        }
                        output == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            check(!end) { "Video encoder did not finish" }
                            break
                        }
                    }
                } while (!outputEnded)
            }
        } finally {
            codec.release()
            if (muxerStarted) muxer.stop()
            muxer.release()
        }
    }
}
