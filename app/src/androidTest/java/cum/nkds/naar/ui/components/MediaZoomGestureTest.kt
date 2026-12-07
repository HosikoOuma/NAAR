package cum.nkds.naar.ui.components

import android.view.LayoutInflater
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.viewinterop.AndroidView
import cum.nkds.naar.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalFoundationApi::class)
class MediaZoomGestureTest {
    @get:Rule val compose = createComposeRule()

    private val zoom = MediaZoomState()
    private lateinit var pager: PagerState
    private var detailRequests = 0

    private fun showViewer(videoSurface: Boolean = false) {
        compose.setContent {
            pager = rememberPagerState { 2 }
            HorizontalPager(
                state = pager,
                userScrollEnabled = !zoom.isZoomed,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                if (page == 0) {
                    ZoomableMedia(
                        state = zoom,
                        aspectRatio = 1f,
                        modifier = Modifier.fillMaxSize().testTag("media"),
                        onSwipeUp = { detailRequests++ },
                    ) { modifier ->
                        if (videoSurface) {
                            AndroidView(
                                factory = { LayoutInflater.from(it).inflate(R.layout.viewer_video, null) },
                                modifier = modifier,
                            )
                        } else {
                            Box(modifier.background(Color.Red))
                        }
                    }
                } else {
                    Box(Modifier.fillMaxSize().background(Color.Blue))
                }
            }
        }
    }

    @Test
    fun pinchZoomWinsOverPagerAndAllowsPanning() {
        showViewer()
        compose.onNodeWithTag("media").performTouchInput {
            pinch(
                start0 = Offset(width * 0.4f, centerY),
                start1 = Offset(width * 0.6f, centerY),
                end0 = Offset(width * 0.2f, centerY),
                end1 = Offset(width * 0.8f, centerY),
                durationMillis = 400,
            )
        }
        compose.runOnIdle {
            assertTrue("Pinch should zoom the media", zoom.isZoomed)
            assertEquals(0, pager.currentPage)
            assertEquals(0, detailRequests)
        }
        compose.onNodeWithTag("media").performTouchInput { swipeLeft() }
        compose.runOnIdle {
            assertEquals("Panning should keep the current media open", 0, pager.currentPage)
            assertTrue("The enlarged media should follow the drag", zoom.transform.x < 0f)
            assertEquals(0, detailRequests)
        }
    }

    @Test
    fun doubleTapResetsZoomAndRestoresPageSwipes() {
        showViewer()
        compose.onNodeWithTag("media").performTouchInput { doubleClick(center) }
        compose.runOnIdle { assertTrue(zoom.isZoomed) }
        compose.onNodeWithTag("media").performTouchInput { doubleClick(center) }
        compose.runOnIdle { assertEquals(MediaTransform(), zoom.transform) }
        compose.onNodeWithTag("media").performTouchInput { swipeLeft() }
        compose.runOnIdle { assertEquals(1, pager.currentPage) }
    }

    @Test
    fun doubleTapAnimatesTowardsTheTappedPointAndBackToFit() {
        showViewer()
        compose.mainClock.autoAdvance = false
        try {
            var focus = Offset.Zero
            var viewportCenter = Offset.Zero
            compose.onNodeWithTag("media").performTouchInput {
                focus = Offset(width * 0.6f, centerY)
                viewportCenter = center
                doubleClick(focus)
            }
            compose.mainClock.advanceTimeBy(80)
            compose.runOnIdle {
                val frame = zoom.transform
                assertTrue("Zoom should pass through intermediate scales", frame.scale > 1f && frame.scale < 3f)
                assertEquals(
                    "The tapped image point should stay under the finger",
                    focus.x,
                    viewportCenter.x + frame.x + (focus.x - viewportCenter.x) * frame.scale,
                    0.5f,
                )
                assertEquals(0, pager.currentPage)
            }
            compose.mainClock.advanceTimeBy(2_000)
            compose.runOnIdle { assertEquals(3f, zoom.transform.scale, 0f) }

            compose.onNodeWithTag("media").performTouchInput { doubleClick(center) }
            compose.mainClock.advanceTimeBy(80)
            compose.runOnIdle {
                assertTrue("Zooming out should also animate", zoom.transform.scale > 1f && zoom.transform.scale < 3f)
                assertEquals(0, pager.currentPage)
            }
            compose.mainClock.advanceTimeBy(2_000)
            compose.runOnIdle {
                assertEquals(MediaTransform(), zoom.transform)
                assertFalse(zoom.isZoomed)
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun panningInterruptsTheZoomAnimationAtItsVisibleScale() {
        showViewer()
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithTag("media").performTouchInput { doubleClick(center) }
            compose.mainClock.advanceTimeBy(80)
            var visibleScale = 1f
            compose.runOnIdle {
                visibleScale = zoom.transform.scale
                assertTrue(visibleScale > 1f && visibleScale < 3f)
            }
            compose.onNodeWithTag("media").performTouchInput { swipeLeft() }
            var panned = MediaTransform()
            compose.runOnIdle {
                panned = zoom.transform
                assertEquals(visibleScale, panned.scale, 0.001f)
                assertTrue("Panning should immediately move the enlarged media", panned.x < 0f)
                assertEquals(0, pager.currentPage)
            }
            compose.mainClock.advanceTimeBy(2_000)
            compose.runOnIdle { assertEquals("The old animation must not overwrite the drag", panned, zoom.transform) }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun resettingDuringAnAnimationKeepsTheMediaAtFit() {
        showViewer()
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithTag("media").performTouchInput { doubleClick(center) }
            compose.mainClock.advanceTimeBy(80)
            compose.runOnIdle {
                assertTrue(zoom.isZoomed)
                zoom.reset()
            }
            compose.mainClock.advanceTimeBy(2_000)
            compose.runOnIdle {
                assertEquals(MediaTransform(), zoom.transform)
                assertFalse(zoom.isZoomed)
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun videoSurfaceAlsoReceivesDoubleTapZoom() {
        showViewer(videoSurface = true)
        compose.onNodeWithTag("media").performTouchInput { doubleClick(center) }
        compose.runOnIdle {
            assertTrue("Zoom gestures should reach the video surface", zoom.isZoomed)
            assertEquals(0, pager.currentPage)
        }
    }

    @Test
    fun upwardSwipeOpensDetailsAfterReleaseWithoutChangingPages() {
        showViewer()
        compose.onNodeWithTag("media").performTouchInput {
            down(Offset(centerX, height * 0.7f))
            moveTo(Offset(centerX, height * 0.3f), 400)
        }
        compose.runOnIdle { assertEquals(0, detailRequests) }
        compose.onNodeWithTag("media").performTouchInput { up() }
        compose.runOnIdle {
            assertEquals(1, detailRequests)
            assertEquals(0, pager.currentPage)
            assertFalse(zoom.isZoomed)
        }
    }

    @Test
    fun shortCancelledDownwardAndHorizontalDragsDoNotOpenDetails() {
        showViewer()
        compose.onNodeWithTag("media").performTouchInput {
            swipe(center, center - Offset(0f, height * 0.02f), 300)
        }
        compose.onNodeWithTag("media").performTouchInput {
            down(Offset(centerX, height * 0.7f))
            moveTo(Offset(centerX, height * 0.3f), 400)
            cancel()
        }
        compose.onNodeWithTag("media").performTouchInput {
            swipeDown(startY = height * 0.3f, endY = height * 0.7f)
        }
        compose.onNodeWithTag("media").performTouchInput { swipeLeft() }
        compose.runOnIdle {
            assertEquals(0, detailRequests)
            assertEquals(1, pager.currentPage)
        }
    }

    @Test
    fun videoSurfaceReceivesTheUpwardInformationGesture() {
        showViewer(videoSurface = true)
        compose.onNodeWithTag("media").performTouchInput {
            swipeUp(startY = height * 0.7f, endY = height * 0.3f)
        }
        compose.runOnIdle {
            assertEquals(1, detailRequests)
            assertEquals(0, pager.currentPage)
        }
    }
}
