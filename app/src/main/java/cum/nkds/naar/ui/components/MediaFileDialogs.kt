package cum.nkds.naar.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import cum.nkds.naar.ui.glass.LiquidAlertDialog as AlertDialog
import cum.nkds.naar.ui.glass.LiquidDropdownMenu as DropdownMenu
import cum.nkds.naar.ui.glass.LiquidDropdownMenuItem as DropdownMenuItem
import androidx.compose.material3.Icon
import cum.nkds.naar.ui.glass.LiquidIconButton as IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import cum.nkds.naar.ui.glass.LiquidTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cum.nkds.naar.R
import cum.nkds.naar.data.MediaFolder
import cum.nkds.naar.data.MediaTransferMode
import cum.nkds.naar.data.isValidMediaFolderName
import cum.nkds.naar.ui.gallery.MediaFilesUiState

@Composable
internal fun MediaFileActionsMenu(
    onMove: (() -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    surfaceColor: Color? = null,
    onSelectAll: (() -> Unit)? = null,
    onInfo: (() -> Unit)? = null,
    menuContainerColor: Color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, enabled = enabled, surfaceColor = surfaceColor) {
            Icon(Icons.Rounded.MoreVert, stringResource(R.string.media_file_actions), tint = tint)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = menuContainerColor,
        ) {
            onSelectAll?.let { selectAll ->
                DropdownMenuItem(text = { Text(stringResource(R.string.select_all)) }, onClick = { expanded = false; selectAll() })
            }
            onInfo?.let { info ->
                DropdownMenuItem(text = { Text(stringResource(R.string.media_info_action)) }, onClick = { expanded = false; info() })
            }
            onMove?.let { move ->
                DropdownMenuItem(text = { Text(stringResource(R.string.move_to_folder)) }, onClick = { expanded = false; move() })
            }
            onCopy?.let { copy ->
                DropdownMenuItem(text = { Text(stringResource(R.string.copy_to_folder)) }, onClick = { expanded = false; copy() })
            }
        }
    }
}

@Composable
internal fun MediaFileDialogs(
    state: MediaFilesUiState,
    folders: List<MediaFolder>,
    onChooseFolder: (MediaFolder) -> Unit,
    onCreateFolder: () -> Unit,
    onSaveFolder: (String) -> Unit,
    onDismissTransfer: () -> Unit,
    onDismissCreateFolder: () -> Unit,
    onBrowseFolders: () -> Unit,
    onChooseFolderParent: () -> Unit,
) {
    state.request?.let { request ->
        val destinations = remember(folders, request) { folders.filter { it.accepts(request.media) } }
        AlertDialog(
            onDismissRequest = onDismissTransfer,
            title = { Text(stringResource(if (request.mode == MediaTransferMode.Move) R.string.move_to_folder else R.string.copy_to_folder)) },
            text = {
                Column {
                    Text(stringResource(R.string.choose_destination_folder), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = onBrowseFolders, enabled = state.folderPicker == null) {
                        Text(stringResource(R.string.browse_device_folders))
                    }
                    Text(stringResource(R.string.browse_device_folders_description), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = onCreateFolder) { Text(stringResource(R.string.create_folder)) }
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        items(destinations, key = MediaFolder::key) { folder ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { onChooseFolder(folder) }.padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                FolderGlyph(MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(24.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(folder.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        stringResource(R.string.folder_location,
                                            if (folder.volumeName == "external_primary") stringResource(R.string.media_info_internal_storage) else folder.volumeName,
                                            folder.relativePath),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    Text(stringResource(R.string.media_transfer_name_conflicts), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = onDismissTransfer) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (state.showCreateFolder) {
        var name by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismissCreateFolder,
            title = { Text(stringResource(R.string.create_folder)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(state.createFolderParent?.let { parent ->
                        stringResource(R.string.folder_location,
                            if (parent.volumeName == "external_primary") stringResource(R.string.media_info_internal_storage) else parent.volumeName,
                            parent.relativePath)
                    } ?: stringResource(R.string.create_folder_location))
                    TextButton(onClick = onChooseFolderParent, enabled = !state.creatingFolder && state.folderPicker == null) {
                        Text(stringResource(R.string.choose_folder_location))
                    }
                    OutlinedTextField(
                        value = name, onValueChange = { name = it }, singleLine = true,
                        label = { Text(stringResource(R.string.folder_name)) },
                        enabled = !state.creatingFolder, isError = state.folderError != null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    state.folderError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (state.creatingFolder) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = { onSaveFolder(name) }, enabled = !state.creatingFolder && state.folderPicker == null && isValidMediaFolderName(name.trim())) {
                    Text(stringResource(R.string.create_folder))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissCreateFolder, enabled = !state.creatingFolder) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
    if (state.busy && state.permission == null) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.media_transfer_in_progress)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(stringResource(R.string.media_transfer_progress, state.completed, state.total))
                }
            },
            confirmButton = {},
        )
    }
}
