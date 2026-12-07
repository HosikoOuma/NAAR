package cum.nkds.naar.data.editor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

data class EditorPhoto(
    val preview: Bitmap,
    val originalSize: PhotoSize,
    val exportSourceSize: PhotoSize,
    val animated: Boolean,
)

data class PhotoExportOptions(val format: PhotoFormat = PhotoFormat.Jpeg, val quality: Int = 95, val scale: Float = 1f)

class PhotoEditorRepository(private val context: Context) {
    private val resolver = context.contentResolver
    // Source and output are resident together. Reserve room for the UI, decoder and preview.
    private val maxExportPixels = ((Runtime.getRuntime().maxMemory() - 64L * 1024 * 1024) / 16)
        .coerceIn(1_000_000L, 32_000_000L)

    suspend fun load(uri: Uri): EditorPhoto = withContext(Dispatchers.IO) {
        var original = PhotoSize(1, 1)
        var animated = false
        val preview = decode(uri) { info ->
            original = PhotoSize(info.size.width, info.size.height)
            animated = info.isAnimated
            fitPhotoSize(original.width, original.height, 2_100_000L, 1600)
        }
        EditorPhoto(preview, original, fitPhotoSize(original.width, original.height, maxExportPixels), animated)
    }

    suspend fun save(
        uri: Uri,
        displayName: String,
        dateTaken: Long,
        edit: PhotoEdit,
        options: PhotoExportOptions,
    ): Uri = withContext(Dispatchers.IO) {
        require(options.scale > 0f && options.scale <= 1f && options.quality in 1..100)
        var outputSize = PhotoSize(1, 1)
        val source = decode(uri) { info ->
            val full = fitPhotoSize(info.size.width, info.size.height, maxExportPixels)
            outputSize = edit.outputSize(full.width, full.height, options.scale)
            // Smaller exports also decode fewer pixels, rather than retaining a full-resolution source.
            PhotoSize((full.width * options.scale).roundToInt().coerceAtLeast(1),
                (full.height * options.scale).roundToInt().coerceAtLeast(1))
        }
        var output: Bitmap? = null
        var destination: Uri? = null
        var published = false
        try {
            currentCoroutineContext().ensureActive()
            val rendered = renderEditedPhoto(source, edit, options.format, outputSize)
            output = rendered
            // Android allocates a fresh filename when another copy already has this name.
            val base = displayName.substringBeforeLast('.', displayName)
                .replace(Regex("[/\\\\\\p{Cntrl}]"), "_").take(100).ifBlank { "Photo" }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "${base}_edit_$stamp.${options.format.extension}")
                put(MediaStore.MediaColumns.MIME_TYPE, options.format.mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/NAAR/")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
                put(MediaStore.MediaColumns.WIDTH, rendered.width)
                put(MediaStore.MediaColumns.HEIGHT, rendered.height)
                if (dateTaken > 0) put(MediaStore.Images.ImageColumns.DATE_TAKEN, dateTaken)
            }
            val target = resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
                ?: throw IOException("Could not create the edited photo.")
            destination = target
            resolver.openOutputStream(target, "w")?.use { stream ->
                val format = if (options.format == PhotoFormat.Png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                if (!rendered.compress(format, options.quality, stream)) throw IOException("Could not encode the photo.")
            } ?: throw IOException("Could not open the edited photo.")
            copyCameraMetadata(uri, target, rendered.width, rendered.height)
            currentCoroutineContext().ensureActive()
            if (resolver.update(target, ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }, null, null) != 1) throw IOException("Could not publish the edited photo.")
            published = true
            target
        } finally {
            output?.recycle()
            source.recycle()
            if (!published) destination?.let { target -> runCatching { resolver.delete(target, null, null) } }
        }
    }

    private fun decode(uri: Uri, target: (ImageDecoder.ImageInfo) -> PhotoSize): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            val size = target(info)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            decoder.setTargetSize(size.width, size.height)
        }.also { bitmap ->
            // Editing produces a static SDR image. The original HDR gain map remains in its source file.
            if (Build.VERSION.SDK_INT >= 34) bitmap.setGainmap(null)
        }

    private fun copyCameraMetadata(source: Uri, destination: Uri, width: Int, height: Int) {
        // Copy only fields that remain true after rendering; never copy orientation or a stale thumbnail.
        val attributes = runCatching {
            resolver.openInputStream(source)?.use { input ->
                val exif = ExifInterface(input)
                CAMERA_TAGS.mapNotNull { tag -> exif.getAttribute(tag)?.let { tag to it } }.toMap()
            }.orEmpty()
        }.getOrDefault(emptyMap())
        resolver.openFileDescriptor(destination, "rw")?.use { descriptor ->
            ExifInterface(descriptor.fileDescriptor).apply {
                attributes.forEach { (tag, value) -> setAttribute(tag, value) }
                setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                setAttribute(ExifInterface.TAG_IMAGE_WIDTH, width.toString())
                setAttribute(ExifInterface.TAG_IMAGE_LENGTH, height.toString())
                setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION, width.toString())
                setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION, height.toString())
                setAttribute(ExifInterface.TAG_SOFTWARE, "NAAR")
                saveAttributes()
            }
        } ?: throw IOException("Could not write photo metadata.")
    }

    private companion object {
        val CAMERA_TAGS = listOf(
            ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_LENS_MODEL,
            ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
            ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, ExifInterface.TAG_FOCAL_LENGTH,
        )
    }
}
