package cum.nkds.naar.ui.gallery

import android.app.Application
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cum.nkds.naar.NaarApplication
import cum.nkds.naar.R
import cum.nkds.naar.localization.localizedString
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.GalleryPreferences
import cum.nkds.naar.data.MediaAccess
import cum.nkds.naar.data.MediaCatalogue
import cum.nkds.naar.data.MediaStoreRepository
import cum.nkds.naar.data.tags.MediaIndex
import cum.nkds.naar.data.tags.MediaStoreInstanceId
import cum.nkds.naar.data.tags.TagProjection
import cum.nkds.naar.data.tags.TagRepository
import cum.nkds.naar.data.tags.TagEditException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GalleryViewModel internal constructor(
    application: Application,
    private val repository: MediaCatalogue,
    private val tagRepository: TagRepository,
    private val preferences: GalleryPreferences = (application as NaarApplication).galleryPreferences,
) : AndroidViewModel(application) {
    constructor(application: Application) : this(
        application, MediaStoreRepository(application), (application as NaarApplication).tagRepository,
    )
    private val mediaIndex = MutableStateFlow(MediaIndex(emptyList()))
    private val selectedTag = MutableStateFlow<String?>(null)
    private val tagError = MutableStateFlow<String?>(null)
    private var mediaAccess = MediaAccess()
    private var refreshJob: Job? = null
    private val refreshHandler = Handler(Looper.getMainLooper())
    private val debouncedRefresh = Runnable { refresh() }
    private val mediaObserver = object : ContentObserver(refreshHandler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            refreshHandler.removeCallbacks(debouncedRefresh)
            refreshHandler.postDelayed(debouncedRefresh, MEDIA_CHANGE_DEBOUNCE_MS)
        }
    }

    private val _uiState = MutableStateFlow(GalleryUiState())
    private val tagProjection = combine(tagRepository.observeSnapshot(), mediaIndex) { snapshot, index ->
        TagProjection.build(snapshot, index)
    }.catch {
        tagError.value = getApplication<Application>().localizedString(R.string.tags_read_error)
        emit(TagProjection())
    }.flowOn(Dispatchers.Default)

    private val visibleState = combine(_uiState, preferences.hiddenFolderIds, preferences.blurredFolderIds) { state, hiddenIds, blurredIds ->
        state.withHiddenFolders(hiddenIds).copy(blurredFolderIds = blurredIds)
    }.flowOn(Dispatchers.Default)

    val uiState = combine(visibleState, tagProjection, selectedTag, tagError) { state, tags, filter, error ->
        val activeFilter = filter?.takeIf { id -> tags.tags.any { it.id == id } }
        state.copy(
            tags = tags.tags,
            mediaTags = tags.assignmentsByMedia,
            selectedTagId = activeFilter,
            visibleMedia = if (activeFilter == null) state.media else state.media.filter { activeFilter in tags.assignmentsByMedia[it.key].orEmpty() },
            tagError = error,
        )
    }.flowOn(Dispatchers.Default).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        GalleryUiState(
            hiddenFolderIds = preferences.hiddenFolderIds.value,
            blurredFolderIds = preferences.blurredFolderIds.value,
        ),
    )

    fun selectTag(id: String?) { selectedTag.value = id }
    fun clearTagError() { tagError.value = null }
    fun setFolderHidden(folderId: String, hidden: Boolean) = preferences.setFolderHidden(folderId, hidden)
    fun setFolderBlurred(folderId: String, blurred: Boolean) = preferences.setFolderBlurred(folderId, blurred)
    fun invertHiddenFolders(folderIds: List<String>) = preferences.invertHiddenFolders(folderIds)
    fun createTag(name: String) = editTags { tagRepository.createTag(name) }
    fun renameTag(id: String, name: String) = editTags { tagRepository.renameTag(id, name) }
    fun moveTag(id: String, offset: Int) = editTags { tagRepository.moveTag(id, offset) }
    fun deleteTag(id: String) = editTags {
        tagRepository.deleteTag(id)
        if (selectedTag.value == id) selectedTag.value = null
    }
    fun setTag(media: GalleryMedia, tagId: String, assigned: Boolean) = editTags {
        tagRepository.setTag(media.indexed(), mediaIndex.value, tagId, assigned)
    }
    fun setTags(media: List<GalleryMedia>, tagId: String, assigned: Boolean) = editTags {
        tagRepository.setTags(media.map { it.indexed() }, mediaIndex.value, tagId, assigned)
    }

    private fun editTags(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                tagError.value = getApplication<Application>().localizedString(
                    (error as? TagEditException)?.messageRes ?: R.string.tags_save_error,
                )
            }
        }
    }

    init {
        application.contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            true,
            mediaObserver,
        )
        application.contentResolver.registerContentObserver(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            true,
            mediaObserver,
        )
    }

    fun onPermissionChanged(access: MediaAccess) {
        val accessChanged = mediaAccess != access
        mediaAccess = access
        if (!access.hasAccess) {
            refreshJob?.cancel()
            _uiState.value = GalleryUiState()
            mediaIndex.value = MediaIndex(emptyList())
            return
        }

        _uiState.update { it.copy(hasPermission = true, canRequestMoreMedia = access.isLimited) }
        if (accessChanged) {
            // Clear immediately; loading the new accessible selection happens on IO.
            _uiState.update { state ->
                state.copy(
                    media = emptyList(),
                    trashedMedia = emptyList(),
                    isLoadingTrash = true,
                    hasTrashError = false,
                    albums = emptyList(),
                    isLoading = true,
                    isLoadingAlbums = true,
                )
            }
            mediaIndex.value = MediaIndex(emptyList())
            refresh()
        }
    }

    fun onAppResumed(access: MediaAccess) {
        val accessChanged = access != mediaAccess
        onPermissionChanged(access)
        // The same grants can now expose newly saved files or a different selected-media set.
        if (!accessChanged && access.hasAccess) refresh()
    }

    fun refresh() {
        if (!_uiState.value.hasPermission) return

        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _uiState.update {
                it.copy(isLoading = it.media.isEmpty(), isLoadingTrash = it.trashedMedia.isEmpty(), hasError = false)
            }
            try {
                val media = repository.getMedia(mediaAccess)
                val trashedMedia = try {
                    repository.getTrashedMedia(mediaAccess) to false
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    emptyList<GalleryMedia>() to true
                }
                val storeFingerprint = withContext(Dispatchers.IO) {
                    MediaStoreInstanceId.get(getApplication<Application>())
                }
                val (albums, index) = withContext(Dispatchers.Default) {
                    buildMediaAlbums(media) to MediaIndex(
                        (media + trashedMedia.first).map { it.indexed(storeFingerprint) }, storeFingerprint,
                    )
                }
                mediaIndex.value = index
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        hasError = false,
                        media = media,
                        trashedMedia = trashedMedia.first,
                        isLoadingTrash = false,
                        hasTrashError = trashedMedia.second,
                        albums = albums,
                        isLoadingAlbums = false,
                    )
                }
                try {
                    tagRepository.reconcile(index)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    tagError.value = getApplication<Application>().localizedString(R.string.tags_update_error)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SecurityException) {
                _uiState.value = GalleryUiState(hasPermission = false)
                mediaIndex.value = MediaIndex(emptyList())
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, isLoadingTrash = false, isLoadingAlbums = false, hasError = true)
                }
            }
        }
    }

    override fun onCleared() {
        refreshHandler.removeCallbacks(debouncedRefresh)
        getApplication<Application>().contentResolver.unregisterContentObserver(mediaObserver)
        super.onCleared()
    }

    private companion object {
        const val MEDIA_CHANGE_DEBOUNCE_MS = 350L
    }
}
