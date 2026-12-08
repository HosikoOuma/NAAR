package cum.nkds.naar.ui.editor

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import cum.nkds.naar.R
import cum.nkds.naar.data.editor.EditorVideo
import cum.nkds.naar.data.editor.VideoEdit
import cum.nkds.naar.data.editor.VideoEditHistory
import cum.nkds.naar.data.editor.VideoEditorRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VideoEditorUiState(
    val loading: Boolean = true,
    val video: EditorVideo? = null,
    val edit: VideoEdit = VideoEdit(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val saving: Boolean = false,
    val progress: Int? = null,
    val savedUri: Uri? = null,
    val error: Int? = null,
)

class VideoEditorViewModel(application: Application, private val savedState: SavedStateHandle) : AndroidViewModel(application) {
    private val repository = VideoEditorRepository(application)
    private val source = Uri.parse(requireNotNull(savedState.get<String>(SOURCE_URI)))
    private val name = savedState.get<String>(SOURCE_NAME) ?: "Video"
    private val dateTaken = savedState.get<Long>(SOURCE_DATE) ?: 0L
    private val gson = Gson()
    private var history = VideoEditHistory()
    private var loadJob: Job? = null
    private var exportJob: Job? = null
    private val _uiState = MutableStateFlow(VideoEditorUiState())
    val uiState = _uiState.asStateFlow()

    init { load() }

    fun load() {
        if (_uiState.value.video != null || loadJob?.isActive == true) return
        _uiState.update { it.copy(loading = true, error = null) }
        loadJob = viewModelScope.launch {
            try {
                val video = repository.load(source)
                val restored = runCatching { gson.fromJson(savedState.get<String>(EDIT), VideoEdit::class.java) }
                    .getOrNull() ?: VideoEdit()
                val edit = restored.normalized(video.durationMs)
                history = VideoEditHistory(edit)
                _uiState.value = VideoEditorUiState(loading = false, video = video, edit = edit)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e("VideoEditor", "Could not load video", error)
                _uiState.update { it.copy(loading = false, error = R.string.video_editor_load_error) }
            }
        }
    }

    fun preview(edit: VideoEdit) {
        val state = _uiState.value
        val video = state.video ?: return
        if (state.saving) return
        val normalized = edit.normalized(video.durationMs)
        _uiState.update { it.copy(edit = normalized, canUndo = history.canUndo || normalized != history.current, canRedo = false) }
    }

    fun commit(edit: VideoEdit = _uiState.value.edit) {
        val state = _uiState.value
        val video = state.video ?: return
        if (state.saving) return
        history.commit(edit.normalized(video.durationMs))
        updateHistory()
    }

    fun undo() {
        if (_uiState.value.saving) return
        history.commit(_uiState.value.edit)
        history.undo()
        updateHistory()
    }

    fun redo() {
        if (_uiState.value.saving) return
        history.redo()
        updateHistory()
    }

    fun cancelGesture() {
        if (!_uiState.value.saving) updateHistory()
    }

    private fun updateHistory() {
        savedState[EDIT] = gson.toJson(history.current)
        _uiState.update { it.copy(edit = history.current, canUndo = history.canUndo, canRedo = history.canRedo) }
    }

    fun save() {
        val state = _uiState.value
        val video = state.video ?: return
        if (state.saving || state.savedUri != null) return
        commit()
        val edit = _uiState.value.edit
        _uiState.update { it.copy(saving = true, progress = null, error = null) }
        exportJob = viewModelScope.launch {
            try {
                val uri = repository.save(video, name, dateTaken, edit) { progress ->
                    _uiState.update { it.copy(progress = progress) }
                }
                _uiState.update { it.copy(savedUri = uri) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e("VideoEditor", "Could not export video", error)
                _uiState.update { it.copy(error = R.string.video_editor_save_error) }
            } finally {
                _uiState.update { it.copy(saving = false, progress = null) }
            }
        }
    }

    fun cancelSave() { exportJob?.cancel() }
    fun clearError() { _uiState.update { it.copy(error = null) } }

    companion object {
        const val SOURCE_URI = "video_uri"
        const val SOURCE_NAME = "video_name"
        const val SOURCE_DATE = "video_date"
        private const val EDIT = "video_edit"
    }
}
