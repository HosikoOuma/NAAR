package cum.nkds.naar.ui.components

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import cum.nkds.naar.ui.browse.MediaSelectionRange
import cum.nkds.naar.ui.browse.MediaSelectionState

@Composable
internal fun Modifier.mediaRangeSelection(
    keys: List<String>,
    grid: MasonryGridState,
    selection: MediaSelectionState?,
): Modifier {
    if (selection == null) return this
    val haptics = LocalHapticFeedback.current
    val focus = LocalFocusManager.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val edge = with(LocalDensity.current) { 56.dp.toPx() }
    val maxSpeed = with(LocalDensity.current) { 900.dp.toPx() }
    var pointer by remember(grid, selection, keys) { mutableStateOf<Offset?>(null) }
    var range by remember(grid, selection, keys) { mutableStateOf<MediaSelectionRange?>(null) }

    LaunchedEffect(range, grid) {
        val activeRange = range ?: return@LaunchedEffect
        grid.scroll(MutatePriority.UserInput) {
            var previousFrame = withFrameNanos { it }
            while (pointer != null) {
                val frame = withFrameNanos { it }
                val seconds = ((frame - previousFrame) / 1_000_000_000f).coerceAtMost(0.05f)
                previousFrame = frame
                val position = pointer ?: break
                val height = grid.scrollIndicatorState.viewportSize.toFloat()
                val edgeSize = minOf(edge, height / 3f)
                if (edgeSize <= 0f) continue
                val speed = when {
                    position.y < edgeSize -> -((edgeSize - position.y) / edgeSize).coerceIn(0f, 1f)
                    position.y > height - edgeSize -> ((position.y - height + edgeSize) / edgeSize).coerceIn(0f, 1f)
                    else -> 0f
                }
                if (speed != 0f) {
                    scrollBy(speed * maxSpeed * seconds)
                    grid.itemIndexAt(position.x, position.y, nearest = true, rtl = rtl)?.let(activeRange::update)
                }
            }
        }
    }

    return pointerInput(grid, selection, keys, rtl) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            val anchor = grid.itemIndexAt(held.position.x, held.position.y, rtl = rtl)
                ?: return@awaitEachGesture
            focus.clearFocus()
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            val activeRange = selection.startRange(keys, anchor)
            range = activeRange
            pointer = held.position
            held.consume()
            try {
                do {
                    // Claim events before thumbnail clicks and scrolling, including the final up.
                    // The outer pinch handler still gets first refusal on multi-touch.
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.any { it.isConsumed } || event.changes.count { it.pressed } > 1) break
                    val change = event.changes.firstOrNull { it.id == held.id } ?: break
                    event.changes.forEach { it.consume() }
                    if (!change.pressed) break
                    pointer = change.position
                    grid.itemIndexAt(change.position.x, change.position.y, nearest = true, rtl = rtl)
                        ?.let(activeRange::update)
                } while (true)
            } finally {
                pointer = null
                range = null
            }
        }
    }
}
