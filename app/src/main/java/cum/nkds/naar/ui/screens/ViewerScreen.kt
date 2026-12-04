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
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.ExperimentalFoundationApi
import coil.compose.AsyncImage
import cum.nkds.naar.R
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.ui.components.MediaZoomState
import cum.nkds.naar.ui.components.ViewerSystemBars
import cum.nkds.naar.ui.components.ZoomableMedia
import cum.nkds.naar.ui.components.TagDialog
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
    var initialPageApplied by rememberSaveable(mediaIndex) { mutableStateOf(false) }
    var controlsVisible by rememberSaveable { mutableStateOf(true) }
    var showTags by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val toggleControls = { controlsVisible = !controlsVisible }

    ViewerSystemBars(controlsVisible = controlsVisible, isActive = isCurrentDestination)
    if (showTags && currentMedia != null) {
        TagDialog(
            tags = tags, assigned = mediaTags[currentMedia.key].orEmpty(),
            onCreate = onCreateTag, onDismiss = { showTags = false },
            onSetTag = { id, assigned -> onSetTag(currentMedia, id, assigned) },
        )
    }

    LaunchedEffect(mediaIndex, media.isEmpty()) {
        if (media.isNotEmpty() && !initialPageApplied) {
            pagerState.scrollToPage(mediaIndex.coerceIn(0, media.lastIndex))
            initialPageApplied = true
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when {
                media.isNotEmpty() -> HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    key = { page -> media[page].key },
                    userScrollEnabled = !zoomState.isZoomed,
                ) { page ->
                    val item = media[page]
                    if (page == currentIndex) {
                        playbackStateHolder.SaveableStateProvider(item.key) {
                            if (item.isVideo) {
                                VideoPage(
                                    media = item,
                                    zoomState = zoomState,
                                    isActive = isCurrentDestination && !pagerState.isScrollInProgress,
                                    controlsVisible = controlsVisible,
                                    onTap = toggleControls,
                                )
                            } else {
                                ImagePage(media = item, zoomState = zoomState, onTap = toggleControls)
                            }
                        }
                    } else {
                        AsyncImage(
                            model = item.uri,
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
        AnimatedVisibility(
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
                        androidx.compose.material3.TextButton(onClick = { showTags = true }) {
                            Text(stringResource(R.string.tags), color = Color.White)
                        }
                        IconButton(onClick = { shareMedia(context, currentMedia) }) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.share_photo),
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
private fun ImagePage(media: GalleryMedia, zoomState: MediaZoomState, onTap: () -> Unit) {
    var aspectRatio by remember(media.key) {
        mutableFloatStateOf(if (media.height > 0) media.width.toFloat() / media.height else 1f)
    }
    ZoomableMedia(
        state = zoomState,
        aspectRatio = aspectRatio,
        modifier = Modifier.fillMaxSize(),
        onTap = onTap,
    ) { modifier ->
        AsyncImage(
            model = media.uri,
            contentDescription = media.displayName,
            contentScale = ContentScale.Fit,
            modifier = modifier,
            onSuccess = { result ->
                val drawable = result.result.drawable
                if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
                    aspectRatio = drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight
                }
            },
        )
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
