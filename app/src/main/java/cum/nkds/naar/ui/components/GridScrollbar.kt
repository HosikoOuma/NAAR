package cum.nkds.naar.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollIndicatorState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import cum.nkds.naar.R
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@Composable
fun BoxScope.GridScrollbar(state: LazyGridState, modifier: Modifier = Modifier) {
    Scrollbar(state = state, modifier = modifier, onScrollToFraction = state::scrollToFraction)
}

@Composable
fun BoxScope.GridScrollbar(state: LazyStaggeredGridState, modifier: Modifier = Modifier) {
    Scrollbar(state = state, modifier = modifier, onScrollToFraction = state::scrollToFraction)
}

@Composable
internal fun BoxScope.GridScrollbar(
    state: MasonryGridState,
    modifier: Modifier = Modifier,
    onDraggingChange: (Boolean) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    Scrollbar(state = state, modifier = modifier, onDraggingChange = onDraggingChange) { fraction ->
        scope.launch { state.scrollToFraction(fraction) }
    }
}

@Composable
private fun BoxScope.Scrollbar(
    state: ScrollableState,
    modifier: Modifier,
    onDraggingChange: (Boolean) -> Unit = {},
    onScrollToFraction: (Float) -> Unit,
) {
    val indicator = state.scrollIndicatorState ?: return
    val contentSize = indicator.contentSize.toFloat()
    val viewportSize = indicator.viewportSize.toFloat()
    if (contentSize <= viewportSize || viewportSize <= 0f) return

    var dragging by remember(state) { mutableStateOf(false) }
    val currentOnDraggingChange by rememberUpdatedState(onDraggingChange)
    val alpha = remember(state) { Animatable(0f) }
    val visible by remember(alpha) { derivedStateOf { alpha.value > 0f } }
    LaunchedEffect(state, alpha) {
        snapshotFlow { state.isScrollInProgress || dragging }.collectLatest { active ->
            if (active) {
                alpha.snapTo(1f)
            } else {
                delay(1_000)
                alpha.animateTo(0f, tween(durationMillis = 250))
            }
        }
    }
    // Remove the touch target too, so hidden scrollbar space belongs to the grid.
    if (!visible) return

    val color = if (dragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    val label = stringResource(R.string.scroll_gallery)

    Canvas(
        modifier = modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight()
            .padding(vertical = 4.dp)
            .width(32.dp)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(indicator.scrollFraction(), 0f..1f)
                setProgress { target ->
                    onScrollToFraction(target)
                    true
                }
            }
            .pointerInput(state) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    dragging = true
                    currentOnDraggingChange(true)
                    val contentSize = indicator.contentSize.toFloat()
                    val viewportSize = indicator.viewportSize.toFloat()
                    val fraction = indicator.scrollFraction()
                    // Keep the grab point inside the thumb instead of jumping to its centre.
                    val thumbHeight = (size.height * viewportSize / contentSize)
                        .coerceIn(48.dp.toPx().coerceAtMost(size.height.toFloat()), size.height.toFloat())
                    val travel = size.height - thumbHeight
                    val thumbTop = fraction * travel
                    val grabOffset = if (down.position.y in thumbTop..(thumbTop + thumbHeight)) {
                        down.position.y - thumbTop
                    } else {
                        thumbHeight / 2f
                    }
                    fun scroll(y: Float) {
                        if (travel > 0f) onScrollToFraction((y - grabOffset) / travel)
                    }
                    try {
                        scroll(down.position.y)
                        do {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed) break
                            if (change.pressed) scroll(change.position.y)
                            change.consume()
                        } while (event.changes.any { it.id == down.id && it.pressed })
                    } finally {
                        dragging = false
                        currentOnDraggingChange(false)
                    }
                }
            },
    ) {
        val thumbHeight = (size.height * viewportSize / contentSize)
            .coerceIn(48.dp.toPx().coerceAtMost(size.height), size.height)
        val thickness = if (dragging) 8.dp.toPx() else 4.dp.toPx()
        val thumbX = if (layoutDirection == LayoutDirection.Ltr) {
            size.width - thickness - 4.dp.toPx()
        } else {
            4.dp.toPx()
        }
        drawRoundRect(
            color = color.copy(alpha = (if (dragging) 1f else 0.8f) * alpha.value),
            topLeft = Offset(thumbX, indicator.scrollFraction() * (size.height - thumbHeight)),
            size = Size(thickness, thumbHeight),
            cornerRadius = CornerRadius(thickness / 2f),
        )
    }
}

private fun ScrollIndicatorState.scrollFraction(): Float {
    val maxOffset = contentSize - viewportSize
    return if (maxOffset > 0) (scrollOffset.toFloat() / maxOffset).coerceIn(0f, 1f) else 0f
}

private fun LazyGridState.scrollToFraction(fraction: Float) {
    val layout = layoutInfo
    val first = layout.visibleItemsInfo.firstOrNull() ?: return
    val rowHeight = first.size.height + layout.mainAxisItemSpacing
    if (rowHeight <= 0 || layout.maxSpan <= 0) return
    val maxOffset = ((scrollIndicatorState?.contentSize ?: 0) - layout.viewportSize.height).coerceAtLeast(0)
    val offset = fraction.coerceIn(0f, 1f) * maxOffset
    val row = (offset / rowHeight).toInt()
    requestScrollToItem(
        index = (row * layout.maxSpan).coerceIn(0, layout.totalItemsCount - 1),
        scrollOffset = (offset - row * rowHeight).roundToInt(),
    )
}

private fun LazyStaggeredGridState.scrollToFraction(fraction: Float) {
    val layout = layoutInfo
    val visibleItems = layout.visibleItemsInfo
    if (visibleItems.isEmpty() || layout.totalItemsCount == 0) return
    val target = fraction.coerceIn(0f, 1f)
    if (target == 0f || target == 1f) {
        // Another column can extend below the last item; let the layout clamp to its end.
        requestScrollToItem(
            index = if (target == 0f) 0 else layout.totalItemsCount - 1,
            scrollOffset = if (target == 0f) 0 else layout.viewportSize.height,
        )
        return
    }

    // Match the indicator's size estimate; staggered columns have no fixed row height.
    val averageItemSize = visibleItems.sumOf { it.size.height } / visibleItems.size + layout.mainAxisItemSpacing
    val laneCount = visibleItems.maxOf { it.lane } + 1
    if (averageItemSize <= 0 || laneCount <= 0) return
    val maxOffset = ((scrollIndicatorState?.contentSize ?: 0) - layout.viewportSize.height).coerceAtLeast(0)
    val offset = target * maxOffset
    val index = (offset * laneCount / averageItemSize).toInt().coerceIn(0, layout.totalItemsCount - 1)
    requestScrollToItem(
        index = index,
        scrollOffset = (offset - index.toFloat() * averageItemSize / laneCount).roundToInt(),
    )
}
