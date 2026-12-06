package cum.nkds.naar.data

import android.content.ClipData
import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ProviderInfo
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.core.content.FileProvider
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.ExternalMediaActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExternalMediaTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val files = mutableListOf<File>()

    private fun file(extension: String = ".png"): File {
        val directory = context.cacheDir.resolve("updates").apply { mkdirs() }
        return File.createTempFile("external-media-test-", extension, directory).also { file ->
            files += file
            val bitmap = Bitmap.createBitmap(32, 48, Bitmap.Config.ARGB_8888)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }

    private fun contentUri(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)

    @After
    fun cleanUp() {
        files.forEach { it.delete() }
    }

    @Test
    fun viewAndSendReadOnlyTheirExpectedUriFields() {
        val uri = Uri.parse("content://external/photo/1")
        val unrelated = Uri.parse("content://external/photo/2")
        assertEquals(listOf(uri), externalMediaRequest(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/jpeg")).uris)
        val send = Intent(Intent.ACTION_SEND).setDataAndType(unrelated, "image/jpeg").putExtra(Intent.EXTRA_STREAM, uri)
        assertEquals(listOf(uri), externalMediaRequest(send).uris)
        assertTrue(externalMediaRequest(Intent(Intent.ACTION_EDIT).setDataAndType(uri, "image/jpeg")).uris.isEmpty())
    }

    @Test
    fun multipleStreamsPreserveOrderAndRemoveDuplicates() {
        val first = Uri.parse("content://external/photo/8")
        val second = Uri.parse("content://external/video/2")
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(first, second, first))
            clipData = ClipData.newRawUri("duplicate", second)
        }
        assertEquals(ExternalMediaRequest(listOf(first, second), "*/*"), externalMediaRequest(intent))
    }

    @Test
    fun clipDataIsUsedWhenStreamsAreMissingOrMalformed() {
        val first = Uri.parse("content://external/photo/1")
        val second = Uri.parse("content://external/photo/2")
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/*"
            clipData = ClipData.newRawUri("media", first).apply {
                addItem(ClipData.Item("text without a URI"))
                addItem(ClipData.Item(second))
                addItem(ClipData.Item(first))
            }
        }
        assertEquals(listOf(first, second), externalMediaRequest(intent).uris)
        val malformed = Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, "not a URI").apply {
            clipData = ClipData.newRawUri("media", first)
        }
        assertEquals(listOf(first), externalMediaRequest(malformed).uris)
        assertTrue(externalMediaRequest(Intent(Intent.ACTION_VIEW)).uris.isEmpty())
    }

    @Test
    fun contentProviderMetadataAndMimeTakePriorityOverSenderHints() = runBlocking {
        val file = file()
        val uri = contentUri(file)
        val result = ExternalMediaRepository(context).read(ExternalMediaRequest(listOf(uri), "video/*"))
        val media = result.media.single()
        assertEquals(0, result.skippedCount)
        assertEquals(uri, media.uri)
        assertEquals(file.name, media.displayName)
        assertEquals(file.length(), media.sizeBytes)
        assertEquals("image/png", media.mimeType)
        assertFalse(media.isVideo)
        assertEquals(0L, media.dateTaken)
        assertEquals(32, MediaDetailsRepository(context).read(media).width)
    }

    @Test
    fun mixedFilesResolveIndividuallyWithoutBeingInTheGallery() = runBlocking {
        val photo = file()
        val video = file(".mp4")
        val uris = listOf(Uri.fromFile(video), Uri.fromFile(photo))
        val result = ExternalMediaRepository(context).read(ExternalMediaRequest(uris, "*/*"))
        assertEquals(uris, result.media.map { it.uri })
        assertEquals(listOf("video/mp4", "image/png"), result.media.map { it.mimeType })
        assertTrue(result.media.first().isVideo)
        assertEquals(photo.lastModified(), result.media.last().dateTaken)
        assertEquals(0, result.skippedCount)
    }

    @Test
    fun providersWithoutMetadataOrKnownFileSizeCanStillBeOpened() = runBlocking {
        val bytes = file().readBytes()
        val provider = object : ContentProvider() {
            override fun onCreate() = true
            override fun getType(uri: Uri): String? = null
            override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? =
                throw UnsupportedOperationException("Metadata is unavailable")
            override fun insert(uri: Uri, values: ContentValues?): Uri? = null
            override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
            override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
            override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor {
                val pipe = ParcelFileDescriptor.createPipe()
                ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]).use { it.write(bytes) }
                return AssetFileDescriptor(pipe[0], 0, AssetFileDescriptor.UNKNOWN_LENGTH)
            }
        }
        provider.attachInfo(context, ProviderInfo().apply { authority = "external" })
        val uri = Uri.parse("content://external/opaque")
        val result = ExternalMediaRepository(ContentResolver.wrap(provider)).read(ExternalMediaRequest(listOf(uri), "image/*"))
        assertEquals(uri, result.media.single().uri)
        assertEquals("image/*", result.media.single().mimeType)
        assertNull(result.media.single().sizeBytes)
        assertEquals(0, result.skippedCount)
    }

    @Test
    fun inaccessibleUnsupportedAndRemoteFilesDoNotDiscardReadableMedia() = runBlocking {
        val valid = contentUri(file())
        val unsupported = contentUri(file(".txt"))
        val missing = Uri.fromFile(context.cacheDir.resolve("missing-${System.nanoTime()}.jpg"))
        val remote = Uri.parse("https://example.com/photo.jpg")
        val result = ExternalMediaRepository(context).read(ExternalMediaRequest(listOf(missing, valid, unsupported, remote), "image/*"))
        assertEquals(listOf(valid), result.media.map { it.uri })
        assertEquals(3, result.skippedCount)
        val empty = ExternalMediaRepository(context).read(ExternalMediaRequest())
        assertTrue(empty.media.isEmpty())
        assertEquals(0, empty.skippedCount)
    }

    @Test
    @Suppress("DEPRECATION")
    fun androidResolvesOpenWithAndShareToTheExternalViewer() {
        val uri = Uri.parse("content://external/photo/1")
        val intents = listOf(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/jpeg"),
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4"),
            Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("file:///sdcard/photo.gif"), "image/gif"),
            Intent(Intent.ACTION_SEND).setType("image/png"),
            Intent(Intent.ACTION_SEND).setType("video/mp4"),
            Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/*"),
            Intent(Intent.ACTION_SEND_MULTIPLE).setType("video/*"),
            Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*"),
        )
        intents.forEach { intent ->
            val matches = context.packageManager.queryIntentActivities(intent.setPackage(context.packageName), PackageManager.MATCH_DEFAULT_ONLY)
            assertEquals(intent.toString(), listOf(ExternalMediaActivity::class.java.name), matches.map { it.activityInfo.name })
        }
        val unsupported = listOf(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf"),
            Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("https://example.com/photo.jpg"), "image/jpeg"),
            Intent(Intent.ACTION_SEND).setType("text/plain"),
        )
        unsupported.forEach { intent ->
            assertTrue(context.packageManager.queryIntentActivities(intent.setPackage(context.packageName), PackageManager.MATCH_DEFAULT_ONLY).isEmpty())
        }
    }
}
