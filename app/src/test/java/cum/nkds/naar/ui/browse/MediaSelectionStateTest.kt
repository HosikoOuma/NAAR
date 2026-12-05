package cum.nkds.naar.ui.browse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MediaSelectionStateTest {
    private val keys = List(20) { "media-$it" }

    @Test
    fun togglingTheLastItemExitsSelection() {
        val state = MediaSelectionState()
        state.toggle(keys[2])
        assertEquals(setOf(keys[2]), state.selectedKeys)
        state.toggle(keys[2])
        assertFalse(state.isActive)
    }

    @Test
    fun draggingDownSelectsEveryInterveningItemAndReversingRestoresEarlierChoices() {
        val initial = setOf(keys[0], keys[5], keys[15])
        val state = MediaSelectionState(initial)
        val range = state.startRange(keys, 3)
        range.update(10)
        assertEquals(initial + keys.subList(3, 11), state.selectedKeys)
        range.update(4)
        assertEquals(initial + keys.subList(3, 5), state.selectedKeys)
        range.update(1)
        assertEquals(initial + keys.subList(1, 4), state.selectedKeys)
    }

    @Test
    fun draggingUpSelectsAnInclusiveRange() {
        val state = MediaSelectionState()
        val range = state.startRange(keys, 12)
        range.update(4)
        assertEquals(keys.subList(4, 13).toSet(), state.selectedKeys)
        assertEquals((12 downTo 4).map { keys[it] }, state.selectedKeys.toList())
    }

    @Test
    fun startingOnASelectedItemDeselectsTheRangeAndReversingRestoresIt() {
        val initial = keys.subList(2, 15).toSet()
        val state = MediaSelectionState(initial)
        val range = state.startRange(keys, 4)
        range.update(10)
        assertEquals(initial - keys.subList(4, 11).toSet(), state.selectedKeys)
        range.update(6)
        assertEquals(initial - keys.subList(4, 7).toSet(), state.selectedKeys)
    }

    @Test
    fun catalogueUpdatesDropOnlyUnavailableSelections() {
        val state = MediaSelectionState(keys.subList(2, 8).toSet())
        state.retain(keys.subList(5, 15).toSet())
        assertEquals(keys.subList(5, 8).toSet(), state.selectedKeys)
        state.clear()
        assertFalse(state.isActive)
    }

    @Test
    fun individualSelectionsKeepTheirOrderAndReselectingAppendsTheItem() {
        val state = MediaSelectionState()
        listOf(8, 2, 6).forEach { state.toggle(keys[it]) }
        assertEquals(listOf(8, 2, 6).map { keys[it] }, state.selectedKeys.toList())
        state.toggle(keys[2])
        state.toggle(keys[2])
        assertEquals(listOf(8, 6, 2).map { keys[it] }, state.selectedKeys.toList())
        state.retain(setOf(keys[2], keys[8]))
        assertEquals(listOf(keys[8], keys[2]), state.selectedKeys.toList())
    }

    @Test
    fun draggingUpKeepsEarlierSelectionsFirstAndPreservesTheAnchorWhenReversing() {
        val state = MediaSelectionState(linkedSetOf(keys[15], keys[2]))
        val range = state.startRange(keys, 8)
        range.update(3)
        assertEquals(listOf(15, 2, 8, 7, 6, 5, 4, 3).map { keys[it] }, state.selectedKeys.toList())
        range.update(6)
        assertEquals(listOf(15, 2, 8, 7, 6).map { keys[it] }, state.selectedKeys.toList())
        range.update(10)
        assertEquals(listOf(15, 2, 8, 9, 10).map { keys[it] }, state.selectedKeys.toList())
    }
}
