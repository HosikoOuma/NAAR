package cum.nkds.naar

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import cum.nkds.naar.ui.gallery.GalleryViewModel
import cum.nkds.naar.data.MediaAccess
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

    LaunchedEffect(mediaAccess) {
        galleryViewModel.onPermissionChanged(mediaAccess)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val access = readMediaAccess(context)
        mediaAccess = access
        galleryViewModel.onAppResumed(access)
    }

    NaarNavigation(
        uiState = uiState,
        onRequestPermission = {
            permissionLauncher.launch(mediaReadPermissions())
        },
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

private fun readMediaAccess(context: android.content.Context): MediaAccess {
    fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    if (Build.VERSION.SDK_INT < 33) {
        val storageGranted = granted(Manifest.permission.READ_EXTERNAL_STORAGE)
        return MediaAccess(images = storageGranted, videos = storageGranted)
    }
    val selectedAccess = Build.VERSION.SDK_INT >= 34 &&
        granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    val allImages = granted(Manifest.permission.READ_MEDIA_IMAGES)
    val allVideos = granted(Manifest.permission.READ_MEDIA_VIDEO)
    return MediaAccess(
        images = allImages || selectedAccess,
        videos = allVideos || selectedAccess,
        isLimited = !allImages || !allVideos,
    )
}
