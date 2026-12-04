package cum.nkds.naar.ui.gallery

import android.app.Application
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cum.nkds.naar.data.MediaAccess
import cum.nkds.naar.data.MediaStoreRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GalleryViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = MediaStoreRepository(application.contentResolver)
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
    val uiState = _uiState.asStateFlow()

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
            return
        }

        _uiState.update { it.copy(hasPermission = true, canRequestMoreMedia = access.isLimited) }
        if (accessChanged) {
            // Drop inaccessible items immediately if a permission has been revoked.
            _uiState.update { state ->
                state.copy(
                    media = state.media.filter { if (it.isVideo) access.videos else access.images },
                    albums = emptyList(),
                    isLoadingAlbums = true,
                )
            }
            refresh()
        }
    }

    fun onAppResumed(access: MediaAccess) {
        onPermissionChanged(access)
    }

    fun refresh() {
        if (!_uiState.value.hasPermission) return

        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _uiState.update {
                it.copy(isLoading = it.media.isEmpty(), hasError = false)
            }
            try {
                val media = repository.getMedia(mediaAccess)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        hasError = false,
                        media = media,
                        isLoadingAlbums = true,
                    )
                }
                val albums = withContext(Dispatchers.Default) { buildMediaAlbums(media) }
                _uiState.update {
                    it.copy(albums = albums, isLoadingAlbums = false)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SecurityException) {
                _uiState.value = GalleryUiState(hasPermission = false)
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, isLoadingAlbums = false, hasError = true)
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
