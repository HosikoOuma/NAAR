package cum.nkds.naar.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.MediaStore
import android.provider.DocumentsContract
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class MediaFileRepository(private val context: Context) {
    private val resolver = context.contentResolver
    private val preferences = context.getSharedPreferences("media_folders", Context.MODE_PRIVATE)

    suspend fun createdFolders(): List<MediaFolder> = withContext(Dispatchers.IO) {
        val documents = preferences.getStringSet("document_folders", emptySet()).orEmpty().mapNotNull { value ->
            runCatching { localDocumentFolder(Uri.parse(value)).also(::checkDocumentFolder) }.getOrNull()
        }
        val directories = preferences.getStringSet("folders", emptySet()).orEmpty().mapNotNull { key ->
            runCatching { MediaFolder(key.substringBefore(':'), key.substringAfter(':')) }.getOrNull()
        }.filter { folder -> directory(folder)?.isDirectory == true }
        (documents + directories).distinctBy(MediaFolder::key)
    }

    suspend fun openFolder(uri: Uri, flags: Int): MediaFolder = withContext(Dispatchers.IO) {
        val folder = localDocumentFolder(uri)
        val access = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        require(flags and access == access) { "Read and write access to the destination folder is required." }
        resolver.takePersistableUriPermission(uri, access)
        checkDocumentFolder(folder)
        rememberDocumentFolder(folder)
        folder
    }

    suspend fun createFolder(name: String, parent: MediaFolder? = null): MediaFolder = withContext(Dispatchers.IO) {
        require(isValidMediaFolderName(name)) { "Enter a valid folder name (up to 255 bytes, without /, \\ or :)." }
        if (parent?.documentUri != null) {
            checkDocumentFolder(parent)
            val names = documentNames(parent)
            require(names.none { it.equals(name, ignoreCase = true) }) { "A folder with this name already exists." }
            val uri = DocumentsContract.createDocument(resolver, Uri.parse(parent.documentUri), DocumentsContract.Document.MIME_TYPE_DIR, name)
                ?: throw IOException("Could not create the folder.")
            val folder = localDocumentFolder(uri)
            rememberDocumentFolder(folder)
            return@withContext folder
        }
        val folder = MediaFolder(parent?.volumeName ?: MediaStore.VOLUME_EXTERNAL_PRIMARY,
            (parent?.relativePath ?: "${Environment.DIRECTORY_DCIM}/") + "$name/")
        val file = directory(folder) ?: throw IOException("Storage is unavailable.")
        require(!file.exists()) { "A folder with this name already exists." }
        if (!file.mkdirs()) throw IOException("Could not create this folder. Check storage access and free space.")
        val saved = preferences.getStringSet("folders", emptySet()).orEmpty() + folder.key
        if (!preferences.edit().putStringSet("folders", saved).commit()) {
            throw IOException("The folder was created, but could not be saved in the folder list.")
        }
        folder
    }

    suspend fun move(media: GalleryMedia, folder: MediaFolder): GalleryMedia = withContext(Dispatchers.IO) {
        require(media.volumeName == folder.volumeName)
        require(!media.isTrashed)
        require(folder.documentUri == null) { "Document destinations must be copied before deleting the source." }
        if (folder.sameLocation(media.folderOrNull())) return@withContext media
        val name = destinationName(media.displayName, folder)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder.relativePath)
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        }
        if (resolver.update(media.uri, values, null, null) != 1) throw IOException("The source file is no longer available.")
        val actualName = runCatching {
            resolver.query(media.uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull() ?: name
        media.copy(relativePath = folder.relativePath, displayName = actualName, albumName = folder.name, albumId = null)
    }

    suspend fun copy(media: GalleryMedia, folder: MediaFolder): GalleryMedia = withContext(Dispatchers.IO) {
        require(!media.isTrashed)
        if (folder.documentUri != null) return@withContext copyDocument(media, folder)
        val collection = if (media.isVideo) MediaStore.Video.Media.getContentUri(folder.volumeName)
            else MediaStore.Images.Media.getContentUri(folder.volumeName)
        val insertCollection = if (folder.relativePath.substringBefore('/') == Environment.DIRECTORY_DOWNLOADS)
            MediaStore.Downloads.getContentUri(folder.volumeName) else collection
        val name = destinationName(media.displayName, folder)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, media.mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder.relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            put(MediaStore.Images.ImageColumns.DATE_TAKEN, media.dateTaken)
        }
        val destination = resolver.insert(insertCollection, values) ?: throw IOException("Could not create the destination file.")
        try {
            val bytesCopied = copyBytes(media, destination)
            currentCoroutineContext().ensureActive()
            val published = resolver.update(destination, ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }, null, null)
            if (published != 1) throw IOException("Could not publish the copied file.")
            resolver.query(destination, arrayOf(
                MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.GENERATION_ADDED,
            ), null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) throw IOException("The copied file is unavailable.")
                media.copy(
                    id = ContentUris.parseId(destination), uri = ContentUris.withAppendedId(collection, ContentUris.parseId(destination)),
                    displayName = cursor.getString(0), generationAdded = cursor.getLong(1),
                    volumeName = folder.volumeName, relativePath = folder.relativePath,
                    albumName = folder.name, albumId = null, sizeBytes = bytesCopied,
                    storeVersion = MediaStore.getVersion(context, folder.volumeName),
                )
            } ?: throw IOException("Could not read the copied file.")
        } catch (error: Exception) {
            // A failed copy must never leave a partial file or remove its source.
            runCatching { resolver.delete(destination, null, null) }
            throw error
        }
    }

    private suspend fun copyDocument(media: GalleryMedia, folder: MediaFolder): GalleryMedia {
        checkDocumentFolder(folder)
        val names = documentNames(folder).mapTo(HashSet()) { it.lowercase(java.util.Locale.ROOT) }
        val name = uniqueMediaName(media.displayName) { it.lowercase(java.util.Locale.ROOT) in names }
        // createDocument creates a new file; it must never open an existing name for writing.
        val destination = DocumentsContract.createDocument(resolver, Uri.parse(folder.documentUri), media.mimeType, name)
            ?: throw IOException("Could not create the destination file.")
        try {
            val size = copyBytes(media, destination)
            val actualName = resolver.query(destination, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_SIZE), null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) throw IOException("The copied file is unavailable.")
                if (!cursor.isNull(1) && cursor.getLong(1) != size) throw IOException("The destination file is incomplete. Its original has been kept.")
                cursor.getString(0)
            } ?: throw IOException("Could not verify the copied file.")
            currentCoroutineContext().ensureActive()
            scanDocument(folder, actualName, media.mimeType)
            // Hidden/.nomedia folders may have no image/video row; retain the document URI then.
            val mediaUri = runCatching { MediaStore.getMediaUri(context, destination) }.getOrNull()
            val indexed = mediaUri?.let { uri ->
                runCatching {
                    resolver.query(uri, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.GENERATION_ADDED,
                        MediaStore.Files.FileColumns.MEDIA_TYPE),
                        null, null, null)?.use { cursor ->
                        val expectedType = if (media.isVideo) MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                            else MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE
                        if (cursor.moveToFirst() && cursor.getInt(2) == expectedType) cursor.getLong(0) to cursor.getLong(1) else null
                    }
                }.getOrNull()
            }
            return media.copy(
                id = indexed?.first ?: -1L,
                // Keep the exact mapped URI: its grant does not cover a synthesized Images/Video URI.
                uri = if (indexed != null) requireNotNull(mediaUri) else destination,
                displayName = actualName, volumeName = folder.volumeName, relativePath = folder.relativePath,
                albumName = folder.name, albumId = null, sizeBytes = size,
                generationAdded = indexed?.second,
                storeVersion = if (indexed != null) runCatching { MediaStore.getVersion(context, folder.volumeName) }.getOrNull() else null,
            )
        } catch (error: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, destination) }
            throw error
        }
    }

    private suspend fun scanDocument(folder: MediaFolder, name: String, mimeType: String) {
        val parent = directory(folder) ?: return
        withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine<Unit> { continuation ->
                MediaScannerConnection.scanFile(context, arrayOf(File(parent, name).absolutePath), arrayOf(mimeType)) { _, _ ->
                    if (continuation.isActive) continuation.resume(Unit)
                }
            }
        }
    }

    private suspend fun copyBytes(media: GalleryMedia, destination: Uri): Long {
        val coroutine = currentCoroutineContext()
        // Preserve original HEVC/HDR bytes instead of requesting playback transcoding.
        val descriptor = resolver.openTypedAssetFileDescriptor(media.uri, "*/*", Bundle().apply {
            putBoolean(MediaStore.EXTRA_ACCEPT_ORIGINAL_MEDIA_FORMAT, true)
        }) ?: throw IOException("Could not open the source file.")
        val copied = descriptor.use { asset -> asset.createInputStream().use { source ->
            val output = resolver.openOutputStream(destination, "w") ?: throw IOException("Could not open the destination file.")
            output.use { target ->
                val buffer = ByteArray(128 * 1024)
                var total = 0L
                while (true) {
                    coroutine.ensureActive()
                    val count = source.read(buffer)
                    if (count < 0) break
                    target.write(buffer, 0, count)
                    total += count
                }
                total
            }
        } }
        if (media.sizeBytes != null && media.sizeBytes != copied) throw IOException("The source file changed while copying. Its original has been kept.")
        return copied
    }

    private fun checkDocumentFolder(folder: MediaFolder) {
        val uri = Uri.parse(requireNotNull(folder.documentUri))
        resolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_FLAGS),
            null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && cursor.getString(0) == DocumentsContract.Document.MIME_TYPE_DIR &&
                cursor.getInt(1) and DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE != 0) return
        }
        throw IOException("This folder is unavailable or read-only. Choose it again using Browse device folders.")
    }

    private fun documentNames(folder: MediaFolder): List<String> {
        val uri = Uri.parse(requireNotNull(folder.documentUri))
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(uri, DocumentsContract.getDocumentId(uri))
        return resolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cursor ->
            buildList { while (cursor.moveToNext()) cursor.getString(0)?.let(::add) }
        } ?: throw IOException("Could not read the destination folder.")
    }

    private fun rememberDocumentFolder(folder: MediaFolder) {
        val saved = preferences.getStringSet("document_folders", emptySet()).orEmpty() + requireNotNull(folder.documentUri)
        if (!preferences.edit().putStringSet("document_folders", saved).commit()) {
            throw IOException("Could not remember the folder. Please choose it again.")
        }
    }

    private fun destinationName(original: String, folder: MediaFolder): String {
        val names = HashSet<String>()
        val arguments = Bundle().apply {
            putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.MediaColumns.RELATIVE_PATH} = ?")
            putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(folder.relativePath))
            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
        }
        val cursor = resolver.query(MediaStore.Files.getContentUri(folder.volumeName),
            arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), arguments, null)
            ?: throw IOException("Could not check destination filenames.")
        cursor.use { while (it.moveToNext()) it.getString(0)?.let { name -> names += name.lowercase(java.util.Locale.ROOT) } }
        val directory = directory(folder)
        return uniqueMediaName(original) { candidate ->
            candidate.lowercase(java.util.Locale.ROOT) in names || directory?.let { File(it, candidate).exists() } == true
        }
    }

    private fun directory(folder: MediaFolder): File? {
        val storage = context.getSystemService(StorageManager::class.java)
        val root = storage.storageVolumes.firstOrNull { it.mediaStoreVolumeName == folder.volumeName }?.directory ?: return null
        return File(root, folder.relativePath)
    }
}
