package cum.nkds.naar.ui.editor

import android.annotation.SuppressLint
import android.view.LayoutInflater
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import cum.nkds.naar.R
import cum.nkds.naar.data.editor.EditorVideo
import cum.nkds.naar.data.editor.PhotoCrop
import cum.nkds.naar.data.editor.VideoEdit
import cum.nkds.naar.data.editor.videoEffects
import cum.nkds.naar.ui.components.BrowseIconButton
import cum.nkds.naar.ui.glass.LiquidSlider as Slider
import cum.nkds.naar.ui.glass.LiquidTextButton as TextButton
import java.util.Locale
import kotlinx.coroutines.delay

@androidx.annotation.OptIn(UnstableApi::class)
@SuppressLint("InflateParams")
@Composable
internal fun VideoEditorPreview(
    video: EditorVideo, edit: VideoEdit, enabled: Boolean, cropMode: Boolean, cropAspect: Float?,
    onPreview: (VideoEdit) -> Unit, onCommit: (VideoEdit) -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var position by rememberSaveable(video.uri.toString()) { mutableLongStateOf(edit.startMs) }
    var wantsToPlay by rememberSaveable { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf(false) }
    var resumed by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var scrub by remember { mutableStateOf<Float?>(null) }
    val end = edit.endPosition(video.durationMs)
    val displayEdit = if (cropMode) edit.copy(crop = PhotoCrop()) else edit
    val player = remember(context, video.uri) {
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            setHandleAudioBecomingNoisy(true)
            setVideoEffects(videoEffects(displayEdit))
            repeatMode = Player.REPEAT_MODE_ONE
            setMediaItem(videoPreviewItem(video, edit))
            seekTo((position - edit.startMs).coerceIn(0L, end - edit.startMs - 1L))
        }
    }

    DisposableEffect(player, lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (!resumed) { player.pause(); wantsToPlay = false }
        }
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                playing = player.isPlaying
                buffering = player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_BUFFERING
                error = player.playerError != null
                position = player.currentPosition.coerceAtLeast(0L) + (player.currentMediaItem?.clippingConfiguration?.startPositionMs ?: 0L)
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady && (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS ||
                        reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY)) wantsToPlay = false
            }
        }
        lifecycle.addObserver(observer)
        player.addListener(listener)
        player.prepare()
        onDispose {
            position = player.currentPosition.coerceAtLeast(0L) + (player.currentMediaItem?.clippingConfiguration?.startPositionMs ?: 0L)
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(player, enabled, resumed, wantsToPlay) {
        player.playWhenReady = enabled && resumed && wantsToPlay
    }
    LaunchedEffect(player, edit.speed, edit.muted) {
        player.setPlaybackSpeed(edit.speed)
        player.volume = if (edit.muted) 0f else 1f
    }
    var renderedEdit by remember(player) { mutableStateOf(displayEdit) }
    LaunchedEffect(player, displayEdit.quarterTurns, displayEdit.flipHorizontal, displayEdit.flipVertical, displayEdit.filter, displayEdit.crop) {
        if (renderedEdit.quarterTurns != displayEdit.quarterTurns || renderedEdit.flipHorizontal != displayEdit.flipHorizontal ||
            renderedEdit.flipVertical != displayEdit.flipVertical || renderedEdit.filter != displayEdit.filter || renderedEdit.crop != displayEdit.crop) {
            // Rebuild the effect pipeline at the same position, including while paused. Media3's
            // cached redraw can retain the old effect chain until buffered frames are consumed.
            val currentPosition = player.currentPosition
            player.stop()
            player.setVideoEffects(videoEffects(displayEdit))
            player.seekTo(currentPosition)
            player.prepare()
            renderedEdit = displayEdit
        }
    }
    var previousStart by remember { mutableLongStateOf(edit.startMs) }
    var previousEnd by remember { mutableLongStateOf(end) }
    LaunchedEffect(player, edit.startMs, end) {
        if (previousStart != edit.startMs || previousEnd != end) {
            wantsToPlay = false
            player.pause()
            position = if (previousStart != edit.startMs) edit.startMs else end - 1L
            player.setMediaItem(videoPreviewItem(video, edit))
            player.seekTo(position - edit.startMs)
            player.prepare()
            previousStart = edit.startMs
            previousEnd = end
        }
    }
    LaunchedEffect(player, wantsToPlay, resumed, enabled, edit.startMs, end) {
        while (wantsToPlay && resumed && enabled) {
            position = player.currentPosition.coerceAtLeast(0L) + edit.startMs
            delay(50L)
        }
    }

    Column(modifier) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().testTag("video_editor_preview"), contentAlignment = Alignment.Center) {
            val dimensions = displayEdit.outputSize(video.width, video.height)
            val scale = minOf(maxWidth / dimensions.width, maxHeight / dimensions.height)
            Box(Modifier.width(scale * dimensions.width).height(scale * dimensions.height).clipToBounds()
                .testTag("video_editor_frame")) {
                AndroidView(
                    factory = { viewContext ->
                        (LayoutInflater.from(viewContext).inflate(R.layout.viewer_video, null) as PlayerView).apply {
                            this.player = player
                            // The Compose container follows the dimensions after effects; PlayerView
                            // otherwise fits the unedited input aspect ratio inside that container.
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                            contentDescription = context.getString(R.string.video_editor_preview)
                        }
                    },
                    update = { view ->
                        if (view.player !== player) view.player = player
                        view.keepScreenOn = playing && enabled && resumed
                    },
                    onRelease = { it.player = null },
                    modifier = Modifier.fillMaxSize(),
                )
                if (cropMode) VideoCropOverlay(edit, cropAspect, enabled && !error,
                    onPreview = { wantsToPlay = false; player.pause(); onPreview(it) },
                    onCommit = onCommit, onCancel = onCancel, modifier = Modifier.fillMaxSize())
            }
            if (error) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.video_playback_error), color = Color.White)
                TextButton(onClick = { player.prepare() }) { Text(stringResource(R.string.retry)) }
            } else if (buffering) CircularProgressIndicator(color = Color.White)
        }
        val positionLabel = stringResource(R.string.video_progress)
        Slider(
            value = scrub ?: ((position - edit.startMs).toFloat() / (end - edit.startMs)).coerceIn(0f, 1f),
            onValueChange = { fraction ->
                wantsToPlay = false
                player.pause()
                scrub = fraction
                position = (edit.startMs + ((end - edit.startMs) * fraction).toLong()).coerceIn(edit.startMs, end - 1L)
                player.seekTo(position - edit.startMs)
            },
            onValueChangeFinished = { scrub = null },
            enabled = enabled && !error,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).semantics { contentDescription = positionLabel },
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BrowseIconButton(stringResource(if (wantsToPlay) R.string.pause_video else R.string.play_video), {
                if (!wantsToPlay && (position >= end - 1L || position < edit.startMs)) {
                    player.seekTo(0L)
                    position = edit.startMs
                }
                wantsToPlay = !wantsToPlay
            }, enabled && !error) {
                Icon(painterResource(if (wantsToPlay) R.drawable.ic_pause else R.drawable.ic_play), null, tint = it)
            }
            Text(formatVideoEditTime(((position - edit.startMs).coerceAtLeast(0L) / edit.speed).toLong()),
                Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            Text(formatVideoEditTime(edit.outputDuration(video.durationMs)), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun videoPreviewItem(video: EditorVideo, edit: VideoEdit): MediaItem = MediaItem.Builder().setUri(video.uri)
    .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
        .setStartPositionMs(edit.startMs).setEndPositionMs(edit.endMs ?: C.TIME_END_OF_SOURCE).build()).build()

internal fun formatVideoEditTime(positionMs: Long): String {
    val milliseconds = positionMs.coerceAtLeast(0L)
    val seconds = milliseconds / 1000L
    return if (seconds >= 3600L) String.format(Locale.getDefault(), "%d:%02d:%02d.%03d",
        seconds / 3600L, seconds / 60L % 60L, seconds % 60L, milliseconds % 1000L)
    else String.format(Locale.getDefault(), "%d:%02d.%03d", seconds / 60L, seconds % 60L, milliseconds % 1000L)
}
