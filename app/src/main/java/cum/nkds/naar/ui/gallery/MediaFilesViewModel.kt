package cum.nkds.naar.ui.gallery

import android.app.Application
import android.content.IntentSender
import android.net.Uri
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cum.nkds.naar.NaarApplication
import cum.nkds.naar.R
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaFileRepository
import cum.nkds.naar.data.MediaFolder
import cum.nkds.naar.data.MediaTransferMode
import cum.nkds.naar.data.folderOrNull
import cum.nkds.naar.data.sameLocation
import cum.nkds.naar.data.isValidMediaFolderName
import cum.nkds.naar.localization.localizedString
import cum.nkds.naar.data.tags.MediaStoreInstanceId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MediaTransferRequest(val media: List<GalleryMedia>, val mode: MediaTransferMode)
data class MediaFilePermission(val id: Long, val sender: IntentSender, val launched: Boolean = false)
data class MediaFolderPicker(val id: Long, val forCreation: Boolean, val launched: Boolean = false)
data class MediaFilesUiState(
    val folders: List<MediaFolder> = emptyList(),
    val request: MediaTransferRequest? = null,
    val showCreateFolder: Boolean = false,
    val creatingFolder: Boolean = false,
    val folderError: String? = null,
    val createFolderParent: MediaFolder? = null,
    val folderPicker: MediaFolderPicker? = null,
    val busy: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0,
    val permission: MediaFilePermission? = null,
    val message: String? = null,
    val revision: Int = 0,
)

/** Owns the operation across activity recreation, including Android's permission dialogs. */
class MediaFilesViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = MediaFileRepository(application)
    private val state = MutableStateFlow(MediaFilesUiState())
    val uiState = state.asStateFlow()
    private var batch: Batch? = null
    private var permissionId = 0L
    private var folderPickerId = 0L
    private var deleting = false
    private val writeChunks = ArrayDeque<List<GalleryMedia>>()
    private val deleteChunks = ArrayDeque<List<Pair<GalleryMedia, GalleryMedia>>>()

    private class Batch(val request: MediaTransferRequest, val folder: MediaFolder) {
        var succeeded = 0
        var failed = 0
        var skipped = 0
        var retainedCopies = 0
        var tagErrors = 0
    }

    init {
        viewModelScope.launch {
            val folders = repository.createdFolders()
            state.update { it.copy(folders = (it.folders + folders).distinctBy(MediaFolder::key)) }
        }
    }

    fun requestTransfer(media: List<GalleryMedia>, mode: MediaTransferMode) {
        if (state.value.busy) return
        val targets = media.filterNot { it.isTrashed }.distinctBy { it.key }
        if (targets.isNotEmpty()) state.update { it.copy(request = MediaTransferRequest(targets, mode)) }
    }

    fun dismissTransfer() { if (!state.value.busy && state.value.folderPicker == null) state.update { it.copy(request = null) } }
    fun showCreateFolder() { if (!state.value.busy) state.update { it.copy(showCreateFolder = true, folderError = null) } }
    fun dismissCreateFolder() { if (!state.value.creatingFolder && state.value.folderPicker == null) state.update { it.copy(showCreateFolder = false, folderError = null) } }
    fun clearMessage() { state.update { it.copy(message = null) } }

    fun browseFolders(forCreation: Boolean = false) {
        if (state.value.busy || state.value.creatingFolder || state.value.folderPicker != null) return
        state.update { it.copy(folderPicker = MediaFolderPicker(++folderPickerId, forCreation)) }
    }

    fun markFolderPickerLaunched(id: Long): Boolean {
        val picker = state.value.folderPicker ?: return false
        if (picker.id != id || picker.launched) return false
        state.update { it.copy(folderPicker = picker.copy(launched = true)) }
        return true
    }

    fun folderPickerResult(uri: Uri?, flags: Int = 0) {
        val picker = state.value.folderPicker ?: return
        if (uri == null) {
            state.update { it.copy(folderPicker = null) }
            return
        }
        viewModelScope.launch {
            try {
                val folder = repository.openFolder(uri, flags)
                state.update { it.copy(
                    folders = (listOf(folder) + it.folders).distinctBy(MediaFolder::key),
                    folderPicker = null,
                    createFolderParent = if (picker.forCreation) folder else it.createFolderParent,
                    folderError = null,
                ) }
                if (!picker.forCreation) transferTo(folder)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                state.update { it.copy(folderPicker = null, message = text(R.string.folder_picker_error)) }
            }
        }
    }

    fun folderPickerFailed() {
        state.update { it.copy(folderPicker = null, message = text(R.string.folder_picker_error)) }
    }

    fun createFolder(name: String) {
        if (state.value.creatingFolder) return
        if (!isValidMediaFolderName(name.trim())) {
            state.update { it.copy(folderError = text(R.string.folder_name_invalid)) }
            return
        }
        state.update { it.copy(creatingFolder = true, folderError = null) }
        viewModelScope.launch {
            try {
                val folder = repository.createFolder(name.trim(), state.value.createFolderParent)
                state.update { it.copy(
                    folders = (it.folders + folder).distinctBy(MediaFolder::key),
                    showCreateFolder = false, creatingFolder = false,
                    message = text(R.string.folder_created, folder.name),
                ) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                state.update { it.copy(creatingFolder = false, folderError = text(R.string.create_folder_error)) }
            }
        }
    }

    fun transferTo(folder: MediaFolder) {
        val request = state.value.request ?: return
        if (state.value.busy || state.value.folderPicker != null || !folder.accepts(request.media)) return
        val active = Batch(request, folder)
        batch = active
        deleting = false
        writeChunks.clear()
        deleteChunks.clear()
        if (request.mode == MediaTransferMode.Move) {
            writeChunks.addAll(request.media.filter {
                canMoveInPlace(it, folder) && !folder.sameLocation(it.folderOrNull())
            }.chunked(500))
        }
        state.update { it.copy(request = null, busy = true, completed = 0, total = request.media.size, message = null) }
        viewModelScope.launch { nextWritePermissionOrTransfer(active) }
    }

    fun markPermissionLaunched(id: Long): Boolean {
        val permission = state.value.permission ?: return false
        if (permission.id != id || permission.launched) return false
        state.update { it.copy(permission = permission.copy(launched = true)) }
        return true
    }

    fun permissionResult(granted: Boolean) {
        if (state.value.permission == null) return
        state.update { it.copy(permission = null) }
        val active = batch ?: return
        viewModelScope.launch {
            if (deleting) {
                val chunk = deleteChunks.removeFirst()
                if (granted) {
                    active.succeeded += chunk.size
                    for ((source, destination) in chunk) updateMovedTags(active, source, destination)
                    nextDeletePermissionOrFinish(active)
                } else {
                    active.retainedCopies += chunk.size + deleteChunks.sumOf { it.size }
                    deleteChunks.clear()
                    finish(active)
                }
            } else if (granted) {
                nextWritePermissionOrTransfer(active)
            } else {
                finish(active, text(R.string.media_transfer_cancelled))
            }
        }
    }

    private suspend fun nextWritePermissionOrTransfer(active: Batch) {
        if (writeChunks.isEmpty()) {
            transfer(active)
            return
        }
        val media = writeChunks.removeFirst()
        try {
            val sender = withContext(Dispatchers.IO) {
                MediaStore.createWriteRequest(getApplication<Application>().contentResolver, media.map { it.uri }).intentSender
            }
            state.update { it.copy(permission = MediaFilePermission(++permissionId, sender)) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            finish(active, text(R.string.media_transfer_permission_error))
        }
    }

    private suspend fun transfer(active: Batch) {
        val copiesToDelete = ArrayList<Pair<GalleryMedia, GalleryMedia>>()
        for ((index, media) in active.request.media.withIndex()) {
            try {
                if (active.request.mode == MediaTransferMode.Move && active.folder.sameLocation(media.folderOrNull())) {
                    active.skipped++
                } else if (active.request.mode == MediaTransferMode.Move && canMoveInPlace(media, active.folder)) {
                    val moved = repository.move(media, active.folder)
                    active.succeeded++
                    updateMovedTags(active, media, moved)
                } else {
                    val copied = repository.copy(media, active.folder)
                    if (active.request.mode == MediaTransferMode.Move) copiesToDelete += media to copied
                    else active.succeeded++
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                active.failed++
            }
            state.update { it.copy(completed = index + 1) }
        }
        // Document trees, other volumes and Downloads require a new file. Keep the source
        // until the complete copy is published and Android approves its deletion.
        deleteChunks.addAll(copiesToDelete.chunked(500))
        nextDeletePermissionOrFinish(active)
    }

    private suspend fun nextDeletePermissionOrFinish(active: Batch) {
        if (deleteChunks.isEmpty()) { finish(active); return }
        deleting = true
        try {
            val sender = withContext(Dispatchers.IO) {
                MediaStore.createDeleteRequest(getApplication<Application>().contentResolver,
                    deleteChunks.first().map { it.first.uri }).intentSender
            }
            state.update { it.copy(permission = MediaFilePermission(++permissionId, sender)) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            active.retainedCopies += deleteChunks.sumOf { it.size }
            deleteChunks.clear()
            finish(active)
        }
    }

    private suspend fun updateMovedTags(active: Batch, source: GalleryMedia, destination: GalleryMedia) {
        try {
            val application = getApplication<NaarApplication>()
            val fingerprint = withContext(Dispatchers.IO) { MediaStoreInstanceId.get(application) }
            application.tagRepository.relocate(source.indexed(fingerprint), destination.indexed(fingerprint))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            active.tagErrors++
        }
    }

    private fun finish(active: Batch, message: String? = null) {
        val result = message ?: buildString {
            append(text(
                if (active.request.mode == MediaTransferMode.Move) R.string.media_moved_result else R.string.media_copied_result,
                active.succeeded,
            ))
            if (active.skipped > 0) append(" " + text(R.string.media_transfer_skipped, active.skipped))
            if (active.failed > 0) append(" " + text(R.string.media_transfer_failed, active.failed))
            if (active.retainedCopies > 0) append(" " + text(R.string.media_transfer_kept_copies, active.retainedCopies))
            if (active.tagErrors > 0) append(" " + text(R.string.media_transfer_tag_error))
        }
        batch = null
        writeChunks.clear()
        deleteChunks.clear()
        state.update { it.copy(busy = false, permission = null, message = result, revision = it.revision + 1) }
    }

    private fun text(id: Int, vararg arguments: Any): String = getApplication<Application>().localizedString(id, *arguments)

    private fun canMoveInPlace(media: GalleryMedia, folder: MediaFolder): Boolean =
        folder.documentUri == null && media.volumeName == folder.volumeName && folder.relativePath.substringBefore('/') != "Download"
}
