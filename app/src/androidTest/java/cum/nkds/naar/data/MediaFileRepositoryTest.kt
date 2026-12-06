package cum.nkds.naar.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.storage.StorageManager
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import androidx.lifecycle.viewModelScope
import cum.nkds.naar.ui.gallery.MediaFilesViewModel
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/** Only creates, reads and removes this test's own media, never the user's library. */
class MediaFileRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val resolver = context.contentResolver
    private val repository = MediaFileRepository(context)
    private val name = "NAAR-test-${UUID.randomUUID()}"
    private val uris = mutableListOf<Uri>()
    private val folders = mutableListOf<MediaFolder>()
    private val root get() = requireNotNull(context.getSystemService(StorageManager::class.java)
        .primaryStorageVolume.directory)
    private val bytes = ByteArrayOutputStream().use { stream ->
        val bitmap = Bitmap.createBitmap(3, 2, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.BLUE)
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        bitmap.recycle()
        stream.toByteArray()
    }

    @After fun cleanup() {
        uris.forEach { runCatching { resolver.delete(it, null, null) } }
        folders.forEach { folder ->
            File(root, folder.relativePath).delete() // Only remove an exact, empty test directory.
        }
        File(root, "DCIM/$name/source").delete()
        File(root, "DCIM/$name/destination").delete()
        File(root, "DCIM/$name").delete()
        val preferences = context.getSharedPreferences("media_folders", Context.MODE_PRIVATE)
        preferences.edit().putStringSet("folders", preferences.getStringSet("folders", emptySet()).orEmpty() - folders.map { it.key }.toSet()).commit()
    }

    @Test fun createsRealEmptyFoldersAndRemembersThemWithoutPlaceholderMedia() = runBlocking {
        val folder = repository.createFolder(name).also { folders += it }
        assertTrue(File(root, folder.relativePath).isDirectory)
        assertTrue(File(root, folder.relativePath).listFiles().orEmpty().isEmpty())
        assertTrue(MediaFileRepository(context).createdFolders().contains(folder))
        try { repository.createFolder(name); fail("Duplicate folder was accepted") } catch (_: IllegalArgumentException) { }
    }

    @Test fun copiesBytesAndDatesAndKeepsBothFilesOnNameConflict() = runBlocking {
        val source = source()
        val destination = MediaFolder(MediaStore.VOLUME_EXTERNAL_PRIMARY, "DCIM/$name/destination/")
        val first = repository.copy(source, destination).also { uris += it.uri }
        val second = repository.copy(source, destination).also { uris += it.uri }
        assertEquals("image.png", first.displayName)
        assertEquals("image (1).png", second.displayName)
        assertNotEquals(source.uri, first.uri)
        listOf(source, first, second).forEach { item ->
            assertArrayEquals(bytes, resolver.openInputStream(item.uri)!!.use { it.readBytes() })
            assertEquals(source.dateTaken, item.dateTaken)
        }
        resolver.query(first.uri, arrayOf(MediaStore.MediaColumns.IS_PENDING, MediaStore.Images.ImageColumns.DATE_TAKEN), null, null, null)!!.use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
            // PNG has no EXIF capture date. Compare actual indexed source metadata,
            // rather than the gallery's fallback timestamp from the test snapshot.
            val originalTaken = resolver.query(source.uri, arrayOf(MediaStore.Images.ImageColumns.DATE_TAKEN), null, null, null)!!.use { original ->
                assertTrue(original.moveToFirst())
                original.getLong(0)
            }
            assertEquals(originalTaken, it.getLong(1))
        }
    }

    @Test fun moveKeepsTheUriAndDoesNotOverwriteAnExistingDestination() = runBlocking {
        val source = source()
        val destination = MediaFolder(MediaStore.VOLUME_EXTERNAL_PRIMARY, "DCIM/$name/destination/")
        val existing = repository.copy(source, destination).also { uris += it.uri }
        val moved = repository.move(source, destination)
        assertEquals(source.uri, moved.uri)
        assertEquals("image (1).png", moved.displayName)
        assertEquals(moved, repository.move(moved, destination))
        assertFalse(File(root, source.relativePath + source.displayName).exists())
        assertArrayEquals(bytes, resolver.openInputStream(existing.uri)!!.use { it.readBytes() })
        assertArrayEquals(bytes, resolver.openInputStream(moved.uri)!!.use { it.readBytes() })
        resolver.query(source.uri, arrayOf(MediaStore.MediaColumns.RELATIVE_PATH), null, null, null)!!.use {
            assertTrue(it.moveToFirst())
            assertEquals(destination.relativePath, it.getString(0))
        }
    }

    @Test fun failedCopyRemovesItsPendingDestinationAndKeepsTheOriginal() = runBlocking {
        val source = source()
        val destination = MediaFolder(MediaStore.VOLUME_EXTERNAL_PRIMARY, "DCIM/$name/destination/")
        try {
            repository.copy(source.copy(sizeBytes = bytes.size.toLong() + 1), destination)
            fail("A truncated copy was accepted")
        } catch (_: java.io.IOException) { }
        assertArrayEquals(bytes, resolver.openInputStream(source.uri)!!.use { it.readBytes() })
        assertTrue(File(root, destination.relativePath).listFiles().orEmpty().isEmpty())
        val copied = repository.copy(source, destination).also { uris += it.uri }
        assertEquals("image.png", copied.displayName)
    }

    @Test fun copyIntoDownloadsIsStillAccessibleThroughTheImageCollection() = runBlocking {
        val source = source()
        val destination = MediaFolder(MediaStore.VOLUME_EXTERNAL_PRIMARY, "Download/$name/").also { folders += it }
        val copied = repository.copy(source, destination).also { uris += it.uri }
        assertTrue(copied.uri.toString().contains("/images/media/"))
        assertArrayEquals(bytes, resolver.openInputStream(copied.uri)!!.use { it.readBytes() })
        resolver.query(copied.uri, arrayOf(MediaStore.MediaColumns.RELATIVE_PATH), null, null, null)!!.use {
            assertTrue(it.moveToFirst())
            assertEquals(destination.relativePath, it.getString(0))
        }
    }

    @Test fun decliningWritePermissionLeavesEverySourceInPlace() = runBlocking {
        val source = source()
        val destination = MediaFolder(MediaStore.VOLUME_EXTERNAL_PRIMARY, "DCIM/$name/destination/")
        withFilesViewModel { model ->
            withContext(Dispatchers.Main) {
                model.requestTransfer(listOf(source, source), MediaTransferMode.Move)
                model.transferTo(destination)
            }
            val waiting = withTimeout(15_000) { model.uiState.first { it.permission != null } }
            assertEquals(1, waiting.total)
            withContext(Dispatchers.Main) { model.permissionResult(false) }
            withTimeout(15_000) { model.uiState.first { !it.busy && it.revision > 0 } }
            assertTrue(File(root, source.relativePath + source.displayName).isFile)
            assertFalse(File(root, destination.relativePath + source.displayName).exists())
        }
    }

    @Test fun decliningSourceDeletionKeepsTheOriginalAndTheCompleteCopy() = runBlocking {
        val source = source()
        // Downloads uses the same copy-then-delete flow as moves between volumes.
        val destination = MediaFolder(MediaStore.VOLUME_EXTERNAL_PRIMARY, "Download/$name/").also { folders += it }
        withFilesViewModel { model ->
            withContext(Dispatchers.Main) {
                model.requestTransfer(listOf(source), MediaTransferMode.Move)
                model.transferTo(destination)
            }
            withTimeout(15_000) { model.uiState.first { it.permission != null } }
            val copyUri = resolver.query(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                arrayOf(MediaStore.MediaColumns._ID), "${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
                arrayOf(destination.relativePath), null)!!.use {
                assertTrue(it.moveToFirst())
                ContentUris.withAppendedId(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), it.getLong(0))
            }.also { uris += it }
            withContext(Dispatchers.Main) { model.permissionResult(false) }
            val result = withTimeout(15_000) { model.uiState.first { !it.busy && it.revision > 0 } }
            assertTrue(result.message.orEmpty().contains("Originals and complete copies kept: 1"))
            listOf(source.uri, copyUri).forEach { uri ->
                assertArrayEquals(bytes, resolver.openInputStream(uri)!!.use { it.readBytes() })
            }
        }
    }

    private suspend fun withFilesViewModel(action: suspend (MediaFilesViewModel) -> Unit) {
        val model = withContext(Dispatchers.Main) { MediaFilesViewModel(context.applicationContext as android.app.Application) }
        try { action(model) } finally { withContext(Dispatchers.Main) { model.viewModelScope.cancel() } }
    }

    private fun source(): GalleryMedia {
        val path = "DCIM/$name/source/"
        val uri = requireNotNull(resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "image.png")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            put(MediaStore.MediaColumns.RELATIVE_PATH, path)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            put(MediaStore.Images.ImageColumns.DATE_TAKEN, 1_700_000_000_000L)
        })).also { uris += it }
        resolver.openOutputStream(uri, "w")!!.use { it.write(bytes) }
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        return GalleryMedia(ContentUris.parseId(uri), uri, "image.png", 1_700_000_000_000L,
            3, 2, "source", null, MediaType.Image, "image/png",
            volumeName = MediaStore.VOLUME_EXTERNAL_PRIMARY, relativePath = path, sizeBytes = bytes.size.toLong())
    }
}
