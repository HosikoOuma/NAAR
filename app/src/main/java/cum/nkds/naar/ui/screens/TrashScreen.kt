package cum.nkds.naar.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cum.nkds.naar.R
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.ui.browse.MediaBrowseState
import cum.nkds.naar.ui.browse.MediaSelectionActions
import cum.nkds.naar.ui.browse.rememberMediaSelectionState
import cum.nkds.naar.ui.browse.rememberBrowseMedia
import cum.nkds.naar.ui.browse.rememberMediaBrowseState
import cum.nkds.naar.ui.components.SelectableMediaTopBar
import cum.nkds.naar.ui.components.mediaSizeText
import cum.nkds.naar.ui.components.rememberBrowseScrollBehavior
import cum.nkds.naar.ui.gallery.GalleryUiState

@Composable
fun TrashScreen(
    uiState: GalleryUiState,
    onRequestPermission: () -> Unit,
    onMediaClick: (List<GalleryMedia>, Int) -> Unit,
    browseState: MediaBrowseState = rememberMediaBrowseState(),
    selectionActions: MediaSelectionActions = MediaSelectionActions(),
    onShuffleMedia: ((List<GalleryMedia>) -> Unit)? = null,
) {
    val visibleMedia by rememberBrowseMedia(uiState.trashedMedia, browseState.options)
    val selection = rememberMediaSelectionState(
        if (uiState.hasPermission) visibleMedia else emptyList(), browseState.options,
    )
    val scrollBehavior = rememberBrowseScrollBehavior()
    Column(modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        SelectableMediaTopBar(
            title = stringResource(R.string.tab_trash),
            state = browseState,
            enabled = uiState.hasPermission,
            scrollBehavior = scrollBehavior,
            selection = selection,
            media = visibleMedia,
            uiState = uiState,
            selectionActions = selectionActions,
            permanentlyDelete = true,
        )
        Column(
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (uiState.hasPermission && !uiState.isLoadingTrash && !uiState.hasTrashError && uiState.trashedMedia.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.trash_space_to_free, mediaSizeText(uiState.trashedMedia)),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Text(
                text = stringResource(R.string.trash_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(modifier = Modifier.weight(1f)) {
            val trash = visibleMedia
            when {
                !uiState.hasPermission -> MediaPermissionContent(onRequestPermission)
                uiState.isLoadingTrash && uiState.trashedMedia.isEmpty() -> GalleryLoadingContent()
                uiState.hasTrashError -> GalleryMessage(stringResource(R.string.trash_load_error))
                uiState.trashedMedia.isEmpty() -> EmptyGalleryContent(
                    title = stringResource(R.string.empty_trash_title),
                    message = stringResource(R.string.empty_trash_message),
                )
                trash == null -> GalleryLoadingContent()
                trash.isEmpty() -> EmptyFilteredMediaContent(browseState)
                else -> key(browseState.options) {
                    MediaGrid(
                        media = trash,
                        sort = browseState.options.sort,
                        selection = selection,
                        onShuffleClick = onShuffleMedia?.let { shuffle -> { shuffle(trash) } },
                    ) { index -> onMediaClick(trash, index) }
                }
            }
        }
    }
}
