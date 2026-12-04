package cum.nkds.naar

import android.Manifest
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

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        mediaAccess = readMediaAccess(context)
    }

    val mediaStoreRequestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) {
        galleryViewModel.refresh()
    }

    fun updateTrashedMedia(media: List<GalleryMedia>, trashed: Boolean) {
        if (media.isEmpty()) return
        try {
            val request = MediaStore.createTrashRequest(context.contentResolver, media.map { it.uri }, trashed)
            mediaStoreRequestLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
        } catch (_: Exception) {
            Toast.makeText(context, R.string.trash_request_error, Toast.LENGTH_LONG).show()
        }
    }

    fun permanentlyDeleteMedia(media: GalleryMedia) {
        try {
            val request = MediaStore.createDeleteRequest(context.contentResolver, listOf(media.uri))
            mediaStoreRequestLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
        } catch (_: Exception) {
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
        onDeleteTrashedMedia = ::permanentlyDeleteMedia,
    )
}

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
