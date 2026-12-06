// Adapted from Kyant's AndroidLiquidGlass catalog (Apache-2.0).
package cum.nkds.naar.ui.glass.utils

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.positionChange

/** Observe a press without consuming the click or a parent's scrolling gestures. */
internal suspend fun PointerInputScope.inspectDragGestures(
    onDragStart: (PointerInputChange) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    onDrag: (PointerInputChange, Offset) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        onDragStart(down)
        var pointer = down.id
        var released = false
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == pointer } ?: break
                if (change.changedToUpIgnoreConsumed()) {
                    val next = event.changes.firstOrNull { it.pressed }
                    if (next == null) {
                        released = true
                        break
                    }
                    pointer = next.id
                } else if (change.isConsumed) {
                    break
                } else {
                    onDrag(change, change.positionChange())
                }
            }
        } finally {
            if (released) onDragEnd() else onDragCancel()
        }
    }
}
