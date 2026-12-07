package cum.nkds.naar.ui.components

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

@Stable
class MediaZoomState {
    internal var transform by mutableStateOf(MediaTransform())
        private set
    private var viewport = MediaSize(0f, 0f)
    private var aspectRatio = 1f
    private var animationJob: Job? = null
    private var animationTarget by mutableStateOf<MediaTransform?>(null)
    val isZoomed: Boolean get() = transform.scale > 1f || animationTarget != null

    fun reset() {
        stopAnimation()
        transform = MediaTransform()
    }

    private fun stopAnimation() {
        animationJob?.cancel()
        animationJob = null
        animationTarget = null
    }

    internal fun resize(size: IntSize) {
        viewport = MediaSize(size.width.toFloat(), size.height.toFloat())
        applyGesture(1f, Offset.Zero, Offset(viewport.width / 2f, viewport.height / 2f))
    }

    internal fun updateAspectRatio(ratio: Float) {
        aspectRatio = ratio
        applyGesture(1f, Offset.Zero, Offset(viewport.width / 2f, viewport.height / 2f))
    }

    internal fun applyGesture(zoom: Float, pan: Offset, focus: Offset) {
        stopAnimation()
        transform = transform.transformed(
            zoom = zoom,
            panX = pan.x,
            panY = pan.y,
            focusX = focus.x,
            focusY = focus.y,
            viewport = viewport,
            content = fittedMediaSize(viewport, aspectRatio),
        )
    }

    internal suspend fun animateDoubleTap(focus: Offset, animationSpec: FiniteAnimationSpec<Float>) {
        val zoomIn = (animationTarget?.scale ?: transform.scale) <= 1f
        stopAnimation()
        val initial = transform
        val target = if (zoomIn) initial.transformed(
            zoom = 3f / initial.scale,
            panX = 0f,
            panY = 0f,
            focusX = focus.x,
            focusY = focus.y,
            viewport = viewport,
            content = fittedMediaSize(viewport, aspectRatio),
        ) else MediaTransform()
        val job = currentCoroutineContext().job
        animationJob = job
        animationTarget = target
        try {
            // A single spring keeps scale and translation in step around the tapped point.
            animate(initialValue = 0f, targetValue = 1f, animationSpec = animationSpec) { progress, _ ->
                val frame = MediaTransform(
                    scale = lerp(initial.scale, target.scale, progress).coerceIn(1f, 5f),
                    x = lerp(initial.x, target.x, progress),
                    y = lerp(initial.y, target.y, progress),
                )
                transform = frame.transformed(
                    zoom = 1f,
                    panX = 0f,
                    panY = 0f,
                    focusX = viewport.width / 2f,
                    focusY = viewport.height / 2f,
                    viewport = viewport,
                    content = fittedMediaSize(viewport, aspectRatio),
                )
            }
            transform = target
        } finally {
            if (animationJob === job) {
                animationJob = null
                animationTarget = null
            }
        }
    }
}

@Composable
fun ZoomableMedia(
    state: MediaZoomState,
    aspectRatio: Float,
    modifier: Modifier = Modifier,
    onTap: () -> Unit = {},
    onSwipeUp: (() -> Unit)? = null,
    content: @Composable (Modifier) -> Unit,
) {
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnSwipeUp by rememberUpdatedState(onSwipeUp)
    val scope = rememberCoroutineScope()
    val zoomAnimationSpec = remember { MotionScheme.expressive().slowSpatialSpec<Float>() }
    LaunchedEffect(state, aspectRatio) { state.updateAspectRatio(aspectRatio) }

    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged(state::resize)
            .pointerInput(state, onSwipeUp != null) {
                val swipeThreshold = 72.dp.toPx()
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var transforming = false
                    var swipingUp = false
                    var canSwipeUp = !state.isZoomed && currentOnSwipeUp != null
                    var accumulatedPan = Offset.Zero
                    do {
                        // Claim multi-touch before the pager handles a horizontal drag.
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.isConsumed }) break
                        val pan = event.calculatePan()
                        accumulatedPan += pan
                        if (event.changes.count { it.pressed } > 1 ||
                            (state.isZoomed && accumulatedPan.getDistance() > viewConfiguration.touchSlop)
                        ) {
                            transforming = true
                            swipingUp = false
                            canSwipeUp = false
                        }
                        if (transforming) {
                            val focus = event.calculateCentroid(useCurrent = false)
                            if (focus != Offset.Unspecified) {
                                state.applyGesture(event.calculateZoom(), pan, focus)
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else {
                            if (canSwipeUp && !swipingUp && accumulatedPan.getDistance() > viewConfiguration.touchSlop) {
                                // Lock a single-finger upward drag; horizontal drags belong to the pager.
                                swipingUp = accumulatedPan.y < -viewConfiguration.touchSlop &&
                                    abs(accumulatedPan.y) > abs(accumulatedPan.x)
                                canSwipeUp = swipingUp
                            }
                            if (swipingUp) {
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                if (event.changes.none { it.pressed } && accumulatedPan.y <= -swipeThreshold) {
                                    currentOnSwipeUp?.invoke()
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(state) {
                detectTapGestures(
                    onTap = { currentOnTap() },
                    onDoubleTap = { focus ->
                        scope.launch { state.animateDoubleTap(focus, zoomAnimationSpec) }
                    },
                )
            },
    ) {
        Box(
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = state.transform.scale
                scaleY = state.transform.scale
                translationX = state.transform.x
                translationY = state.transform.y
            },
        ) {
            content(Modifier.fillMaxSize())
        }
    }
}
