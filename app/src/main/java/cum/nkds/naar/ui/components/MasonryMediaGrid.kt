package cum.nkds.naar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.layout.LazyLayout
import androidx.compose.foundation.lazy.layout.LazyLayoutItemProvider
import androidx.compose.foundation.lazy.layout.LazyLayoutMeasurePolicy
import androidx.compose.foundation.scrollableArea
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.getScrollViewportLength
import androidx.compose.ui.semantics.indexForKey
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.scrollToIndex
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.verticalScrollAxisRange
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.R
import cum.nkds.naar.ui.browse.MediaSelectionState
import cum.nkds.naar.ui.glass.LocalBrowseBottomPadding
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private const val MEDIA_GRID_HEADER_KEY = "media_grid_header"

@Composable
internal fun MasonryMediaGrid(
    media: List<GalleryMedia>,
    columns: Int,
    state: MasonryGridState,
    blurSettings: MediaBlurSettings,
    modifier: Modifier = Modifier,
    selection: MediaSelectionState? = null,
    contentTopPadding: Dp = 0.dp,
    header: (@Composable () -> Unit)? = null,
    onMediaClick: (Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val onClick = rememberUpdatedState(onMediaClick)
    val currentSelection = rememberUpdatedState(selection)
    val currentHeader = rememberUpdatedState(header)
    val hasHeader = header != null
    val haptics = LocalHapticFeedback.current
    val selectLabel = stringResource(R.string.select_media)
    val keys = remember(media) { media.map { it.key } }
    val provider = remember(media, keys, hasHeader) {
        object : LazyLayoutItemProvider {
            override val itemCount: Int get() = media.size + if (hasHeader) 1 else 0
            override fun getKey(index: Int): Any = if (index == media.size) MEDIA_GRID_HEADER_KEY else keys[index]
            override fun getIndex(key: Any): Int =
                if (hasHeader && key == MEDIA_GRID_HEADER_KEY) media.size else keys.indexOf(key)

            @Composable
            override fun Item(index: Int, key: Any) {
                if (index == media.size) {
                    Box(Modifier.fillMaxWidth()) { currentHeader.value?.invoke() }
                    return
                }
                val selectionState = currentSelection.value
                val selected = selectionState?.selectedKeys?.contains(keys[index]) == true
                Box(
                    modifier = Modifier.fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            if (selectionState?.isActive == true) selectionState.toggle(keys[index])
                            else onClick.value(index)
                        }
                        .then(if (selectionState != null) Modifier.semantics {
                            this.selected = selected
                            onLongClick(selectLabel) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                selectionState.toggle(keys[index])
                                true
                            }
                        } else Modifier),
                ) {
                    MediaThumbnail(
                        media = media[index],
                        modifier = Modifier.fillMaxSize(),
                        blurred = blurSettings.shouldBlur(media[index]),
                    )
                    if (selected) {
                        Box(Modifier.fillMaxSize()
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                            .border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)))
                    }
                    if (selectionState?.isActive == true) {
                        Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(24.dp)
                            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.35f), CircleShape)
                            .border(2.dp, if (selected) MaterialTheme.colorScheme.primary else Color.White, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                }
            }
        }
    }
    val bottomPadding = LocalBrowseBottomPadding.current
    val measurePolicy = remember(media, columns, state, keys, bottomPadding, contentTopPadding, hasHeader) {
        val aspectRatios = media.map { item ->
            if (item.width > 0 && item.height > 0) item.width.toFloat() / item.height else 1f
        }
        var cachedLayout: MasonryGridLayout? = null
        LazyLayoutMeasurePolicy { constraints ->
            val padding = 12.dp.roundToPx()
            val spacing = 8.dp.roundToPx()
            val headerPlaceable = if (hasHeader) {
                compose(media.size).single().measure(Constraints.fixedWidth(constraints.maxWidth))
            } else null
            val topPadding = padding + contentTopPadding.roundToPx() + (headerPlaceable?.height ?: 0)
            val positions = cachedLayout?.takeIf {
                it.width == constraints.maxWidth && it.padding == padding && it.spacing == spacing && it.topPadding == topPadding
            }
                ?: MasonryGridLayout(aspectRatios, constraints.maxWidth, columns, padding, spacing, topPadding)
                    .also { cachedLayout = it }
            state.updateLayout(
                positions, keys, constraints.maxHeight,
                contentBottomPadding = bottomPadding.roundToPx(),
                contentHeaderHeight = headerPlaceable?.height ?: 0,
            )
            val offset = state.scrollOffset.roundToInt()
            val visible = positions.visibleIndices(offset, constraints.maxHeight)
            val placeables = visible.map { index ->
                val item = positions.items[index]
                compose(index).map { it.measure(Constraints.fixed(item.width, item.height)) }
            }
            layout(constraints.maxWidth, constraints.maxHeight) {
                headerPlaceable?.placeRelative(0, contentTopPadding.roundToPx() - offset)
                visible.forEachIndexed { visibleIndex, index ->
                    val item = positions.items[index]
                    placeables[visibleIndex].forEach { it.placeRelative(item.x, item.y - offset) }
                }
            }
        }
    }
    LazyLayout(
        itemProvider = { provider },
        modifier = modifier.scrollableArea(state, Orientation.Vertical)
            .mediaRangeSelection(keys, state, selection).semantics {
            isTraversalGroup = true
            collectionInfo = CollectionInfo(rowCount = -1, columnCount = columns)
            indexForKey { key -> provider.getIndex(key) }
            getScrollViewportLength { state.scrollViewportSize.toFloat() }
            verticalScrollAxisRange = ScrollAxisRange(
                value = { state.scrollOffset },
                maxValue = { state.maxScrollOffset.toFloat() },
            )
            scrollBy { _, y ->
                scope.launch { state.scroll { scrollBy(y) } }
                true
            }
            scrollToIndex { index ->
                if (index !in media.indices) false else {
                    scope.launch { state.scrollToItem(index) }
                    true
                }
            }
        },
        measurePolicy = measurePolicy,
    )
}
