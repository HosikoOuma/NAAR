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
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.viewinterop.AndroidView
import cum.nkds.naar.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalFoundationApi::class)
class MediaZoomGestureTest {
    @get:Rule val compose = createComposeRule()

    private val zoom = MediaZoomState()
    private lateinit var pager: PagerState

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
        }
        compose.onNodeWithTag("media").performTouchInput { swipeLeft() }
        compose.runOnIdle {
            assertEquals("Panning should keep the current media open", 0, pager.currentPage)
            assertTrue("The enlarged media should follow the drag", zoom.transform.x < 0f)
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
    fun videoTextureAlsoReceivesDoubleTapZoom() {
        showViewer(videoSurface = true)
        compose.onNodeWithTag("media").performTouchInput { doubleClick(center) }
        compose.runOnIdle {
            assertTrue("Zoom gestures should reach the video surface", zoom.isZoomed)
            assertEquals(0, pager.currentPage)
        }
    }
}
