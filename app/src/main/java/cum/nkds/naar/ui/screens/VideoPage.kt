package cum.nkds.naar.ui.screens

import android.annotation.SuppressLint
import android.graphics.Rect
import android.view.LayoutInflater
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import cum.nkds.naar.ui.glass.LiquidButton as Button
import cum.nkds.naar.ui.glass.LiquidDropdownMenu as DropdownMenu
import cum.nkds.naar.ui.glass.LiquidDropdownMenuItem as LiquidDropdownMenuItem
import cum.nkds.naar.ui.glass.LiquidIconButton as FilledIconButton
import androidx.compose.material3.Icon
import cum.nkds.naar.ui.glass.LiquidIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import cum.nkds.naar.ui.glass.LiquidSlider as Slider
import androidx.compose.material3.Text
import cum.nkds.naar.ui.glass.LiquidToggleButton as ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.media3.common.PlaybackParameters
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
import cum.nkds.naar.ui.glass.LiquidCapsule
import cum.nkds.naar.ui.glass.LocalViewerMediaBackdrop
import cum.nkds.naar.ui.glass.liquidGlass
import com.kyant.backdrop.backdrops.layerBackdrop
import kotlinx.coroutines.delay
import java.text.NumberFormat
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
    onShowDetails: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val mediaBackdrop = LocalViewerMediaBackdrop.current
    val timeBubbleSurface = Color.White.copy(alpha = 0.24f)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var positionMs by rememberSaveable(media.key) { mutableLongStateOf(0L) }
    var wantsToPlay by rememberSaveable(media.key) { mutableStateOf(true) }
    var repeat by rememberSaveable(media.key) { mutableStateOf(false) }
    var muted by rememberSaveable(media.key) { mutableStateOf(false) }
    var playbackSpeed by rememberSaveable(media.key) { mutableFloatStateOf(1f) }
    var durationMs by remember(media.key) { mutableLongStateOf(media.durationMs) }
    var playing by remember(media.key) { mutableStateOf(false) }
    var buffering by remember(media.key) { mutableStateOf(true) }
    var hasError by remember(media.key) { mutableStateOf(false) }
    var seekable by remember(media.key) { mutableStateOf(false) }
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
    LaunchedEffect(player, playbackSpeed) { player.playbackParameters = PlaybackParameters(playbackSpeed) }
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
                modifier = Modifier.fillMaxSize().then(
                    mediaBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier,
                ),
                onTap = onTap,
                onSwipeUp = onShowDetails,
            ) { modifier ->
                AndroidView(
                    factory = { viewContext ->
                        (LayoutInflater.from(viewContext).inflate(R.layout.viewer_video, null) as PlayerView).apply {
                            this.player = player
                        }
                    },
                    update = { view ->
                        if (view.player !== player) view.player = player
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
                    FilledIconButton(onClick = {
                        player.prepare()
                        wantsToPlay = true
                    }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.retry))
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
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            VideoControls(
                positionMs = positionMs,
                durationMs = durationMs,
                wantsToPlay = wantsToPlay,
                repeat = repeat,
                muted = muted,
                seekable = seekable && !hasError,
                enabled = !hasError,
                playbackSpeed = playbackSpeed,
                pictureInPictureEnabled = isActive,
                glassSurfaceColor = timeBubbleSurface,
                sliderTrackColor = Color.Transparent,
                onSeek = {
                    player.seekTo(it)
                    positionMs = it
                },
                onSkip = { offsetMs ->
                    val target = (player.currentPosition + offsetMs).coerceIn(0L, durationMs)
                    player.seekTo(target)
                    positionMs = target
                },
                onPlaybackSpeedChange = { playbackSpeed = it },
                onPlayChange = { play ->
                    if (play && player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
                    wantsToPlay = play
                },
                onRepeatChange = { repeat = it },
                onMuteChange = { muted = it },
                onPictureInPicture = if (pictureInPicture?.isSupported == true) {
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VideoControls(
    positionMs: Long,
    durationMs: Long,
    wantsToPlay: Boolean,
    repeat: Boolean,
    muted: Boolean,
    seekable: Boolean,
    enabled: Boolean,
    playbackSpeed: Float,
    pictureInPictureEnabled: Boolean,
    glassSurfaceColor: Color,
    sliderTrackColor: Color,
    onSeek: (Long) -> Unit,
    onSkip: (Long) -> Unit,
    onPlaybackSpeedChange: (Float) -> Unit,
    onPlayChange: (Boolean) -> Unit,
    onRepeatChange: (Boolean) -> Unit,
    onMuteChange: (Boolean) -> Unit,
    onPictureInPicture: (() -> Unit)?,
) {
    var scrubFraction by remember { mutableStateOf<Float?>(null) }
    var speedMenuExpanded by remember { mutableStateOf(false) }
    val fraction = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val progressLabel = stringResource(R.string.video_progress)
    val rewindLabel = stringResource(R.string.rewind_10_seconds)
    val forwardLabel = stringResource(R.string.forward_10_seconds)
    val rateLabel = formatPlaybackSpeed(playbackSpeed, LocalConfiguration.current.locales[0])
    val speedDescription = stringResource(R.string.playback_speed_current, rateLabel)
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

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Slider(
            value = scrubFraction ?: fraction,
            onValueChange = {
                scrubFraction = it
            },
            onValueChangeFinished = {
                scrubFraction?.let { onSeek((it * durationMs).toLong().coerceIn(0L, durationMs)) }
                scrubFraction = null
            },
            enabled = seekable && durationMs > 0L,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = progressLabel },
            trackColor = sliderTrackColor,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DurationBubble(
                text = formatMediaDuration(scrubFraction?.let { (it * durationMs).toLong() } ?: positionMs),
                glassSurfaceColor = glassSurfaceColor,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                DurationBubble(
                    text = formatMediaDuration(durationMs),
                    glassSurfaceColor = glassSurfaceColor,
                    muted = true,
                )
                Box {
                    Button(
                        onClick = { speedMenuExpanded = true },
                        modifier = Modifier.semantics {
                            contentDescription = speedDescription
                        },
                        surfaceColor = Color.Transparent,
                    ) { Text(rateLabel, color = Color.White) }
                    DropdownMenu(
                        expanded = speedMenuExpanded,
                        onDismissRequest = { speedMenuExpanded = false },
                    ) {
                        Text(
                            text = stringResource(R.string.playback_speed),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        PLAYBACK_SPEEDS.forEach { speed ->
                            val optionLabel = formatPlaybackSpeed(speed, LocalConfiguration.current.locales[0])
                            LiquidDropdownMenuItem(
                                text = { Text(optionLabel) },
                                onClick = {
                                    onPlaybackSpeedChange(speed)
                                    speedMenuExpanded = false
                                },
                                selected = speed == playbackSpeed,
                                trailingIcon = {
                                    if (speed == playbackSpeed) Icon(Icons.Rounded.Check, contentDescription = null)
                                },
                            )
                        }
                    }
                }
                if (onPictureInPicture != null) {
                    IconButton(
                        onClick = onPictureInPicture,
                        enabled = enabled && pictureInPictureEnabled,
                        surfaceColor = Color.Transparent,
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_picture_in_picture),
                            contentDescription = stringResource(R.string.picture_in_picture),
                            tint = Color.White,
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = { onSkip(-10_000L) },
                enabled = enabled && seekable && durationMs > 0L,
                modifier = Modifier.weight(1f).height(56.dp).semantics { contentDescription = rewindLabel },
                surfaceColor = Color.Transparent,
            ) { Text("−10", color = Color.White) }
            ToggleButton(
                checked = wantsToPlay,
                onCheckedChange = onPlayChange,
                enabled = enabled,
                modifier = Modifier.weight(1f).height(56.dp),
                surfaceColor = if (wantsToPlay) Color.White.copy(alpha = 0.88f) else Color.Transparent,
            ) {
                Icon(
                    painterResource(if (wantsToPlay) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = stringResource(if (wantsToPlay) R.string.pause_video else R.string.play_video),
                    modifier = Modifier.size(28.dp),
                    tint = if (wantsToPlay) Color.Black else Color.White,
                )
            }
            Button(
                onClick = { onSkip(10_000L) },
                enabled = enabled && seekable && durationMs > 0L,
                modifier = Modifier.weight(1f).height(56.dp).semantics { contentDescription = forwardLabel },
                surfaceColor = Color.Transparent,
            ) { Text("+10", color = Color.White) }
            labels.forEachIndexed { index, label ->
                if (index == 0) return@forEachIndexed
                val selected = checked[index]
                ToggleButton(
                    checked = selected,
                    onCheckedChange = actions[index],
                    enabled = enabled,
                    modifier = Modifier.weight(1f).height(56.dp),
                    surfaceColor = if (selected) Color.White.copy(alpha = 0.88f) else Color.Transparent,
                ) {
                    Icon(
                        painterResource(icons[index]),
                        contentDescription = label,
                        modifier = Modifier.size(28.dp),
                        tint = if (selected) Color.Black else Color.White,
                    )
                }
            }
        }
    }
}

private val PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

private fun formatPlaybackSpeed(speed: Float, locale: java.util.Locale): String {
    val fractionDigits = when {
        speed % 1f == 0f -> 0
        speed * 10f % 1f == 0f -> 1
        else -> 2
    }
    val number = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = fractionDigits
        maximumFractionDigits = 2
    }.format(speed)
    return "$number×"
}

@Composable
private fun DurationBubble(
    text: String,
    glassSurfaceColor: Color,
    muted: Boolean = false,
) {
    Text(
        text = text,
        color = Color.White.copy(alpha = if (muted) 0.76f else 1f),
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.liquidGlass(
            shape = LiquidCapsule,
            tint = glassSurfaceColor,
            blurRadius = 6.dp,
            refraction = 6.dp,
        ).padding(horizontal = 8.dp, vertical = 5.dp),
    )
}
