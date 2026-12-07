package cum.nkds.naar.ui.components

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.ScrollIndicatorState
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import kotlin.math.roundToInt

@Composable
internal fun rememberMasonryGridState(): MasonryGridState =
    rememberSaveable(saver = MasonryGridState.Saver) { MasonryGridState() }

@Stable
internal class MasonryGridState : ScrollableState {
    var scrollOffset by mutableFloatStateOf(0f)
        private set
    private var layout by mutableStateOf<MasonryGridLayout?>(null)
    private var keys: List<String> = emptyList()
    private var viewportHeight by mutableIntStateOf(0)
    private var bottomPadding by mutableIntStateOf(0)
    private var headerHeight by mutableIntStateOf(0)
    private var restoredAnchor: Anchor? = null
    private val scrolling = ScrollableState { delta ->
        val previous = scrollOffset
        scrollOffset = (previous + delta).coerceIn(0f, maxScrollOffset.toFloat())
        scrollOffset - previous
    }

    val maxScrollOffset: Int get() = ((layout?.contentHeight ?: 0) + bottomPadding - viewportHeight).coerceAtLeast(0)
    val scrollViewportSize: Int get() = (viewportHeight - (layout?.topPadding ?: 0) + headerHeight - (layout?.padding ?: 0)).coerceAtLeast(0)
    val firstVisibleItemIndex: Int?
        get() = layout?.visibleIndices(scrollOffset.roundToInt(), viewportHeight)?.firstOrNull()
    override val isScrollInProgress: Boolean get() = scrolling.isScrollInProgress
    override val canScrollForward: Boolean get() = scrollOffset < maxScrollOffset
    override val canScrollBackward: Boolean get() = scrollOffset > 0f
    override val lastScrolledForward: Boolean get() = scrolling.lastScrolledForward
    override val lastScrolledBackward: Boolean get() = scrolling.lastScrolledBackward
    override val scrollIndicatorState: ScrollIndicatorState = object : ScrollIndicatorState {
        override val scrollOffset: Int get() = this@MasonryGridState.scrollOffset.roundToInt()
        override val contentSize: Int get() = (layout?.contentHeight ?: 0) + bottomPadding
        override val viewportSize: Int get() = viewportHeight
    }

    override suspend fun scroll(scrollPriority: MutatePriority, block: suspend ScrollScope.() -> Unit) =
        scrolling.scroll(scrollPriority, block)

    override fun dispatchRawDelta(delta: Float): Float = scrolling.dispatchRawDelta(delta)

    suspend fun scrollToItem(index: Int) {
        scroll(MutatePriority.UserInput) {
            val currentLayout = layout ?: return@scroll
            val item = currentLayout.items.getOrNull(index) ?: return@scroll
            scrollBy(item.y - currentLayout.topPadding + headerHeight - scrollOffset)
        }
    }

    suspend fun scrollToFraction(fraction: Float) {
        scroll(MutatePriority.UserInput) {
            scrollBy(fraction.coerceIn(0f, 1f) * maxScrollOffset - scrollOffset)
        }
    }

    fun itemIndexAt(x: Float, y: Float, nearest: Boolean = false, rtl: Boolean = false): Int? {
        val current = layout ?: return null
        val contentX = if (rtl) current.width - x else x
        val contentY = y.coerceIn(0f, (viewportHeight - 1).coerceAtLeast(0).toFloat()) + scrollOffset
        val visible = current.visibleIndices(scrollOffset.toInt(), viewportHeight)
        val hit = visible.firstOrNull { index ->
            val item = current.items[index]
            contentX >= item.x && contentX < item.x + item.width &&
                contentY >= item.y && contentY < item.bottom
        }
        if (hit != null || !nearest) return hit
        return visible.minByOrNull { index ->
            val item = current.items[index]
            val dx = maxOf(item.x - contentX, 0f, contentX - item.x - item.width)
            val dy = maxOf(item.y - contentY, 0f, contentY - item.bottom)
            dx * dx + dy * dy
        }
    }

    fun updateLayout(
        next: MasonryGridLayout,
        nextKeys: List<String>,
        height: Int,
        contentBottomPadding: Int = 0,
        contentHeaderHeight: Int = 0,
    ) {
        // Preserve the current media while browsing; stay at the top when new files arrive there.
        Snapshot.withoutReadObservation {
            if (layout !== next || keys !== nextKeys) {
                val anchor = restoredAnchor ?: if (scrollOffset == 0f) null else anchor()
                layout = next
                keys = nextKeys
                if (next.items.isNotEmpty()) {
                    if (anchor != null) {
                        val index = nextKeys.indexOf(anchor.key).takeIf { it >= 0 }
                            ?: anchor.index.coerceIn(next.items.indices)
                        val item = next.items[index]
                        scrollOffset = item.y - next.topPadding + anchor.offset * item.width
                    }
                    restoredAnchor = null
                } else {
                    restoredAnchor = anchor
                }
            }
            viewportHeight = height
            bottomPadding = contentBottomPadding
            headerHeight = contentHeaderHeight
            scrollOffset = scrollOffset.coerceIn(0f, maxScrollOffset.toFloat())
        }
    }

    private fun anchor(): Anchor? {
        val currentLayout = layout ?: return restoredAnchor
        val index = currentLayout.visibleIndices(scrollOffset.roundToInt(), viewportHeight).firstOrNull()
            ?: return restoredAnchor
        val item = currentLayout.items[index]
        return Anchor(keys.getOrNull(index), index, (scrollOffset - item.y + currentLayout.topPadding) / item.width)
    }

    private data class Anchor(val key: String?, val index: Int, val offset: Float)

    companion object {
        val Saver = listSaver<MasonryGridState, Any>(
            save = { state ->
                val anchor = state.anchor()
                listOf(anchor?.key.orEmpty(), anchor?.index ?: 0, anchor?.offset ?: 0f)
            },
            restore = { values ->
                MasonryGridState().apply {
                    restoredAnchor = Anchor((values[0] as String).ifEmpty { null }, values[1] as Int, values[2] as Float)
                }
            },
        )
    }
}
