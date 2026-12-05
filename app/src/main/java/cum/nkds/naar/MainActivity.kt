package cum.nkds.naar

import android.Manifest
import android.app.Activity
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.provider.MediaStore
import android.widget.Toast
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import cum.nkds.naar.ui.gallery.GalleryViewModel
import cum.nkds.naar.data.readMediaAccess
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.ui.navigation.NaarNavigation
import cum.nkds.naar.ui.theme.NaarTheme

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
        uiState = uiState,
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
    )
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
