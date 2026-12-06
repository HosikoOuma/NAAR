package cum.nkds.naar

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import cum.nkds.naar.ui.glass.LiquidAlertDialog as AlertDialog
import androidx.compose.material3.Text
import cum.nkds.naar.ui.glass.LiquidTextButton as TextButton
import android.provider.MediaStore
import android.widget.Toast
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import cum.nkds.naar.ui.gallery.GalleryViewModel
import cum.nkds.naar.data.readMediaAccess
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaFolder
import cum.nkds.naar.data.MediaTransferMode
import cum.nkds.naar.ui.components.MediaFileDialogs
import cum.nkds.naar.ui.gallery.MediaFilesViewModel
import cum.nkds.naar.ui.gallery.albumsWithCreatedFolders
import cum.nkds.naar.ui.navigation.NaarNavigation
import cum.nkds.naar.ui.theme.NaarTheme
import cum.nkds.naar.ui.updates.AppUpdateHost
import cum.nkds.naar.ui.updates.AppUpdateViewModel

class MainActivity : ComponentActivity() {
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
    var mediaAccess by remember { mutableStateOf(readMediaAccess(context)) }
    var mediaRequests by remember { mutableStateOf<List<MediaStoreAction>>(emptyList()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        mediaAccess = readMediaAccess(context)
    }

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

    LaunchedEffect(mediaAccess) {
        galleryViewModel.onPermissionChanged(mediaAccess)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val access = readMediaAccess(context)
        mediaAccess = access
        galleryViewModel.onAppResumed(access)
    }

    uiState.tagError?.let { message ->
        AlertDialog(
            onDismissRequest = galleryViewModel::clearTagError,
            text = { Text(message) },
            confirmButton = { TextButton(onClick = galleryViewModel::clearTagError) { Text("OK") } },
        )
    }

    NaarNavigation(
        uiState = uiState.copy(albums = albums, availableFolders = availableFolders),
        onCreateTag = galleryViewModel::createTag,
        onDeleteTag = galleryViewModel::deleteTag,
        onSetTag = galleryViewModel::setTag,
        onSelectTag = galleryViewModel::selectTag,
        onRequestPermission = {
            permissionLauncher.launch(mediaReadPermissions())
        },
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

private fun mediaReadPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    )

    Build.VERSION.SDK_INT >= 33 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
    )
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}
