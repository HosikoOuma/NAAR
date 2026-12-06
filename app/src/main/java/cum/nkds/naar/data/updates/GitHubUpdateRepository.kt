package cum.nkds.naar.data.updates

import android.content.Context
import android.os.Build
import cum.nkds.naar.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

class GitHubUpdateRepository internal constructor(
    context: Context,
    private val connect: (String, String) -> HttpsURLConnection,
) : AppUpdateRepository {
    constructor(context: Context) : this(context, ::openGitHubConnection)

    private val app = context.applicationContext

    override suspend fun checkForUpdate(): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val connection = connect(
                "https://api.github.com/repos/${BuildConfig.UPDATE_REPOSITORY}/releases/latest",
                "application/vnd.github+json",
            )
            try {
                when (connection.responseCode) {
                    HttpURLConnection.HTTP_NOT_FOUND -> UpdateCheckResult.NoPublicRelease
                    HttpURLConnection.HTTP_OK -> {
                        val json = connection.inputStream.use { input ->
                            val output = ByteArrayOutputStream()
                            val buffer = ByteArray(8192)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val count = input.read(buffer)
                                if (count == -1) break
                                if (output.size() + count > 2 * 1024 * 1024) throw AppUpdateException(UpdateFailure.INVALID_RELEASE)
                                output.write(buffer, 0, count)
                            }
                            output.toString(Charsets.UTF_8.name())
                        }
                        GitHubReleaseCodec.read(json, BuildConfig.UPDATE_REPOSITORY, BuildConfig.VERSION_NAME, Build.SUPPORTED_ABIS.toList())
                    }
                    else -> {
                        val rateLimited = connection.responseCode == 429 ||
                            (connection.responseCode == 403 && connection.getHeaderField("X-RateLimit-Remaining") == "0")
                        throw AppUpdateException(if (rateLimited) UpdateFailure.RATE_LIMIT else UpdateFailure.NETWORK)
                    }
                }
            } finally {
                connection.disconnect()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: AppUpdateException) {
            throw error
        } catch (error: Exception) {
            throw AppUpdateException(UpdateFailure.NETWORK, error)
        }
    }

    override suspend fun download(release: AppRelease, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val asset = release.apk ?: throw AppUpdateException(UpdateFailure.DOWNLOAD)
        if (!GitHubReleaseCodec.isReleaseUrl(asset.downloadUrl, BuildConfig.UPDATE_REPOSITORY, "download")) {
            throw AppUpdateException(UpdateFailure.DOWNLOAD)
        }
        val directory = File(app.cacheDir, "updates")
        val partial = File(directory, "update.pending.apk")
        val apk = File(directory, "update.apk")
        try {
            if (!directory.isDirectory && !directory.mkdirs()) throw AppUpdateException(UpdateFailure.DOWNLOAD)
            val connection = connect(asset.downloadUrl, "application/octet-stream")
            try {
                if (connection.responseCode != HttpURLConnection.HTTP_OK ||
                    (connection.contentLengthLong >= 0 && connection.contentLengthLong != asset.size)) {
                    throw AppUpdateException(UpdateFailure.DOWNLOAD)
                }
                val digest = MessageDigest.getInstance("SHA-256")
                var received = 0L
                var lastPercent = -1
                connection.inputStream.use { input ->
                    partial.outputStream().buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count == -1) break
                            received += count
                            if (received > asset.size) throw AppUpdateException(UpdateFailure.DOWNLOAD)
                            output.write(buffer, 0, count)
                            digest.update(buffer, 0, count)
                            val progress = (received.toDouble() / asset.size).toFloat()
                            val percent = (progress * 100).toInt()
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(progress)
                            }
                        }
                    }
                }
                if (received != asset.size) throw AppUpdateException(UpdateFailure.DOWNLOAD)
                val actualDigest = digest.digest().joinToString("") { "%02x".format(it) }
                if (asset.sha256 != null && !actualDigest.equals(asset.sha256, ignoreCase = true)) {
                    throw AppUpdateException(UpdateFailure.INVALID_APK)
                }
                currentCoroutineContext().ensureActive()
                validateApk(partial, release)
                if (apk.exists() && !apk.delete()) throw AppUpdateException(UpdateFailure.DOWNLOAD)
                if (!partial.renameTo(apk)) throw AppUpdateException(UpdateFailure.DOWNLOAD)
                onProgress(1f)
                apk
            } finally {
                connection.disconnect()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: AppUpdateException) {
            throw error
        } catch (error: Exception) {
            throw AppUpdateException(UpdateFailure.DOWNLOAD, error)
        } finally {
            partial.delete()
        }
    }

    private fun validateApk(file: File, release: AppRelease) {
        val info = app.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
            ?: throw AppUpdateException(UpdateFailure.INVALID_APK)
        val apkVersion = info.versionName?.let(ReleaseVersion::parse)
        val releaseVersion = ReleaseVersion.parse(release.version)
        if (info.packageName != app.packageName || info.longVersionCode <= BuildConfig.VERSION_CODE ||
            apkVersion == null || releaseVersion == null || apkVersion.compareTo(releaseVersion) != 0 ||
            (info.applicationInfo?.minSdkVersion ?: Int.MAX_VALUE) > Build.VERSION.SDK_INT) {
            throw AppUpdateException(UpdateFailure.INVALID_APK)
        }
    }

}

private fun openGitHubConnection(address: String, accept: String): HttpsURLConnection {
    var uri = URI(address)
    repeat(6) {
        if (uri.scheme != "https") throw AppUpdateException(UpdateFailure.NETWORK)
        val connection = uri.toURL().openConnection() as HttpsURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 20_000
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("User-Agent", "NAAR/${BuildConfig.VERSION_NAME}")
        connection.setRequestProperty("Accept", accept)
        if (uri.host == "api.github.com") connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        try {
            if (connection.responseCode !in listOf(301, 302, 303, 307, 308)) return connection
            val location = connection.getHeaderField("Location") ?: throw AppUpdateException(UpdateFailure.NETWORK)
            uri = uri.resolve(location)
        } catch (error: Exception) {
            connection.disconnect()
            throw error
        }
        connection.disconnect()
    }
    throw AppUpdateException(UpdateFailure.NETWORK)
}
