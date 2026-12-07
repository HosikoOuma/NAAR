package cum.nkds.naar.ui.editor

import android.app.Application
import android.net.Uri
import android.util.AtomicFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import cum.nkds.naar.R
import cum.nkds.naar.data.editor.EditorPhoto
import cum.nkds.naar.data.editor.PhotoEdit
import cum.nkds.naar.data.editor.PhotoEditHistory
import cum.nkds.naar.data.editor.PhotoEditorRepository
import cum.nkds.naar.data.editor.PhotoExportOptions
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class PhotoEditorUiState(
    val loading: Boolean = true,
    val photo: EditorPhoto? = null,
    val edit: PhotoEdit = PhotoEdit(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val saving: Boolean = false,
    val savedUri: Uri? = null,
    val error: Int? = null,
)

class PhotoEditorViewModel(application: Application, savedState: SavedStateHandle) : AndroidViewModel(application) {
    private val repository = PhotoEditorRepository(application)
    private val source = Uri.parse(requireNotNull(savedState.get<String>(SOURCE_URI)))
    private val name = savedState.get<String>(SOURCE_NAME) ?: "Photo"
    private val dateTaken = savedState.get<Long>(SOURCE_DATE) ?: 0L
    private val session = savedState.get<String>(SESSION) ?: UUID.randomUUID().toString().also { savedState[SESSION] = it }
    private val sessionFile = AtomicFile(File(application.cacheDir, "photo-editor/$session.json"))
    private val gson = Gson()
    private val persistence = Mutex()
    private var revision = 0L
    private var persistedRevision = -1L
    private var history = PhotoEditHistory()
    private val _uiState = MutableStateFlow(PhotoEditorUiState())
    val uiState = _uiState.asStateFlow()

    init { load() }

    fun load() {
        if (_uiState.value.photo != null) return
        _uiState.value = _uiState.value.copy(loading = true, error = null)
        viewModelScope.launch {
            try {
                val edit = withContext(Dispatchers.IO) {
                    runCatching { sessionFile.openRead().bufferedReader().use { gson.fromJson(it, PhotoEdit::class.java) } }
                        .getOrNull() ?: PhotoEdit()
                }
                val photo = repository.load(source)
                history = PhotoEditHistory(edit)
                _uiState.value = PhotoEditorUiState(loading = false, photo = photo, edit = edit)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.value = _uiState.value.copy(loading = false, error = R.string.editor_load_error)
            } catch (_: OutOfMemoryError) {
                _uiState.value = _uiState.value.copy(loading = false, error = R.string.editor_memory_error)
            }
        }
    }

    fun preview(edit: PhotoEdit) {
        if (_uiState.value.saving || _uiState.value.photo == null) return
        _uiState.value = _uiState.value.copy(edit = edit, canUndo = history.canUndo || edit != history.current, canRedo = false)
    }

    fun commit(edit: PhotoEdit = _uiState.value.edit) {
        if (_uiState.value.saving || _uiState.value.photo == null) return
        history.commit(edit)
        updateHistory()
        persist(edit)
    }

    fun cancelGesture() { updateHistory() }

    fun undo() {
        if (_uiState.value.saving) return
        history.commit(_uiState.value.edit)
        history.undo()
        updateHistory()
        persist(history.current)
    }

    fun redo() {
        if (_uiState.value.saving) return
        history.redo()
        updateHistory()
        persist(history.current)
    }

    fun clearError() { _uiState.value = _uiState.value.copy(error = null) }

    fun save(options: PhotoExportOptions) {
        if (_uiState.value.saving || _uiState.value.photo == null || _uiState.value.savedUri != null) return
        commit()
        val edit = _uiState.value.edit
        _uiState.value = _uiState.value.copy(saving = true, error = null)
        viewModelScope.launch {
            try {
                val uri = repository.save(source, name, dateTaken, edit, options)
                _uiState.value = _uiState.value.copy(saving = false, savedUri = uri)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.value = _uiState.value.copy(saving = false, error = R.string.editor_save_error)
            } catch (_: OutOfMemoryError) {
                _uiState.value = _uiState.value.copy(saving = false, error = R.string.editor_memory_error)
            }
        }
    }

    private fun updateHistory() {
        _uiState.value = _uiState.value.copy(edit = history.current, canUndo = history.canUndo, canRedo = history.canRedo)
    }

    private fun persist(edit: PhotoEdit) {
        // Keep drawings out of the activity Bundle, whose size is limited by Android's Binder.
        val version = ++revision
        viewModelScope.launch(Dispatchers.IO) {
            persistence.withLock {
                if (version <= persistedRevision) return@withLock
                runCatching {
                    sessionFile.baseFile.parentFile?.mkdirs()
                    val stream = sessionFile.startWrite()
                    try {
                        stream.write(gson.toJson(edit).toByteArray(Charsets.UTF_8))
                        sessionFile.finishWrite(stream)
                        persistedRevision = version
                    } catch (error: Throwable) {
                        sessionFile.failWrite(stream)
                        throw error
                    }
                }
            }
        }
    }

    companion object {
        const val SOURCE_URI = "photo_uri"
        const val SOURCE_NAME = "photo_name"
        const val SOURCE_DATE = "photo_date"
        private const val SESSION = "photo_editor_session"
    }
}
