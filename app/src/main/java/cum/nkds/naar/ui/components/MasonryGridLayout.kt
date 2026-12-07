package cum.nkds.naar.ui.components

import kotlin.math.roundToInt

internal data class MasonryGridItem(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
) {
    val bottom: Int get() = y + height
}

/** Uses catalogue dimensions to assign every item a position independent of scroll history. */
internal class MasonryGridLayout(
    aspectRatios: List<Float>,
    val width: Int,
    columns: Int,
    val padding: Int,
    val spacing: Int,
    val topPadding: Int = padding,
) {
    val items: List<MasonryGridItem>
    val contentHeight: Int
    private val maxItemHeight: Int

    init {
        val availableWidth = (width - padding * 2 - spacing * (columns - 1)).coerceAtLeast(columns)
        val widths = IntArray(columns) { availableWidth / columns + if (it < availableWidth % columns) 1 else 0 }
        val lefts = IntArray(columns) { padding }
        for (column in 1 until columns) lefts[column] = lefts[column - 1] + widths[column - 1] + spacing
        val bottoms = IntArray(columns) { topPadding }
        items = aspectRatios.map { ratio ->
            var column = 0
            for (candidate in 1 until columns) {
                if (bottoms[candidate] < bottoms[column]) column = candidate
            }
            val height = (widths[column] / ratio.coerceIn(0.5f, 2f)).roundToInt().coerceAtLeast(1)
            MasonryGridItem(lefts[column], bottoms[column], widths[column], height).also {
                bottoms[column] = it.bottom + spacing
            }
        }
        contentHeight = if (items.isEmpty()) topPadding + padding else bottoms.max() - spacing + padding
        maxItemHeight = items.maxOfOrNull { it.height } ?: 0
    }

    fun visibleIndices(scrollOffset: Int, viewportHeight: Int): List<Int> {
        // Tops are ordered, but bottoms are not: a tall item can overlap several later items.
        var low = 0
        var high = items.size
        val earliestTop = scrollOffset - maxItemHeight
        while (low < high) {
            val middle = (low + high) ushr 1
            if (items[middle].y < earliestTop) low = middle + 1 else high = middle
        }
        return buildList {
            var index = low
            val end = scrollOffset + viewportHeight
            while (index < items.size && items[index].y < end) {
                if (items[index].bottom > scrollOffset) add(index)
                index++
            }
        }
    }
}
