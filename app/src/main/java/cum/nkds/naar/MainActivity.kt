package cum.nkds.naar

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import cum.nkds.naar.ui.glass.LiquidAlertDialog as AlertDialog
import androidx.compose.material3.Text
import cum.nkds.naar.ui.glass.LiquidTextButton as TextButton
import android.provider.MediaStore
import android.widget.Toast
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import cum.nkds.naar.ui.gallery.GalleryViewModel
import cum.nkds.naar.data.MediaAccess
import cum.nkds.naar.data.readMediaAccess
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaFolder
import cum.nkds.naar.data.MediaTransferMode
import cum.nkds.naar.ui.components.MediaFileDialogs
import cum.nkds.naar.ui.gallery.MediaFilesViewModel
import cum.nkds.naar.ui.gallery.albumsWithCreatedFolders
import cum.nkds.naar.ui.navigation.NaarNavigation
import cum.nkds.naar.ui.onboarding.MediaPermissionGate
import cum.nkds.naar.ui.theme.NaarTheme
import cum.nkds.naar.ui.updates.AppUpdateHost
import cum.nkds.naar.ui.updates.AppUpdateViewModel

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NaarTheme {
                NaarApp()
            }
        }
    }
}

@Composable
private fun NaarApp() {
    MediaPermissionGate { mediaAccess, onRequestPermission ->
        NaarGalleryApp(mediaAccess, onRequestPermission)
    }
}

@Composable
private fun NaarGalleryApp(mediaAccess: MediaAccess, onRequestPermission: () -> Unit) {
    val context = LocalContext.current
    val galleryViewModel: GalleryViewModel = viewModel()
    val uiState by galleryViewModel.uiState.collectAsStateWithLifecycle()
    val filesViewModel: MediaFilesViewModel = viewModel()
    val filesState by filesViewModel.uiState.collectAsStateWithLifecycle()
    val updateViewModel: AppUpdateViewModel = viewModel(factory = AppUpdateViewModel.Factory)
    val updateState by updateViewModel.uiState.collectAsStateWithLifecycle()
    val albums = remember(uiState.albums, filesState.folders, uiState.hiddenFolderIds) {
        albumsWithCreatedFolders(uiState.albums, filesState.folders).filterNot { it.id in uiState.hiddenFolderIds }
    }
    val availableFolders = remember(uiState.availableFolders, filesState.folders) {
        albumsWithCreatedFolders(uiState.availableFolders, filesState.folders)
    }
    val destinationFolders = remember(albums, filesState.folders, uiState.hiddenFolderIds) {
        (filesState.folders + albums.mapNotNull { it.folder } + listOf(
            MediaFolder(MediaStore.VOLUME_EXTERNAL_PRIMARY, "DCIM/"),
            MediaFolder(MediaStore.VOLUME_EXTERNAL_PRIMARY, "Pictures/"),
            MediaFolder(MediaStore.VOLUME_EXTERNAL_PRIMARY, "Movies/"),
        )).distinctBy(MediaFolder::key).filterNot { it.key in uiState.hiddenFolderIds }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.relativePath })
    }
    var mediaRequests by remember { mutableStateOf<List<MediaStoreAction>>(emptyList()) }

    val mediaStoreRequestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        mediaRequests = if (result.resultCode == Activity.RESULT_OK) mediaRequests.drop(1) else emptyList()
        galleryViewModel.refresh()
    }

    val filePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        filesViewModel.permissionResult(result.resultCode == Activity.RESULT_OK)
    }
    val folderPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        filesViewModel.folderPickerResult(
            if (result.resultCode == Activity.RESULT_OK) result.data?.data else null,
            result.data?.flags ?: 0,
        )
    }
    LaunchedEffect(filesState.folderPicker?.id) {
        val picker = filesState.folderPicker ?: return@LaunchedEffect
        if (filesViewModel.markFolderPickerLaunched(picker.id)) {
            try {
                folderPickerLauncher.launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
                    putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                    val initial = if (picker.forCreation) filesState.createFolderParent?.documentUri else null
                    putExtra(DocumentsContract.EXTRA_INITIAL_URI, initial?.let(Uri::parse) ?:
                        DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:"))
                })
            } catch (_: Exception) {
                filesViewModel.folderPickerFailed()
            }
        }
    }
    LaunchedEffect(filesState.permission?.id) {
        val permission = filesState.permission ?: return@LaunchedEffect
        if (filesViewModel.markPermissionLaunched(permission.id)) {
            try {
                filePermissionLauncher.launch(IntentSenderRequest.Builder(permission.sender).build())
            } catch (_: Exception) {
                filesViewModel.permissionResult(false)
            }
        }
    }
    LaunchedEffect(filesState.message) {
        filesState.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            filesViewModel.clearMessage()
        }
    }
    LaunchedEffect(filesState.revision) {
        if (filesState.revision > 0) galleryViewModel.refresh()
    }

    fun updateTrashedMedia(media: List<GalleryMedia>, trashed: Boolean) {
        if (media.isEmpty()) return
        mediaRequests = media.distinctBy { it.key }.chunked(500).map { MediaStoreAction(it, trashed) }
    }

    fun permanentlyDeleteMedia(media: List<GalleryMedia>) {
        if (media.isEmpty()) return
        mediaRequests = media.distinctBy { it.key }.chunked(500).map { MediaStoreAction(it, null) }
    }

    LaunchedEffect(mediaRequests) {
        val action = mediaRequests.firstOrNull() ?: return@LaunchedEffect
        try {
            val uris = action.media.map { it.uri }
            val request = if (action.trashed == null) MediaStore.createDeleteRequest(context.contentResolver, uris)
            else MediaStore.createTrashRequest(context.contentResolver, uris, action.trashed)
            mediaStoreRequestLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
        } catch (_: Exception) {
            mediaRequests = emptyList()
            Toast.makeText(context, R.string.trash_request_error, Toast.LENGTH_LONG).show()
        }
    }

    LifecycleResumeEffect(mediaAccess) {
        galleryViewModel.onAppResumed(readMediaAccess(context))
        onPauseOrDispose { }
    }

    uiState.tagError?.let { message ->
        AlertDialog(
            onDismissRequest = galleryViewModel::clearTagError,
            text = { Text(message) },
            confirmButton = { TextButton(onClick = galleryViewModel::clearTagError) { Text(stringResource(android.R.string.ok)) } },
        )
    }

    NaarNavigation(
        uiState = uiState.copy(albums = albums, availableFolders = availableFolders),
        onCreateTag = galleryViewModel::createTag,
        onRenameTag = galleryViewModel::renameTag,
        onMoveTag = galleryViewModel::moveTag,
        onDeleteTag = galleryViewModel::deleteTag,
        onSetTag = galleryViewModel::setTag,
        onSelectTag = galleryViewModel::selectTag,
        onRequestPermission = onRequestPermission,
        onTrashMedia = { media -> updateTrashedMedia(listOf(media), true) },
        onRestoreMedia = { media -> updateTrashedMedia(listOf(media), false) },
        onDeleteTrashedMedia = { permanentlyDeleteMedia(listOf(it)) },
        onTrashSelection = { updateTrashedMedia(it, true) },
        onDeleteTrashedSelection = ::permanentlyDeleteMedia,
        onSetSelectionTag = galleryViewModel::setTags,
        onMoveMedia = { filesViewModel.requestTransfer(it, MediaTransferMode.Move) },
        onCopyMedia = { filesViewModel.requestTransfer(it, MediaTransferMode.Copy) },
        onCreateFolder = filesViewModel::showCreateFolder,
        onSetFolderHidden = galleryViewModel::setFolderHidden,
        onSetFolderBlurred = galleryViewModel::setFolderBlurred,
        onInvertHiddenFolders = galleryViewModel::invertHiddenFolders,
        updateState = updateState,
        onCheckForUpdates = { updateViewModel.checkForUpdates() },
        onShowUpdate = updateViewModel::showUpdate,
    )
    MediaFileDialogs(
        state = filesState,
        folders = destinationFolders,
        onChooseFolder = filesViewModel::transferTo,
        onCreateFolder = filesViewModel::showCreateFolder,
        onSaveFolder = filesViewModel::createFolder,
        onDismissTransfer = filesViewModel::dismissTransfer,
        onDismissCreateFolder = filesViewModel::dismissCreateFolder,
        onBrowseFolders = { filesViewModel.browseFolders() },
        onChooseFolderParent = { filesViewModel.browseFolders(forCreation = true) },
    )
    AppUpdateHost(viewModel = updateViewModel, state = updateState)
}

private data class MediaStoreAction(val media: List<GalleryMedia>, val trashed: Boolean?)
