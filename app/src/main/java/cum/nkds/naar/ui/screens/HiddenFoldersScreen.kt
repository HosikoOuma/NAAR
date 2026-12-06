package cum.nkds.naar.ui.screens

import android.provider.MediaStore
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import cum.nkds.naar.ui.glass.LiquidCheckbox as Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import cum.nkds.naar.ui.glass.LiquidIconButton as IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import cum.nkds.naar.ui.glass.LiquidTextButton as TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cum.nkds.naar.R
import cum.nkds.naar.data.MediaAlbum
import cum.nkds.naar.ui.components.FolderGlyph
import cum.nkds.naar.ui.glass.LocalBrowseBottomPadding

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiddenFoldersScreen(
    folders: List<MediaAlbum>,
    hiddenFolderIds: Set<String>,
    onSetFolderHidden: (String, Boolean) -> Unit,
    onInvertSelection: () -> Unit,
    onBack: () -> Unit,
    isLoading: Boolean = false,
    hasError: Boolean = false,
    hasPermission: Boolean = true,
    canRequestMoreMedia: Boolean = false,
    onRequestPermission: () -> Unit = {},
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val sortedFolders = remember(folders) {
        folders.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, MediaAlbum::name).thenBy { it.id })
    }
    Column(modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        LargeTopAppBar(
            title = { Text(stringResource(R.string.hidden_folders)) },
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
        if (!hasPermission) {
            Box(modifier = Modifier.weight(1f)) { MediaPermissionContent(onRequestPermission) }
            return@Column
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 16.dp + LocalBrowseBottomPadding.current),
        ) {
            item(key = "summary") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.hidden_folders_description))
                    if (canRequestMoreMedia) {
                        Text(stringResource(R.string.limited_media_access))
                        TextButton(onClick = onRequestPermission) { Text(stringResource(R.string.manage_media_access)) }
                    }
                    if (hasError) {
                        Text(stringResource(R.string.hidden_folders_load_error), color = MaterialTheme.colorScheme.error)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            stringResource(R.string.hidden_folders_count, folders.count { it.id in hiddenFolderIds }, folders.size),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = onInvertSelection, enabled = folders.isNotEmpty()) {
                            Text(stringResource(R.string.invert_selection))
                        }
                    }
                }
            }
            if (folders.isEmpty()) {
                item(key = "empty") {
                    Box(modifier = Modifier.fillMaxWidth().fillParentMaxHeight(0.5f)) {
                        if (isLoading) GalleryLoadingContent() else EmptyGalleryContent(
                            title = stringResource(R.string.no_folders_to_hide),
                            message = stringResource(R.string.empty_albums_message),
                        )
                    }
                }
            } else items(sortedFolders, key = MediaAlbum::id) { album ->
                val hidden = album.id in hiddenFolderIds
                ListItem(
                    checked = hidden,
                    onCheckedChange = { onSetFolderHidden(album.id, it) },
                    supportingContent = album.folder?.let { folder ->
                        {
                            Text(
                                text = stringResource(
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
                    leadingContent = { FolderGlyph(MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(24.dp)) },
                    trailingContent = { Checkbox(checked = hidden, onCheckedChange = null) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(album.name) }
            }
        }
    }
}
