package cum.nkds.naar.data.editor

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class EditorVideo(val uri: Uri, val durationMs: Long, val width: Int, val height: Int, val hasAudio: Boolean)

@androidx.annotation.OptIn(UnstableApi::class)
class VideoEditorRepository(private val context: Context) {
    private val resolver = context.contentResolver

    suspend fun load(uri: Uri): EditorVideo = withContext(Dispatchers.IO) {
        MediaMetadataRetriever().use { retriever ->
            retriever.setDataSource(context, uri)
            fun metadata(key: Int) = retriever.extractMetadata(key)
            val duration = metadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (duration <= 0L || width <= 0 || height <= 0) throw IOException("No editable video track.")
            currentCoroutineContext().ensureActive()
            EditorVideo(uri, duration, if (rotation % 180 == 0) width else height,
                if (rotation % 180 == 0) height else width,
                metadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes")
        }
    }

    suspend fun save(
        video: EditorVideo,
        displayName: String,
        dateTaken: Long,
        edit: VideoEdit,
        onProgress: (Int?) -> Unit = {},
    ): Uri {
        var publishedUri: Uri? = null
        try {
            return withContext(Dispatchers.IO) {
                val directory = File(context.cacheDir, "video-editor").apply { mkdirs() }
                val output = File.createTempFile("export-", ".mp4", directory)
                try {
                    transform(video, edit, output) { progress -> onProgress(progress?.let { it * 9 / 10 }) }
                    currentCoroutineContext().ensureActive()
                    val rendered = load(Uri.fromFile(output))
                    publish(output, rendered, displayName, dateTaken, onProgress).also { publishedUri = it }
                } finally {
                    output.delete()
                }
            }
        } catch (cancelled: CancellationException) {
            // Cancellation can win while a completed IO result is being dispatched to the caller.
            withContext(NonCancellable + Dispatchers.IO) {
                publishedUri?.let { runCatching { resolver.delete(it, null, null) } }
            }
            throw cancelled
        }
    }

    private suspend fun transform(video: EditorVideo, edit: VideoEdit, output: File, onProgress: (Int?) -> Unit) =
        withContext(Dispatchers.Main.immediate) {
            coroutineScope {
                val completed = CompletableDeferred<Unit>()
                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            completed.complete(Unit)
                        }

                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            completed.completeExceptionally(exportException)
                        }
                    }).build()
                try {
                    transformer.start(videoComposition(video.uri, edit, video.durationMs, video.hasAudio), output.absolutePath)
                    val progressJob = launch {
                        val holder = ProgressHolder()
                        while (isActive) {
                            onProgress(if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE)
                                holder.progress else null)
                            delay(250L)
                        }
                    }
                    try { completed.await() } finally { progressJob.cancel() }
                } finally {
                    // This also runs on cancellation, on the Transformer's application thread.
                    transformer.cancel()
                }
            }
        }

    private suspend fun publish(
        output: File, rendered: EditorVideo, displayName: String, dateTaken: Long, onProgress: (Int?) -> Unit,
    ): Uri {
        val base = displayName.substringBeforeLast('.', displayName)
            .replace(Regex("[/\\\\\\p{Cntrl}]"), "_").take(100).ifBlank { "Video" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "${base}_edit_$stamp.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/NAAR/")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            put(MediaStore.MediaColumns.WIDTH, rendered.width)
            put(MediaStore.MediaColumns.HEIGHT, rendered.height)
            put(MediaStore.Video.VideoColumns.DURATION, rendered.durationMs)
            if (dateTaken > 0L) put(MediaStore.Video.VideoColumns.DATE_TAKEN, dateTaken)
        }
        currentCoroutineContext().ensureActive()
        val destination = resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: throw IOException("Could not create the edited video.")
        var published = false
        try {
            resolver.openOutputStream(destination, "w")?.use { target ->
                output.inputStream().use { input ->
                    val buffer = ByteArray(256 * 1024)
                    var copied = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        target.write(buffer, 0, count)
                        copied += count
                        onProgress(90 + (copied * 9 / output.length().coerceAtLeast(1L)).toInt())
                    }
                }
            } ?: throw IOException("Could not open the edited video.")
            currentCoroutineContext().ensureActive()
            if (resolver.update(destination, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) != 1)
                throw IOException("Could not publish the edited video.")
            published = true
            onProgress(100)
            return destination
        } finally {
            if (!published) runCatching { resolver.delete(destination, null, null) }
        }
    }
}
