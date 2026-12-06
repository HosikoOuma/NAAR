// Adapted from Kyant's AndroidLiquidGlass catalog (Apache-2.0).
// Uses Android frame/time APIs and consumes horizontal drags after touch slop.
package cum.nkds.naar.ui.glass.utils

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

internal class DampedDragAnimation(
    private val animationScope: CoroutineScope,
    initialValue: Float,
    private val valueRange: ClosedFloatingPointRange<Float>,
    visibilityThreshold: Float,
    private val initialScale: Float = 1f,
    private val pressedScale: Float = 1.5f,
    private val onDragStarted: DampedDragAnimation.(Offset) -> Unit = {},
    private val onDragStopped: DampedDragAnimation.() -> Unit = {},
    private val onDragCancelled: DampedDragAnimation.() -> Unit = {},
    private val onDrag: DampedDragAnimation.(IntSize, Offset) -> Unit,
) {
    private val valueAnimationSpec = spring(1f, 1000f, visibilityThreshold)
    private val velocityAnimationSpec = spring(0.5f, 300f, visibilityThreshold * 10f)
    private val pressAnimationSpec = spring(1f, 1000f, 0.001f)
    private val scaleXAnimationSpec = spring(0.6f, 250f, 0.001f)
    private val scaleYAnimationSpec = spring(0.7f, 250f, 0.001f)
    private val valueAnimation = Animatable(initialValue, visibilityThreshold)
    private val velocityAnimation = Animatable(0f, 5f)
    private val pressAnimation = Animatable(0f, 0.001f)
    private val scaleXAnimation = Animatable(initialScale, 0.001f)
    private val scaleYAnimation = Animatable(initialScale, 0.001f)
    private val mutatorMutex = MutatorMutex()
    private val velocityTracker = VelocityTracker()
    private var releaseJob: Job? = null
    private var isDragging = false

    val value: Float get() = valueAnimation.value
    val progress: Float
        get() = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start))
            .coerceIn(0f, 1f)
    val pressProgress: Float get() = pressAnimation.value
    val scaleX: Float get() = scaleXAnimation.value
    val scaleY: Float get() = scaleYAnimation.value
    val velocity: Float get() = velocityAnimation.value

    val pressModifier: Modifier = Modifier.pointerInput(this) {
        inspectDragGestures(
            onDragStart = { press() },
            onDragEnd = ::release,
            onDragCancel = ::release,
            onDrag = { _, _ -> },
        )
    }

    val modifier: Modifier = Modifier.pointerInput(this) {
        detectHorizontalDragGestures(
            onDragStart = {
                isDragging = true
                press()
                onDragStarted(it)
            },
            onDragEnd = {
                isDragging = false
                onDragStopped()
                release()
            },
            onDragCancel = {
                isDragging = false
                onDragCancelled()
                release()
            },
        ) { change, amount ->
            change.consume()
            onDrag(size, Offset(amount, 0f))
        }
    }

    fun press() {
        releaseJob?.cancel()
        velocityTracker.resetTracking()
        animationScope.launch {
            launch { pressAnimation.animateTo(1f, pressAnimationSpec) }
            launch { scaleXAnimation.animateTo(pressedScale, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(pressedScale, scaleYAnimationSpec) }
        }
    }

    fun release() {
        // A tap detector is cancelled when the horizontal drag wins touch slop.
        // Its onPress finally block must not end the glass animation mid-drag.
        if (isDragging) return
        releaseJob?.cancel()
        releaseJob = animationScope.launch {
            withFrameNanos { }
            val threshold = (valueRange.endInclusive - valueRange.start) * 0.025f
            snapshotFlow { abs(valueAnimation.value - valueAnimation.targetValue) }
                .first { it <= threshold }
            launch { pressAnimation.animateTo(0f, pressAnimationSpec) }
            launch { scaleXAnimation.animateTo(initialScale, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(initialScale, scaleYAnimationSpec) }
        }
    }

    fun updateValue(value: Float) {
        animationScope.launch {
            valueAnimation.animateTo(value.coerceIn(valueRange), valueAnimationSpec) {
                velocityTracker.addPosition(SystemClock.uptimeMillis(), Offset(this.value, 0f))
                val velocity = velocityTracker.calculateVelocity().x /
                    (valueRange.endInclusive - valueRange.start)
                animationScope.launch { velocityAnimation.animateTo(velocity, velocityAnimationSpec) }
            }
        }
    }

    fun animateToValue(value: Float) {
        animationScope.launch {
            mutatorMutex.mutate {
                press()
                launch { valueAnimation.animateTo(value.coerceIn(valueRange), valueAnimationSpec) }
                launch { velocityAnimation.animateTo(0f, velocityAnimationSpec) }
                release()
            }
        }
    }
}
