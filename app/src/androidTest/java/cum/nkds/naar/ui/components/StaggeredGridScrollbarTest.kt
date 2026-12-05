package cum.nkds.naar.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class StaggeredGridScrollbarTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var grid: LazyStaggeredGridState
    private var openedItems = 0

    private fun showGrid(count: Int = 301) {
        compose.setContent {
            NaarTheme {
                grid = rememberLazyStaggeredGridState()
                Box(Modifier.fillMaxSize()) {
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Fixed(2),
                        state = grid,
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalItemSpacing = 8.dp,
                        modifier = Modifier.fillMaxSize().testTag("grid"),
                    ) {
                        items(count) { index ->
                            val height = when (index % 5) {
                                0 -> 80.dp
                                1 -> 240.dp
                                2 -> 140.dp
                                3 -> 180.dp
                                else -> 100.dp
                            }
                            Box(Modifier.fillMaxWidth().height(height).clickable { openedItems++ })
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

    private fun assertEndVisible() {
        val layout = grid.layoutInfo
        val lastItem = layout.visibleItemsInfo.last()
        assertEquals(layout.totalItemsCount - 1, lastItem.index)
        assertTrue("The last item should be fully visible", lastItem.offset.y >= 0)
        // Staggered grids can retain canScrollForward after a jump; verify the actual bounds.
        val contentBottom = layout.visibleItemsInfo.maxOf { it.offset.y + it.size.height }
        assertTrue("No trailing item should be clipped", contentBottom <= layout.viewportSize.height)
    }

    @Test
    fun thumbDragsToBothEndsWithUnequalItemHeights() {
        showGrid()
        revealScrollbar()
        compose.onNodeWithContentDescription("Scroll gallery").performTouchInput {
            swipe(Offset(centerX, 1f), Offset(centerX, height - 1f), durationMillis = 500)
        }
        compose.runOnIdle {
            assertEndVisible()
            assertEquals(0, openedItems)
        }
        compose.onNodeWithContentDescription("Scroll gallery").performTouchInput {
            swipe(Offset(centerX, height - 1f), Offset(centerX, 1f), durationMillis = 500)
        }
        compose.runOnIdle {
            assertEquals(0, grid.firstVisibleItemIndex)
            assertEquals(0, grid.firstVisibleItemScrollOffset)
            assertFalse(grid.canScrollBackward)
            assertEquals(0, openedItems)
        }
    }

    @Test
    fun accessibilityProgressReachesBothEndsWithUnequalItemHeights() {
        showGrid()
        revealScrollbar()
        compose.onNodeWithContentDescription("Scroll gallery").performSemanticsAction(SemanticsActions.SetProgress) {
            assertTrue(it(1f))
        }
        compose.runOnIdle {
            assertEndVisible()
        }
        compose.onNodeWithContentDescription("Scroll gallery").performSemanticsAction(SemanticsActions.SetProgress) {
            assertTrue(it(0f))
        }
        compose.runOnIdle {
            assertEquals(0, grid.firstVisibleItemIndex)
            assertEquals(0, grid.firstVisibleItemScrollOffset)
            assertFalse(grid.canScrollBackward)
            assertEquals(0, openedItems)
        }
    }

    @Test
    fun tappingTrackJumpsInsideTheMosaicWithoutOpeningItems() {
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
    fun scrollbarIsAbsentWhenEverythingFits() {
        showGrid(count = 2)
        compose.onNodeWithContentDescription("Scroll gallery").assertDoesNotExist()
    }
}
