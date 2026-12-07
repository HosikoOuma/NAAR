package cum.nkds.naar.ui.glass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu as MaterialDropdownMenu
import androidx.compose.material3.DropdownMenuItem as MaterialDropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/** Keep the native popup's anchor, scrolling, focus and animated dismissal. */
@Composable
internal fun LiquidDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 8.dp),
    scrollState: ScrollState = rememberScrollState(),
    containerColor: Color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
    content: @Composable ColumnScope.() -> Unit,
) {
    val scene = LocalLiquidScene.current ?: rememberLiquidBackdrop()
    val surface = rememberLayerBackdrop()
    MaterialTheme(motionScheme = MotionScheme.expressive()) {
        // Match the popup's spatial spring so the rim softens as the menu unfolds.
        val expansion by animateFloatAsState(
            targetValue = if (expanded) 1f else 0f,
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "Liquid menu expansion",
        )
        val shape = RoundedCornerShape(lerp(36.dp, 28.dp, expansion))
        MaterialDropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
            modifier = modifier.liquidGlass(
                backdrop = scene,
                shape = shape,
                tint = containerColor,
                blurRadius = 20.dp,
                refraction = lerp(26.dp, 18.dp, expansion),
                exportedBackdrop = surface,
            ),
            offset = offset,
            scrollState = scrollState,
            shape = shape,
            containerColor = Color.Transparent,
            tonalElevation = 0.dp,
            shadowElevation = 8.dp,
        ) {
            CompositionLocalProvider(LocalLiquidBackdrop provides surface) { content() }
        }
    }
}

@Composable
internal fun LiquidDropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    selected: Boolean? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val hovered by interactionSource.collectIsHoveredAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val press by animateFloatAsState(
        targetValue = if (enabled && pressed) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "Liquid menu item press",
    )
    val emphasis by animateFloatAsState(
        targetValue = if (!enabled) 0f else when {
            pressed -> 0.14f
            hovered || focused -> 0.10f
            selected == true -> 0.08f
            else -> 0f
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "Liquid menu item highlight",
    )
    val ink = MaterialTheme.colorScheme.onSurface
    MaterialDropdownMenuItem(
        text = text,
        onClick = onClick,
        modifier = modifier
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .graphicsLayer {
                scaleX = 1f - 0.015f * press
                scaleY = 1f - 0.035f * press
            }
            .clip(RoundedCornerShape(18.dp))
            .drawBehind { drawRect(ink.copy(alpha = emphasis.coerceIn(0f, 1f))) }
            .then(if (selected == null) Modifier else Modifier.semantics { this.selected = selected }),
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 12.dp),
        interactionSource = interactionSource,
    )
}
