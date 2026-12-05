package cum.nkds.naar.data

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Gainmap
import android.graphics.drawable.Animatable
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry
import coil.drawable.ScaleDrawable
import coil.imageLoader
import coil.request.SuccessResult
import cum.nkds.naar.NaarApplication
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class MediaDecodingTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as NaarApplication

    private fun media(file: File, mime: String) = GalleryMedia(
        id = 1, uri = Uri.fromFile(file), displayName = file.name, dateTaken = 1,
        width = 32, height = 48, albumName = "Tests", albumId = "tests",
        type = MediaType.Image, mimeType = mime,
    )

    @Test fun animatedGifDoesNotReuseTheGridsStaticPoster() = runBlocking {
        val file = File.createTempFile("animated-test-", ".gif", app.cacheDir)
        try {
            // Synthetic two-frame red/blue GIF, looping every 200 ms.
            file.writeBytes(Base64.decode("R0lGODlhAQABAIAAAP8AAAAA/yH/C05FVFNDQVBFMi4wAwEAAAAh+QQACgAAACwAAAAAAQABAAACAkQBACH5BAAKAAAALAAAAAABAAEAAAICTAEAOw==", Base64.DEFAULT))
            val media = media(file, "image/gif")
            val poster = app.imageLoader.execute(mediaImageRequest(app, media, animate = false).newBuilder().size(32).build()) as SuccessResult
            assertTrue(poster.drawable is BitmapDrawable)
            val animated = app.imageLoader.execute(mediaImageRequest(app, media, animate = true).newBuilder().size(32).build()) as SuccessResult
            val drawable = animated.drawable
            assertTrue(drawable is Animatable)
            assertTrue(drawable is ScaleDrawable && drawable.child is AnimatedImageDrawable)
            assertTrue(poster.memoryCacheKey != animated.memoryCacheKey)
        } finally {
            file.delete()
        }
    }

    @Test fun viewerDecoderPreservesUltraHdrGainmap() = runBlocking {
        assumeTrue(Build.VERSION.SDK_INT >= 34)
        val file = File.createTempFile("ultra-hdr-test-", ".jpg", app.cacheDir)
        val bitmap = Bitmap.createBitmap(32, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }
        val gainmapBitmap = Bitmap.createBitmap(16, 24, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        try {
            bitmap.gainmap = Gainmap(gainmapBitmap).apply {
                setRatioMin(1f, 1f, 1f)
                setRatioMax(4f, 4f, 4f)
                setGamma(1f, 1f, 1f)
                setDisplayRatioForFullHdr(4f)
                setMinDisplayRatioForHdrTransition(1f)
            }
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
            val request = mediaImageRequest(app, media(file, "image/jpeg"), animate = true).newBuilder().size(16).build()
            val result = app.imageLoader.execute(request) as SuccessResult
            val decoded = (result.drawable as BitmapDrawable).bitmap
            assertTrue("Resizing the displayed image must retain its gain map", decoded.hasGainmap())
            assertNotNull(decoded.gainmap)
            assertEquals(MediaDynamicRange.UltraHdr, result.drawable.imageDisplayInfo()?.dynamicRange)
        } finally {
            bitmap.recycle()
            gainmapBitmap.recycle()
            file.delete()
        }
    }
}
