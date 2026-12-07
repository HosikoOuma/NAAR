package cum.nkds.naar.ui.onboarding

import android.graphics.Bitmap
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.R
import cum.nkds.naar.data.MediaAccess
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WelcomeScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun text(resource: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(resource)

    @Test
    fun monogramHoldsForOneSecondThenDocksAndRevealsPermissionCard() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            NaarTheme {
                WelcomeScreen(false, false, {})
            }
        }
        capture("welcome-intro")
        val monogram = compose.onNodeWithContentDescription(text(R.string.app_name), useUnmergedTree = true)
        val initialBounds = monogram.fetchSemanticsNode().boundsInRoot
        assertTrue("The initial monogram must be visible: $initialBounds", monogram.isDisplayed())
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText(text(R.string.welcome_permission_message)).assertDoesNotExist()
        val heldBounds = monogram.fetchSemanticsNode().boundsInRoot
        assertEquals(initialBounds.width, heldBounds.width, 1f)
        assertEquals(initialBounds.top, heldBounds.top, 1f)

        compose.mainClock.autoAdvance = true
        compose.onNodeWithText(text(R.string.welcome_permission_message)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.welcome_grant_permission)).performScrollTo().assertIsEnabled()
        val dockedBounds = monogram.fetchSemanticsNode().boundsInRoot
        assertTrue(dockedBounds.width < initialBounds.width / 2)
        assertTrue(dockedBounds.top < initialBounds.top)
        assertTrue(dockedBounds.left < initialBounds.left)
    }

    @Test
    fun existingFullPartialAndSelectedAccessBypassWelcome() {
        var access by mutableStateOf(MediaAccess(images = true, videos = true))
        compose.setContent {
            NaarTheme {
                MediaAccessContent(access, onRequestPermission = {}) { Text("Gallery content") }
            }
        }
        for (granted in listOf(
            MediaAccess(images = true, videos = true),
            MediaAccess(images = true, isLimited = true),
            MediaAccess(videos = true, isLimited = true),
            MediaAccess(images = true, videos = true, isLimited = true),
        )) {
            compose.runOnIdle { access = granted }
            compose.onNodeWithText("Gallery content").assertIsDisplayed()
            compose.onNodeWithText(text(R.string.welcome_permission_message)).assertDoesNotExist()
        }
    }

    @Test
    fun permissionRequestPreventsDoubleTapAndGrantedAccessOpensGallery() {
        var access by mutableStateOf(MediaAccess())
        var requesting by mutableStateOf(false)
        var requests = 0
        compose.setContent {
            NaarTheme {
                MediaAccessContent(
                    access = access,
                    requestInProgress = requesting,
                    onRequestPermission = { requests++; requesting = true },
                ) { Text("Gallery content") }
            }
        }
        compose.onNodeWithText(text(R.string.welcome_grant_permission)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.welcome_grant_permission)).assertIsNotEnabled().performClick()
        compose.runOnIdle {
            assertEquals(1, requests)
            access = MediaAccess(images = true, videos = true, isLimited = true)
            requesting = false
        }
        compose.onNodeWithText("Gallery content").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.welcome_permission_message)).assertDoesNotExist()
    }

    @Test
    fun deniedPermissionCanBeRequestedAgainFromTheSameButton() {
        var denied by mutableStateOf(false)
        var requests = 0
        compose.setContent {
            NaarTheme {
                MediaAccessContent(
                    access = MediaAccess(),
                    permissionDenied = denied,
                    onRequestPermission = {
                        requests++
                        denied = true
                    },
                ) { Text("Gallery content") }
            }
        }
        repeat(3) {
            compose.onNodeWithText(text(R.string.welcome_grant_permission)).performScrollTo().performClick()
            compose.onNodeWithText(text(R.string.welcome_permission_denied)).assertIsDisplayed()
            compose.onNodeWithText("Gallery content").assertDoesNotExist()
        }
        compose.runOnIdle { assertEquals(3, requests) }
    }

    @Test
    fun restoringThePermissionScreenDoesNotReplayTheIntro() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            NaarTheme { WelcomeScreen(false, false, {}) }
        }
        compose.onNodeWithText(text(R.string.welcome_grant_permission)).performScrollTo().assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText(text(R.string.welcome_grant_permission)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun permissionActionStaysReachableInBothThemesAndWithLargeText() {
        var dark by mutableStateOf(false)
        var fontScale by mutableStateOf(1f)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                NaarTheme(darkTheme = dark) { WelcomeScreen(false, false, {}) }
            }
        }
        compose.onNodeWithText(text(R.string.welcome_grant_permission)).performScrollTo().assertIsDisplayed()
        capture("welcome-light")
        compose.runOnIdle { dark = true }
        compose.onNodeWithText(text(R.string.welcome_grant_permission)).assertIsDisplayed()
        capture("welcome-dark")
        compose.runOnIdle { fontScale = 2f }
        compose.onNodeWithText(text(R.string.welcome_grant_permission)).performScrollTo().assertIsDisplayed()
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            instrumentation.targetContext.cacheDir.resolve("$name.png").outputStream().use {
                screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        } finally {
            screenshot.recycle()
        }
    }
}
