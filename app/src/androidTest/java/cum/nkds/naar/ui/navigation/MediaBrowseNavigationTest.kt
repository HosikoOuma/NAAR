package cum.nkds.naar.ui.navigation

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.espresso.Espresso.pressBack
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaType
import cum.nkds.naar.data.tags.Tag
import cum.nkds.naar.ui.browse.MediaBrowseOptions
import cum.nkds.naar.ui.browse.MediaBrowseState
import cum.nkds.naar.ui.browse.MediaKind
import cum.nkds.naar.ui.browse.MediaSort
import cum.nkds.naar.ui.screens.GalleryScreen
import cum.nkds.naar.ui.theme.NaarTheme
import cum.nkds.naar.ui.gallery.GalleryUiState
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MediaBrowseNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun gallerySortingFilteringAndViewerOrderSurviveRestoration() {
        val zeta = media(1, "zeta.jpg")
        val alpha = media(2, "Alpha.jpg")
        val video = media(3, "clip.mp4", video = true)
        val restoration = StateRestorationTester(compose)
        showLibrary(listOf(zeta, video, alpha), restoration = restoration)
        compose.onNodeWithContentDescription("Settings").assertIsDisplayed()
        compose.onNodeWithContentDescription("Sort and filter").assertIsDisplayed()
        compose.onNodeWithText("Sort and filter").assertDoesNotExist()
        compose.onNodeWithText("Tags").assertDoesNotExist()
        chooseSort("Name")
        awaitOrder("Alpha.jpg", "clip.mp4", "zeta.jpg")
        chooseBrowseOption("Reverse order")
        awaitOrder("zeta.jpg", "clip.mp4", "Alpha.jpg")
        chooseType("Photos only")
        awaitOrder("zeta.jpg", "Alpha.jpg")
        thumbnail(alpha).performClick()
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(alpha.displayName)

        restoration.emulateSavedInstanceStateRestore()
        awaitViewer(alpha)
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(alpha.displayName)
        compose.onNodeWithContentDescription("Back").performClick()
        awaitOrder("zeta.jpg", "Alpha.jpg")
        assertReverseOrderSelected()
        compose.onNodeWithText("Photos only").assertDoesNotExist()
        selectTab("Search")
        selectTab("Media")
        awaitOrder("zeta.jpg", "Alpha.jpg")
    }

    @Test
    fun tagManagementAndBackupsAreAvailableFromSettings() {
        showLibrary(listOf(media(1, "one.jpg")))
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Tags").performClick()
        compose.onNodeWithText("Tags").assertIsDisplayed()
        compose.onNodeWithText("No tags yet.").assertIsDisplayed()
        compose.onNodeWithText("Database backups").assertExists()
        compose.onNodeWithText("Create database backup").assertExists()
        compose.onNodeWithText("Choose backup to import").assertExists()
        compose.onNodeWithText("Create tag").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithContentDescription("Settings").assertIsDisplayed()
    }

    @Test
    fun settingsCanCreateAndConfirmTagDeletionWithoutMediaPermission() {
        var state by mutableStateOf(GalleryUiState())
        compose.setContent {
            NaarTheme {
                NaarNavigation(
                    uiState = state,
                    onRequestPermission = {},
                    onCreateTag = { name -> state = state.copy(tags = state.tags + Tag("test-tag", name, 0)) },
                    onDeleteTag = { id -> state = state.copy(tags = state.tags.filterNot { it.id == id }) },
                )
            }
        }
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Tags").performClick()
        compose.onNodeWithText("Create tag").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("Holiday")
        compose.onNodeWithText("Create tag").performClick()
        compose.onNodeWithText("Holiday").assertIsDisplayed()
        compose.onNodeWithContentDescription("Delete tag Holiday").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Holiday").assertIsDisplayed()
        compose.onNodeWithContentDescription("Delete tag Holiday").performClick()
        compose.onNode(hasText("Delete tag") and hasClickAction()).performClick()
        compose.onNodeWithText("No tags yet.").assertIsDisplayed()
        compose.runOnIdle { assertTrue(state.tags.isEmpty()) }
    }

    @Test
    fun toolbarActionsStayVisibleWhenTheGalleryCollapsesAndExpands() {
        val library = (1L..80L).map { media(it, "photo-$it.jpg") }
        showLibrary(library)
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasContentDescription("photo-", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        assertToolbarActions()
        val expandedTitleTop = compose.onNode(hasText("Media") and !hasClickAction()).fetchSemanticsNode().boundsInRoot.top
        val grid = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        grid.performTouchInput { swipeUp() }
        assertToolbarActions()
        val collapsedTitleTop = compose.onNode(hasText("Media") and !hasClickAction()).fetchSemanticsNode().boundsInRoot.top
        assertTrue("The large title must collapse when the grid scrolls", collapsedTitleTop < expandedTitleTop)
        chooseSort("Name")
        chooseBrowseOption("Reverse order")
        assertReverseOrderSelected()
        openDatePicker()
        compose.onNodeWithText("Cancel").performClick()
        chooseType("Photos only")
        grid.performScrollToIndex(0)
        grid.performTouchInput { swipeDown() }
        assertToolbarActions()
        assertTrue(compose.onNode(hasText("Media") and !hasClickAction()).fetchSemanticsNode().boundsInRoot.top > collapsedTitleTop)
    }

    private fun assertToolbarActions() {
        for (description in listOf("Sort and filter", "Settings")) {
            compose.onNodeWithContentDescription(description).assertIsDisplayed()
            compose.onNodeWithText(description).assertDoesNotExist()
        }
        compose.onNodeWithText("Date taken").assertDoesNotExist()
    }

    @Test
    fun folderFiltersChangeCountsAndCarryIntoTheFolder() {
        val photo = media(1, "camera.jpg")
        val video = media(2, "camera.mp4", video = true)
        val download = media(3, "download.jpg").copy(albumId = "downloads", albumName = "Downloads")
        showLibrary(listOf(photo, video, download))
        selectTab("Albums")
        chooseSort("Item count")
        chooseType("Videos only")
        awaitText("1 item")
        compose.onNodeWithText("Downloads").assertDoesNotExist()
        compose.onNodeWithText("Camera").performClick()
        awaitOrder("camera.mp4")
        compose.onNodeWithText("Videos only").assertDoesNotExist()

        chooseType("Photos only")
        awaitOrder("camera.jpg")
        chooseSort("File size")
        thumbnail(photo).performClick()
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(photo.displayName)
        compose.onNodeWithText("1 of 1", substring = true).assertDoesNotExist()
    }

    @Test
    fun trashViewerRestoresItsFilteredCollection() {
        val photo = media(1, "trash.jpg").copy(isTrashed = true)
        val video = media(2, "trash.mp4", video = true).copy(isTrashed = true)
        val restoration = StateRestorationTester(compose)
        showLibrary(listOf(media(3, "outside.jpg")), listOf(photo, video), restoration)
        selectTab("Trash")
        chooseSort("Name")
        chooseBrowseOption("Reverse order")
        chooseType("Photos only")
        awaitOrder("trash.jpg")
        thumbnail(photo).performClick()
        compose.onNodeWithContentDescription("Restore").assertIsDisplayed()
        restoration.emulateSavedInstanceStateRestore()
        awaitViewer(photo)
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(photo.displayName)
        compose.onNodeWithContentDescription("Restore").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        awaitOrder("trash.jpg")
    }

    @Test
    fun searchCombinesItsQueryWithSortingAndTypeFiltering() {
        val first = media(1, "trip-a.jpg")
        val second = media(2, "trip-b.jpg")
        val video = media(3, "trip-c.mp4", video = true)
        val other = media(4, "outside.jpg")
        showLibrary(listOf(video, other, second, first))
        selectTab("Search")
        compose.onNode(hasSetTextAction()).performTextInput("trip")
        compose.onNode(hasSetTextAction()).performImeAction()
        chooseSort("File size")
        chooseBrowseOption("Reverse order")
        chooseType("Photos only")
        awaitOrder("trip-a.jpg", "trip-b.jpg")
        thumbnail(second).performClick()
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(second.displayName)
        compose.onNodeWithText("2 of 2", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").performClick()
        awaitOrder("trip-a.jpg", "trip-b.jpg")
    }

    @Test
    fun singleDateCanBeAppliedCancelledAndClearedWithoutResettingSortAndType() {
        val firstDay = LocalDate.of(2026, 6, 10)
        val matchDate = firstDay.plusDays(2).atTime(23, 59).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val otherDate = firstDay.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val match = media(1, "inside.jpg").copy(dateTaken = matchDate, dateAdded = matchDate)
        val other = media(2, "outside.jpg").copy(dateTaken = otherDate, dateAdded = otherDate)
        val state = MediaBrowseState(MediaBrowseOptions(MediaSort.Size, true, MediaKind.Photos))
        compose.setContent {
            NaarTheme {
                GalleryScreen(GalleryUiState(hasPermission = true, media = listOf(match, other)), {}, { _, _ -> }, browseState = state)
            }
        }
        openDatePicker()
        compose.onNodeWithContentDescription("Switch to text input mode").performClick()
        compose.onNodeWithText("Start date").assertDoesNotExist()
        compose.onNodeWithText("End date").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextReplacement(dateInput(firstDay.plusDays(2)))
        compose.onNodeWithText("Apply").performClick()
        awaitOrder("inside.jpg")
        compose.runOnIdle {
            assertEquals(firstDay.plusDays(2).toEpochDay(), state.options.date)
        }
        openDatePicker()
        compose.onNodeWithText("Cancel").performClick()
        awaitOrder("inside.jpg")
        chooseBrowseOption("Clear date")
        awaitOrder("inside.jpg", "outside.jpg")
        compose.runOnIdle { assertEquals(MediaBrowseOptions(MediaSort.Size, true, MediaKind.Photos), state.options) }
    }

    private fun dateInput(date: LocalDate): String = android.text.format.DateFormat.getDateFormatOrder(compose.activity)
        .joinToString("") { part -> when (part) {
            'd' -> date.dayOfMonth.toString().padStart(2, '0')
            'M' -> date.monthValue.toString().padStart(2, '0')
            else -> date.year.toString()
        } }

    private fun chooseSort(name: String) = chooseBrowseOption(name)

    private fun chooseType(name: String) = chooseBrowseOption(name)

    private fun chooseBrowseOption(name: String) {
        compose.onNodeWithContentDescription("Sort and filter").performClick()
        compose.onNode(hasText(name) and hasClickAction()).performClick()
    }

    private fun assertReverseOrderSelected() {
        compose.onNodeWithContentDescription("Sort and filter").performClick()
        compose.onNode(hasText("Reverse order") and hasClickAction()).assertIsSelected()
        pressBack()
    }

    private fun openDatePicker() {
        compose.onNodeWithContentDescription("Sort and filter").performClick()
        compose.onNode((hasText("Filter by date") or hasText("Date:", substring = true)) and hasClickAction()).performClick()
    }

    private fun selectTab(name: String) = compose.onNode((hasText(name) or hasContentDescription(name)) and hasClickAction()).performClick()

    private fun thumbnail(media: GalleryMedia): SemanticsNodeInteraction =
        compose.onNode(hasContentDescription(media.displayName) and hasClickAction())

    private fun awaitOrder(vararg names: String) {
        val thumbnails = hasContentDescription(".jpg", substring = true) or hasContentDescription(".mp4", substring = true)
        compose.waitUntil(5_000) {
            compose.onAllNodes(thumbnails and hasClickAction()).fetchSemanticsNodes()
                .sortedWith(compareBy({ it.positionInRoot.y }, { it.positionInRoot.x }))
                .map { it.config[SemanticsProperties.ContentDescription].first() } == names.toList()
        }
    }

    private fun awaitText(text: String, substring: Boolean = false) {
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text, substring)).fetchSemanticsNodes().size == 1 }
    }

    private fun awaitViewer(media: GalleryMedia) {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasTestTag("viewer_media") and hasContentDescription(media.displayName))
                .fetchSemanticsNodes().size == 1
        }
    }

    private fun showLibrary(
        media: List<GalleryMedia>,
        trash: List<GalleryMedia> = emptyList(),
        restoration: StateRestorationTester? = null,
    ) {
        val content: @Composable () -> Unit = {
            NaarTheme { NaarNavigation(GalleryUiState(hasPermission = true, media = media, trashedMedia = trash), {}) }
        }
        if (restoration == null) compose.setContent(content) else restoration.setContent(content)
    }

    private fun media(id: Long, name: String, video: Boolean = false): GalleryMedia {
        val file = compose.activity.cacheDir.resolve("browse-navigation-$id.png")
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return GalleryMedia(
            id = id,
            uri = Uri.fromFile(file),
            displayName = name,
            dateTaken = 10 - id,
            width = 32,
            height = 32,
            albumName = "Camera",
            albumId = "camera",
            type = if (video) MediaType.Video else MediaType.Image,
            mimeType = if (video) "video/mp4" else "image/png",
            sizeBytes = id * 100,
        )
    }
}
