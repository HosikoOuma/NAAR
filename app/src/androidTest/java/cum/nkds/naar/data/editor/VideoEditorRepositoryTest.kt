package cum.nkds.naar.data.editor

import android.media.MediaExtractor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoEditorRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val repository = VideoEditorRepository(context)

    @Test fun exportTrimsBetweenKeyframesChangesSpeedRotatesAndPreservesAudioAndTheSource() = runBlocking {
        val source = createEditorVideo(context)
        val original = source.readBytes()
        var saved: Uri? = null
        try {
            val video = repository.load(Uri.fromFile(source))
            assertTrue(video.hasAudio)
            val uri = withTimeout(45_000L) {
                repository.save(video, source.name, 1234567890000L,
                    VideoEdit(startMs = 350L, endMs = 1650L, speed = 2f, quarterTurns = 1))
            }
            saved = uri
            val output = repository.load(uri)
            assertEquals(240, output.width)
            assertEquals(320, output.height)
            assertTrue("Expected ~650 ms, got ${output.durationMs}", output.durationMs in 550L..800L)
            assertTrue(output.hasAudio)
            assertTrue(original.contentEquals(source.readBytes()))
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.IS_PENDING,
                MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.MIME_TYPE), null, null, null)!!.use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
                assertEquals("Movies/NAAR/", cursor.getString(1))
                assertEquals("video/mp4", cursor.getString(2))
            }
        } finally {
            saved?.let { context.contentResolver.delete(it, null, null) }
            source.delete()
        }
    }

    @Test fun muteRemovesTheAudioTrackAndMonochromeChangesTheEncodedPixels() = runBlocking {
        val source = createEditorVideo(context)
        var saved: Uri? = null
        try {
            val video = repository.load(Uri.fromFile(source))
            val uri = withTimeout(45_000L) { repository.save(video, source.name, 0L,
                VideoEdit(muted = true, filter = PhotoFilter.Mono)) }
            saved = uri
            assertFalse(repository.load(uri).hasAudio)
            MediaExtractor().apply {
                try {
                    setDataSource(context, uri, null)
                    assertEquals(1, trackCount)
                    assertTrue(getTrackFormat(0).getString("mime")!!.startsWith("video/"))
                } finally { release() }
            }
            MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(context, uri)
                val frame = requireNotNull(retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST))
                try {
                    val pixel = frame.getPixel(frame.width / 4, frame.height / 2)
                    val r = android.graphics.Color.red(pixel)
                    val g = android.graphics.Color.green(pixel)
                    val b = android.graphics.Color.blue(pixel)
                    assertTrue("Monochrome pixel was $r,$g,$b", maxOf(r, g, b) - minOf(r, g, b) < 15)
                    assertTrue(r in 20..230)
                } finally { frame.recycle() }
            }
        } finally {
            saved?.let { context.contentResolver.delete(it, null, null) }
            source.delete()
        }
    }

    @Test fun cancellingDuringPublicationRemovesThePendingCopyAndTemporaryFile() = runBlocking {
        val source = createEditorVideo(context, withAudio = false)
        val name = "editor-cancel-${System.nanoTime()}"
        try {
            val video = repository.load(Uri.fromFile(source))
            lateinit var export: Deferred<Uri>
            var reachedPublication = false
            export = async(start = CoroutineStart.LAZY) {
                repository.save(video, "$name.mp4", 0L, VideoEdit(filter = PhotoFilter.Sepia)) { progress ->
                    if (progress != null && progress >= 90) {
                        reachedPublication = true
                        export.cancel()
                    }
                }
            }
            export.start()
            withTimeout(45_000L) { export.join() }
            assertTrue(reachedPublication)
            assertTrue(export.isCancelled)
            assertTrue(File(context.cacheDir, "video-editor").listFiles().orEmpty().isEmpty())
            context.contentResolver.query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?", arrayOf("$name%"), null)!!.use { cursor ->
                assertEquals(0, cursor.count)
            }
        } finally { source.delete() }
    }

    @Test fun cancellingAnActiveTransformationReleasesTheEncoderAndRemovesItsFile() = runBlocking {
        val source = createEditorVideo(context, withAudio = false)
        try {
            val video = repository.load(Uri.fromFile(source))
            lateinit var export: Deferred<Uri>
            export = async(start = CoroutineStart.LAZY) {
                repository.save(video, source.name, 0L, VideoEdit(filter = PhotoFilter.Mono)) {
                    export.cancel()
                }
            }
            export.start()
            withTimeout(45_000L) { export.join() }
            assertTrue(export.isCancelled)
            assertTrue(File(context.cacheDir, "video-editor").listFiles().orEmpty().isEmpty())
            // A subsequent export must still be able to acquire the device encoder.
            val output = withTimeout(45_000L) { repository.save(video, source.name, 0L, VideoEdit(filter = PhotoFilter.Sepia)) }
            try { assertTrue(repository.load(output).durationMs > 0L) }
            finally { context.contentResolver.delete(output, null, null) }
        } finally { source.delete() }
    }

    @Test fun rotationAndMirroringUseTheDisplayedAxesForAPortraitSource() = runBlocking {
        val source = createEditorVideo(context, withAudio = false, rotation = 90)
        var saved: Uri? = null
        try {
            val video = repository.load(Uri.fromFile(source))
            assertEquals(240, video.width)
            assertEquals(320, video.height)
            val uri = withTimeout(45_000L) { repository.save(video, source.name, 0L,
                VideoEdit(quarterTurns = 1, flipHorizontal = true)) }
            saved = uri
            val output = repository.load(uri)
            assertEquals(320, output.width)
            assertEquals(240, output.height)
            MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(context, uri)
                val frame = requireNotNull(retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST))
                try {
                    val left = android.graphics.Color.green(frame.getPixel(frame.width / 4, frame.height / 2))
                    val right = android.graphics.Color.green(frame.getPixel(frame.width * 3 / 4, frame.height / 2))
                    assertTrue("The dark source half should remain on the left after two rotations and a mirror: $left, $right", right > left + 30)
                } finally { frame.recycle() }
            }
        } finally {
            saved?.let { context.contentResolver.delete(it, null, null) }
            source.delete()
        }
    }

    @Test fun cropExportsOnlyTheSelectedPixelsAndKeepsTheSoundAndSource() = runBlocking {
        val source = createEditorVideo(context)
        val original = source.readBytes()
        var saved: Uri? = null
        try {
            val video = repository.load(Uri.fromFile(source))
            val crop = PhotoCrop(.5f, 0f, 1f, 1f)
            val uri = withTimeout(45_000L) { repository.save(video, source.name, 0L, VideoEdit(crop = crop)) }
            saved = uri
            val output = repository.load(uri)
            assertEquals(160, output.width)
            assertEquals(240, output.height)
            assertTrue(output.hasAudio)
            assertTrue(original.contentEquals(source.readBytes()))
            assertCroppedPixels(Uri.fromFile(source), uri, crop)
        } finally {
            saved?.let { context.contentResolver.delete(it, null, null) }
            source.delete()
        }
    }

    @Test fun offCenterCropUsesTheRotatedAndMirroredPortraitFrame() = runBlocking {
        val source = createEditorVideo(context, withAudio = false, rotation = 90)
        var fullUri: Uri? = null
        var croppedUri: Uri? = null
        try {
            val video = repository.load(Uri.fromFile(source))
            val edit = VideoEdit(quarterTurns = 1, flipHorizontal = true)
            val full = withTimeout(45_000L) { repository.save(video, source.name, 0L, edit) }
            fullUri = full
            val crop = PhotoCrop(.25f, .25f, .75f, 1f)
            val cropped = withTimeout(45_000L) { repository.save(video, source.name, 0L, edit.copy(crop = crop)) }
            croppedUri = cropped
            val output = repository.load(cropped)
            assertEquals(160, output.width)
            assertEquals(180, output.height)
            assertCroppedPixels(full, cropped, crop)
        } finally {
            fullUri?.let { context.contentResolver.delete(it, null, null) }
            croppedUri?.let { context.contentResolver.delete(it, null, null) }
            source.delete()
        }
    }

    private fun assertCroppedPixels(full: Uri, cropped: Uri, crop: PhotoCrop) {
        fun frame(uri: Uri) = MediaMetadataRetriever().use { retriever ->
            retriever.setDataSource(context, uri)
            requireNotNull(retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST))
        }
        val source = frame(full)
        val output = frame(cropped)
        try {
            for (x in listOf(.21f, .43f, .79f)) for (y in listOf(.21f, .43f, .79f)) {
                val expected = source.getPixel(((crop.left + x * crop.width) * source.width).toInt().coerceAtMost(source.width - 1),
                    ((crop.top + y * crop.height) * source.height).toInt().coerceAtMost(source.height - 1))
                val actual = output.getPixel((x * output.width).toInt(), (y * output.height).toInt())
                for (channel in listOf<(Int) -> Int>(android.graphics.Color::red, android.graphics.Color::green, android.graphics.Color::blue)) {
                    assertTrue("Crop sample at ($x, $y): expected ${channel(expected)}, got ${channel(actual)}",
                        kotlin.math.abs(channel(expected) - channel(actual)) < 25)
                }
            }
        } finally { source.recycle(); output.recycle() }
    }
}
