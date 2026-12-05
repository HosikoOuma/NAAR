package cum.nkds.naar.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cum.nkds.naar.R
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.ui.components.GalleryGlyph
import cum.nkds.naar.ui.components.GridScrollbar
import cum.nkds.naar.ui.components.MediaThumbnail
import cum.nkds.naar.ui.gallery.GalleryUiState

@Composable
fun GalleryScreen(
    uiState: GalleryUiState,
    onRequestPermission: () -> Unit,
    onMediaClick: (Int) -> Unit,
    onManageTags: () -> Unit = {},
    onSelectTag: (String?) -> Unit = {},
    onBackups: (() -> Unit)? = null,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onManageTags) { Text(stringResource(R.string.tags)) }
            if (onBackups != null) TextButton(onClick = onBackups) { Text(stringResource(R.string.tag_backups)) }
        }
        if (uiState.tags.isNotEmpty()) {
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = uiState.selectedTagId == null, onClick = { onSelectTag(null) }, label = { Text(stringResource(R.string.all_media)) }) }
                items(uiState.tags, key = { it.id }) { tag ->
                    FilterChip(selected = uiState.selectedTagId == tag.id, onClick = { onSelectTag(tag.id) }, label = { Text(tag.name) })
                }
            }
        }
        if (!uiState.hasPermission) {
            Box(modifier = Modifier.weight(1f)) { MediaPermissionContent(onRequestPermission) }
        } else {
            Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
        if (uiState.canRequestMoreMedia) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.limited_media_access),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onRequestPermission) {
                    Text(stringResource(R.string.manage_media_access))
                }
            }
        }
        when {
            uiState.isLoading && uiState.media.isEmpty() -> GalleryLoadingContent()
            uiState.hasError -> GalleryMessage(stringResource(R.string.gallery_load_error))
            uiState.visibleMedia.isEmpty() -> EmptyGalleryContent(
                title = stringResource(if (uiState.selectedTagId == null) R.string.empty_gallery_title else R.string.no_tagged_media),
                message = stringResource(if (uiState.selectedTagId == null) R.string.empty_gallery_message else R.string.choose_another_tag),
            )

            else -> MediaGrid(media = uiState.visibleMedia, onMediaClick = onMediaClick)
        }
            }
        }
    }
}

@Composable
fun MediaGrid(
    media: List<GalleryMedia>,
    modifier: Modifier = Modifier,
    onMediaClick: (Int) -> Unit,
) {
    val gridState = rememberLazyStaggeredGridState()
    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(minSize = 156.dp),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalItemSpacing = 8.dp,
        ) {
            itemsIndexed(media, key = { _, item -> item.key }) { index, item ->
                val aspectRatio = if (item.width > 0 && item.height > 0) {
                    (item.width.toFloat() / item.height).coerceIn(0.5f, 2f)
                } else {
                    1f
                }
                MediaThumbnail(
                    media = item,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspectRatio)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onMediaClick(index) },
                )
            }
        }
        GridScrollbar(state = gridState)
    }
}

@Composable
fun MediaPermissionContent(onRequestPermission: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
            GalleryGlyph(
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(22.dp).size(84.dp),
            )
        }
        Text(
            text = stringResource(R.string.permission_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 24.dp),
        )
        Text(
            text = stringResource(R.string.permission_message),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp, bottom = 24.dp),
        )
        Button(onClick = onRequestPermission) {
            Text(text = stringResource(R.string.allow_photo_access))
        }
    }
}

@Composable
fun EmptyGalleryContent(title: String, message: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        GalleryGlyph(
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 20.dp),
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GalleryLoadingContent() {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        LoadingIndicator(modifier = Modifier.size(48.dp))
        Text(
            text = stringResource(R.string.loading_photos),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}

@Composable
fun GalleryMessage(message: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
