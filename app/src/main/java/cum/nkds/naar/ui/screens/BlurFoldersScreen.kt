package cum.nkds.naar.ui.screens

import android.provider.MediaStore
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import cum.nkds.naar.ui.glass.LiquidCheckbox as Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import cum.nkds.naar.ui.glass.LiquidIconButton as IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import cum.nkds.naar.ui.glass.LiquidSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cum.nkds.naar.NaarApplication
import cum.nkds.naar.R
import cum.nkds.naar.data.MediaAlbum
import cum.nkds.naar.ui.glass.LocalBrowseBottomPadding

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlurFoldersScreen(
    folders: List<MediaAlbum>,
    blurredFolderIds: Set<String>,
    onSetFolderBlurred: (String, Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val preferences = (LocalContext.current.applicationContext as NaarApplication).galleryPreferences
    val blurFolders by preferences.blurFolders.collectAsStateWithLifecycle()
    val sortedFolders = remember(folders) {
        folders.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, MediaAlbum::name).thenBy { it.id })
    }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

    Column(modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        LargeTopAppBar(
            title = { Text(stringResource(R.string.blur_folder_covers)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            windowInsets = WindowInsets(0.dp),
            scrollBehavior = scrollBehavior,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                scrolledContainerColor = MaterialTheme.colorScheme.surface,
            ),
        )
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp + LocalBrowseBottomPadding.current),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ListItem(
                onClick = { preferences.setBlurFolders(!blurFolders) },
                supportingContent = { Text(stringResource(R.string.blur_folder_covers_description)) },
                trailingContent = {
                    Switch(checked = blurFolders, onCheckedChange = preferences::setBlurFolders)
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.blur_folder_covers)) }

            Text(stringResource(R.string.blur_selected_folders), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.blur_selected_folders_description))
            if (sortedFolders.isEmpty()) {
                Text(stringResource(R.string.no_folders_to_blur))
            } else {
                sortedFolders.forEach { album ->
                    val blurred = album.id in blurredFolderIds
                    ListItem(
                        onClick = { onSetFolderBlurred(album.id, !blurred) },
                        supportingContent = album.folder?.let { folder ->
                            {
                                Text(
                                    stringResource(
                                        R.string.folder_location,
                                        if (folder.volumeName == MediaStore.VOLUME_EXTERNAL_PRIMARY) {
                                            stringResource(R.string.media_info_internal_storage)
                                        } else folder.volumeName,
                                        folder.relativePath,
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        trailingContent = { Checkbox(checked = blurred, onCheckedChange = null) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(album.name) }
                }
            }
        }
    }
}
