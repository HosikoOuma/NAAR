package cum.nkds.naar.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import cum.nkds.naar.R
import cum.nkds.naar.ui.components.FolderGlyph
import cum.nkds.naar.ui.components.GalleryGlyph
import cum.nkds.naar.ui.components.SearchGlyph
import cum.nkds.naar.ui.components.TrashGlyph
import cum.nkds.naar.ui.glass.components.LiquidBottomTab
import cum.nkds.naar.ui.glass.components.LiquidBottomTabs
import cum.nkds.naar.ui.glass.components.LiquidButton
import cum.nkds.naar.ui.glass.rememberLiquidBackdrop

@Composable
fun NaarNavigationBar(
    selectedTab: String,
    onSelectTab: (String) -> Unit,
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = WindowInsets(0.dp),
    backdrop: Backdrop? = null,
) {
    val tabs = listOf("photos", "albums", "trash")
    val labels = listOf(R.string.tab_photos, R.string.tab_albums, R.string.tab_trash)
    val selectedIndex = tabs.indexOf(selectedTab)
    val searchSelected = selectedTab == "search"
    val searchLabel = stringResource(R.string.tab_search)
    val source = backdrop ?: rememberLiquidBackdrop()
    val colors = MaterialTheme.colorScheme
    val isLightTheme = colors.surface.luminance() > 0.5f
    val searchColor = if (searchSelected) {
        if (isLightTheme) Color(0xFF0088FF) else Color(0xFF0091FF)
    } else colors.onSurface
    Row(
        modifier.windowInsetsPadding(windowInsets).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiquidBottomTabs(
            selectedTabIndex = selectedIndex,
            onTabSelected = { onSelectTab(tabs[it]) },
            backdrop = source,
            tabsCount = tabs.size,
            modifier = Modifier.weight(1f),
        ) {
            tabs.forEachIndexed { index, tab ->
                LiquidBottomTab(
                    selected = index == selectedIndex,
                    onClick = { onSelectTab(tab) },
                ) {
                    val color = MaterialTheme.colorScheme.onSurface
                    when (index) {
                        0 -> GalleryGlyph(color, Modifier.size(24.dp))
                        1 -> FolderGlyph(color, Modifier.size(24.dp))
                        else -> TrashGlyph(color, Modifier.size(24.dp))
                    }
                    Text(stringResource(labels[index]), color = color, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
        LiquidButton(
            onClick = { onSelectTab("search") },
            backdrop = source,
            modifier = Modifier.size(64.dp).semantics {
                contentDescription = searchLabel
                selected = searchSelected
            },
            surfaceColor = if (searchSelected) colors.surfaceVariant.copy(alpha = 0.80f)
            else (if (isLightTheme) Color(0xFFFAFAFA) else Color(0xFF121212)).copy(alpha = 0.64f),
            contentPadding = PaddingValues(0.dp),
        ) {
            SearchGlyph(searchColor, Modifier.size(24.dp))
        }
    }
}
