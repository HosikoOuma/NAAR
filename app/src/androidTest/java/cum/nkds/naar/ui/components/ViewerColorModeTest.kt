package cum.nkds.naar.ui.components

import android.content.pm.ActivityInfo
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import cum.nkds.naar.data.ImageDisplayInfo
import cum.nkds.naar.data.MediaDynamicRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class ViewerColorModeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun visibleDestinationEnablesHdrBeforeTheNavigationTransitionFinishes() {
        assumeTrue(Build.VERSION.SDK_INT >= 34)
        lateinit var owner: LifecycleOwner
        compose.runOnUiThread {
            owner = object : LifecycleOwner {
                override val lifecycle = LifecycleRegistry(this).apply { currentState = Lifecycle.State.STARTED }
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                rememberViewerColorMode(ImageDisplayInfo(MediaDynamicRange.UltraHdr, "sRGB"), isActive = true)
            }
        }
        compose.runOnIdle { assertEquals(ActivityInfo.COLOR_MODE_HDR, compose.activity.window.colorMode) }
    }

    @Test fun asynchronouslyLoadedHdrRedrawsTheImageWithoutAnyUserInteraction() {
        assumeTrue(Build.VERSION.SDK_INT >= 34)
        var info by mutableStateOf<ImageDisplayInfo?>(null)
        val drawnModes = CopyOnWriteArrayList<Int>()
        compose.setContent {
            val redraw = rememberViewerColorMode(info, isActive = true)
            Box(Modifier.size(100.dp).drawWithContent {
                redraw.value
                drawnModes += compose.activity.window.colorMode
                drawRect(Color.Gray)
                drawContent()
            })
        }
        compose.runOnIdle { assertTrue(drawnModes.isNotEmpty()) }
        compose.runOnIdle {
            drawnModes.clear()
            // Simulate the first photo finishing decoding after the initial frame.
            info = ImageDisplayInfo(MediaDynamicRange.UltraHdr, "sRGB")
        }
        compose.waitUntil(timeoutMillis = 5_000) { ActivityInfo.COLOR_MODE_HDR in drawnModes }
        compose.runOnIdle {
            assertEquals(ActivityInfo.COLOR_MODE_HDR, compose.activity.window.colorMode)
            assertTrue("The existing image layer must redraw after HDR is enabled", drawnModes.isNotEmpty())
        }
    }

    @Test fun hdrIsScopedToTheCurrentImageAndRestoresThePreviousWindowMode() {
        assumeTrue(Build.VERSION.SDK_INT >= 34)
        var range by mutableStateOf(MediaDynamicRange.UltraHdr)
        var active by mutableStateOf(true)
        var originalMode = ActivityInfo.COLOR_MODE_DEFAULT
        compose.activityRule.scenario.onActivity { originalMode = it.window.colorMode }
        compose.setContent { rememberViewerColorMode(ImageDisplayInfo(range, "sRGB"), active) }
        compose.runOnIdle { assertEquals(ActivityInfo.COLOR_MODE_HDR, compose.activity.window.colorMode) }
        compose.runOnIdle { range = MediaDynamicRange.Sdr }
        compose.runOnIdle { assertEquals(originalMode, compose.activity.window.colorMode) }
        compose.runOnIdle { range = MediaDynamicRange.UltraHdr }
        compose.runOnIdle { assertEquals(ActivityInfo.COLOR_MODE_HDR, compose.activity.window.colorMode) }
        compose.runOnIdle { active = false }
        compose.runOnIdle { assertEquals(originalMode, compose.activity.window.colorMode) }
    }
}
