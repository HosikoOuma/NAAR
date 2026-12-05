package cum.nkds.naar.data

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

data class MediaDetails(
    val sizeBytes: Long? = null,
    val width: Int = 0,
    val height: Int = 0,
    val dateAdded: Long? = null,
    val dateModified: Long? = null,
    val durationMs: Long? = null,
    val camera: String? = null,
    val lens: String? = null,
    val aperture: Double? = null,
    val exposureSeconds: Double? = null,
    val iso: Int? = null,
    val focalLengthMm: Double? = null,
    val rotationDegrees: Int? = null,
    val frameRate: Double? = null,
    val bitrate: Long? = null,
    val dynamicRange: MediaDynamicRange? = null,
    val colorSpace: String? = null,
    val unavailable: Boolean = false,
) {
    companion object {
        fun from(media: GalleryMedia) = MediaDetails(
            sizeBytes = media.sizeBytes,
            width = media.width,
            height = media.height,
            durationMs = media.durationMs.takeIf { media.isVideo && it > 0 },
        )
    }
}

/** Detailed metadata is read only when requested, never during catalogue or thumbnail loading. */
class MediaDetailsRepository(context: Context) {
    private val context = context.applicationContext
    private val resolver: ContentResolver = context.contentResolver

    suspend fun read(media: GalleryMedia): MediaDetails = withContext(Dispatchers.IO) {
        var details = MediaDetails.from(media)
        if (media.uri.scheme == ContentResolver.SCHEME_CONTENT) {
            optional {
                resolver.query(
                    media.uri,
                    arrayOf(MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.DATE_MODIFIED),
                    null, null, null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        details = details.copy(
                            sizeBytes = cursor.number(MediaStore.MediaColumns.SIZE)?.takeIf { it >= 0 } ?: details.sizeBytes,
                            dateAdded = cursor.number(MediaStore.MediaColumns.DATE_ADDED)?.takeIf { it > 0 }?.times(1_000),
                            dateModified = cursor.number(MediaStore.MediaColumns.DATE_MODIFIED)?.takeIf { it > 0 }?.times(1_000),
                        )
                    }
                }
            }
        }
        currentCoroutineContext().ensureActive()
        val readable = optional {
            resolver.openAssetFileDescriptor(media.uri, "r")?.use { descriptor ->
                val size = descriptor.length.takeIf { it >= 0 } ?: descriptor.parcelFileDescriptor.statSize.takeIf { it >= 0 }
                details = details.copy(sizeBytes = size ?: details.sizeBytes)
                true
            }
        } == true
        if (!readable) return@withContext details.copy(unavailable = true)

        details = if (media.isVideo) readVideo(media, details) else readImage(media, details)
        currentCoroutineContext().ensureActive()
        details
    }

    private fun readImage(media: GalleryMedia, initial: MediaDetails): MediaDetails {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        optional { resolver.openInputStream(media.uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } }
        var details = initial.copy(
            width = bounds.outWidth.takeIf { it > 0 } ?: initial.width,
            height = bounds.outHeight.takeIf { it > 0 } ?: initial.height,
            colorSpace = bounds.outColorSpace?.name,
        )
        if (!ExifInterface.isSupportedMimeType(media.mimeType)) return details
        optional {
            resolver.openInputStream(media.uri)?.use { input ->
                val exif = ExifInterface(input)
                val make = exif.text(ExifInterface.TAG_MAKE)
                val model = exif.text(ExifInterface.TAG_MODEL)
                val camera = when {
                    model == null -> make
                    make == null || model.startsWith(make, ignoreCase = true) -> model
                    else -> "$make $model"
                }
                val rotation = exif.rotationDegrees
                details = details.copy(
                    width = if (rotation == 90 || rotation == 270) details.height else details.width,
                    height = if (rotation == 90 || rotation == 270) details.width else details.height,
                    rotationDegrees = rotation,
                    camera = camera,
                    lens = exif.text(ExifInterface.TAG_LENS_MODEL),
                    aperture = exif.positive(ExifInterface.TAG_F_NUMBER),
                    exposureSeconds = exif.positive(ExifInterface.TAG_EXPOSURE_TIME),
                    iso = exif.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, 0).takeIf { it > 0 },
                    focalLengthMm = exif.positive(ExifInterface.TAG_FOCAL_LENGTH),
                )
            }
        }
        return details
    }

    private fun readVideo(media: GalleryMedia, initial: MediaDetails): MediaDetails = optional {
        MediaMetadataRetriever().use { retriever ->
            retriever.setDataSource(context, media.uri)
            fun value(key: Int) = retriever.extractMetadata(key)
            val width = value(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: initial.width
            val height = value(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: initial.height
            val rotation = value(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull()
            initial.copy(
                width = if (rotation == 90 || rotation == 270) height else width,
                height = if (rotation == 90 || rotation == 270) width else height,
                rotationDegrees = rotation,
                durationMs = value(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it >= 0 } ?: initial.durationMs,
                frameRate = value(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 },
                bitrate = value(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()?.takeIf { it > 0 },
                dynamicRange = videoDynamicRange(value(MediaMetadataRetriever.METADATA_KEY_COLOR_TRANSFER)?.toIntOrNull()),
            )
        }
    } ?: initial
}

private fun Cursor.number(name: String): Long? = getColumnIndex(name).takeIf { it >= 0 && !isNull(it) }?.let(::getLong)
private fun ExifInterface.text(tag: String): String? = getAttribute(tag)?.trim()?.takeIf { it.isNotEmpty() }
private fun ExifInterface.positive(tag: String): Double? = getAttributeDouble(tag, Double.NaN).takeIf { it.isFinite() && it > 0 }

private inline fun <T> optional(block: () -> T): T? = try {
    block()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}
