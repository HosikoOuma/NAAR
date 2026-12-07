package cum.nkds.naar.ui.screens

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaType
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ViewerHistoryTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun loadingCancelledSwipesAndRecreationDoNotRecordUnviewedPages() {
        val photos = (1L..3L).map { id ->
            GalleryMedia(
                id, Uri.parse("content://media/external/images/media/$id"), "$id.jpg", 0, 32, 48,
                "Tests", "tests", MediaType.Image, "image/jpeg",
            )
        }
        var available by mutableStateOf(emptyList<GalleryMedia>())
        var active by mutableStateOf(false)
        val viewed = mutableListOf<String>()
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            NaarTheme(darkTheme = true) {
                ViewerScreen(
                    media = available, isLoading = available.isEmpty(), mediaIndex = 2, isCurrentDestination = active,
                    onBack = {}, onMediaViewed = { viewed += it.key },
                )
            }
        }
        compose.runOnIdle { available = photos }
        compose.runOnIdle { assertEquals(emptyList<String>(), viewed); active = true }
        compose.runOnIdle { assertEquals(listOf(photos[2].key), viewed) }
        compose.onNodeWithTag("viewer_media").performTouchInput {
            down(center)
            moveTo(center.copy(x = centerX + 30f), delayMillis = 500)
            up()
        }
        compose.runOnIdle { assertEquals(listOf(photos[2].key), viewed) }
        restoration.emulateSavedInstanceStateRestore()
        compose.runOnIdle { assertEquals(listOf(photos[2].key), viewed) }
        compose.onNodeWithTag("viewer_media").performTouchInput { swipeRight() }
        compose.runOnIdle { assertEquals(listOf(photos[2].key, photos[1].key), viewed) }
    }
}
