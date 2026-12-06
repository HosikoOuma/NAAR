package cum.nkds.naar.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import cum.nkds.naar.R
import cum.nkds.naar.ui.components.FolderGlyph
import cum.nkds.naar.ui.components.GalleryGlyph
import cum.nkds.naar.ui.components.SearchGlyph
import cum.nkds.naar.ui.components.TrashGlyph
import cum.nkds.naar.ui.glass.components.LiquidBottomTab
import cum.nkds.naar.ui.glass.components.LiquidBottomTabs
import cum.nkds.naar.ui.glass.rememberLiquidBackdrop

@Composable
fun NaarNavigationBar(
    selectedTab: String,
    onSelectTab: (String) -> Unit,
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = WindowInsets(0.dp),
    backdrop: Backdrop? = null,
) {
    val tabs = listOf("photos", "albums", "search", "trash")
    val labels = listOf(R.string.tab_photos, R.string.tab_albums, R.string.tab_search, R.string.tab_trash)
    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val source = backdrop ?: rememberLiquidBackdrop()
    Box(
        modifier.windowInsetsPadding(windowInsets).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        LiquidBottomTabs(
            selectedTabIndex = selectedIndex,
            onTabSelected = { onSelectTab(tabs[it]) },
            backdrop = source,
            tabsCount = tabs.size,
            modifier = Modifier.fillMaxWidth(),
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
                        2 -> SearchGlyph(color, Modifier.size(24.dp))
                        else -> TrashGlyph(color, Modifier.size(24.dp))
                    }
                    Text(stringResource(labels[index]), color = color, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
    }
}
