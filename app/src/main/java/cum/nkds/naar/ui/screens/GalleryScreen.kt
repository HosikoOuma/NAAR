package cum.nkds.naar.ui.screens

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import cum.nkds.naar.ui.glass.LiquidButton as Button
import cum.nkds.naar.ui.glass.LiquidFilterChip as FilterChip
import cum.nkds.naar.ui.glass.LiquidFloatingActionButton as FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import cum.nkds.naar.ui.glass.LiquidTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cum.nkds.naar.NaarApplication
import cum.nkds.naar.R
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.GalleryPreferences
import cum.nkds.naar.ui.browse.MediaBrowseState
import cum.nkds.naar.ui.browse.MediaSort
import cum.nkds.naar.ui.browse.MediaSelectionActions
import cum.nkds.naar.ui.browse.MediaSelectionState
import cum.nkds.naar.ui.browse.rememberMediaSelectionState
import cum.nkds.naar.ui.browse.rememberBrowseMedia
import cum.nkds.naar.ui.browse.rememberMediaBrowseState
import cum.nkds.naar.ui.components.BrowseIconButton
import cum.nkds.naar.ui.components.GalleryGlyph
import cum.nkds.naar.ui.components.GridScrollbar
import cum.nkds.naar.ui.components.MasonryMediaGrid
import cum.nkds.naar.ui.components.rememberMediaBlurSettings
import cum.nkds.naar.ui.components.ScrollingMediaDateBubble
import cum.nkds.naar.ui.components.SelectableMediaTopBar
import cum.nkds.naar.ui.components.ShuffleGlyph
import cum.nkds.naar.ui.components.rememberBrowseScrollBehavior
import cum.nkds.naar.ui.components.rememberMasonryGridState
import cum.nkds.naar.ui.gallery.GalleryUiState
import cum.nkds.naar.ui.glass.LocalBrowseBottomPadding
import cum.nkds.naar.ui.glass.LocalLiquidBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

@Composable
fun GalleryScreen(
    uiState: GalleryUiState,
    onRequestPermission: () -> Unit,
    onMediaClick: (List<GalleryMedia>, Int) -> Unit,
    onSettings: () -> Unit = {},
    onSelectTag: (String?) -> Unit = {},
    browseState: MediaBrowseState = rememberMediaBrowseState(),
    selectionActions: MediaSelectionActions = MediaSelectionActions(),
    onShuffleMedia: ((List<GalleryMedia>) -> Unit)? = null,
) {
    val visibleMedia by rememberBrowseMedia(uiState.visibleMedia, browseState.options)
    val selection = rememberMediaSelectionState(
        if (uiState.hasPermission) visibleMedia else emptyList(), browseState.options, uiState.selectedTagId,
    )
    val scrollBehavior = rememberBrowseScrollBehavior()
    val contentBackdrop = rememberLayerBackdrop()
    var tagBarHeight by remember { mutableIntStateOf(0) }
    val tagBarPadding = if (uiState.tags.isEmpty()) 0.dp else with(LocalDensity.current) { tagBarHeight.toDp() }
    Column(modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        SelectableMediaTopBar(
            title = stringResource(R.string.tab_photos),
            state = browseState,
            enabled = uiState.hasPermission,
            scrollBehavior = scrollBehavior,
            selection = selection,
            media = visibleMedia,
            uiState = uiState,
            selectionActions = selectionActions,
            actions = {
                BrowseIconButton(stringResource(R.string.settings), onSettings) { color ->
                    Icon(Icons.Rounded.Settings, contentDescription = null, tint = color)
                }
            },
        )
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            Column(
                modifier = Modifier.fillMaxSize()
                    .then(if (uiState.tags.isNotEmpty()) Modifier.layerBackdrop(contentBackdrop) else Modifier),
            ) {
                if (!uiState.hasPermission) {
                    MediaPermissionContent(onRequestPermission)
                } else {
                    if (uiState.canRequestMoreMedia) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = tagBarPadding, end = 8.dp),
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
                    val media = visibleMedia
                    when {
                        uiState.isLoading && uiState.media.isEmpty() -> GalleryLoadingContent()
                        uiState.hasError -> GalleryMessage(stringResource(R.string.gallery_load_error))
                        uiState.visibleMedia.isEmpty() -> EmptyGalleryContent(
                            title = stringResource(if (uiState.selectedTagId == null) R.string.empty_gallery_title else R.string.no_tagged_media),
                            message = stringResource(if (uiState.selectedTagId == null) R.string.empty_gallery_message else R.string.choose_another_tag),
                        )
                        media == null -> GalleryLoadingContent()
                        media.isEmpty() -> EmptyFilteredMediaContent(browseState)
                        else -> key(browseState.options, uiState.selectedTagId) {
                            MediaGrid(
                                media = media,
                                sort = browseState.options.sort,
                                selection = selection,
                                contentTopPadding = if (uiState.canRequestMoreMedia) 0.dp else tagBarPadding,
                                onShuffleClick = onShuffleMedia?.let { shuffle -> { shuffle(media) } },
                            ) { index -> onMediaClick(media, index) }
                        }
                    }
                }
            }
            if (uiState.tags.isNotEmpty()) {
                CompositionLocalProvider(LocalLiquidBackdrop provides contentBackdrop) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter)
                            .onSizeChanged { tagBarHeight = it.height },
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item { FilterChip(selected = uiState.selectedTagId == null, onClick = { onSelectTag(null) }, label = { Text(stringResource(R.string.all_media)) }) }
                        items(uiState.tags, key = { it.id }) { tag ->
                            FilterChip(selected = uiState.selectedTagId == tag.id, onClick = { onSelectTag(tag.id) }, label = { Text(tag.name) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MediaGrid(
    media: List<GalleryMedia>,
    modifier: Modifier = Modifier,
    preferences: GalleryPreferences = (LocalContext.current.applicationContext as NaarApplication).galleryPreferences,
    selection: MediaSelectionState? = null,
    onShuffleClick: (() -> Unit)? = null,
    contentTopPadding: Dp = 0.dp,
    sort: MediaSort = MediaSort.DateAdded,
    showDateBubble: Boolean = true,
    header: (@Composable () -> Unit)? = null,
    onMediaClick: (Int) -> Unit,
) {
    val gridState = rememberMasonryGridState()
    var isScrollbarDragging by remember(gridState) { mutableStateOf(false) }
    val columns by preferences.gridColumns.collectAsStateWithLifecycle()
    val showShuffleButton by preferences.showShuffleButton.collectAsStateWithLifecycle()
    val blurSettings = rememberMediaBlurSettings(preferences)
    val haptics = LocalHapticFeedback.current
    val gridBackdrop = rememberLayerBackdrop()
    Box(
        modifier = modifier.fillMaxSize().pointerInput(gridState, preferences, haptics) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var pinching = false
                var zoom = 1f
                do {
                    // Claim multi-touch before thumbnail clicks and single-finger scrolling.
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.count { it.pressed } > 1) {
                        pinching = true
                        zoom *= event.calculateZoom()
                        val currentColumns = preferences.gridColumns.value
                        val nextColumns = when {
                            zoom <= 0.8f -> (currentColumns + 1).coerceAtMost(4)
                            zoom >= 1.25f -> (currentColumns - 1).coerceAtLeast(2)
                            else -> currentColumns
                        }
                        if (nextColumns != currentColumns) {
                            preferences.setGridColumns(nextColumns)
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        if (zoom <= 0.8f || zoom >= 1.25f) zoom = 1f
                    }
                    if (pinching) event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        },
    ) {
        MasonryMediaGrid(
            media = media,
            columns = columns,
            state = gridState,
            blurSettings = blurSettings,
            modifier = Modifier.fillMaxSize().layerBackdrop(gridBackdrop),
            selection = selection,
            contentTopPadding = contentTopPadding,
            header = header,
            onMediaClick = onMediaClick,
        )
        if (showDateBubble) {
            ScrollingMediaDateBubble(
                media = media,
                sort = sort,
                state = gridState,
                modifier = Modifier.padding(top = contentTopPadding),
                isScrollbarDragging = isScrollbarDragging,
            )
        }
        GridScrollbar(state = gridState, onDraggingChange = { isScrollbarDragging = it })
        if (showShuffleButton && onShuffleClick != null && media.isNotEmpty() && selection?.isActive != true) {
            val description = stringResource(R.string.shuffle_media)
            CompositionLocalProvider(LocalLiquidBackdrop provides gridBackdrop) {
                FloatingActionButton(
                    onClick = onShuffleClick,
                    modifier = Modifier.align(Alignment.BottomEnd)
                        .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp + LocalBrowseBottomPadding.current)
                        .semantics { contentDescription = description },
                ) {
                    ShuffleGlyph(color = LocalContentColor.current, modifier = Modifier.size(24.dp))
                }
            }
        }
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
fun EmptyGalleryContent(title: String, message: String, onResetFilters: (() -> Unit)? = null) {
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
        if (onResetFilters != null) {
            TextButton(onClick = onResetFilters, modifier = Modifier.padding(top = 12.dp)) {
                Text(stringResource(R.string.reset_media_filters))
            }
        }
    }
}

@Composable
internal fun EmptyFilteredMediaContent(state: MediaBrowseState) {
    EmptyGalleryContent(
        title = stringResource(R.string.no_filtered_media),
        message = stringResource(R.string.change_media_filters),
        onResetFilters = { state.options = state.options.clearFilters() },
    )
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
