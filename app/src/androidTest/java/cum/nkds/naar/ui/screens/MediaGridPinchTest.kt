package cum.nkds.naar.ui.screens

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.GalleryPreferences
import cum.nkds.naar.data.MediaType
import cum.nkds.naar.ui.theme.NaarTheme
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class MediaGridPinchTest {
    @get:Rule val compose = createComposeRule()
    private val openedItems = mutableListOf<Int>()
    private val thumbnails = hasContentDescription("pinch-item-", substring = true) and hasClickAction()
    private val preferenceName = "grid-pinch-test-${UUID.randomUUID()}"
    private lateinit var storedPreferences: SharedPreferences
    private var preferences by mutableStateOf<GalleryPreferences?>(null)
    private var gridVisible by mutableStateOf(true)
    private val hapticEvents = mutableListOf<HapticFeedbackType>()
    private val haptics = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            hapticEvents += hapticFeedbackType
        }
    }

    @Before
    fun createPreferences() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        storedPreferences = context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
        preferences = GalleryPreferences(storedPreferences)
    }

    @After
    fun deletePreferences() {
        InstrumentationRegistry.getInstrumentation().targetContext.deleteSharedPreferences(preferenceName)
    }

    private fun showGrid(restoration: StateRestorationTester? = null) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = context.cacheDir.resolve("grid-pinch-test.png")
        val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        try {
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
        val media = List(180) { index ->
            GalleryMedia(
                id = index.toLong(),
                uri = Uri.fromFile(file).buildUpon().fragment(index.toString()).build(),
                displayName = "pinch-item-$index.png",
                dateTaken = 1_700_000_000_000L - index,
                width = 600,
                height = when (index % 4) {
                    0 -> 900
                    1 -> 400
                    2 -> 600
                    else -> 1_200
                },
                albumName = "Tests",
                albumId = "tests",
                type = MediaType.Image,
                mimeType = "image/png",
            )
        }
        val content: @Composable () -> Unit = {
            NaarTheme {
                CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                    if (gridVisible) {
                        MediaGrid(
                            media,
                            Modifier.testTag("media-grid"),
                            preferences = checkNotNull(preferences),
                            onMediaClick = { openedItems += it },
                        )
                    }
                }
            }
        }
        if (restoration != null) restoration.setContent(content) else compose.setContent(content)
    }

    private fun assertColumns(expected: Int) {
        val positions = compose.onAllNodes(thumbnails).fetchSemanticsNodes()
            .filter { it.boundsInRoot.height > 0f }
            .map { it.boundsInRoot.left.toInt() }.distinct()
        assertEquals("Visible thumbnails should occupy $expected columns", expected, positions.size)
    }

    private fun thumbnailPositions(): Map<String, Offset> = compose.onAllNodes(thumbnails).fetchSemanticsNodes()
        .associate { it.config[SemanticsProperties.ContentDescription].first() to it.positionInRoot }

    private fun assertSameColumns(before: Map<String, Offset>) {
        val after = thumbnailPositions()
        val common = before.keys.intersect(after.keys)
        assertTrue("The same part of the library should be visible", common.size >= 3)
        common.forEach { name ->
            assertEquals("$name should stay in its column", before.getValue(name).x, after.getValue(name).x, 1f)
        }
    }

    @Test
    fun mediaKeepTheirColumnsAfterScrollingAwayAndBack() {
        showGrid()
        compose.onNodeWithTag("media-grid").resize(inward = true)
        val scrollable = compose.onNode(hasScrollAction())
        scrollable.performScrollToIndex(40)
        val positions = thumbnailPositions()

        scrollable.performScrollToIndex(170)
        scrollable.performScrollToIndex(40)
        assertSameColumns(positions)
        scrollable.performScrollToIndex(0)
        scrollable.performScrollToIndex(40)
        assertSameColumns(positions)
    }

    @Test
    fun mediaKeepTheirColumnsWhenScrollingBackAfterJumpingIntoUnvisitedMedia() {
        showGrid()
        val scrollable = compose.onNode(hasScrollAction())
        scrollable.performScrollToIndex(120)
        val positions = thumbnailPositions()

        repeat(12) {
            compose.onNodeWithTag("media-grid").performTouchInput {
                swipeDown(startY = height * 0.25f, endY = height * 0.75f, durationMillis = 400)
            }
        }
        scrollable.performScrollToIndex(120)
        assertSameColumns(positions)
    }

    @Test
    fun mediaKeepTheirColumnsAfterVisitingEarlierUnmeasuredMedia() {
        showGrid()
        compose.onNodeWithTag("media-grid").resize(inward = true, strong = true)
        val scrollable = compose.onNode(hasScrollAction())
        scrollable.performScrollToIndex(140)
        val positions = thumbnailPositions()

        scrollable.performScrollToIndex(0)
        for (index in 20..140 step 20) scrollable.performScrollToIndex(index)
        assertSameColumns(positions)
    }

    @Test
    fun scrollbarReachesBothEndsAndKeepsTheSameMediaInTheirColumns() {
        showGrid()
        val scrollable = compose.onNode(hasScrollAction())
        scrollable.performScrollToIndex(80)
        val positions = thumbnailPositions()
        compose.onNodeWithTag("media-grid").performTouchInput {
            down(Offset(centerX, height * 0.6f))
            moveBy(Offset(0f, -80f), delayMillis = 200)
            advanceEventTime(200)
            up()
        }
        val scrollbar = compose.onNodeWithContentDescription("Scroll gallery")
        scrollbar.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(1f)) }
        compose.onNodeWithContentDescription("pinch-item-179.png").assertIsDisplayed()
        val bottom = compose.onNodeWithTag("media-grid").fetchSemanticsNode().boundsInRoot.bottom
        compose.onAllNodes(thumbnails).fetchSemanticsNodes().forEach { item ->
            assertTrue("Every trailing thumbnail should fit", item.positionInRoot.y + item.size.height <= bottom + 1f)
        }

        scrollbar.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(0f)) }
        compose.onNodeWithContentDescription("pinch-item-0.png").assertIsDisplayed()
        scrollable.performScrollToIndex(80)
        assertSameColumns(positions)
        compose.runOnIdle { assertTrue(openedItems.isEmpty()) }
    }

    @Test
    fun restoringTheScreenKeepsTheSameColumnAssignments() {
        val restoration = StateRestorationTester(compose)
        showGrid(restoration)
        compose.onNodeWithTag("media-grid").resize(inward = true, strong = true)
        compose.onNode(hasScrollAction()).performScrollToIndex(140)
        val positions = thumbnailPositions()

        restoration.emulateSavedInstanceStateRestore()

        assertSameColumns(positions)
    }

    private fun SemanticsNodeInteraction.resize(inward: Boolean, strong: Boolean = false) {
        performTouchInput {
            val startSpan = if (inward) 0.7f else 0.4f
            val endSpan = if (strong) {
                if (inward) 0.3f else 0.85f
            } else {
                if (inward) 0.5f else 0.56f
            }
            pinch(
                start0 = Offset(width * (1 - startSpan) / 2, centerY),
                start1 = Offset(width * (1 + startSpan) / 2, centerY),
                end0 = Offset(width * (1 - endSpan) / 2, centerY),
                end1 = Offset(width * (1 + endSpan) / 2, centerY),
                durationMillis = 500,
            )
        }
    }

    @Test
    fun pinchesSelectTwoThreeAndFourColumnsAndRespectBothLimits() {
        showGrid()
        val grid = compose.onNodeWithTag("media-grid")
        assertColumns(2)
        grid.resize(inward = true)
        assertColumns(3)
        grid.resize(inward = true)
        assertColumns(4)
        grid.resize(inward = true)
        assertColumns(4)
        grid.resize(inward = false)
        assertColumns(3)
        grid.resize(inward = false)
        assertColumns(2)
        grid.resize(inward = false)
        assertColumns(2)
        compose.runOnIdle {
            assertTrue("Resizing must not open media", openedItems.isEmpty())
            assertEquals("Only actual size changes should vibrate", List(4) { HapticFeedbackType.SegmentTick }, hapticEvents)
        }
    }

    @Test
    fun strongPinchCrossesBothStepsInOneGesture() {
        showGrid()
        val grid = compose.onNodeWithTag("media-grid")
        grid.resize(inward = true, strong = true)
        assertColumns(4)
        grid.resize(inward = false, strong = true)
        assertColumns(2)
        compose.runOnIdle {
            assertTrue(openedItems.isEmpty())
            assertEquals("Each step should give one tick", List(4) { HapticFeedbackType.SegmentTick }, hapticEvents)
        }
    }

    @Test
    fun smallPinchesAndTwoFingerTapsDoNotResizeOrOpenMedia() {
        showGrid()
        val grid = compose.onNodeWithTag("media-grid")
        grid.performTouchInput {
            pinch(
                start0 = Offset(width * 0.2f, centerY),
                start1 = Offset(width * 0.8f, centerY),
                end0 = Offset(width * 0.22f, centerY),
                end1 = Offset(width * 0.78f, centerY),
                durationMillis = 400,
            )
        }
        assertColumns(2)
        grid.performTouchInput {
            down(0, Offset(width * 0.25f, height * 0.15f))
            down(1, Offset(width * 0.75f, height * 0.15f))
            up(1)
            up(0)
        }
        assertColumns(2)
        compose.runOnIdle {
            assertTrue("Multi-touch must cancel thumbnail taps", openedItems.isEmpty())
            assertTrue("Gestures without resizing must not vibrate", hapticEvents.isEmpty())
        }
    }

    @Test
    fun resizingKeepsCurrentMediaVisibleAndPreservesScrollingAndTaps() {
        showGrid()
        compose.onNode(hasScrollAction()).performScrollToIndex(60)
        compose.onNodeWithContentDescription("pinch-item-60.png").assertIsDisplayed()
        val grid = compose.onNodeWithTag("media-grid")
        grid.resize(inward = true)
        assertColumns(3)
        compose.onNodeWithContentDescription("pinch-item-60.png").assertIsDisplayed()
        compose.runOnIdle { assertTrue(openedItems.isEmpty()) }

        val beforeScroll = compose.onAllNodes(thumbnails).fetchSemanticsNodes().map { it.id }
        grid.performTouchInput { swipeUp(durationMillis = 400) }
        val afterScroll = compose.onAllNodes(thumbnails).fetchSemanticsNodes()
        assertTrue("Single-finger swipes must still scroll", afterScroll.any { it.id !in beforeScroll })
        assertColumns(3)
        compose.runOnIdle { assertTrue("A swipe must not open media", openedItems.isEmpty()) }

        val item = afterScroll.first { it.boundsInRoot.height > 100f }
        val description = item.config[SemanticsProperties.ContentDescription].first()
        val expectedIndex = description.removePrefix("pinch-item-").removeSuffix(".png").toInt()
        compose.onNodeWithContentDescription(description).performTouchInput { click(center) }
        compose.runOnIdle { assertEquals(listOf(expectedIndex), openedItems) }
    }

    @Test
    fun repeatedSwipesDoNotOpenMediaWhenThumbnailsAreReused() {
        showGrid()
        compose.runOnIdle { checkNotNull(preferences).setGridColumns(3) }
        val scrollable = compose.onNode(hasScrollAction())
        for (index in listOf(60, 110, 20, 90, 40, 130, 0, 70)) {
            scrollable.performScrollToIndex(index)
            compose.onNodeWithTag("media-grid").performTouchInput { swipeUp(durationMillis = 400) }
            compose.runOnIdle { assertTrue("Swiping from $index must not open media", openedItems.isEmpty()) }
        }
    }

    @Test
    fun columnCountAndCurrentMediaSurviveStateRestoration() {
        val restoration = StateRestorationTester(compose)
        showGrid(restoration)
        compose.onNode(hasScrollAction()).performScrollToIndex(60)
        compose.onNodeWithTag("media-grid").resize(inward = true, strong = true)
        assertColumns(4)
        compose.onNodeWithContentDescription("pinch-item-60.png").assertIsDisplayed()

        restoration.emulateSavedInstanceStateRestore()

        assertColumns(4)
        compose.onNodeWithContentDescription("pinch-item-60.png").assertIsDisplayed()
        compose.runOnIdle {
            assertTrue(openedItems.isEmpty())
            assertEquals("Restoring a screen must not vibrate", 2, hapticEvents.size)
        }
    }

    @Test
    fun newScreenReadsTheLastSavedSizeWithoutRestoringCompositionState() {
        showGrid()
        compose.onNodeWithTag("media-grid").resize(inward = true, strong = true)
        assertColumns(4)
        compose.runOnIdle { gridVisible = false }
        compose.onNodeWithTag("media-grid").assertDoesNotExist()

        compose.runOnIdle {
            preferences = GalleryPreferences(storedPreferences)
            assertEquals(4, checkNotNull(preferences).gridColumns.value)
            gridVisible = true
        }

        assertColumns(4)
        compose.runOnIdle {
            assertEquals("Loading the saved size must not vibrate", 2, hapticEvents.size)
            assertTrue(openedItems.isEmpty())
        }
    }
}
