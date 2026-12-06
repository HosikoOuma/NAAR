package cum.nkds.naar.ui.updates

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import cum.nkds.naar.ui.glass.LiquidAlertDialog as AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import cum.nkds.naar.ui.glass.LiquidTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import cum.nkds.naar.R
import java.io.File

@Composable
internal fun AppUpdateHost(viewModel: AppUpdateViewModel, state: AppUpdateUiState) {
    val context = LocalContext.current
    var pendingInstallPath by rememberSaveable { mutableStateOf<String?>(null) }

    fun launchInstaller(file: File) {
        if (!file.isFile) {
            viewModel.downloadedFileMissing()
            return
        }
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
            context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                clipData = ClipData.newRawUri("NAAR update", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
            viewModel.installationStarted()
        } catch (_: Exception) {
            viewModel.installationFailed()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val path = pendingInstallPath
        pendingInstallPath = null
        if (context.packageManager.canRequestPackageInstalls()) {
            path?.let { launchInstaller(File(it)) }
        } else {
            viewModel.installationFailed(permissionDenied = true)
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            viewModel.clearMessage()
        }
    }

    AppUpdateDialog(
        state = state,
        onDismiss = viewModel::dismissUpdate,
        onDownload = viewModel::downloadUpdate,
        onInstall = { file ->
            if (context.packageManager.canRequestPackageInstalls()) {
                launchInstaller(file)
            } else {
                pendingInstallPath = file.absolutePath
                try {
                    permissionLauncher.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
                } catch (_: Exception) {
                    pendingInstallPath = null
                    viewModel.installationFailed()
                }
            }
        },
        onOpenRelease = {
            state.release?.let { release ->
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.pageUrl)))
                } catch (_: Exception) {
                    viewModel.openReleaseFailed()
                }
            }
        },
    )
}

@Composable
internal fun AppUpdateDialog(
    state: AppUpdateUiState,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onInstall: (File) -> Unit,
    onOpenRelease: () -> Unit,
) {
    val release = state.release ?: return
    if (!state.showDialog) return
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.update_available, release.version)) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.installed_version, state.currentVersion), style = MaterialTheme.typography.bodySmall)
                if (release.title != release.version && release.title != "v${release.version}") {
                    Text(release.title, style = MaterialTheme.typography.titleMedium)
                }
                if (release.notes.isNotBlank()) SelectionContainer { Text(release.notes) }
                when {
                    state.isDownloading -> {
                        LinearProgressIndicator(progress = { state.downloadProgress }, modifier = Modifier.fillMaxWidth())
                        Text(stringResource(R.string.update_downloading, (state.downloadProgress * 100).toInt()))
                    }
                    state.downloadedApk != null -> Text(stringResource(R.string.update_ready))
                    release.apk != null -> Text(stringResource(R.string.update_download_size, Formatter.formatFileSize(context, release.apk.size)))
                    else -> Text(stringResource(R.string.update_no_compatible_apk))
                }
                state.downloadFailure?.let { Text(stringResource(it.messageRes), color = MaterialTheme.colorScheme.error) }
                if (release.apk != null) {
                    TextButton(onClick = onOpenRelease, enabled = !state.isDownloading) { Text(stringResource(R.string.update_open_github)) }
                }
            }
        },
        confirmButton = {
            if (!state.isDownloading) {
                val downloaded = state.downloadedApk
                TextButton(onClick = {
                    when {
                        downloaded != null -> onInstall(downloaded)
                        release.apk != null -> onDownload()
                        else -> onOpenRelease()
                    }
                }) {
                    Text(stringResource(when {
                        downloaded != null -> R.string.update_install
                        release.apk != null -> R.string.update_download
                        else -> R.string.update_open_github
                    }))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(if (state.isDownloading) R.string.cancel else R.string.update_later))
            }
        },
    )
}
