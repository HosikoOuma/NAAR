package cum.nkds.naar.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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

@Stable
class MediaZoomState {
    internal var transform by mutableStateOf(MediaTransform())
        private set
    private var viewport = MediaSize(0f, 0f)
    private var aspectRatio = 1f
    val isZoomed: Boolean get() = transform.scale > 1f

    fun reset() {
        transform = MediaTransform()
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
}

@Composable
fun ZoomableMedia(
    state: MediaZoomState,
    aspectRatio: Float,
    modifier: Modifier = Modifier,
    onTap: () -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    val currentOnTap by rememberUpdatedState(onTap)
    LaunchedEffect(state, aspectRatio) { state.updateAspectRatio(aspectRatio) }

    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged(state::resize)
            .pointerInput(state) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var transforming = false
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
                        }
                        if (transforming) {
                            val focus = event.calculateCentroid(useCurrent = false)
                            if (focus != Offset.Unspecified) {
                                state.applyGesture(event.calculateZoom(), pan, focus)
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(state) {
                detectTapGestures(
                    onTap = { currentOnTap() },
                    onDoubleTap = { focus ->
                        if (state.isZoomed) state.reset() else state.applyGesture(3f, Offset.Zero, focus)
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
