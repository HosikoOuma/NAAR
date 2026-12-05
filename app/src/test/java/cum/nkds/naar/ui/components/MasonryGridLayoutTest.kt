package cum.nkds.naar.ui.components

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MasonryGridLayoutTest {
    @Test
    fun tallItemsRemainVisibleAfterShorterNeighboursLeaveTheViewport() {
        val layout = MasonryGridLayout(listOf(0.5f, 2f, 2f, 2f, 2f), 224, 2, 12, 8)

        assertEquals(listOf(0, 3), layout.visibleIndices(scrollOffset = 130, viewportHeight = 20))
    }

    @Test
    fun arbitraryViewportJumpsFindAllIntersectingItemsInALargeLibrary() {
        val random = Random(42)
        val ratios = List(4_096) { 0.5f + random.nextFloat() * 1.5f }
        for (columns in 2..4) {
            val layout = MasonryGridLayout(ratios, 1081, columns, 12, 8)
            val offsets = listOf(0, layout.contentHeight - 1200, layout.contentHeight) +
                List(50) { random.nextInt(layout.contentHeight) }
            for (offset in offsets.shuffled(random)) {
                val expected = layout.items.indices.filter { index ->
                    val item = layout.items[index]
                    item.bottom > offset && item.y < offset + 1200
                }
                assertEquals("Viewport at $offset with $columns columns", expected, layout.visibleIndices(offset, 1200))
            }
        }
    }

    @Test
    fun unevenColumnWidthsKeepAllItemsWithinPaddingAndSeparateTheirBounds() {
        for (columns in 2..4) {
            val layout = MasonryGridLayout(List(200) { listOf(0.1f, 0.5f, 1f, 2f, 10f)[it % 5] }, 1081, columns, 12, 8)
            layout.items.forEach { item ->
                assertTrue(item.x >= 12)
                assertTrue(item.x + item.width <= 1081 - 12)
                assertTrue(item.height in (item.width / 2)..(item.width * 2))
                assertTrue(item.bottom <= layout.contentHeight - 12)
            }
            layout.items.groupBy { it.x }.values.forEach { column ->
                column.zipWithNext().forEach { (before, after) ->
                    assertEquals(before.bottom + 8, after.y)
                }
            }
            assertEquals(1081 - 12, layout.items.maxOf { it.x + it.width })
            assertEquals(layout.items.maxOf { it.bottom } + 12, layout.contentHeight)
        }
    }
}
