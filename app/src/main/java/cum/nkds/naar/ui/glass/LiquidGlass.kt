package cum.nkds.naar.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow

internal val LocalLiquidBackdrop = staticCompositionLocalOf<Backdrop?> { null }
internal val LocalLiquidScene = staticCompositionLocalOf<Backdrop?> { null }
internal val LocalViewerMediaBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }
internal val LocalBrowseBottomPadding = staticCompositionLocalOf { 0.dp }
internal val LiquidCapsule = RoundedCornerShape(50)

/** Capture the scene for separate dialog windows, never for controls inside this layer. */
@Composable
internal fun LiquidGlassRoot(content: @Composable () -> Unit) {
    val background = MaterialTheme.colorScheme.surface
    val scene = rememberLayerBackdrop {
        drawRect(background)
        drawContent()
    }
    val windowScene = remember(scene) { WindowSceneBackdrop(scene) }
    val ambient = rememberLiquidBackdrop(inherit = false)
    CompositionLocalProvider(
        LocalLiquidBackdrop provides ambient,
        LocalLiquidScene provides windowScene,
    ) {
        Box(
            Modifier.fillMaxSize()
                .onGloballyPositioned { windowScene.origin = it.positionOnScreen() }
                .layerBackdrop(scene),
        ) { content() }
    }
}

/** Dialog and activity coordinates belong to different windows. Align in screen space. */
@Stable
private class WindowSceneBackdrop(private val layer: LayerBackdrop) : Backdrop {
    var origin by mutableStateOf<Offset?>(null)
    override val isCoordinatesDependent: Boolean = true

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        val source = origin ?: return
        if (coordinates == null || !coordinates.isAttached) return
        val offset = coordinates.positionOnScreen() - source
        withTransform({ translate(-offset.x, -offset.y) }) {
            drawLayer(layer.graphicsLayer)
        }
    }
}

@Composable
internal fun rememberLiquidBackdrop(inherit: Boolean = true): Backdrop {
    val inherited = LocalLiquidBackdrop.current.takeIf { inherit }
    val surface = MaterialTheme.colorScheme.surface
    val sheen = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val fallback = rememberCanvasBackdrop {
        drawRect(surface)
        drawRect(Brush.linearGradient(listOf(sheen, Color.Transparent, sheen)))
    }
    return inherited ?: fallback
}

/** exportedBackdrop contains only the glass surface, avoiding recursive glass-on-glass draws. */
@Composable
internal fun Modifier.liquidGlass(
    shape: Shape = LiquidCapsule,
    backdrop: Backdrop = rememberLiquidBackdrop(),
    tint: Color = MaterialTheme.colorScheme.surface.copy(alpha = 0.48f),
    blurRadius: Dp = 8.dp,
    refraction: Dp = 12.dp,
    exportedBackdrop: LayerBackdrop? = null,
    pressed: Boolean = false,
    enabled: Boolean = true,
): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        vibrancy()
        blur(blurRadius.toPx())
        lens(refraction.toPx(), (refraction * if (pressed) 1.6f else 1f).toPx(), depthEffect = true)
    },
    highlight = { Highlight.Plain.copy(alpha = if (enabled) 0.72f else 0.24f) },
    shadow = { Shadow(radius = 6.dp, color = Color.Black.copy(alpha = 0.10f)) },
    exportedBackdrop = exportedBackdrop,
    onDrawSurface = { drawRect(tint) },
)
