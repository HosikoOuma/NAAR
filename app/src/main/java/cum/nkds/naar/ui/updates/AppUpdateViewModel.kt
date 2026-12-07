package cum.nkds.naar.ui.updates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cum.nkds.naar.BuildConfig
import cum.nkds.naar.R
import cum.nkds.naar.data.updates.AppRelease
import cum.nkds.naar.data.updates.AppUpdateException
import cum.nkds.naar.data.updates.AppUpdateRepository
import cum.nkds.naar.data.updates.GitHubUpdateRepository
import cum.nkds.naar.data.updates.UpdateCheckResult
import cum.nkds.naar.data.updates.UpdateFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class AppUpdateUiState(
    val currentVersion: String = BuildConfig.VERSION_NAME,
    val isChecking: Boolean = false,
    val result: UpdateCheckResult? = null,
    val checkFailure: UpdateFailure? = null,
    val showDialog: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadedApk: File? = null,
    val downloadFailure: UpdateFailure? = null,
    val message: Int? = null,
    val updatesEnabled: Boolean = true,
) {
    val release: AppRelease? get() = (result as? UpdateCheckResult.Available)?.release
    val busy: Boolean get() = isChecking || isDownloading
}

class AppUpdateViewModel(
    private val repository: AppUpdateRepository,
    currentVersion: String = BuildConfig.VERSION_NAME,
    updatesEnabled: Boolean = true,
) : ViewModel() {
    private val state = MutableStateFlow(AppUpdateUiState(currentVersion = currentVersion, updatesEnabled = updatesEnabled))
    val uiState = state.asStateFlow()
    private var reportCheckResult = false
    private var downloadJob: Job? = null

    init {
        checkForUpdates(userInitiated = false)
    }

    fun checkForUpdates(userInitiated: Boolean = true) {
        if (!state.value.updatesEnabled || state.value.isDownloading) return
        if (state.value.isChecking) {
            reportCheckResult = reportCheckResult || userInitiated
            return
        }
        reportCheckResult = userInitiated
        state.update { it.copy(isChecking = true, checkFailure = null, message = null) }
        viewModelScope.launch {
            try {
                val result = repository.checkForUpdate()
                state.update { previous ->
                    val sameApk = (result as? UpdateCheckResult.Available)?.release?.apk == previous.release?.apk
                    previous.copy(
                        result = result,
                        showDialog = result is UpdateCheckResult.Available,
                        downloadedApk = previous.downloadedApk.takeIf { sameApk },
                        downloadFailure = null,
                        message = if (!reportCheckResult) null else when (result) {
                            UpdateCheckResult.UpToDate -> R.string.update_up_to_date
                            UpdateCheckResult.NoPublicRelease -> R.string.update_no_public_release
                            is UpdateCheckResult.Available -> null
                        },
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val failure = (error as? AppUpdateException)?.failure ?: UpdateFailure.NETWORK
                state.update { it.copy(checkFailure = failure, message = failure.messageRes.takeIf { reportCheckResult }) }
            } finally {
                state.update { it.copy(isChecking = false) }
            }
        }
    }

    fun showUpdate() {
        if (state.value.release != null) state.update { it.copy(showDialog = true) }
    }

    fun dismissUpdate() {
        downloadJob?.cancel()
        state.update { it.copy(showDialog = false) }
    }

    fun downloadUpdate() {
        val release = state.value.release ?: return
        if (state.value.busy || release.apk == null || downloadJob?.isCompleted == false) return
        state.update { it.copy(isDownloading = true, downloadProgress = 0f, downloadedApk = null, downloadFailure = null) }
        downloadJob = viewModelScope.launch {
            try {
                val file = repository.download(release) { progress -> state.update { it.copy(downloadProgress = progress) } }
                state.update { it.copy(downloadedApk = file) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                state.update { it.copy(downloadFailure = (error as? AppUpdateException)?.failure ?: UpdateFailure.DOWNLOAD) }
            }
        }
        downloadJob?.invokeOnCompletion { state.update { it.copy(isDownloading = false) } }
    }

    fun installationFailed(permissionDenied: Boolean = false) {
        val failure = if (permissionDenied) UpdateFailure.INSTALL_PERMISSION else UpdateFailure.INSTALL
        state.update { it.copy(downloadFailure = failure, message = failure.messageRes) }
    }

    fun downloadedFileMissing() {
        state.update { it.copy(downloadedApk = null, downloadFailure = UpdateFailure.DOWNLOAD, message = R.string.update_download_error) }
    }

    fun installationStarted() { state.update { it.copy(downloadFailure = null) } }
    fun openReleaseFailed() { state.update { it.copy(message = R.string.update_open_release_error) } }
    fun clearMessage() { state.update { it.copy(message = null) } }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                AppUpdateViewModel(
                    GitHubUpdateRepository(checkNotNull(this[APPLICATION_KEY])),
                    updatesEnabled = !BuildConfig.DEBUG,
                )
            }
        }
    }
}

internal val UpdateFailure.messageRes: Int get() = when (this) {
    UpdateFailure.NETWORK -> R.string.update_check_error
    UpdateFailure.RATE_LIMIT -> R.string.update_rate_limit
    UpdateFailure.INVALID_RELEASE -> R.string.update_invalid_release
    UpdateFailure.DOWNLOAD -> R.string.update_download_error
    UpdateFailure.INVALID_APK -> R.string.update_invalid_apk
    UpdateFailure.INSTALL -> R.string.update_install_error
    UpdateFailure.INSTALL_PERMISSION -> R.string.update_install_permission
}
