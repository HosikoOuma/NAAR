package cum.nkds.naar.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import cum.nkds.naar.ui.glass.LiquidAlertDialog as AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import cum.nkds.naar.ui.glass.LiquidIconButton as IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import cum.nkds.naar.ui.glass.LiquidTextButton as TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cum.nkds.naar.R
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.shareMedia
import cum.nkds.naar.ui.browse.MediaBrowseState
import cum.nkds.naar.ui.browse.MediaSelectionActions
import cum.nkds.naar.ui.browse.MediaSelectionState
import cum.nkds.naar.ui.gallery.GalleryUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SelectableMediaTopBar(
    title: String,
    state: MediaBrowseState,
    enabled: Boolean,
    scrollBehavior: TopAppBarScrollBehavior,
    selection: MediaSelectionState,
    media: List<GalleryMedia>?,
    uiState: GalleryUiState,
    selectionActions: MediaSelectionActions,
    permanentlyDelete: Boolean = false,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val context = LocalContext.current
    val mediaByKey = remember(media) { media.orEmpty().associateBy { it.key } }
    val selected = remember(mediaByKey, selection.selectedKeys) {
        selection.selectedKeys.mapNotNull { mediaByKey[it] }
    }
    // Dialogs keep their original targets even if assigning a tag changes the visible collection.
    var tagTargets by remember { mutableStateOf<List<GalleryMedia>?>(null) }
    var deleteTargets by remember { mutableStateOf<List<GalleryMedia>?>(null) }
    var infoTargets by remember { mutableStateOf<List<GalleryMedia>?>(null) }
    LaunchedEffect(uiState.hasPermission) {
        if (!uiState.hasPermission) {
            selection.clear()
            tagTargets = null
            deleteTargets = null
            infoTargets = null
        }
    }
    BackHandler(selection.isActive && tagTargets == null && deleteTargets == null && infoTargets == null) { selection.clear() }
    if (selection.isActive) {
        LargeTopAppBar(
            title = { Text(stringResource(R.string.selected_media_count, selection.selectedKeys.size), maxLines = 1) },
            navigationIcon = {
                IconButton(onClick = selection::clear) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.clear_selection))
                }
            },
            actions = {
                BrowseIconButton(
                    description = stringResource(R.string.delete_short),
                    onClick = { deleteTargets = selected },
                    enabled = selected.isNotEmpty(),
                ) { Icon(Icons.Rounded.Delete, null, tint = it) }
                BrowseIconButton(
                    description = stringResource(R.string.share_photo),
                    onClick = { shareMedia(context, selected) },
                    enabled = selected.isNotEmpty(),
                ) { Icon(Icons.Rounded.Share, null, tint = it) }
                BrowseIconButton(
                    description = stringResource(R.string.tags),
                    onClick = { tagTargets = selected },
                    enabled = selected.isNotEmpty(),
                ) { TagGlyph(it, Modifier.size(24.dp)) }
                MediaFileActionsMenu(
                    onMove = if (permanentlyDelete) null else ({ selectionActions.onMove(selected) }),
                    onCopy = if (permanentlyDelete) null else ({ selectionActions.onCopy(selected) }),
                    enabled = selected.isNotEmpty(),
                    onSelectAll = { selection.selectAll(mediaByKey.keys) },
                    onInfo = { infoTargets = selected },
                )
            },
            windowInsets = WindowInsets(0.dp),
            scrollBehavior = scrollBehavior,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                scrolledContainerColor = MaterialTheme.colorScheme.surface,
            ),
        )
    } else {
        MediaBrowseTopBar(title, state, enabled, scrollBehavior, onBack = onBack, actions = actions)
    }
    infoTargets?.takeIf { it.isNotEmpty() }?.let { targets ->
        if (targets.size == 1) {
            MediaDetailsSheet(media = targets.single(), onDismiss = { infoTargets = null })
        } else {
            MediaSizeDialog(media = targets, onDismiss = { infoTargets = null })
        }
    }
    tagTargets?.let { targets ->
        val assignments = targets.map { uiState.mediaTags[it.key].orEmpty() }
        val allAssigned = assignments.reduceOrNull { all, next -> all.intersect(next) }.orEmpty()
        val someAssigned = assignments.flatten().toSet() - allAssigned
        TagDialog(
            tags = uiState.tags,
            assigned = allAssigned,
            partiallyAssigned = someAssigned,
            onCreate = selectionActions.onCreateTag,
            onSetTag = { id, assigned -> selectionActions.onSetTag(targets, id, assigned) },
            onDismiss = { tagTargets = null },
        )
    }
    deleteTargets?.takeIf { it.isNotEmpty() }?.let { targets ->
        AlertDialog(
            onDismissRequest = { deleteTargets = null },
            title = { Text(stringResource(if (permanentlyDelete) R.string.delete_permanently_title else R.string.move_to_trash)) },
            text = { Text(pluralStringResource(
                if (permanentlyDelete) R.plurals.delete_selected_permanently_confirmation else R.plurals.move_selected_to_trash_confirmation,
                targets.size, targets.size,
            )) },
            confirmButton = {
                TextButton(onClick = {
                    deleteTargets = null
                    selectionActions.onDelete(targets)
                }) { Text(stringResource(if (permanentlyDelete) R.string.delete_permanently else R.string.confirm_move_to_trash)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTargets = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
