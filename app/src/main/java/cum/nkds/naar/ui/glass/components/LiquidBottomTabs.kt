// Adapted from Kyant's AndroidLiquidGlass catalog (Apache-2.0).
// Uses the published Android Compose layer API and avoids navigation callbacks
// when selection changes externally or a drag is cancelled.
package cum.nkds.naar.ui.glass.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import cum.nkds.naar.ui.glass.utils.DampedDragAnimation
import cum.nkds.naar.ui.glass.utils.InteractiveHighlight
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/** A negative selectedTabIndex leaves the panel without a selected destination. */
@Composable
internal fun LiquidBottomTabs(
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    require(tabsCount > 1) { "Bottom tabs require at least two destinations." }
    val isLightTheme = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val accentColor = if (isLightTheme) Color(0xFF0088FF) else Color(0xFF0091FF)
    val containerColor = (if (isLightTheme) Color(0xFFFAFAFA) else Color(0xFF121212)).copy(alpha = 0.64f)
    val tabsBackdrop = rememberLayerBackdrop()
    val tintLayer = rememberGraphicsLayer()
    val currentIndex by rememberUpdatedState(selectedTabIndex)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnSelected by rememberUpdatedState(onTabSelected)
    BoxWithConstraints(modifier.alpha(if (enabled) 1f else 0.38f), contentAlignment = Alignment.CenterStart) {
        val density = LocalDensity.current
        val width = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val tabWidth = with(density) { (width - 8.dp.toPx()).coerceAtLeast(1f) / tabsCount }
        val offsetAnimation = remember { Animatable(0f) }
        fun panelOffset(): Float {
            val fraction = (offsetAnimation.value / width).coerceIn(-1f, 1f)
            return with(density) { 4.dp.toPx() } * fraction.sign * EaseOut.transform(abs(fraction))
        }
        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val scope = rememberCoroutineScope()
        var dragIndex by remember { mutableFloatStateOf(currentIndex.coerceIn(0, tabsCount - 1).toFloat()) }
        val animation = remember(scope, tabWidth, tabsCount, isLtr) {
            DampedDragAnimation(
                animationScope = scope,
                initialValue = currentIndex.coerceIn(0, tabsCount - 1).toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                pressedScale = 78f / 56f,
                onDragStarted = { dragIndex = value },
                onDragStopped = {
                    val target = dragIndex.roundToInt().coerceIn(0, tabsCount - 1)
                    animateToValue(target.toFloat())
                    scope.launch { offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f)) }
                    if (currentEnabled && target != currentIndex) currentOnSelected(target)
                },
                onDragCancelled = {
                    animateToValue(currentIndex.toFloat())
                    scope.launch { offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f)) }
                },
                onDrag = { _, amount ->
                    dragIndex = (dragIndex + amount.x / tabWidth * if (isLtr) 1f else -1f)
                        .coerceIn(0f, (tabsCount - 1).toFloat())
                    updateValue(dragIndex)
                    scope.launch { offsetAnimation.snapTo(offsetAnimation.value + amount.x) }
                },
            )
        }
        LaunchedEffect(animation) {
            snapshotFlow { currentIndex }.collectLatest {
                if (it in 0 until tabsCount && animation.value != it.toFloat()) animation.animateToValue(it.toFloat())
            }
        }
        val highlight = remember(scope, animation, tabWidth, width, density, isLtr) {
            InteractiveHighlight(scope) { size, _ ->
                Offset(
                    (if (isLtr) (animation.value + 0.5f) * tabWidth
                    else size.width - (animation.value + 0.5f) * tabWidth) + panelOffset(),
                    size.height / 2f,
                )
            }
        }
        Row(
            Modifier.graphicsLayer { translationX = panelOffset() }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { Capsule() },
                    effects = { vibrancy(); blur(8.dp.toPx()); lens(24.dp.toPx(), 24.dp.toPx()) },
                    layerBlock = {
                        val scale = lerp(1f, 1f + 16.dp.toPx() / size.width, animation.pressProgress)
                        scaleX = scale
                        scaleY = scale
                    },
                    onDrawSurface = { drawRect(containerColor) },
                )
                .then(highlight.modifier)
                .height(64.dp).fillMaxWidth().padding(4.dp).selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
        CompositionLocalProvider(
            LocalLiquidBottomTabScale provides { lerp(1f, 1.2f, animation.pressProgress) },
        ) {
            Row(
                Modifier.clearAndSetSemantics {}.alpha(0f).layerBackdrop(tabsBackdrop)
                    .graphicsLayer { translationX = panelOffset() }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { Capsule() },
                        effects = {
                            val progress = animation.pressProgress
                            vibrancy()
                            blur(8.dp.toPx())
                            lens(24.dp.toPx() * progress, 24.dp.toPx() * progress)
                        },
                        highlight = { Highlight.Default.copy(alpha = animation.pressProgress) },
                        onDrawSurface = { drawRect(containerColor) },
                    )
                    .then(highlight.modifier)
                    .height(56.dp).fillMaxWidth().padding(horizontal = 4.dp)
                    .drawWithContent {
                        tintLayer.colorFilter = ColorFilter.tint(accentColor)
                        tintLayer.record { this@drawWithContent.drawContent() }
                        drawLayer(tintLayer)
                    },
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
        if (currentIndex in 0 until tabsCount) Box(
            Modifier.padding(horizontal = 4.dp)
                .graphicsLayer {
                    translationX = animation.value * tabWidth * (if (isLtr) 1f else -1f) + panelOffset()
                }
                .clearAndSetSemantics {}
                .then(if (enabled) highlight.gestureModifier.then(animation.pressModifier).then(animation.modifier) else Modifier)
                .drawBackdrop(
                    backdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop),
                    shape = { Capsule() },
                    effects = {
                        val progress = animation.pressProgress
                        lens(10.dp.toPx() * progress, 14.dp.toPx() * progress, chromaticAberration = true)
                    },
                    highlight = { Highlight.Default.copy(alpha = animation.pressProgress) },
                    shadow = { Shadow(alpha = animation.pressProgress) },
                    innerShadow = { InnerShadow(radius = 8.dp * animation.pressProgress, alpha = animation.pressProgress) },
                    layerBlock = { scaleX = animation.scaleX; scaleY = animation.scaleY },
                    onDrawSurface = {
                        val progress = animation.pressProgress
                        drawRect(
                            (if (isLightTheme) Color.Black else Color.White).copy(alpha = 0.1f),
                            alpha = 1f - progress,
                        )
                        drawRect(Color.Black.copy(alpha = 0.03f * progress))
                    },
                )
                .height(56.dp).fillMaxWidth(1f / tabsCount),
        )
    }
}
