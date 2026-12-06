package cum.nkds.naar.ui.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip as MaterialFilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import cum.nkds.naar.ui.glass.components.LiquidButton as BackdropLiquidButton
import cum.nkds.naar.ui.glass.components.LiquidSlider as BackdropLiquidSlider
import cum.nkds.naar.ui.glass.components.LiquidToggle

@Composable
internal fun LiquidButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    selected: Boolean = false,
    subtle: Boolean = false,
    surfaceColor: Color? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    BackdropLiquidButton(
        onClick = onClick,
        backdrop = rememberLiquidBackdrop(),
        enabled = enabled,
        modifier = modifier,
        contentPadding = contentPadding,
        surfaceColor = surfaceColor ?: if (selected) colors.surfaceVariant.copy(alpha = 0.80f)
        else colors.surface.copy(alpha = if (subtle) 0.60f else 0.64f),
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) { content() }
        }
    }
}

@Composable
internal fun LiquidTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) = LiquidButton(
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    subtle = true,
    content = content,
)

@Composable
internal fun LiquidIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    surfaceColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val contentColor = if (enabled) colors.contentColor else colors.disabledContentColor
    BackdropLiquidButton(
        onClick = onClick,
        backdrop = rememberLiquidBackdrop(),
        enabled = enabled,
        modifier = modifier.size(48.dp),
        surfaceColor = surfaceColor ?: if (colors.containerColor.alpha > 0f) {
            colors.containerColor.copy(alpha = colors.containerColor.alpha.coerceAtLeast(0.60f))
        } else MaterialTheme.colorScheme.surface.copy(alpha = 0.60f),
        contentPadding = PaddingValues(0.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) { content() }
    }
}

@Composable
internal fun LiquidFloatingActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) = LiquidIconButton(onClick = onClick, modifier = modifier.size(56.dp), content = content)

@Composable
internal fun LiquidToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    surfaceColor: Color? = null,
    content: @Composable RowScope.() -> Unit,
) = LiquidButton(
    onClick = { onCheckedChange(!checked) },
    modifier = modifier.semantics { toggleableState = ToggleableState(checked) },
    enabled = enabled,
    selected = checked,
    surfaceColor = surfaceColor,
    content = content,
)

@Composable
internal fun LiquidSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) = LiquidToggle(
    selected = checked,
    onSelect = onCheckedChange,
    backdrop = rememberLiquidBackdrop(),
    modifier = modifier,
    enabled = enabled,
)

@Composable
internal fun LiquidSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    trackColor: Color? = null,
) = BackdropLiquidSlider(
    value = value,
    onValueChange = onValueChange,
    backdrop = rememberLiquidBackdrop(),
    modifier = modifier,
    enabled = enabled,
    onValueChangeFinished = onValueChangeFinished,
    valueRange = valueRange,
    trackColor = trackColor,
)

@Composable
internal fun LiquidCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) = LiquidTriStateCheckbox(
    state = ToggleableState(checked),
    onClick = onCheckedChange?.let { { it(!checked) } },
    modifier = modifier,
    enabled = enabled,
)

@Composable
internal fun LiquidTriStateCheckbox(
    state: ToggleableState,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val color = MaterialTheme.colorScheme.onSurface
    Box(
        modifier.size(48.dp).then(
            if (onClick == null) Modifier else Modifier.triStateToggleable(
                state = state, enabled = enabled, role = Role.Checkbox, onClick = onClick,
            ),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier.size(24.dp).liquidGlass(
                shape = RoundedCornerShape(7.dp),
                tint = color.copy(alpha = if (state == ToggleableState.Off) 0.05f else 0.20f),
                refraction = 4.dp,
                enabled = enabled,
            ).padding(5.dp),
        ) {
            val stroke = 2.dp.toPx()
            val ink = color.copy(alpha = if (enabled) 1f else 0.38f)
            when (state) {
                ToggleableState.On -> {
                    drawLine(ink, Offset(0f, size.height * 0.5f), Offset(size.width * 0.38f, size.height * 0.85f), stroke, StrokeCap.Round)
                    drawLine(ink, Offset(size.width * 0.38f, size.height * 0.85f), Offset(size.width, size.height * 0.12f), stroke, StrokeCap.Round)
                }
                ToggleableState.Indeterminate -> drawLine(
                    ink, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), stroke, StrokeCap.Round,
                )
                ToggleableState.Off -> Unit
            }
        }
    }
}

@Composable
internal fun LiquidFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    MaterialFilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        modifier = modifier.liquidGlass(
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (selected) 0.18f else 0.04f),
            refraction = 6.dp,
        ),
        shape = LiquidCapsule,
        border = null,
        colors = FilterChipDefaults.filterChipColors(containerColor = Color.Transparent, selectedContainerColor = Color.Transparent),
    )
}
