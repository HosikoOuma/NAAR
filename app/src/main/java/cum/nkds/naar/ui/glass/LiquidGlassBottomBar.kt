package cum.nkds.naar.ui.glass

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import cum.nkds.naar.ui.glass.components.LiquidBottomTab
import cum.nkds.naar.ui.glass.components.LiquidBottomTabs

@Composable
internal fun LiquidGlassBottomBar(
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    labels: List<String>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: @Composable (Int, Color) -> Unit,
) {
    LiquidBottomTabs(
        selectedTabIndex = selectedIndex,
        onTabSelected = onSelected,
        backdrop = rememberLiquidBackdrop(),
        tabsCount = labels.size,
        modifier = modifier,
        enabled = enabled,
    ) {
        labels.forEachIndexed { index, label ->
            LiquidBottomTab(
                selected = selectedIndex == index,
                onClick = { onSelected(index) },
                enabled = enabled,
            ) {
                val color = MaterialTheme.colorScheme.onSurface
                icon(index, color)
                Text(label, color = color, style = MaterialTheme.typography.labelSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
