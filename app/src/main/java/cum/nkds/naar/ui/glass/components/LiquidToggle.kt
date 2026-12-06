// Adapted from Kyant's AndroidLiquidGlass catalog (Apache-2.0).
// Adds switch semantics, a full touch target, disabled state and drag cancellation.
package cum.nkds.naar.ui.glass.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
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

@Composable
internal fun LiquidToggle(
    selected: Boolean,
    onSelect: (Boolean) -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val isLightTheme = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val accentColor = if (isLightTheme) Color(0xFF34C759) else Color(0xFF30D158)
    val trackColor = if (isLightTheme) Color(0x33787878) else Color(0x5C787880)
    val dragWidth = with(LocalDensity.current) { 20.dp.toPx() }
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val scope = rememberCoroutineScope()
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)
    var fraction by remember { mutableFloatStateOf(if (selected) 1f else 0f) }
    var dragging by remember { mutableStateOf(false) }
    val animation = remember(scope, dragWidth, isLtr) {
        DampedDragAnimation(
            animationScope = scope,
            initialValue = fraction,
            valueRange = 0f..1f,
            visibilityThreshold = 0.001f,
            onDragStarted = { dragging = true },
            onDragStopped = {
                dragging = false
                val next = fraction >= 0.5f
                fraction = if (next) 1f else 0f
                animateToValue(fraction)
                if (next != currentSelected) currentOnSelect(next)
            },
            onDragCancelled = {
                dragging = false
                fraction = if (currentSelected) 1f else 0f
                animateToValue(fraction)
            },
            onDrag = { _, amount ->
                fraction = (fraction + amount.x / dragWidth * if (isLtr) 1f else -1f).coerceIn(0f, 1f)
                updateValue(fraction)
            },
        )
    }
    LaunchedEffect(animation) {
        snapshotFlow { currentSelected }
            .collectLatest {
                if (!dragging) {
                    fraction = if (it) 1f else 0f
                    if (animation.value != fraction) animation.animateToValue(fraction)
                }
            }
    }
    LaunchedEffect(enabled) {
        if (!enabled) {
            dragging = false
            fraction = if (currentSelected) 1f else 0f
            animation.updateValue(fraction)
            animation.release()
        }
    }
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    LaunchedEffect(pressed) {
        if (pressed) animation.press() else if (!dragging) animation.release()
    }
    val trackBackdrop = rememberLayerBackdrop()
    Box(
        modifier
            .sizeIn(minWidth = 64.dp, minHeight = 48.dp)
            .toggleable(
                value = selected,
                interactionSource = interactions,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onSelect,
            )
            .then(if (enabled) animation.modifier else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(64.dp, 28.dp).graphicsLayer { alpha = if (enabled) 1f else 0.38f }) {
            Box(
                Modifier.layerBackdrop(trackBackdrop).clip(Capsule())
                    .drawBehind { drawRect(lerp(trackColor, accentColor, animation.value)) }
                    .size(64.dp, 28.dp),
            )
            Box(
                Modifier.align(Alignment.CenterStart)
                    .graphicsLayer {
                        translationX = lerp(2.dp.toPx(), 2.dp.toPx() + dragWidth, animation.value) *
                            if (isLtr) 1f else -1f
                    }
                    .drawBackdrop(
                        backdrop = rememberCombinedBackdrop(
                            backdrop,
                            rememberBackdrop(trackBackdrop) { draw ->
                                val progress = animation.pressProgress
                                scale(lerp(2f / 3f, 0.75f, progress), lerp(0f, 0.75f, progress)) { draw() }
                            },
                        ),
                        shape = { Capsule() },
                        effects = {
                            val progress = animation.pressProgress
                            blur(8.dp.toPx() * (1f - progress))
                            lens(5.dp.toPx() * progress, 10.dp.toPx() * progress, chromaticAberration = true)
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
