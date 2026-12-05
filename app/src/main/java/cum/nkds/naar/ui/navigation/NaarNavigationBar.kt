package cum.nkds.naar.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarDefaults
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cum.nkds.naar.R
import cum.nkds.naar.ui.components.FolderGlyph
import cum.nkds.naar.ui.components.GalleryGlyph
import cum.nkds.naar.ui.components.SearchGlyph
import cum.nkds.naar.ui.components.TrashGlyph

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun NaarNavigationBar(
    selectedTab: String,
    onSelectTab: (String) -> Unit,
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = ShortNavigationBarDefaults.windowInsets,
) {
    ShortNavigationBar(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        windowInsets = windowInsets,
    ) {
        ShortNavigationBarItem(
            selected = selectedTab == "photos",
            onClick = { onSelectTab("photos") },
            icon = {
                GalleryGlyph(
                    color = if (selectedTab == "photos") {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(24.dp),
                )
            },
            label = { Text(stringResource(R.string.tab_photos)) },
        )
        ShortNavigationBarItem(
            selected = selectedTab == "albums",
            onClick = { onSelectTab("albums") },
            icon = {
                FolderGlyph(
                    color = if (selectedTab == "albums") {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(24.dp),
                )
            },
            label = { Text(stringResource(R.string.tab_albums)) },
        )
        ShortNavigationBarItem(
            selected = selectedTab == "search",
            onClick = { onSelectTab("search") },
            icon = {
                SearchGlyph(
                    color = if (selectedTab == "search") {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(24.dp),
                )
            },
            label = { Text(stringResource(R.string.tab_search)) },
        )
        ShortNavigationBarItem(
            selected = selectedTab == "trash",
            onClick = { onSelectTab("trash") },
            icon = {
                TrashGlyph(
                    color = if (selectedTab == "trash") {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(24.dp),
                )
            },
            label = { Text(stringResource(R.string.tab_trash)) },
        )
    }
}
