package cum.nkds.naar.ui.components

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class MasonryGridStateTest {
    private val keys = List(200) { "media-$it" }
    private val ratios = List(200) { listOf(0.5f, 1.5f, 1f, 2f)[it % 4] }
    private fun layout(columns: Int = 2) = MasonryGridLayout(ratios, 1081, columns, 12, 8)

    @Test
    fun resizingPreservesTheVisibleMediaAndItsRelativeOffset() = runTest {
        val before = layout()
        val state = MasonryGridState()
        state.updateLayout(before, keys, 1200)
        state.scrollToItem(80)
        state.dispatchRawDelta(75f)
        val index = before.visibleIndices(state.scrollOffset.toInt(), 1200).first()
        val anchor = before.items[index]
        val offset = (state.scrollOffset - anchor.y + before.padding) / anchor.width

        val after = layout(columns = 4)
        state.updateLayout(after, keys, 1200)

        assertTrue(index in after.visibleIndices(state.scrollOffset.toInt(), 1200))
        val resized = after.items[index]
        assertEquals(offset, (state.scrollOffset - resized.y + after.padding) / resized.width, 0.001f)
    }

    @Test
    fun prependingMediaPreservesTheAnchorByKey() = runTest {
        val before = layout()
        val state = MasonryGridState()
        state.updateLayout(before, keys, 1200)
        state.scrollToItem(80)
        val index = before.visibleIndices(state.scrollOffset.toInt(), 1200).first()
        val anchor = before.items[index]
        val offset = (state.scrollOffset - anchor.y + before.padding) / anchor.width

        val after = MasonryGridLayout(listOf(1f, 0.5f) + ratios, 1081, 2, 12, 8)
        state.updateLayout(after, listOf("new-1", "new-2") + keys, 1200)

        val updated = after.items[index + 2]
        assertEquals(offset, (state.scrollOffset - updated.y + after.padding) / updated.width, 0.001f)
    }

    @Test
    fun prependingNewMediaAtTheTopShowsItImmediately() {
        val state = MasonryGridState()
        state.updateLayout(layout(), keys, 1200)

        val updated = MasonryGridLayout(listOf(1f, 0.5f) + ratios, 1081, 2, 12, 8)
        state.updateLayout(updated, listOf("new-1", "new-2") + keys, 1200)

        assertEquals(0f, state.scrollOffset)
        assertEquals(0, state.firstVisibleItemIndex)
    }

    @Test
    fun scrollingAndScrollbarClampToTheExactContentBounds() = runTest {
        val state = MasonryGridState()
        state.updateLayout(layout(), keys, 1200)

        state.scrollToFraction(1f)
        assertEquals(state.maxScrollOffset.toFloat(), state.scrollOffset)
        assertFalse(state.canScrollForward)
        assertEquals(0f, state.dispatchRawDelta(500f))

        state.scrollToFraction(0f)
        assertEquals(0f, state.scrollOffset)
        assertFalse(state.canScrollBackward)
        assertEquals(0f, state.dispatchRawDelta(-500f))
        assertTrue(state.canScrollForward)
    }

    @Test
    fun floatingNavigationPaddingKeepsTheLastMediaAboveTheBar() = runTest {
        val layout = layout()
        val state = MasonryGridState()
        val bottomInset = 280
        state.updateLayout(layout, keys, 1200, contentBottomPadding = bottomInset)

        state.scrollToFraction(1f)

        val lastBottom = layout.items.maxOf { it.bottom } - state.scrollOffset
        assertTrue(lastBottom <= 1200 - bottomInset)
        assertEquals(layout.contentHeight + bottomInset, state.scrollIndicatorState.contentSize)
        assertFalse(state.canScrollForward)

        state.updateLayout(layout, keys, 1200, contentBottomPadding = 0)
        assertEquals((layout.contentHeight - 1200).toFloat(), state.scrollOffset)
    }

    @Test
    fun firstVisibleItemIndexTracksTheGridScrollPosition() = runTest {
        val layout = layout()
        val state = MasonryGridState()
        state.updateLayout(layout, keys, 1200)

        assertEquals(layout.visibleIndices(0, 1200).first(), state.firstVisibleItemIndex)

        state.scrollToItem(80)

        assertEquals(
            layout.visibleIndices(state.scrollOffset.toInt(), 1200).first(),
            state.firstVisibleItemIndex,
        )
    }

    @Test
    fun selectionHitTestingUsesActualMasonryBoundsAndScrollOffset() = runTest {
        val layout = layout(columns = 3)
        val state = MasonryGridState()
        state.updateLayout(layout, keys, 1200)
        state.scrollToItem(70)
        val visible = layout.visibleIndices(state.scrollOffset.toInt(), 1200)
        visible.forEach { index ->
            val item = layout.items[index]
            val top = maxOf(item.y.toFloat(), state.scrollOffset)
            val bottom = minOf(item.bottom.toFloat(), state.scrollOffset + 1200)
            val x = item.x + item.width / 2f
            val y = (top + bottom) / 2 - state.scrollOffset
            assertEquals(index, state.itemIndexAt(x, y))
            assertEquals(index, state.itemIndexAt(layout.width - x, y, rtl = true))
        }
        assertNull(state.itemIndexAt(0f, 100f))
        assertTrue(state.itemIndexAt(0f, 100f, nearest = true) in visible)
    }
}
