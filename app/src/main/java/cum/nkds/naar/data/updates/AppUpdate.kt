package cum.nkds.naar.data.updates

import java.io.File

data class ReleaseApk(
    val name: String,
    val downloadUrl: String,
    val size: Long,
    val sha256: String? = null,
)

data class AppRelease(
    val version: String,
    val title: String,
    val notes: String,
    val pageUrl: String,
    val apk: ReleaseApk?,
)

sealed interface UpdateCheckResult {
    data object UpToDate : UpdateCheckResult
    data object NoPublicRelease : UpdateCheckResult
    data class Available(val release: AppRelease) : UpdateCheckResult
}

enum class UpdateFailure {
    NETWORK, RATE_LIMIT, INVALID_RELEASE, DOWNLOAD, INVALID_APK, INSTALL, INSTALL_PERMISSION,
}

class AppUpdateException(val failure: UpdateFailure, cause: Throwable? = null) : Exception(failure.name, cause)

interface AppUpdateRepository {
    suspend fun checkForUpdate(): UpdateCheckResult
    suspend fun download(release: AppRelease, onProgress: (Float) -> Unit): File
}
