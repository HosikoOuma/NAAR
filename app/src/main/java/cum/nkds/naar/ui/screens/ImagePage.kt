package cum.nkds.naar.ui.screens

import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import cum.nkds.naar.ui.glass.LiquidIconButton as FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import coil.compose.AsyncImage
import cum.nkds.naar.R
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.ImageDisplayInfo
import cum.nkds.naar.data.imageDisplayInfo
import cum.nkds.naar.data.mediaImageRequest
import cum.nkds.naar.ui.components.MediaZoomState
import cum.nkds.naar.ui.components.ZoomableMedia
import cum.nkds.naar.ui.glass.LocalViewerMediaBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop

@Composable
internal fun ImagePage(
    media: GalleryMedia,
    zoomState: MediaZoomState,
    isActive: Boolean,
    onDisplayInfo: (ImageDisplayInfo?) -> Unit,
    colorModeRedraw: State<Int>,
    onTap: () -> Unit,
    onShowDetails: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val mediaBackdrop = LocalViewerMediaBackdrop.current
    val request = remember(context, media) { mediaImageRequest(context, media, animate = true) }
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var drawable by remember(media.key) { mutableStateOf<Drawable?>(null) }
    var failed by remember(media.key) { mutableStateOf(false) }
    var retry by remember(media.key) { mutableIntStateOf(0) }
    var aspectRatio by remember(media.key) {
        mutableFloatStateOf(if (media.height > 0) media.width.toFloat() / media.height else 1f)
    }

    LaunchedEffect(drawable, isActive, lifecycleState) {
        (drawable as? Animatable)?.let { animation ->
            if (isActive && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)) animation.start() else animation.stop()
        }
    }
    DisposableEffect(drawable) {
        val animation = drawable as? Animatable
        onDispose { animation?.stop() }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        ZoomableMedia(
            state = zoomState,
            aspectRatio = aspectRatio,
            modifier = Modifier.fillMaxSize().then(mediaBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier),
            onTap = onTap,
            onSwipeUp = onShowDetails,
        ) { modifier ->
            key(retry) {
                AsyncImage(
                    model = request,
                    // The viewer pager labels the current photo or video.
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = modifier.drawWithContent {
                        // Observe inside the image's draw layer, not just the window or composition.
                        colorModeRedraw.value
                        drawContent()
                    },
                    onLoading = { failed = false },
                    onSuccess = { result ->
                        val image = result.result.drawable
                        drawable = image
                        onDisplayInfo(image.imageDisplayInfo())
                        if (image.intrinsicWidth > 0 && image.intrinsicHeight > 0) {
                            aspectRatio = image.intrinsicWidth.toFloat() / image.intrinsicHeight
                        }
                    },
                    onError = {
                        drawable = null
                        failed = true
                        onDisplayInfo(null)
                    },
                )
            }
        }
        if (failed) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.photo_unavailable), color = Color.White)
                FilledIconButton(onClick = { retry++ }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.retry))
                }
            }
        }
    }
}
