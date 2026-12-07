package cum.nkds.naar.ui.navigation

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.NaarApplication
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaType
import cum.nkds.naar.data.history.MediaHistoryDatabase
import cum.nkds.naar.data.history.MediaHistoryRepository
import cum.nkds.naar.ui.gallery.GalleryUiState
import cum.nkds.naar.ui.history.MediaHistoryViewModel
import cum.nkds.naar.ui.theme.NaarTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class HistoryNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val application = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as NaarApplication
    private val preferences = application.galleryPreferences
    private val database = Room.inMemoryDatabaseBuilder(application, MediaHistoryDatabase::class.java).build()
    private val repository = MediaHistoryRepository(database, preferences)
    private val store = ViewModelStore()
    private val history = ViewModelProvider(store, object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MediaHistoryViewModel(application, repository) as T
    })[MediaHistoryViewModel::class.java]
    private var originalSaveHistory = true

    @Before
    fun enableHistory() {
        originalSaveHistory = preferences.saveViewingHistory.value
        preferences.setSaveViewingHistory(true)
    }

    @After
    fun cleanUp() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync { store.clear() }
        database.close()
        preferences.setSaveViewingHistory(originalSaveHistory)
    }

    @Test
    fun settledViewsAppearInHistoryAndItsViewerKeepsTheOriginalOrderAfterRestoration() {
        val photos = (1L..3L).map(::media)
        val restoration = showLibrary(photos)
        compose.onNode(hasContentDescription(photos[1].displayName) and hasClickAction()).performClick()
        awaitHistory(photos[1])
        compose.onNodeWithTag("viewer_media").performTouchInput { swipeLeft() }
        awaitHistory(photos[2], photos[1])
        compose.onNodeWithTag("viewer_media").performTouchInput { swipeRight() }
        awaitHistory(photos[1], photos[2])
        compose.onNodeWithContentDescription("Back").performClick()
        openHistory()
        compose.onNode(hasContentDescription(photos[0].displayName) and hasClickAction()).assertDoesNotExist()
        compose.onNode(hasContentDescription(photos[1].displayName) and hasClickAction()).assertIsDisplayed()
        compose.onNode(hasContentDescription(photos[2].displayName) and hasClickAction()).assertIsDisplayed().performClick()
        awaitHistory(photos[2], photos[1])
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(photos[2].displayName)

        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(photos[2].displayName)
        compose.onNode(hasText("2 of 2", substring = true)).assertDoesNotExist()
        compose.onNodeWithTag("viewer_media").performTouchInput { swipeRight() }
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(photos[1].displayName)
        compose.onNode(hasText("1 of 2", substring = true)).assertDoesNotExist()
        awaitHistory(photos[1], photos[2])
    }

    @Test
    fun historyCanBePausedAndClearedWithoutDeletingFiles() {
        val photos = (1L..2L).map(::media)
        runBlocking { repository.record(photos[0]) }
        val restoration = showLibrary(photos)
        openHistory()
        compose.onNodeWithText("Save viewing history").performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNode(isToggleable()).assertIsOff()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNode(hasContentDescription(photos[1].displayName) and hasClickAction()).performClick()
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(photos[1].displayName)
        compose.runOnIdle { assertEquals(listOf(photos[0].key), history.uiState.value.entries.map { it.mediaKey }) }
        compose.onNodeWithContentDescription("Back").performClick()
        openHistory()
        compose.onNodeWithText("Clear history").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNode(hasContentDescription(photos[0].displayName) and hasClickAction()).assertIsDisplayed()
        compose.onNodeWithText("Clear history").performClick()
        compose.onNodeWithText("Clear", useUnmergedTree = true).performClick()
        awaitHistory()
        compose.onNodeWithText("No viewed media").assertIsDisplayed()
        assertTrue(photos.all { java.io.File(it.uri.path!!).exists() })
    }

    private fun showLibrary(photos: List<GalleryMedia>): StateRestorationTester = StateRestorationTester(compose).also {
        it.setContent {
            NaarTheme {
                NaarNavigation(
                    GalleryUiState(hasPermission = true, media = photos), {}, historyViewModel = history,
                )
            }
        }
    }

    private fun openHistory() {
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Viewing history").performScrollTo().performClick()
        compose.onNodeWithText("Save viewing history").assertIsDisplayed()
    }

    private fun awaitHistory(vararg photos: GalleryMedia) {
        val expected = photos.map { it.key }
        try {
            compose.waitUntil(15_000) {
                !history.uiState.value.isLoading && history.uiState.value.entries.map { it.mediaKey } == expected
            }
        } catch (timeout: androidx.compose.ui.test.ComposeTimeoutException) {
            assertEquals("History state: ${history.uiState.value}", expected, history.uiState.value.entries.map { it.mediaKey })
            throw timeout
        }
    }

    private fun media(id: Long): GalleryMedia {
        val file = compose.activity.cacheDir.resolve("history-$id.png")
        val bitmap = Bitmap.createBitmap(32, 48, Bitmap.Config.ARGB_8888)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return GalleryMedia(
            id = id, uri = Uri.fromFile(file), displayName = file.name, dateTaken = 100 - id,
            width = 32, height = 48, albumName = "Tests", albumId = "tests", type = MediaType.Image, mimeType = "image/png",
        )
    }
}
