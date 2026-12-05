package cum.nkds.naar.ui.components

import android.content.pm.ActivityInfo
import android.os.Build
import android.view.Display
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import cum.nkds.naar.data.ImageDisplayInfo
import cum.nkds.naar.data.MediaDynamicRange
import java.util.function.Consumer

@Composable
internal fun rememberViewerColorMode(imageInfo: ImageDisplayInfo?, isActive: Boolean): State<Int> {
    val redraw = remember { mutableIntStateOf(0) }
    if (!isActive) return redraw
    val activity = LocalActivity.current ?: return redraw
    val window = activity.window
    val view = LocalView.current
    // The window belongs to the Activity. A visible NavBackStackEntry remains STARTED until
    // its enter animation finishes, even though the Activity is already RESUMED.
    val lifecycle = (activity as? LifecycleOwner)?.lifecycle ?: LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateAsState()
    val previousMode = remember(window) { window.colorMode }
    DisposableEffect(window) {
        onDispose { window.colorMode = previousMode }
    }
    val mode = when {
        !state.isAtLeast(Lifecycle.State.RESUMED) -> previousMode
        imageInfo == null -> previousMode
        Build.VERSION.SDK_INT >= 34 && imageInfo.dynamicRange != MediaDynamicRange.Sdr -> ActivityInfo.COLOR_MODE_HDR
        imageInfo.isWideColorGamut -> ActivityInfo.COLOR_MODE_WIDE_COLOR_GAMUT
        else -> previousMode
    }
    DisposableEffect(window, view, mode) {
        var disposed = false
        val redrawImage = Runnable {
            if (!disposed) {
                redraw.intValue++
                view.invalidate()
            }
        }
        if (window.colorMode != mode) {
            window.colorMode = mode
            // The window surface changes asynchronously. Re-record the image on the next frame
            // so a photo first drawn in SDR is redrawn without a swipe or a second decode.
            view.postOnAnimation(redrawImage)
        }
        val display = view.display
        val ratioListener = if (Build.VERSION.SDK_INT >= 34 && mode == ActivityInfo.COLOR_MODE_HDR &&
            display?.isHdrSdrRatioAvailable == true
        ) {
            Consumer<Display> { redrawImage.run() }.also {
                // Display headroom can arrive after the window has already entered HDR mode.
                display.registerHdrSdrRatioChangedListener(view.context.mainExecutor, it)
            }
        } else {
            null
        }
        onDispose {
            disposed = true
            view.removeCallbacks(redrawImage)
            if (Build.VERSION.SDK_INT >= 34 && ratioListener != null) {
                display?.unregisterHdrSdrRatioChangedListener(ratioListener)
            }
        }
    }
    return redraw
}
