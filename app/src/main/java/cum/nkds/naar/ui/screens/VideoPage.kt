package cum.nkds.naar.ui.screens

import android.annotation.SuppressLint
import android.graphics.Rect
import android.view.LayoutInflater
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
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
import cum.nkds.naar.R
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.ui.components.MediaZoomState
import cum.nkds.naar.ui.components.VideoPictureInPictureState
import cum.nkds.naar.ui.components.ZoomableMedia
import cum.nkds.naar.ui.components.formatMediaDuration
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.math.roundToInt

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@SuppressLint("InflateParams") // AndroidView supplies the layout parameters and measures the view.
@Composable
internal fun VideoPage(
    media: GalleryMedia,
    zoomState: MediaZoomState,
    isActive: Boolean,
    controlsVisible: Boolean,
    onTap: () -> Unit,
    pictureInPicture: VideoPictureInPictureState? = null,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var positionMs by rememberSaveable(media.key) { mutableLongStateOf(0L) }
    var wantsToPlay by rememberSaveable(media.key) { mutableStateOf(true) }
    var repeat by rememberSaveable(media.key) { mutableStateOf(false) }
    var muted by rememberSaveable(media.key) { mutableStateOf(false) }
    var durationMs by remember(media.key) { mutableLongStateOf(media.durationMs) }
    var playing by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var hasError by remember { mutableStateOf(false) }
    var seekable by remember { mutableStateOf(false) }
    var aspectRatio by remember(media.key) {
        mutableFloatStateOf(if (media.height > 0) media.width.toFloat() / media.height else 1f)
    }
    var lifecycleState by remember(lifecycle) { mutableStateOf(lifecycle.currentState) }
    val inPictureInPicture = pictureInPicture?.isActive == true
    val playbackAllowed = lifecycleState.isAtLeast(Lifecycle.State.STARTED) &&
        (lifecycleState.isAtLeast(Lifecycle.State.RESUMED) || inPictureInPicture)
    var videoBounds by remember(media.key) { mutableStateOf<Rect?>(null) }

    val player = remember(context, media.key) {
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                true,
            )
            setHandleAudioBecomingNoisy(true)
            setMediaItem(MediaItem.fromUri(media.uri))
            seekTo(positionMs)
        }
    }

    DisposableEffect(lifecycle, player, pictureInPicture) {
        val observer = LifecycleEventObserver { _, _ ->
            lifecycleState = lifecycle.currentState
            if (!lifecycleState.isAtLeast(Lifecycle.State.STARTED) ||
                (!lifecycleState.isAtLeast(Lifecycle.State.RESUMED) && pictureInPicture?.isActive != true)
            ) player.pause()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                playing = player.isPlaying
                buffering = player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_IDLE
                hasError = player.playerError != null
                seekable = player.isCurrentMediaItemSeekable
                if (player.duration != C.TIME_UNSET) durationMs = player.duration.coerceAtLeast(0L)
                positionMs = player.currentPosition.coerceAtLeast(0L)
                val videoSize = player.videoSize
                if (videoSize.width > 0 && videoSize.height > 0) {
                    aspectRatio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                }
                if (player.playbackState == Player.STATE_ENDED) wantsToPlay = false
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady && (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS ||
                        reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY)
                ) {
                    wantsToPlay = false
                }
            }
        }
        player.addListener(listener)
        player.prepare()
        onDispose {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player, wantsToPlay, isActive, playbackAllowed) {
        player.playWhenReady = wantsToPlay && isActive && playbackAllowed
    }
    LaunchedEffect(player, repeat) {
        player.repeatMode = if (repeat) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }
    LaunchedEffect(player, muted) { player.volume = if (muted) 0f else 1f }
    LaunchedEffect(player, playbackAllowed, playing) {
        while (playbackAllowed && playing) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            delay(200)
        }
    }

    DisposableEffect(pictureInPicture, player, isActive) {
        onDispose { if (isActive) pictureInPicture?.clearPlayback() }
    }
    LaunchedEffect(pictureInPicture, player, isActive, hasError, aspectRatio, videoBounds, wantsToPlay) {
        if (isActive) {
            if (hasError) {
                pictureInPicture?.clearPlayback()
            } else {
                pictureInPicture?.updatePlayback(aspectRatio, videoBounds, wantsToPlay) {
                    if (!wantsToPlay && player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
                    wantsToPlay = !wantsToPlay
                }
            }
        }
    }
    LaunchedEffect(inPictureInPicture) {
        if (inPictureInPicture) zoomState.reset()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ZoomableMedia(
                state = zoomState,
                aspectRatio = aspectRatio,
                modifier = Modifier.fillMaxSize(),
                onTap = onTap,
            ) { modifier ->
                AndroidView(
                    factory = { viewContext ->
                        (LayoutInflater.from(viewContext).inflate(R.layout.viewer_video, null) as PlayerView).apply {
                            setEnableComposeSurfaceSyncWorkaround(true)
                            this.player = player
                        }
                    },
                    update = { view ->
                        view.contentDescription = media.displayName
                        view.keepScreenOn = playing && isActive && playbackAllowed
                    },
                    onRelease = { view -> view.player = null },
                    modifier = modifier.onGloballyPositioned { coordinates ->
                        if (!inPictureInPicture) {
                            val bounds = coordinates.boundsInWindow()
                            val ratio = if (aspectRatio.isFinite() && aspectRatio > 0f) aspectRatio else 1f
                            val width = min(bounds.width, bounds.height * ratio)
                            val height = width / ratio
                            val left = bounds.left + (bounds.width - width) / 2f
                            val top = bounds.top + (bounds.height - height) / 2f
                            videoBounds = Rect(
                                left.roundToInt(), top.roundToInt(),
                                (left + width).roundToInt(), (top + height).roundToInt(),
                            )
                        }
                    },
                )
            }
            if (hasError && controlsVisible && !inPictureInPicture) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp),
                ) {
                    Text(stringResource(R.string.video_playback_error), color = Color.White)
                    Button(onClick = {
                        player.prepare()
                        wantsToPlay = true
                    }) {
                        Text(stringResource(R.string.retry))
                    }
                }
            } else if (buffering && controlsVisible && !inPictureInPicture) {
                CircularWavyProgressIndicator(color = Color.White, modifier = Modifier.size(48.dp))
            }
        }

        if (!inPictureInPicture) AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Box(
                modifier = Modifier.background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))),
                ).navigationBarsPadding(),
            ) {
                VideoControls(
                    positionMs = positionMs,
                    durationMs = durationMs,
                    playing = playing,
                    wantsToPlay = wantsToPlay,
                    repeat = repeat,
                    muted = muted,
                    seekable = seekable && !hasError,
                    enabled = !hasError,
                    onSeek = {
                        player.seekTo(it)
                        positionMs = it
                    },
                    onPlayChange = { play ->
                        if (play && player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
                        wantsToPlay = play
                    },
                    onRepeatChange = { repeat = it },
                    onMuteChange = { muted = it },
                    onPictureInPicture = if (pictureInPicture?.isSupported == true && isActive) {
                        {
                            zoomState.reset()
                            if (!pictureInPicture.enter()) {
                                Toast.makeText(context, R.string.picture_in_picture_unavailable, Toast.LENGTH_LONG).show()
                            }
                        }
                    } else null,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VideoControls(
    positionMs: Long,
    durationMs: Long,
    playing: Boolean,
    wantsToPlay: Boolean,
    repeat: Boolean,
    muted: Boolean,
    seekable: Boolean,
    enabled: Boolean,
    onSeek: (Long) -> Unit,
    onPlayChange: (Boolean) -> Unit,
    onRepeatChange: (Boolean) -> Unit,
    onMuteChange: (Boolean) -> Unit,
    onPictureInPicture: (() -> Unit)?,
) {
    var scrubFraction by remember { mutableStateOf<Float?>(null) }
    val fraction = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val sliderState = rememberSliderState()
    SideEffect { sliderState.value = scrubFraction ?: fraction }
    val progressLabel = stringResource(R.string.video_progress)
    val labels = listOf(
        stringResource(if (wantsToPlay) R.string.pause_video else R.string.play_video),
        stringResource(R.string.repeat_video),
        stringResource(if (muted) R.string.unmute_video else R.string.mute_video),
    )
    val icons = listOf(
        if (wantsToPlay) R.drawable.ic_pause else R.drawable.ic_play,
        R.drawable.ic_repeat,
        if (muted) R.drawable.ic_volume_off else R.drawable.ic_volume_up,
    )
    val checked = listOf(wantsToPlay, repeat, muted)
    val actions = listOf(onPlayChange, onRepeatChange, onMuteChange)
    val interactions = remember { List(3) { MutableInteractionSource() } }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Slider(
            state = sliderState,
            onValueChange = {
                sliderState.value = it
                scrubFraction = it
            },
            onValueChangeFinished = {
                scrubFraction?.let { onSeek((it * durationMs).toLong().coerceIn(0L, durationMs)) }
                scrubFraction = null
            },
            enabled = seekable && durationMs > 0L,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = progressLabel },
            track = { state ->
                LinearWavyProgressIndicator(
                    progress = { state.value },
                    modifier = Modifier.fillMaxWidth().height(12.dp),
                    trackColor = Color.White.copy(alpha = 0.24f),
                    waveSpeed = if (playing) 24.dp else 0.dp,
                )
            },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatMediaDuration(scrubFraction?.let { (it * durationMs).toLong() } ?: positionMs),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatMediaDuration(durationMs),
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.labelMedium,
                )
                if (onPictureInPicture != null) {
                    IconButton(onClick = onPictureInPicture, enabled = enabled) {
                        Icon(
                            painterResource(R.drawable.ic_picture_in_picture),
                            contentDescription = stringResource(R.string.picture_in_picture),
                            tint = Color.White,
                        )
                    }
                }
            }
        }
        ButtonGroup(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState = menuState) },
        ) {
            labels.forEachIndexed { index, label ->
                customItem(
                    buttonGroupContent = {
                        ToggleButton(
                            checked = checked[index],
                            onCheckedChange = actions[index],
                            enabled = enabled,
                            interactionSource = interactions[index],
                            shapes = when (index) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                2 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f).height(64.dp)
                                .animateWidth(interactions[index], compressionLimit = 8.dp),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(painterResource(icons[index]), contentDescription = null, modifier = Modifier.size(24.dp))
                                Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                    },
                    menuContent = { menuState ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            enabled = enabled,
                            onClick = {
                                actions[index](!checked[index])
                                menuState.dismiss()
                            },
                        )
                    },
                )
            }
        }
    }
}
