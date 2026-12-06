package cum.nkds.naar.data

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.IntentCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

internal data class ExternalMediaRequest(val uris: List<Uri> = emptyList(), val mimeType: String? = null)

internal data class ExternalMediaResult(val media: List<GalleryMedia>, val skippedCount: Int)

internal fun externalMediaRequest(intent: Intent): ExternalMediaRequest = optionalExternal {
    val streams = when (intent.action) {
        Intent.ACTION_VIEW -> listOfNotNull(intent.data)
        Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            ?.filterIsInstance<Uri>().orEmpty()
        else -> return@optionalExternal ExternalMediaRequest()
    }
    val uris = streams.ifEmpty {
        intent.clipData?.let { clip -> (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri } }.orEmpty()
    }
    ExternalMediaRequest(uris.distinct(), intent.type)
} ?: ExternalMediaRequest()

/** Resolve granted URIs directly; external files need not belong to the gallery's MediaStore catalogue. */
internal class ExternalMediaRepository(private val resolver: ContentResolver) {
    constructor(context: Context) : this(context.contentResolver)

    suspend fun read(request: ExternalMediaRequest): ExternalMediaResult = withContext(Dispatchers.IO) {
        val media = request.uris.mapNotNull { uri ->
            currentCoroutineContext().ensureActive()
            optionalExternal { readMedia(uri, request.mimeType) }
        }
        ExternalMediaResult(media, request.uris.size - media.size)
    }

    private fun readMedia(uri: Uri, intentMimeType: String?): GalleryMedia? {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT && uri.scheme != ContentResolver.SCHEME_FILE) return null
        val file = if (uri.scheme == ContentResolver.SCHEME_FILE) uri.path?.let(::File) else null
        val metadata = optionalExternal {
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                ExternalMediaMetadata(
                    name = cursor.text(OpenableColumns.DISPLAY_NAME),
                    size = cursor.number(OpenableColumns.SIZE)?.takeIf { it >= 0 },
                    date = cursor.number(MediaStore.Images.ImageColumns.DATE_TAKEN)?.takeIf { it > 0 }
                        ?: cursor.number(MediaStore.MediaColumns.DATE_MODIFIED)?.takeIf { it > 0 }?.times(1_000),
                    width = cursor.number(MediaStore.MediaColumns.WIDTH)?.toInt()?.coerceAtLeast(0) ?: 0,
                    height = cursor.number(MediaStore.MediaColumns.HEIGHT)?.toInt()?.coerceAtLeast(0) ?: 0,
                    duration = cursor.number(MediaStore.Video.VideoColumns.DURATION)?.coerceAtLeast(0) ?: 0,
                )
            }
        } ?: ExternalMediaMetadata()
        val name = metadata.name ?: file?.name?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.takeIf { it.isNotBlank() }
            ?: "Media"
        val providerMime = optionalExternal { resolver.getType(uri) }?.let(Intent::normalizeMimeType)
        // A concrete provider type is authoritative; generic binary types need a filename or intent hint.
        if (providerMime != null && providerMime !in GENERIC_MIME_TYPES && !providerMime.isMediaMimeType()) return null
        val mimeType = listOf(
            providerMime,
            mimeTypeFromName(name),
            mimeTypeFromName(uri.lastPathSegment),
            intentMimeType?.let(Intent::normalizeMimeType),
        ).firstOrNull { it?.isMediaMimeType() == true } ?: return null
        var size = metadata.size
        resolver.openAssetFileDescriptor(uri, "r")?.use { descriptor ->
            size = size ?: descriptor.length.takeIf { it >= 0 }
                ?: descriptor.parcelFileDescriptor.statSize.takeIf { it >= 0 }
        } ?: return null
        return GalleryMedia(
            id = 0,
            uri = uri,
            displayName = name,
            dateTaken = metadata.date ?: file?.lastModified()?.takeIf { it > 0 } ?: 0,
            width = metadata.width,
            height = metadata.height,
            albumName = null,
            albumId = null,
            type = if (mimeType.startsWith("video/")) MediaType.Video else MediaType.Image,
            mimeType = mimeType,
            durationMs = metadata.duration,
            sizeBytes = size,
        )
    }
}

private data class ExternalMediaMetadata(
    val name: String? = null,
    val size: Long? = null,
    val date: Long? = null,
    val width: Int = 0,
    val height: Int = 0,
    val duration: Long = 0,
)

private val GENERIC_MIME_TYPES = setOf("*/*", "application/octet-stream", "binary/octet-stream")

private fun String.isMediaMimeType(): Boolean = startsWith("image/") || startsWith("video/")

private fun mimeTypeFromName(name: String?): String? = name?.substringAfterLast('.', "")
    ?.lowercase(Locale.ROOT)?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }

private fun Cursor.text(name: String): String? = getColumnIndex(name).takeIf { it >= 0 && !isNull(it) }
    ?.let(::getString)?.takeIf { it.isNotBlank() }

private fun Cursor.number(name: String): Long? = getColumnIndex(name).takeIf { it >= 0 && !isNull(it) }?.let(::getLong)

private inline fun <T> optionalExternal(block: () -> T): T? = try {
    block()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}
