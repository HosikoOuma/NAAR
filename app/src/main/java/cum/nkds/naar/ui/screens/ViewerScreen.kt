package cum.nkds.naar.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.ExperimentalFoundationApi
import coil.compose.AsyncImage
import cum.nkds.naar.R
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.ImageDisplayInfo
import cum.nkds.naar.data.mediaImageRequest
import cum.nkds.naar.ui.components.MediaZoomState
import cum.nkds.naar.ui.components.ViewerSystemBars
import cum.nkds.naar.ui.components.rememberVideoPictureInPictureState
import cum.nkds.naar.ui.components.MediaDetailsDialog
import cum.nkds.naar.ui.components.BrowseIconButton
import cum.nkds.naar.ui.components.rememberViewerColorMode
import cum.nkds.naar.ui.components.TagDialog
import cum.nkds.naar.ui.components.TagGlyph
import cum.nkds.naar.ui.components.MediaFileActionsMenu
import cum.nkds.naar.data.tags.Tag
import java.text.DateFormat
import java.util.Date

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalFoundationApi::class,
)
@Composable
fun ViewerScreen(
    media: List<GalleryMedia>,
    isLoading: Boolean,
    mediaIndex: Int,
    isCurrentDestination: Boolean = true,
    onBack: () -> Unit,
    tags: List<Tag> = emptyList(),
    mediaTags: Map<String, Set<String>> = emptyMap(),
    onCreateTag: (String) -> Unit = {},
    onSetTag: (GalleryMedia, String, Boolean) -> Unit = { _, _, _ -> },
    onDeleteTag: (String) -> Unit = {},
    onMoveToTrash: (GalleryMedia) -> Unit = {},
    onRestoreFromTrash: (GalleryMedia) -> Unit = {},
    onDeleteTrashedMedia: (GalleryMedia) -> Unit = {},
    onMoveMedia: (GalleryMedia) -> Unit = {},
    onCopyMedia: (GalleryMedia) -> Unit = {},
) {
    val initialPage = mediaIndex.coerceIn(0, (media.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { media.size },
    )
    val currentIndex = pagerState.currentPage.coerceIn(0, (media.size - 1).coerceAtLeast(0))
    val currentMedia = media.getOrNull(currentIndex)
    val zoomState = remember(currentMedia?.key) { MediaZoomState() }
    val playbackStateHolder = rememberSaveableStateHolder()
    var selectedMediaKey by rememberSaveable(mediaIndex) { mutableStateOf<String?>(null) }
    var selectedMediaIndex by rememberSaveable(mediaIndex) { mutableIntStateOf(mediaIndex) }
    var controlsVisible by rememberSaveable { mutableStateOf(true) }
    var showTags by remember { mutableStateOf(false) }
    var showTrashConfirmation by remember { mutableStateOf(false) }
    var showPermanentDeleteConfirmation by remember { mutableStateOf(false) }
    var showDetails by rememberSaveable(currentMedia?.key) { mutableStateOf(false) }
    var imageInfo by remember(currentMedia?.key) { mutableStateOf<ImageDisplayInfo?>(null) }
    val context = LocalContext.current
    val pictureInPicture = rememberVideoPictureInPictureState()
    val inPictureInPicture = pictureInPicture?.isActive == true
    val toggleControls = { controlsVisible = !controlsVisible }

    ViewerSystemBars(controlsVisible = controlsVisible && !inPictureInPicture, isActive = isCurrentDestination)
    val colorModeRedraw = rememberViewerColorMode(imageInfo = imageInfo, isActive = isCurrentDestination)
    if (showDetails && currentMedia != null && !inPictureInPicture) {
        MediaDetailsDialog(media = currentMedia, imageInfo = imageInfo, onDismiss = { showDetails = false })
    }
    if (showTags && currentMedia != null && !inPictureInPicture) {
        TagDialog(
            tags = tags, assigned = mediaTags[currentMedia.key].orEmpty(),
            onCreate = onCreateTag, onDismiss = { showTags = false },
            onSetTag = { id, assigned -> onSetTag(currentMedia, id, assigned) },
            onDelete = onDeleteTag,
        )
    }
    if (showTrashConfirmation && currentMedia != null && !inPictureInPicture) {
        AlertDialog(
            onDismissRequest = { showTrashConfirmation = false },
            title = { Text(stringResource(R.string.move_to_trash)) },
            text = { Text(stringResource(R.string.move_to_trash_confirmation, currentMedia.displayName)) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    showTrashConfirmation = false
                    onMoveToTrash(currentMedia)
                }) { Text(stringResource(R.string.confirm_move_to_trash)) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showTrashConfirmation = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
    if (showPermanentDeleteConfirmation && currentMedia?.isTrashed == true && !inPictureInPicture) {
        AlertDialog(
            onDismissRequest = { showPermanentDeleteConfirmation = false },
            title = { Text(stringResource(R.string.delete_permanently_title)) },
            text = {
                Text(stringResource(R.string.delete_permanently_confirmation, currentMedia.displayName))
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    showPermanentDeleteConfirmation = false
                    onDeleteTrashedMedia(currentMedia)
                }) { Text(stringResource(R.string.delete_permanently)) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showPermanentDeleteConfirmation = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    LaunchedEffect(media, mediaIndex, isLoading, isCurrentDestination) {
        if (!isCurrentDestination) return@LaunchedEffect
        if (media.isEmpty()) {
            if (!isLoading && selectedMediaKey != null) onBack()
            return@LaunchedEffect
        }

        val selectedIndex = media.indexOfFirst { it.key == selectedMediaKey }
        // When the selected item disappears, its old index points to the next item.
        // At the end of the list, clamp to the previous remaining item instead.
        val targetPage = if (selectedIndex >= 0) selectedIndex else selectedMediaIndex.coerceIn(media.indices)
        pagerState.scrollToPage(targetPage)

        snapshotFlow { pagerState.currentPage }.collect { page ->
            selectedMediaKey = media.getOrNull(page)?.key
            selectedMediaIndex = page
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when {
                media.isNotEmpty() -> HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    key = { page -> media[page].key },
                    userScrollEnabled = !zoomState.isZoomed && !inPictureInPicture,
                ) { page ->
                    val item = media[page]
                    if (page == currentIndex) {
                        playbackStateHolder.SaveableStateProvider(item.key) {
                            if (item.isVideo) {
                                VideoPage(
                                    media = item,
                                    zoomState = zoomState,
                                    isActive = isCurrentDestination && !pagerState.isScrollInProgress && !showDetails,
                                    controlsVisible = controlsVisible,
                                    onTap = toggleControls,
                                    pictureInPicture = pictureInPicture,
                                )
                            } else {
                                ImagePage(
                                    media = item,
                                    zoomState = zoomState,
                                    isActive = isCurrentDestination && !pagerState.isScrollInProgress && !showDetails,
                                    onDisplayInfo = { imageInfo = it },
                                    colorModeRedraw = colorModeRedraw,
                                    onTap = toggleControls,
                                )
                            }
                        }
                    } else {
                        AsyncImage(
                            model = remember(context, item) { mediaImageRequest(context, item, animate = false) },
                            contentDescription = item.displayName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                isLoading -> LoadingIndicator(
                    color = Color.White,
                    modifier = Modifier.size(48.dp),
                )

                else -> Text(
                    text = stringResource(R.string.photo_unavailable),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        if (!inPictureInPicture) AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            TopAppBar(
                modifier = Modifier.background(
                    Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent)),
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            tint = Color.White,
                        )
                    }
                },
                title = {
                    ViewerTitle(currentMedia, currentIndex, media.size)
                },
                actions = {
                    if (currentMedia != null) {
                        if (currentMedia.isTrashed) {
                            BrowseIconButton(
                                description = stringResource(R.string.restore),
                                onClick = { onRestoreFromTrash(currentMedia) },
                            ) {
                                Icon(painterResource(R.drawable.ic_restore_from_trash), contentDescription = null, tint = Color.White)
                            }
                            BrowseIconButton(
                                description = stringResource(R.string.delete_short),
                                onClick = { showPermanentDeleteConfirmation = true },
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, tint = Color.White)
                            }
                        } else {
                            BrowseIconButton(
                                description = stringResource(R.string.tags),
                                onClick = { showTags = true },
                            ) { TagGlyph(Color.White, Modifier.size(24.dp)) }
                            BrowseIconButton(
                                description = stringResource(R.string.delete_short),
                                onClick = { showTrashConfirmation = true },
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, tint = Color.White)
                            }
                        }
                        IconButton(onClick = { showDetails = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = stringResource(R.string.media_information),
                                tint = Color.White,
                            )
                        }
                        IconButton(onClick = { shareMedia(context, currentMedia) }) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.share_photo),
                                tint = Color.White,
                            )
                        }
                        if (!currentMedia.isTrashed) {
                            MediaFileActionsMenu(
                                onMove = { onMoveMedia(currentMedia) },
                                onCopy = { onCopyMedia(currentMedia) },
                                tint = Color.White,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
            )
        }
    }
}

@Composable
private fun ViewerTitle(media: GalleryMedia?, index: Int, total: Int) {
    if (media == null) {
        Text(stringResource(R.string.photo_viewer), color = Color.White)
        return
    }
    val formattedDate = remember(media.dateTaken) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
            .format(Date(media.dateTaken))
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = media.displayName,
            color = Color.White,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = stringResource(
                R.string.viewer_media_details,
                stringResource(R.string.photo_position, index + 1, total),
                formattedDate,
            ),
            color = Color.White.copy(alpha = 0.72f),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun shareMedia(context: Context, media: GalleryMedia) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = media.mimeType
        putExtra(Intent.EXTRA_STREAM, media.uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_photo)))
}
