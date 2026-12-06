package cum.nkds.naar.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.MaterialTheme
import cum.nkds.naar.ui.glass.LiquidIconButton as IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cum.nkds.naar.R
import cum.nkds.naar.NaarApplication
import cum.nkds.naar.data.MediaAlbum
import cum.nkds.naar.ui.browse.MediaBrowseState
import cum.nkds.naar.ui.browse.rememberBrowseAlbums
import cum.nkds.naar.ui.browse.rememberMediaBrowseState
import cum.nkds.naar.ui.components.FolderGlyph
import cum.nkds.naar.ui.components.GridScrollbar
import cum.nkds.naar.ui.components.MediaThumbnail
import cum.nkds.naar.ui.components.rememberMediaBlurSettings
import cum.nkds.naar.ui.components.MediaBrowseTopBar
import cum.nkds.naar.ui.components.rememberBrowseScrollBehavior
import cum.nkds.naar.ui.gallery.GalleryUiState
import cum.nkds.naar.ui.glass.LocalBrowseBottomPadding

@Composable
fun AlbumsScreen(
    uiState: GalleryUiState,
    onRequestPermission: () -> Unit,
    onAlbumClick: (MediaAlbum) -> Unit,
    browseState: MediaBrowseState = rememberMediaBrowseState(),
    onCreateFolder: () -> Unit = {},
) {
    val visibleAlbums by rememberBrowseAlbums(uiState.albums, browseState.options)
    val preferences = (LocalContext.current.applicationContext as NaarApplication).galleryPreferences
    val blurSettings = rememberMediaBlurSettings(preferences)
    val scrollBehavior = rememberBrowseScrollBehavior()
    Column(modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        MediaBrowseTopBar(
            title = stringResource(R.string.folders),
            state = browseState,
            enabled = uiState.hasPermission,
            scrollBehavior = scrollBehavior,
            albums = true,
            actions = {
                IconButton(onClick = onCreateFolder, enabled = uiState.hasPermission) {
                    androidx.compose.material3.Icon(
                        imageVector = androidx.compose.material.icons.Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.create_folder),
                    )
                }
            },
        )
        Box(modifier = Modifier.weight(1f)) {
            val albums = visibleAlbums
            when {
                !uiState.hasPermission -> MediaPermissionContent(onRequestPermission)
                uiState.isLoading && uiState.media.isEmpty() -> GalleryLoadingContent()
                uiState.isLoadingAlbums -> GalleryLoadingContent()
                uiState.hasError -> GalleryMessage(stringResource(R.string.gallery_load_error))
                uiState.albums.isEmpty() -> EmptyGalleryContent(
                    title = stringResource(R.string.empty_albums_title),
                    message = stringResource(R.string.empty_albums_message),
                )
                albums == null -> GalleryLoadingContent()
                albums.isEmpty() -> EmptyFilteredMediaContent(browseState)
                else -> key(browseState.options) {
                    val gridState = rememberLazyGridState()
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 156.dp),
                            state = gridState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp + LocalBrowseBottomPadding.current),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            items(albums, key = MediaAlbum::id) { album ->
                                AlbumCard(
                                    album = album,
                                    blurredCover = album.media.firstOrNull()?.let {
                                        blurSettings.shouldBlur(it, folderCover = true)
                                    } == true,
                                    onClick = { onAlbumClick(album) },
                                )
                            }
                        }
                        GridScrollbar(state = gridState)
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumCard(album: MediaAlbum, blurredCover: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.15f)
                .clip(RoundedCornerShape(24.dp)),
        ) {
            val cover = album.media.firstOrNull()
            if (cover != null) {
                MediaThumbnail(media = cover, modifier = Modifier.fillMaxSize(), blurred = blurredCover)
            } else {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Box(contentAlignment = Alignment.Center) {
                        FolderGlyph(MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(56.dp))
                    }
                }
            }
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
            ) {
                FolderGlyph(
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp).size(24.dp),
                )
            }
        }
        Column(modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(
                text = album.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = pluralStringResource(
                    R.plurals.media_count,
                    album.media.size,
                    album.media.size,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
