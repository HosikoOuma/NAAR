package cum.nkds.naar.ui.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cum.nkds.naar.NaarApplication
import cum.nkds.naar.R
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.history.MediaHistoryEntry
import cum.nkds.naar.data.history.MediaHistoryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MediaHistoryUiState(
    val entries: List<MediaHistoryEntry> = emptyList(),
    val isLoading: Boolean = true,
    val error: Int? = null,
)

class MediaHistoryViewModel internal constructor(
    application: Application,
    private val repository: MediaHistoryRepository,
) : AndroidViewModel(application) {
    constructor(application: Application) : this(application, (application as NaarApplication).mediaHistoryRepository)

    private val writeError = MutableStateFlow<Int?>(null)
    private val history = repository.entries.map { MediaHistoryUiState(entries = it, isLoading = false) }
        .catch { emit(MediaHistoryUiState(isLoading = false, error = R.string.history_load_error)) }
    val uiState = combine(history, writeError) { state, error -> state.copy(error = error ?: state.error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MediaHistoryUiState())

    fun record(media: GalleryMedia) = edit(R.string.history_save_error) { repository.record(media) }

    fun clear() = edit(R.string.history_clear_error) { repository.clear() }

    private fun edit(errorMessage: Int, action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
                writeError.value = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                writeError.value = errorMessage
            }
        }
    }
}
