package cum.nkds.naar.ui.components

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import cum.nkds.naar.R
import kotlin.math.roundToInt

@Stable
internal class VideoPictureInPictureState(private val activity: ComponentActivity) {
    val isSupported: Boolean = activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    var isInPictureInPicture by mutableStateOf(activity.isInPictureInPictureMode)
        private set
    private var isEntering by mutableStateOf(false)
    val isActive: Boolean get() = isEntering || isInPictureInPicture

    internal val playbackAction = "${activity.packageName}.TOGGLE_PICTURE_IN_PICTURE_PLAYBACK"
    private var onPlayPause: (() -> Unit)? = null
    private var params = PictureInPictureParams.Builder().build()

    fun updatePlayback(
        aspectRatio: Float,
        sourceRect: Rect?,
        wantsToPlay: Boolean,
        onPlayPause: () -> Unit,
    ) {
        if (!isSupported) return
        this.onPlayPause = onPlayPause
        val label = activity.getString(if (wantsToPlay) R.string.pause_video else R.string.play_video)
        val action = RemoteAction(
            Icon.createWithResource(activity, if (wantsToPlay) R.drawable.ic_pause else R.drawable.ic_play),
            label,
            label,
            PendingIntent.getBroadcast(
                activity,
                0,
                Intent(playbackAction).setPackage(activity.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        val ratio = if (aspectRatio.isFinite() && aspectRatio > 0f) aspectRatio else 1f
        // Android accepts only ratios between 1:2.39 and 2.39:1, including after rounding.
        val boundedRatio = Rational((ratio.coerceIn(0.4f, 2.4f) * 10_000).roundToInt(), 10_000)
            .coerceIn(Rational(100, 239), Rational(239, 100))
        params = PictureInPictureParams.Builder()
            .setAspectRatio(boundedRatio)
            .setAutoEnterEnabled(false)
            .setSeamlessResizeEnabled(true)
            .setActions(listOf(action))
            .apply { if (sourceRect != null && !sourceRect.isEmpty) setSourceRectHint(sourceRect) }
            .build()
        if (isActive) activity.setPictureInPictureParams(params)
    }

    fun enter(): Boolean {
        if (!isSupported || onPlayPause == null || activity.isFinishing || activity.isDestroyed) return false
        if (isActive) return true
        // Hide Compose controls before Android starts shrinking the activity.
        isEntering = true
        val entered = try {
            activity.enterPictureInPictureMode(params)
        } catch (_: IllegalStateException) {
            false
        } catch (_: SecurityException) {
            false
        }
        if (!entered) isEntering = false
        return entered
    }

    fun onModeChanged(inPictureInPicture: Boolean) {
        isInPictureInPicture = inPictureInPicture
        isEntering = false
    }

    fun togglePlayback() {
        if (isActive) onPlayPause?.invoke()
    }

    fun clearPlayback() {
        onPlayPause = null
        if (!isSupported) return
        params = PictureInPictureParams.Builder().setAutoEnterEnabled(false).setActions(emptyList()).build()
        if (isActive && !activity.isDestroyed) activity.setPictureInPictureParams(params)
    }
}

@Composable
internal fun rememberVideoPictureInPictureState(): VideoPictureInPictureState? {
    val activity = LocalActivity.current as? ComponentActivity ?: return null
    val state = remember(activity) { VideoPictureInPictureState(activity) }
    DisposableEffect(activity, state) {
        val listener = Consumer<PictureInPictureModeChangedInfo> { state.onModeChanged(it.isInPictureInPictureMode) }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME || event == Lifecycle.Event.ON_STOP) {
                state.onModeChanged(activity.isInPictureInPictureMode)
            }
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == state.playbackAction) state.togglePlayback()
            }
        }
        activity.addOnPictureInPictureModeChangedListener(listener)
        activity.lifecycle.addObserver(observer)
        ContextCompat.registerReceiver(activity, receiver, IntentFilter(state.playbackAction), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            activity.removeOnPictureInPictureModeChangedListener(listener)
            activity.lifecycle.removeObserver(observer)
            activity.unregisterReceiver(receiver)
        }
    }
    return state
}
