package cum.nkds.naar.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class GridScrollbarTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var grid: LazyGridState
    private var openedItems = 0

    private fun showGrid(count: Int = 301) {
        compose.setContent {
            NaarTheme {
                grid = rememberLazyGridState()
                Box(Modifier.fillMaxSize()) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        state = grid,
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxSize().testTag("grid"),
                    ) {
                        items(count) { index ->
                            Box(
                                Modifier.fillMaxWidth().height(120.dp)
                                    .testTag("item-$index").clickable { openedItems++ },
                            )
                        }
                    }
                    GridScrollbar(grid)
                }
            }
        }
    }

    private fun revealScrollbar() {
        compose.onNodeWithTag("grid").performTouchInput {
            down(Offset(centerX, height * 0.6f))
            moveBy(Offset(0f, -80f), delayMillis = 200)
            advanceEventTime(200)
            up()
        }
        compose.onNodeWithContentDescription("Scroll gallery").assertExists()
    }

    @Test
    fun thumbDragsToBothEndsWithoutOpeningItems() {
        showGrid()
        revealScrollbar()
        compose.onNodeWithContentDescription("Scroll gallery").performTouchInput {
            swipe(Offset(centerX, 1f), Offset(centerX, height - 1f), durationMillis = 500)
        }
        compose.runOnIdle {
            assertFalse("The thumb should reach the last row", grid.canScrollForward)
            assertTrue(grid.layoutInfo.visibleItemsInfo.any { it.index == 300 })
            assertEquals(0, openedItems)
        }
        compose.onNodeWithContentDescription("Scroll gallery").performTouchInput {
            swipe(Offset(centerX, height - 1f), Offset(centerX, 1f), durationMillis = 500)
        }
        compose.runOnIdle {
            assertEquals(0, grid.firstVisibleItemIndex)
            assertEquals(0, grid.firstVisibleItemScrollOffset)
            assertEquals(0, openedItems)
        }
    }

    @Test
    fun tappingTrackJumpsToThatPartOfTheGrid() {
        showGrid()
        revealScrollbar()
        compose.onNodeWithContentDescription("Scroll gallery").performTouchInput {
            click(Offset(centerX, height * 0.75f))
        }
        compose.runOnIdle {
            assertTrue(grid.firstVisibleItemIndex > 150)
            assertTrue(grid.canScrollForward)
            assertEquals(0, openedItems)
        }
    }

    @Test
    fun scrollbarAutoHidesWithoutResizingItemsOrBlockingEdgeTaps() {
        showGrid()
        compose.onNodeWithContentDescription("Scroll gallery").assertDoesNotExist()
        val itemWidth = compose.onNodeWithTag("item-2").fetchSemanticsNode().size.width

        revealScrollbar()
        assertEquals(itemWidth, compose.onNodeWithTag("item-2").fetchSemanticsNode().size.width)
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithContentDescription("Scroll gallery").assertDoesNotExist()
        assertEquals(itemWidth, compose.onNodeWithTag("item-2").fetchSemanticsNode().size.width)

        compose.onNodeWithTag("item-2").performTouchInput {
            click(Offset(width - 1f, centerY))
        }
        compose.runOnIdle { assertEquals("The hidden scrollbar must not intercept item taps", 1, openedItems) }
    }

    @Test
    fun holdingThumbKeepsScrollbarVisibleUntilRelease() {
        showGrid()
        revealScrollbar()
        compose.onNodeWithContentDescription("Scroll gallery").performTouchInput {
            down(Offset(centerX, 24f))
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithContentDescription("Scroll gallery").assertExists()
        compose.onNodeWithContentDescription("Scroll gallery").performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithContentDescription("Scroll gallery").assertDoesNotExist()
    }

    @Test
    fun scrollbarIsAbsentWhenEverythingFits() {
        showGrid(count = 3)
        compose.onNodeWithContentDescription("Scroll gallery").assertDoesNotExist()
    }
}
