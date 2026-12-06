// Adapted from Kyant's AndroidLiquidGlass catalog (Apache-2.0).
// Adds full-track dragging, seek completion, disabled and accessibility support.
package cum.nkds.naar.ui.glass.components

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import cum.nkds.naar.ui.glass.utils.DampedDragAnimation
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt

@Composable
internal fun LiquidSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    trackColor: Color? = null,
) {
    require(valueRange.endInclusive > valueRange.start) { "Slider range must be increasing." }
    val isLightTheme = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val accentColor = if (isLightTheme) Color(0xFF0088FF) else Color(0xFF0091FF)
    val resolvedTrackColor = trackColor ?: if (isLightTheme) Color(0x33787878) else Color(0x5C787880)
    val currentValue by rememberUpdatedState(value.coerceIn(valueRange))
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    val trackBackdrop = rememberLayerBackdrop()
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val scope = rememberCoroutineScope()

    fun commit(target: Float): Boolean {
        if (!enabled) return false
        val clamped = target.coerceIn(valueRange)
        if (clamped == currentValue) return false
        currentOnChange(clamped)
        currentOnFinished?.invoke()
        return true
    }

    BoxWithConstraints(
        modifier.fillMaxWidth().sizeIn(minHeight = 48.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(currentValue, valueRange)
                if (!enabled) disabled()
                setProgress { commit(it) }
            }
            .onKeyEvent {
                if (!enabled || it.type != KeyEventType.KeyDown) return@onKeyEvent false
                val step = (valueRange.endInclusive - valueRange.start) / 20f
                val target = when (it.key) {
                    Key.DirectionRight -> currentValue + if (isLtr) step else -step
                    Key.DirectionLeft -> currentValue + if (isLtr) -step else step
                    Key.DirectionUp -> currentValue + step
                    Key.DirectionDown -> currentValue - step
                    Key.MoveHome -> valueRange.start
                    Key.MoveEnd -> valueRange.endInclusive
                    else -> return@onKeyEvent false
                }
                commit(target)
                true
            }
            .focusable(enabled),
        contentAlignment = Alignment.CenterStart,
    ) {
        val trackWidth = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val range = valueRange.endInclusive - valueRange.start
        fun valueAt(x: Float): Float {
            val fraction = (x / trackWidth).coerceIn(0f, 1f)
            return valueRange.start + range * if (isLtr) fraction else 1f - fraction
        }
        var dragValue by remember(valueRange) { mutableFloatStateOf(currentValue) }
        val animation = remember(scope, trackWidth, valueRange, isLtr) {
            DampedDragAnimation(
                animationScope = scope,
                initialValue = currentValue,
                valueRange = valueRange,
                visibilityThreshold = range * 0.001f,
                onDragStarted = { position ->
                    dragValue = valueAt(position.x)
                    updateValue(dragValue)
                    currentOnChange(dragValue)
                },
                onDragStopped = { currentOnFinished?.invoke() },
                onDragCancelled = { currentOnFinished?.invoke() },
                onDrag = { _, amount ->
                    dragValue = (dragValue + range * amount.x / trackWidth * if (isLtr) 1f else -1f)
                        .coerceIn(valueRange)
                    updateValue(dragValue)
                    currentOnChange(dragValue)
                },
            )
        }
        LaunchedEffect(animation) {
            snapshotFlow { currentValue }.collectLatest { animation.updateValue(it) }
        }
        LaunchedEffect(enabled) { if (!enabled) animation.release() }
        Box(
            Modifier.fillMaxWidth().height(48.dp)
                .then(if (enabled) animation.modifier else Modifier)
                .then(
                    if (enabled) Modifier.pointerInput(animation) {
                        detectTapGestures(
                            onPress = {
                                animation.press()
                                try { tryAwaitRelease() } finally { animation.release() }
                            },
                            onTap = {
                                val target = valueAt(it.x)
                                animation.animateToValue(target)
                                currentOnChange(target)
                                currentOnFinished?.invoke()
                            },
                        )
                    } else Modifier,
                )
                .graphicsLayer { alpha = if (enabled) 1f else 0.38f },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.layerBackdrop(trackBackdrop)) {
                Box(Modifier.clip(Capsule()).background(resolvedTrackColor).height(6.dp).fillMaxWidth())
                Box(
                    Modifier.clip(Capsule()).background(accentColor).height(6.dp)
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            val width = (constraints.maxWidth * animation.progress).roundToInt()
                            layout(width, placeable.height) { placeable.place(0, 0) }
                        },
                )
            }
            Box(
                Modifier.graphicsLayer {
                    translationX = (-size.width / 2f + trackWidth * animation.progress)
                        .coerceIn(-size.width / 4f, trackWidth - size.width * 3f / 4f) *
                        if (isLtr) 1f else -1f
                }
                    .drawBackdrop(
                        backdrop = rememberCombinedBackdrop(
                            backdrop,
                            rememberBackdrop(trackBackdrop) { draw ->
                                val progress = animation.pressProgress
                                scale(lerp(2f / 3f, 1f, progress), lerp(0f, 1f, progress)) { draw() }
                            },
                        ),
                        shape = { Capsule() },
                        effects = {
                            val progress = animation.pressProgress
                            blur(8.dp.toPx() * (1f - progress))
                            lens(10.dp.toPx() * progress, 14.dp.toPx() * progress, chromaticAberration = true)
                        },
                        highlight = {
                            Highlight.Ambient.copy(
                                width = Highlight.Ambient.width / 1.5f,
                                blurRadius = Highlight.Ambient.blurRadius / 1.5f,
                                alpha = animation.pressProgress,
                            )
                        },
                        shadow = { Shadow(radius = 4.dp, color = Color.Black.copy(alpha = 0.05f)) },
                        innerShadow = { InnerShadow(radius = 4.dp * animation.pressProgress, alpha = animation.pressProgress) },
                        layerBlock = {
                            val velocity = animation.velocity / 10f
                            scaleX = animation.scaleX / (1f - (velocity * 0.75f).coerceIn(-0.2f, 0.2f))
                            scaleY = animation.scaleY * (1f - (velocity * 0.25f).coerceIn(-0.2f, 0.2f))
                        },
                        onDrawSurface = { drawRect(Color.White.copy(alpha = 1f - animation.pressProgress)) },
                    )
                    .size(40.dp, 24.dp),
            )
        }
    }
}
