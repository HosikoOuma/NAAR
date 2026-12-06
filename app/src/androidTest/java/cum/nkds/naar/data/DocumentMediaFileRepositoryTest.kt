package cum.nkds.naar.data

import android.app.Activity
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.ui.gallery.MediaFilesViewModel
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Grants access through the real system picker. Touches only this test's UUID directory and media. */
class DocumentMediaFileRepositoryTest {
    @get:Rule val activity = ActivityScenarioRule(ComponentActivity::class.java)
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val resolver = context.contentResolver
    private val repository = MediaFileRepository(context)
    private val name = "NAAR-saf-test-${UUID.randomUUID()}"
    private val path = "$name/Empty/Nested/"
    private val documents = mutableListOf<Uri>()
    private val mediaUris = mutableListOf<Uri>()
    private var tree: Uri? = null
    private val bytes = ByteArrayOutputStream().use { stream ->
        val bitmap = Bitmap.createBitmap(3, 2, Bitmap.Config.ARGB_8888)
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        bitmap.recycle()
        stream.toByteArray()
    }

    @After fun cleanup() {
        documents.asReversed().forEach { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
        mediaUris.forEach { runCatching { resolver.delete(it, null, null) } }
        val preferences = context.getSharedPreferences("media_folders", Context.MODE_PRIVATE)
        val saved = preferences.getStringSet("document_folders", emptySet()).orEmpty().filterNot { uri ->
            runCatching { localDocumentFolder(Uri.parse(uri)).relativePath.startsWith("$name/") }.getOrDefault(false)
        }.toSet()
        preferences.edit().putStringSet("document_folders", saved).commit()
        tree?.let { runCatching { resolver.releasePersistableUriPermission(it, accessFlags) } }
        // No recursive removal: an unexpected/nonempty directory is deliberately kept.
        shell("rmdir /sdcard/$path /sdcard/$name/Empty /sdcard/$name")
        shell("rmdir /sdcard/DCIM/$name")
    }

    @Test fun copiesIntoAnEmptyUnindexedFolderAndCreatesANestedFolder() = runBlocking {
        val folder = chooseFolder()
        assertEquals(path, folder.relativePath)
        val source = source()
        val first = repository.copy(source, folder).also { track(it) }
        val second = repository.copy(source, folder).also { track(it) }
        assertEquals("image.png", first.displayName)
        assertEquals("image (1).png", second.displayName)
        listOf(source, first, second).forEach { item ->
            assertArrayEquals(bytes, resolver.openInputStream(item.uri)!!.use { it.readBytes() })
        }
        val child = repository.createFolder("Created here", folder).also { documents += Uri.parse(it.documentUri) }
        assertEquals(path + "Created here/", child.relativePath)
        assertTrue(MediaFileRepository(context).createdFolders().any { it.key == folder.key && it.documentUri != null })
        assertTrue(MediaFileRepository(context).createdFolders().any { it.key == child.key && it.documentUri != null })
    }

    @Test fun failedDocumentCopyRemovesThePartialFileAndKeepsTheSource() = runBlocking {
        val folder = chooseFolder()
        val source = source()
        try {
            repository.copy(source.copy(sizeBytes = bytes.size.toLong() + 1), folder)
            fail("An incomplete copy was accepted")
        } catch (_: java.io.IOException) { }
        assertTrue(childNames(folder).isEmpty())
        assertArrayEquals(bytes, resolver.openInputStream(source.uri)!!.use { it.readBytes() })
    }

    @Test fun documentMoveDoesNotDeleteTheSourceWhenDeletionIsDeclined() = runBlocking {
        val folder = chooseFolder()
        val source = source()
        val model = withContext(Dispatchers.Main) { MediaFilesViewModel(context.applicationContext as android.app.Application) }
        try {
            withContext(Dispatchers.Main) {
                model.requestTransfer(listOf(source), MediaTransferMode.Move)
                model.transferTo(folder)
            }
            withTimeout(15_000) { model.uiState.first { it.permission != null || (!it.busy && it.revision > 0) } }
            assertNotNull("Document moves must copy before requesting deletion", model.uiState.value.permission)
            val document = DocumentsContract.buildDocumentUriUsingTree(Uri.parse(folder.documentUri), "primary:${path}image.png")
                .also { documents += it }
            assertArrayEquals(bytes, resolver.openInputStream(document)!!.use { it.readBytes() })
            withContext(Dispatchers.Main) { model.permissionResult(false) }
            val result = withTimeout(15_000) { model.uiState.first { !it.busy && it.revision > 0 } }
            assertTrue(result.message.orEmpty().contains("Originals and complete copies kept: 1"))
            assertArrayEquals(bytes, resolver.openInputStream(source.uri)!!.use { it.readBytes() })
        } finally {
            withContext(Dispatchers.Main) { model.viewModelScope.cancel() }
        }
    }

    @Test fun parsesLocalTreeLocationsAndPreservesTheGrantedAncestor() {
        val root = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADocuments")
        val child = DocumentsContract.buildDocumentUriUsingTree(root, "primary:Documents/Empty/.hidden")
        val folder = localDocumentFolder(child)
        assertEquals("external_primary", folder.volumeName)
        assertEquals("Documents/Empty/.hidden/", folder.relativePath)
        assertEquals("primary:Documents", DocumentsContract.getTreeDocumentId(Uri.parse(folder.documentUri)))
        val sd = localDocumentFolder(Uri.parse("content://com.android.externalstorage.documents/tree/ABCD-1234%3APhotos"))
        assertEquals("abcd-1234", sd.volumeName)
        listOf(
            "content://com.android.externalstorage.documents/tree/primary%3A",
            "content://com.android.externalstorage.documents/tree/primary%3ADocuments%2F..%2FDCIM",
            "content://another.provider/tree/primary%3ADocuments",
        ).forEach { invalid ->
            try { localDocumentFolder(Uri.parse(invalid)); fail("Accepted $invalid") } catch (_: IllegalArgumentException) { }
        }
    }

    @Test fun cancellingFolderSelectionKeepsTheTransferAndParentUnchanged() = runBlocking {
        val model = withContext(Dispatchers.Main) { MediaFilesViewModel(context.applicationContext as android.app.Application) }
        try {
            withContext(Dispatchers.Main) {
                model.requestTransfer(listOf(source()), MediaTransferMode.Copy)
                model.browseFolders()
                val picker = requireNotNull(model.uiState.value.folderPicker)
                assertTrue(model.markFolderPickerLaunched(picker.id))
                assertFalse(model.markFolderPickerLaunched(picker.id))
                model.folderPickerResult(null)
                assertNotNull(model.uiState.value.request)
                assertFalse(model.uiState.value.busy)
                assertNull(model.uiState.value.folderPicker)
                model.showCreateFolder()
                model.browseFolders(forCreation = true)
                model.folderPickerResult(null)
                assertTrue(model.uiState.value.showCreateFolder)
                assertNull(model.uiState.value.createFolderParent)
            }
        } finally {
            withContext(Dispatchers.Main) { model.viewModelScope.cancel() }
        }
    }

    private suspend fun chooseFolder(): MediaFolder {
        shell("mkdir -p /sdcard/$path")
        val automation = instrumentation.uiAutomation
        val previousFlags = automation.serviceInfo.flags
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        }
        val result = CompletableDeferred<Pair<Uri, Int>>()
        var unregister: (() -> Unit)? = null
        activity.scenario.onActivity { screen ->
            val launcher = screen.activityResultRegistry.register(name, ActivityResultContracts.StartActivityForResult()) { selected ->
                val uri = selected.data?.data
                if (selected.resultCode == Activity.RESULT_OK && uri != null) result.complete(uri to (selected.data?.flags ?: 0))
                else result.completeExceptionally(AssertionError("Folder selection was cancelled"))
            }
            unregister = { launcher.unregister() }
            launcher.launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                addFlags(accessFlags or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
                putExtra(DocumentsContract.EXTRA_INITIAL_URI,
                    DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:${path.trimEnd('/')}"))
                putExtra(Intent.EXTRA_LOCAL_ONLY, true)
            })
        }
        try {
            val selectLabel = clickSystemNode { it.viewIdResourceName == "android:id/button1" && it.isEnabled }
            clickSystemNode { it.viewIdResourceName == "android:id/button1" && it.isEnabled && it.text?.toString() != selectLabel }
            val (uri, flags) = withTimeout(15_000) { result.await() }
            assertEquals("The picker must select only this test's own directory", path, localDocumentFolder(uri).relativePath)
            tree = uri
            return repository.openFolder(uri, flags)
        } finally {
            activity.scenario.onActivity { unregister?.invoke() }
            automation.serviceInfo = automation.serviceInfo.apply { flags = previousFlags }
        }
    }

    private fun clickSystemNode(matches: (AccessibilityNodeInfo) -> Boolean): String? {
        val deadline = SystemClock.uptimeMillis() + 15_000
        while (SystemClock.uptimeMillis() < deadline) {
            fun find(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
                if (node == null) return null
                if (matches(node)) return node
                for (index in 0 until node.childCount) find(node.getChild(index))?.let { return it }
                return null
            }
            val node = find(instrumentation.uiAutomation.rootInActiveWindow)
            if (node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return node.text?.toString()
            SystemClock.sleep(100)
        }
        throw AssertionError("The system folder picker did not show the expected button")
    }

    private fun childNames(folder: MediaFolder): List<String> {
        val uri = Uri.parse(folder.documentUri)
        return resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(uri, DocumentsContract.getDocumentId(uri)),
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)!!.use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }
    }

    private fun track(media: GalleryMedia) {
        val parent = requireNotNull(tree)
        documents += DocumentsContract.buildDocumentUriUsingTree(parent, "primary:$path${media.displayName}")
    }

    private fun source(): GalleryMedia {
        val path = "DCIM/$name/"
        val uri = requireNotNull(resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "image.png")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            put(MediaStore.MediaColumns.RELATIVE_PATH, path)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        })).also { mediaUris += it }
        resolver.openOutputStream(uri, "w")!!.use { it.write(bytes) }
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        return GalleryMedia(ContentUris.parseId(uri), uri, "image.png", 100, 3, 2, name, null, MediaType.Image, "image/png",
            volumeName = MediaStore.VOLUME_EXTERNAL_PRIMARY, relativePath = path, sizeBytes = bytes.size.toLong())
    }

    private fun shell(command: String) {
        instrumentation.uiAutomation.executeShellCommand(command).use { descriptor ->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
        }
    }

    private companion object {
        const val accessFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}
