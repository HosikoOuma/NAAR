package cum.nkds.naar.ui.screens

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
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExperimentalMaterial3Api
import cum.nkds.naar.ui.glass.LiquidAlertDialog as AlertDialog
import cum.nkds.naar.ui.glass.LiquidTextButton as TextButton
import androidx.compose.material3.Icon
import cum.nkds.naar.ui.glass.LiquidIconButton as IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.ExperimentalFoundationApi
import coil.compose.AsyncImage
import cum.nkds.naar.R
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.ImageDisplayInfo
import cum.nkds.naar.data.mediaImageRequest
import cum.nkds.naar.data.shareMedia
import cum.nkds.naar.ui.components.MediaZoomState
import cum.nkds.naar.ui.components.ViewerSystemBars
import cum.nkds.naar.ui.components.rememberVideoPictureInPictureState
import cum.nkds.naar.ui.components.MediaDetailsSheet
import cum.nkds.naar.ui.components.BrowseIconButton
import cum.nkds.naar.ui.components.rememberViewerColorMode
import cum.nkds.naar.ui.components.TagDialog
import cum.nkds.naar.ui.components.MediaFileActionsMenu
import cum.nkds.naar.data.tags.Tag
import cum.nkds.naar.ui.glass.LocalLiquidBackdrop
import cum.nkds.naar.ui.glass.LocalLiquidScene
import cum.nkds.naar.ui.glass.LocalViewerMediaBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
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
    allowMediaManagement: Boolean = true,
    unavailableMessage: String? = null,
) {
    val initialPage = mediaIndex.coerceIn(0, (media.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { media.size },
    )
    // currentPage changes halfway through a drag, including one the user cancels.
    // Keep the current player and zoom state alive until a page actually settles.
    val currentIndex = pagerState.settledPage.coerceIn(0, (media.size - 1).coerceAtLeast(0))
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
    val onShowDetails: (() -> Unit)? = if (isCurrentDestination && !inPictureInPicture && !showDetails) {
        { showDetails = true }
    } else null
    val informationLabel = stringResource(R.string.media_information)
    val toggleControls = { controlsVisible = !controlsVisible }
    val mediaBackdrop = rememberLayerBackdrop {
        drawRect(Color.Black)
        drawContent()
    }
    val screenBackground = MaterialTheme.colorScheme.surface
    val sceneBackdrop = rememberLayerBackdrop {
        drawRect(screenBackground)
        drawContent()
    }

    ViewerSystemBars(controlsVisible = (controlsVisible || showDetails) && !inPictureInPicture, isActive = isCurrentDestination)
    val colorModeRedraw = rememberViewerColorMode(imageInfo = imageInfo, isActive = isCurrentDestination)
    if (showDetails && currentMedia != null && isCurrentDestination && !inPictureInPicture) {
        MediaDetailsSheet(media = currentMedia, imageInfo = imageInfo, onDismiss = { showDetails = false })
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
                TextButton(onClick = {
                    showTrashConfirmation = false
                    onMoveToTrash(currentMedia)
                }) { Text(stringResource(R.string.confirm_move_to_trash)) }
            },
            dismissButton = {
                TextButton(onClick = { showTrashConfirmation = false }) {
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
                TextButton(onClick = {
                    showPermanentDeleteConfirmation = false
                    onDeleteTrashedMedia(currentMedia)
                }) { Text(stringResource(R.string.delete_permanently)) }
            },
            dismissButton = {
                TextButton(onClick = { showPermanentDeleteConfirmation = false }) {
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

        snapshotFlow { pagerState.settledPage }.collect { page ->
            selectedMediaKey = media.getOrNull(page)?.key
            selectedMediaIndex = page
        }
    }

    CompositionLocalProvider(
        LocalLiquidBackdrop provides mediaBackdrop,
        LocalLiquidScene provides sceneBackdrop,
        LocalViewerMediaBackdrop provides mediaBackdrop,
    ) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black).layerBackdrop(sceneBackdrop)) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when {
                media.isNotEmpty() -> HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize().testTag("viewer_media").semantics {
                        if (onShowDetails != null) {
                            customActions = listOf(CustomAccessibilityAction(informationLabel) {
                                onShowDetails()
                                true
                            })
                        }
                    },
                    key = { page -> media[page].key },
                    userScrollEnabled = !zoomState.isZoomed && !inPictureInPicture && !showDetails,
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
                                    onShowDetails = onShowDetails,
                                )
                            } else {
                                ImagePage(
                                    media = item,
                                    zoomState = zoomState,
                                    isActive = isCurrentDestination && !pagerState.isScrollInProgress && !showDetails,
                                    onDisplayInfo = { imageInfo = it },
                                    colorModeRedraw = colorModeRedraw,
                                    onTap = toggleControls,
                                    onShowDetails = onShowDetails,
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
                    text = unavailableMessage ?: stringResource(R.string.photo_unavailable),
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
                    IconButton(onClick = onBack, surfaceColor = Color.Transparent) {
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
                        if (allowMediaManagement && currentMedia.isTrashed) {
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
                        } else if (allowMediaManagement) {
                            BrowseIconButton(
                                description = stringResource(R.string.delete_short),
                                onClick = { showTrashConfirmation = true },
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, tint = Color.White)
                            }
                        }
                        IconButton(
                            onClick = { shareMedia(context, listOf(currentMedia)) },
                            surfaceColor = Color.Transparent,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.share_photo),
                                tint = Color.White,
                            )
                        }
                        if (allowMediaManagement && !currentMedia.isTrashed) {
                            MediaFileActionsMenu(
                                onMove = { onMoveMedia(currentMedia) },
                                onCopy = { onCopyMedia(currentMedia) },
                                onTags = { showTags = true },
                                tint = Color.White,
                                surfaceColor = Color.Transparent,
                                menuContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.50f),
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
}

@Composable
private fun ViewerTitle(media: GalleryMedia?, index: Int, total: Int) {
    if (media == null) {
        Text(stringResource(R.string.photo_viewer), color = Color.White)
        return
    }
    val locale = LocalConfiguration.current.locales[0]
    val formattedDate = remember(media.dateTaken, locale) {
        media.dateTaken.takeIf { it > 0 }?.let {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).format(Date(it))
        }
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
            text = if (formattedDate == null) stringResource(R.string.photo_position, index + 1, total) else stringResource(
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
