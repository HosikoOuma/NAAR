package cum.nkds.naar.ui.tags

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cum.nkds.naar.NaarApplication
import cum.nkds.naar.R
import cum.nkds.naar.localization.localizedString
import cum.nkds.naar.data.MediaStoreRepository
import cum.nkds.naar.data.readMediaAccess
import cum.nkds.naar.data.tags.BackupAnalysis
import cum.nkds.naar.data.tags.BackupCodec
import cum.nkds.naar.data.tags.BackupExporter
import cum.nkds.naar.data.tags.BackupImporter
import cum.nkds.naar.data.tags.ImportReport
import cum.nkds.naar.data.tags.MediaIndex
import cum.nkds.naar.data.tags.MediaStoreInstanceId
import cum.nkds.naar.data.tags.TagBackup
import cum.nkds.naar.data.tags.analyzeBackup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStreamReader
import java.nio.charset.CodingErrorAction

data class BackupUiState(
    val busy: Boolean = false,
    val phase: String = "",
    val analysis: BackupAnalysis? = null,
    val report: ImportReport? = null,
    val message: String? = null,
    val accessibleMedia: Int = 0,
    val limitedAccess: Boolean = true,
)

class BackupViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NaarApplication
    private val importer = BackupImporter(app.tagRepository.database)
    private var prepared: TagBackup? = null
    private var operation: Job? = null
    private val _state = MutableStateFlow(BackupUiState())
    val state = _state.asStateFlow()

    fun export(uri: Uri) = runOperation(app.localizedString(R.string.backup_creating)) {
        val snapshot = BackupExporter(app, app.tagRepository).export(uri)
        _state.update {
            it.copy(message = app.localizedString(R.string.backup_saved, snapshot.tags.size, snapshot.media.size, snapshot.assignments.size))
        }
    }

    fun analyze(uri: Uri) = runOperation(app.localizedString(R.string.backup_reading)) {
        prepared = null
        _state.update { it.copy(analysis = null, report = null) }
        val backup = withContext(Dispatchers.IO) {
            val coroutine = currentCoroutineContext()
            val decoder = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            requireNotNull(app.contentResolver.openInputStream(uri)) { "Could not open the selected document." }.use { input ->
                InputStreamReader(input, decoder).buffered().use { reader -> BackupCodec.read(reader) { coroutine.ensureActive() } }
            }
        }
        val index = freshIndex()
        val analysis = withContext(Dispatchers.Default) { analyzeBackup(backup, index) }
        prepared = backup
        _state.update { it.copy(analysis = analysis) }
    }

    fun importPrepared() {
        val backup = prepared ?: return
        runOperation(app.localizedString(R.string.backup_checking_media)) {
            // Never use the counts or catalogue from an earlier analysis to commit.
            val index = freshIndex()
            val analysis = withContext(Dispatchers.Default) { analyzeBackup(backup, index) }
            if (analysis != _state.value.analysis) {
                _state.update { it.copy(analysis = analysis, message = app.localizedString(R.string.backup_media_changed)) }
                return@runOperation
            }
            _state.update { it.copy(phase = app.localizedString(R.string.backup_saving_tags)) }
            val report = importer.merge(backup, index) { written, total ->
                _state.update { it.copy(phase = app.localizedString(R.string.backup_saving_references, written, total)) }
            }
            _state.update { it.copy(report = report, analysis = analysis, message = app.localizedString(R.string.backup_import_complete)) }
        }
    }

    private suspend fun freshIndex(): MediaIndex {
        val access = readMediaAccess(app)
        _state.update { it.copy(phase = app.localizedString(R.string.backup_reading_media), limitedAccess = !access.hasAccess || access.isLimited) }
        val media = if (access.hasAccess) MediaStoreRepository(app).getMedia(access) else emptyList()
        val storeFingerprint = withContext(Dispatchers.IO) { MediaStoreInstanceId.get(app) }
        _state.update { it.copy(accessibleMedia = media.size) }
        return withContext(Dispatchers.Default) {
            MediaIndex(media.map { it.indexed(storeFingerprint) }, storeFingerprint)
        }
    }

    fun cancel() { operation?.cancel() }

    private fun runOperation(phase: String, action: suspend () -> Unit) {
        if (_state.value.busy) return
        operation = viewModelScope.launch {
            _state.update { it.copy(busy = true, phase = phase, message = null, report = null) }
            try {
                action()
            } catch (cancelled: CancellationException) {
                _state.update { it.copy(message = app.localizedString(R.string.backup_cancelled)) }
                throw cancelled
            } catch (error: Exception) {
                _state.update { it.copy(message = app.localizedString(R.string.backup_failed)) }
            } finally {
                _state.update { it.copy(busy = false, phase = "") }
            }
        }
    }
}
