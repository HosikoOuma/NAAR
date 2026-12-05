package cum.nkds.naar.data

import android.graphics.Bitmap
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MediaDetailsRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun media(file: File) = GalleryMedia(
        id = 1, uri = Uri.fromFile(file), displayName = file.name, dateTaken = 1,
        width = 0, height = 0, albumName = "Tests", albumId = "tests",
        type = MediaType.Image, mimeType = "image/jpeg",
    )

    @Test fun readsOriginalDimensionsFileSizeAndRotatedExifWithoutChangingTheFile() = runBlocking {
        val file = File.createTempFile("details-test-", ".jpg", context.cacheDir)
        try {
            val bitmap = Bitmap.createBitmap(32, 48, Bitmap.Config.ARGB_8888)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            bitmap.recycle()
            ExifInterface(file).apply {
                setAttribute(ExifInterface.TAG_MAKE, "Test Camera")
                setAttribute(ExifInterface.TAG_MODEL, "Test Camera One")
                setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
                setAttribute(ExifInterface.TAG_F_NUMBER, "2.8")
                setAttribute(ExifInterface.TAG_EXPOSURE_TIME, "0.008")
                setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, "200")
                saveAttributes()
            }
            val original = file.readBytes()
            val details = MediaDetailsRepository(context).read(media(file))
            assertFalse(details.unavailable)
            assertEquals(file.length(), details.sizeBytes)
            assertEquals(48, details.width)
            assertEquals(32, details.height)
            assertEquals(90, details.rotationDegrees)
            assertEquals("Test Camera One", details.camera)
            assertEquals(2.8, details.aperture!!, 0.001)
            assertEquals(0.008, details.exposureSeconds!!, 0.0001)
            assertEquals(200, details.iso)
            assertTrue(original.contentEquals(file.readBytes()))
        } finally {
            file.delete()
        }
    }

    @Test fun inaccessibleFileKeepsTheCatalogueInformation() = runBlocking {
        val file = File(context.cacheDir, "missing-${System.nanoTime()}.jpg")
        val item = media(file).copy(width = 1200, height = 800, sizeBytes = 9876)
        val details = MediaDetailsRepository(context).read(item)
        assertTrue(details.unavailable)
        assertEquals(1200, details.width)
        assertEquals(800, details.height)
        assertEquals(9876L, details.sizeBytes)
        assertNull(details.camera)
        assertNull(details.dynamicRange)
    }
}
