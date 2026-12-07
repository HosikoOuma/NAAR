package cum.nkds.naar.ui.onboarding

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import cum.nkds.naar.data.MediaAccess
import cum.nkds.naar.data.mediaReadPermissions
import cum.nkds.naar.data.readMediaAccess

@Composable
internal fun MediaPermissionGate(content: @Composable (MediaAccess, () -> Unit) -> Unit) {
    val context = LocalContext.current
    var access by remember { mutableStateOf(readMediaAccess(context)) }
    var requestInProgress by rememberSaveable { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }

    fun refreshAccess() {
        access = readMediaAccess(context)
        if (access.hasAccess) denied = false
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        requestInProgress = false
        refreshAccess()
        denied = !access.hasAccess
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refreshAccess() }

    val requestPermission: () -> Unit = {
        if (!requestInProgress) {
            requestInProgress = true
            launcher.launch(mediaReadPermissions())
        }
    }

    MediaAccessContent(
        access = access,
        requestInProgress = requestInProgress,
        permissionDenied = denied,
        onRequestPermission = requestPermission,
    ) {
        content(access, requestPermission)
    }
}

@Composable
internal fun MediaAccessContent(
    access: MediaAccess,
    requestInProgress: Boolean = false,
    permissionDenied: Boolean = false,
    onRequestPermission: () -> Unit,
    content: @Composable () -> Unit,
) {
    val motion = remember { MotionScheme.expressive() }
    AnimatedContent(
        targetState = access.hasAccess,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            (fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.slowSpatialSpec(), initialScale = 0.96f))
                .togetherWith(fadeOut(motion.fastEffectsSpec()))
                .using(null)
        },
        label = "Welcome to gallery",
    ) { hasAccess ->
        if (hasAccess) {
            content()
        } else {
            WelcomeScreen(
                requestInProgress = requestInProgress,
                permissionDenied = permissionDenied,
                onRequestPermission = onRequestPermission,
            )
        }
    }
}
