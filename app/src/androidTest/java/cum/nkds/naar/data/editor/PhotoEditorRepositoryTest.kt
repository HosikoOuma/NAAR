package cum.nkds.naar.data.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoEditorRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun quadrants(): Bitmap = Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888).apply {
        for (y in 0 until height) for (x in 0 until width) setPixel(x, y,
            if (y < height / 2) { if (x < width / 2) Color.RED else Color.GREEN }
            else { if (x < width / 2) Color.BLUE else Color.YELLOW })
    }

    @Test fun rendererRotatesMirrorsAndCropsActualPixels() {
        val source = quadrants()
        val rotated = renderEditedPhoto(source, PhotoEdit().rotated(), PhotoFormat.Png)
        val flipped = renderEditedPhoto(source, PhotoEdit().mirrored(true), PhotoFormat.Png)
        val cropped = renderEditedPhoto(source, PhotoEdit(crop = PhotoCrop(0f, 0f, .5f, .5f)), PhotoFormat.Png)
        try {
            assertEquals(40, rotated.width); assertEquals(80, rotated.height)
            assertEquals(Color.BLUE, rotated.getPixel(10, 10))
            assertEquals(Color.RED, rotated.getPixel(30, 10))
            assertEquals(Color.GREEN, flipped.getPixel(10, 10))
            assertEquals(40, cropped.width); assertEquals(20, cropped.height)
            assertEquals(Color.RED, cropped.getPixel(20, 10))
        } finally { source.recycle(); rotated.recycle(); flipped.recycle(); cropped.recycle() }
    }

    @Test fun inkFollowsImageGeometryAndPngRetainsTransparencyWhileJpegUsesWhite() {
        val source = Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888)
        val edit = PhotoEdit(strokes = listOf(PhotoStroke(listOf(PhotoPoint(.25f, .25f)), Color.MAGENTA, .2f))).rotated()
        val png = renderEditedPhoto(source, edit, PhotoFormat.Png)
        val jpeg = renderEditedPhoto(source, edit, PhotoFormat.Jpeg)
        try {
            assertEquals(Color.MAGENTA, png.getPixel(30, 20))
            assertEquals(0, Color.alpha(png.getPixel(5, 5)))
            assertEquals(Color.WHITE, jpeg.getPixel(5, 5))
            assertEquals(Color.MAGENTA, jpeg.getPixel(30, 20))
        } finally { source.recycle(); png.recycle(); jpeg.recycle() }
    }

    @Test fun decodeAppliesExifOrientationAndExportPreservesSourceAndPublishesFreshCopy() = runBlocking {
        val file = File.createTempFile("editor-source-", ".jpg", context.cacheDir)
        val bitmap = quadrants()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
        bitmap.recycle()
        ExifInterface(file).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            setAttribute(ExifInterface.TAG_MAKE, "NAAR test camera")
            saveAttributes()
        }
        val originalBytes = file.readBytes()
        val repository = PhotoEditorRepository(context)
        var destination: Uri? = null
        var preview: Bitmap? = null
        try {
            val loaded = repository.load(Uri.fromFile(file))
            preview = loaded.preview
            assertEquals(PhotoSize(40, 80), loaded.originalSize)
            assertEquals(40, loaded.preview.width); assertEquals(80, loaded.preview.height)
            assertFalse(loaded.animated)
            destination = repository.save(Uri.fromFile(file), "test.jpg", 1_700_000_000_000L,
                PhotoEdit(crop = PhotoCrop(0f, 0f, 1f, .5f)), PhotoExportOptions(PhotoFormat.Png))
            assertNotEquals(Uri.fromFile(file), destination)
            assertTrue(originalBytes.contentEquals(file.readBytes()))
            context.contentResolver.query(destination, arrayOf(MediaStore.MediaColumns.IS_PENDING,
                MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.MIME_TYPE), null, null, null)!!.use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0)); assertEquals("Pictures/NAAR/", it.getString(1)); assertEquals("image/png", it.getString(2))
            }
            context.contentResolver.openInputStream(destination)!!.use { input ->
                val result = BitmapFactory.decodeStream(input)!!
                try { assertEquals(40, result.width); assertEquals(40, result.height) } finally { result.recycle() }
            }
            context.contentResolver.openInputStream(destination)!!.use {
                val exif = ExifInterface(it)
                assertEquals(ExifInterface.ORIENTATION_NORMAL, exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 0))
                assertEquals("NAAR test camera", exif.getAttribute(ExifInterface.TAG_MAKE))
                assertEquals(40, exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0))
            }
        } finally {
            preview?.recycle()
            destination?.let { context.contentResolver.delete(it, null, null) }
            file.delete()
        }
    }
}
