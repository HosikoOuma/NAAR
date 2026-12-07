package cum.nkds.naar.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import cum.nkds.naar.R
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaAlbum
import cum.nkds.naar.ui.browse.MediaBrowseState
import cum.nkds.naar.ui.browse.MediaSelectionActions
import cum.nkds.naar.ui.browse.rememberMediaSelectionState
import cum.nkds.naar.ui.browse.rememberBrowseMedia
import cum.nkds.naar.ui.browse.rememberMediaBrowseState
import cum.nkds.naar.ui.components.SelectableMediaTopBar
import cum.nkds.naar.ui.components.rememberBrowseScrollBehavior
import cum.nkds.naar.ui.gallery.GalleryUiState

@Composable
fun AlbumScreen(
    uiState: GalleryUiState,
    album: MediaAlbum?,
    onBack: () -> Unit,
    onMediaClick: (List<GalleryMedia>, Int) -> Unit,
    browseState: MediaBrowseState = rememberMediaBrowseState(),
    selectionActions: MediaSelectionActions = MediaSelectionActions(),
    onShuffleMedia: ((List<GalleryMedia>) -> Unit)? = null,
) {
    val visibleMedia by rememberBrowseMedia(album?.media.orEmpty(), browseState.options)
    val selection = rememberMediaSelectionState(
        if (uiState.hasPermission) visibleMedia else emptyList(), browseState.options, album?.id,
    )
    val scrollBehavior = rememberBrowseScrollBehavior()
    Column(modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        SelectableMediaTopBar(
            title = album?.name ?: stringResource(R.string.album_unavailable),
            state = browseState,
            enabled = uiState.hasPermission && album != null,
            scrollBehavior = scrollBehavior,
            selection = selection,
            media = visibleMedia,
            uiState = uiState,
            selectionActions = selectionActions,
            onBack = onBack,
        )
        Box(modifier = Modifier.weight(1f)) {
            val media = visibleMedia
            when {
                uiState.isLoading && album == null -> GalleryLoadingContent()
                !uiState.hasPermission || album == null -> GalleryMessage(stringResource(R.string.album_unavailable))
                media == null -> GalleryLoadingContent()
                album.media.isEmpty() && !browseState.options.hasFilters -> EmptyGalleryContent(
                    title = stringResource(R.string.empty_folder_title),
                    message = stringResource(R.string.empty_folder_message),
                )
                media.isEmpty() -> EmptyFilteredMediaContent(browseState)
                else -> key(browseState.options) {
                    MediaGrid(
                        media = media,
                        sort = browseState.options.sort,
                        selection = selection,
                        onShuffleClick = onShuffleMedia?.let { shuffle -> { shuffle(media) } },
                    ) { index -> onMediaClick(media, index) }
                }
            }
        }
    }
}
