package cum.nkds.naar.ui.glass

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import cum.nkds.naar.ui.glass.utils.DampedDragAnimation
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LiquidRegressionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun plainTextRemainsReadableWhenTheThemeChanges() {
        var dark by mutableStateOf(true)
        compose.setContent {
            NaarTheme(darkTheme = dark) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                    Text("Readable text")
                }
            }
        }
        fun assertInk(lightInk: Boolean) {
            val pixels = compose.onNodeWithText("Readable text").captureToImage().toPixelMap()
            var contrastingPixels = 0
            for (y in 0 until pixels.height) for (x in 0 until pixels.width) {
                val luminance = pixels[x, y].luminance()
                if (if (lightInk) luminance > 0.6f else luminance < 0.1f) contrastingPixels++
            }
            assertTrue("Text must have visible ink on the theme surface", contrastingPixels > 30)
        }
        assertInk(lightInk = true)
        compose.runOnIdle { dark = false }
        assertInk(lightInk = false)
    }

    @Test
    fun dragKeepsTheGlassPressedAfterTheTapDetectorCancels() {
        lateinit var animation: DampedDragAnimation
        compose.setContent {
            val scope = rememberCoroutineScope()
            animation = remember(scope) {
                DampedDragAnimation(scope, 0.5f, 0f..1f, 0.001f, onDrag = { _, _ -> })
            }
            Box(
                Modifier.fillMaxSize().then(animation.modifier).pointerInput(animation) {
                    detectTapGestures(onPress = {
                        animation.press()
                        try { tryAwaitRelease() } finally { animation.release() }
                    })
                },
            )
        }
        compose.onRoot().performTouchInput {
            down(center)
            moveTo(center + Offset(width * 0.2f, 0f), 200)
        }
        compose.mainClock.advanceTimeBy(600)
        compose.runOnIdle {
            assertTrue("The glass must stay expanded for the entire drag", animation.pressProgress > 0.9f)
            assertTrue(animation.scaleX > 1.4f)
        }
        compose.onRoot().performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1_000)
        compose.runOnIdle { assertTrue(animation.pressProgress < 0.01f) }
    }

    @Test
    fun glassButtonTextHasContrastOverAnOppositeColoredBackdrop() {
        var dark by mutableStateOf(true)
        compose.setContent {
            NaarTheme(darkTheme = dark) {
                val background = if (dark) Color.White else Color.Black
                val backdrop = rememberCanvasBackdrop { drawRect(background) }
                CompositionLocalProvider(LocalLiquidBackdrop provides backdrop) {
                    LiquidTextButton(onClick = {}) { Text("Glass label") }
                }
            }
        }
        repeat(2) {
            val pixels = compose.onNodeWithText("Glass label").captureToImage().toPixelMap()
            var darkest = 1f
            var lightest = 0f
            for (y in 0 until pixels.height) for (x in 0 until pixels.width) {
                val luminance = pixels[x, y].luminance()
                darkest = minOf(darkest, luminance)
                lightest = maxOf(lightest, luminance)
            }
            val contrast = (lightest + 0.05f) / (darkest + 0.05f)
            assertTrue("Glass text must remain readable against the captured scene: $contrast", contrast >= 4.5f)
            compose.runOnIdle { dark = !dark }
        }
    }
}
