package cum.nkds.naar.ui.screens

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeUp
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.NaarApplication
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaType
import cum.nkds.naar.data.tags.Tag
import cum.nkds.naar.ui.browse.MediaSelectionActions
import cum.nkds.naar.ui.gallery.GalleryUiState
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.Before
import org.junit.After
import java.util.concurrent.atomic.AtomicReference

class MediaSelectionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val media = List(120) { index ->
        GalleryMedia(
            id = index.toLong(), uri = Uri.parse("content://cum.nkds.naar.selection-test/media/$index"),
            displayName = "selection-$index.jpg", dateTaken = 1000L - index,
            width = 200, height = if (index % 3 == 0) 300 else 200,
            albumId = "tests", albumName = "Tests", type = MediaType.Image, mimeType = "image/jpeg",
        )
    }
    private val thumbnails = hasContentDescription("selection-", substring = true) and hasClickAction()
    private var state by mutableStateOf(GalleryUiState(hasPermission = true, media = media, visibleMedia = media))
    private val opened = mutableListOf<Int>()
    private val deleted = mutableListOf<List<GalleryMedia>>()
    private var originalColumns = 2
    private var originalBlurPreviews = false

    @Before
    fun saveGridPreference() {
        val preferences = (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as NaarApplication)
            .galleryPreferences
        originalColumns = preferences.gridColumns.value
        originalBlurPreviews = preferences.blurPreviews.value
        preferences.setBlurPreviews(false)
    }

    @After
    fun restoreGridPreference() {
        val preferences = (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as NaarApplication)
            .galleryPreferences
        preferences.setGridColumns(originalColumns)
        preferences.setBlurPreviews(originalBlurPreviews)
    }

    private fun showGallery(restoration: StateRestorationTester? = null, actions: MediaSelectionActions = MediaSelectionActions(onDelete = { deleted += it })) {
        val content: @androidx.compose.runtime.Composable () -> Unit = {
            NaarTheme {
                GalleryScreen(state, {}, { _, index -> opened += index }, selectionActions = actions)
            }
        }
        if (restoration == null) compose.setContent(content) else restoration.setContent(content)
        compose.waitUntil(5_000) { compose.onAllNodes(thumbnails).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun item(index: Int) = compose.onNode(hasContentDescription(media[index].displayName) and hasClickAction())
    private fun select(index: Int) = item(index).performSemanticsAction(SemanticsActions.OnLongClick) { it() }

    @Suppress("DEPRECATION")
    private fun assertSharedOrder(expected: List<GalleryMedia>) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val captured = AtomicReference<Intent?>()
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.action != Intent.ACTION_CHOOSER) return null
                captured.set(intent.getParcelableExtra(Intent.EXTRA_INTENT))
                return Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            compose.onNodeWithContentDescription("Share media").performClick()
            compose.runOnIdle {
                val intent = requireNotNull(captured.get()) { "The share button must open a chooser" }
                val uris = expected.map { it.uri }
                assertEquals(uris, intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM))
                val clip = requireNotNull(intent.clipData)
                assertEquals(uris, (0 until clip.itemCount).map { clip.getItemAt(it).uri })
            }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    @Test
    fun longPressSelectsWithoutOpeningAndTapsToggleUntilSelectionIsClosed() {
        showGallery()
        item(0).performTouchInput { longClick() }
        item(0).assertIsSelected()
        compose.onNodeWithText("Selected: 1").assertIsDisplayed()
        compose.onNodeWithContentDescription("Delete").assertIsDisplayed()
        compose.onNodeWithContentDescription("Share media").assertIsDisplayed()
        compose.onNodeWithContentDescription("Tags").assertIsDisplayed()
        item(1).performClick()
        compose.onNodeWithText("Selected: 2").assertIsDisplayed()
        item(0).performClick()
        item(0).assertIsNotSelected()
        compose.runOnIdle { assertTrue(opened.isEmpty()) }
        compose.onNodeWithContentDescription("Clear selection").performClick()
        item(0).performClick()
        compose.runOnIdle { assertEquals(listOf(0), opened) }
    }

    @Test
    fun heldFingerSelectsEveryMediaBetweenEndpointsInBothDirections() {
        showGallery()
        val grid = compose.onNode(hasScrollAction())
        val origin = grid.fetchSemanticsNode().boundsInRoot.topLeft
        val start = item(0).fetchSemanticsNode().boundsInRoot.center - origin
        val endIndex = compose.onAllNodes(thumbnails).fetchSemanticsNodes()
            .filter { it.boundsInRoot.bottom < grid.fetchSemanticsNode().boundsInRoot.bottom - 80 }
            .maxOf { node -> node.config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].first()
                .removePrefix("selection-").removeSuffix(".jpg").toInt() }
        val end = item(endIndex).fetchSemanticsNode().boundsInRoot.center - origin
        grid.performTouchInput {
            down(start)
            advanceEventTime(700)
            moveTo(start, delayMillis = 16)
            moveTo(end, delayMillis = 250)
            up()
        }
        compose.onNodeWithText("Selected: ${endIndex + 1}").assertIsDisplayed()
        (0..endIndex).forEach { item(it).assertIsSelected() }
        compose.onNodeWithContentDescription("Clear selection").performClick()
        grid.performTouchInput {
            down(end)
            advanceEventTime(700)
            moveTo(end, delayMillis = 16)
            moveTo(start, delayMillis = 250)
            up()
        }
        compose.onNodeWithText("Selected: ${endIndex + 1}").assertIsDisplayed()
        compose.runOnIdle { assertTrue(opened.isEmpty()) }
        assertSharedOrder((endIndex downTo 0).map { media[it] })
    }

    @Test
    fun sharingStartsWithTheFirstSelectedItemAndKeepsOrderAfterRestoration() {
        val restoration = StateRestorationTester(compose)
        showGallery(restoration)
        select(3)
        item(1).performClick()
        item(0).performClick()
        restoration.emulateSavedInstanceStateRestore()
        assertSharedOrder(listOf(media[3], media[1], media[0]))

        item(3).performClick()
        item(3).performClick()
        assertSharedOrder(listOf(media[1], media[0], media[3]))
    }

    @Test
    fun selectionSurvivesRestorationAndCatalogueRemovalDropsStaleItems() {
        val restoration = StateRestorationTester(compose)
        showGallery(restoration)
        select(0)
        item(1).performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Selected: 2").assertIsDisplayed()
        compose.runOnIdle { state = state.copy(media = media.drop(1), visibleMedia = media.drop(1)) }
        compose.onNodeWithText("Selected: 1").assertIsDisplayed()
        item(1).assertIsSelected()
        compose.runOnIdle { state = state.copy(hasPermission = false) }
        compose.onNodeWithContentDescription("Clear selection").assertDoesNotExist()
    }

    @Test
    fun deleteConfirmsTheWholeSelectionAndCancellationKeepsIt() {
        showGallery()
        select(0)
        item(1).performClick()
        compose.onNodeWithContentDescription("Delete").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertTrue(deleted.isEmpty()) }
        compose.onNodeWithText("Selected: 2").assertIsDisplayed()
        compose.onNodeWithContentDescription("Delete").performClick()
        compose.onNodeWithText("Move", useUnmergedTree = true).performClick()
        compose.runOnIdle { assertEquals(listOf(media.take(2)), deleted) }
    }

    @Test
    fun tagsApplyToEverySelectedItemIncludingPartiallyAssignedTags() {
        val tag = Tag(id = "trip", name = "Trip", displayOrder = 0)
        val changes = mutableListOf<Triple<List<GalleryMedia>, String, Boolean>>()
        state = state.copy(tags = listOf(tag), mediaTags = mapOf(media[0].key to setOf(tag.id)))
        showGallery(actions = MediaSelectionActions(onSetTag = { targets, id, assigned ->
            changes += Triple(targets, id, assigned)
        }))
        select(0)
        item(1).performClick()
        compose.onNodeWithContentDescription("Tags").performClick()
        compose.onNode(hasText("Trip") and hasAnyAncestor(isDialog())).performClick()
        compose.runOnIdle { assertEquals(listOf(Triple(media.take(2), tag.id, true)), changes) }
    }

    @Test
    fun holdingAtTheBottomScrollsAndExtendsSelectionBeyondTheOriginalViewport() {
        showGallery()
        val grid = compose.onNode(hasScrollAction())
        val bounds = grid.fetchSemanticsNode().boundsInRoot
        val start = item(0).fetchSemanticsNode().boundsInRoot.center - bounds.topLeft
        val lastVisible = compose.onAllNodes(thumbnails).fetchSemanticsNodes().maxOf { node ->
            node.config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].first()
                .removePrefix("selection-").removeSuffix(".jpg").toInt()
        }
        compose.mainClock.autoAdvance = false
        try {
            grid.performTouchInput {
                down(start)
                advanceEventTime(700)
                moveTo(start, delayMillis = 16)
            }
            compose.mainClock.advanceTimeBy(800)
            grid.performTouchInput { moveTo(Offset(start.x, height - 4f), delayMillis = 100) }
            compose.mainClock.advanceTimeBy(1600)
            grid.performTouchInput { up() }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        val nowVisible = compose.onAllNodes(thumbnails).fetchSemanticsNodes().map { node ->
            node.config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].first()
                .removePrefix("selection-").removeSuffix(".jpg").toInt()
        }
        assertTrue("Holding at the edge should reveal more media", nowVisible.max() > lastVisible)
        nowVisible.filter { it < nowVisible.max() - 2 }.forEach { item(it).assertIsSelected() }
        compose.runOnIdle { assertTrue(opened.isEmpty()) }
    }

    @Test
    fun pinchingKeepsSelectionAndBackOnlyClosesSelection() {
        showGallery()
        select(0)
        compose.onNode(hasScrollAction()).performTouchInput {
            pinch(
                start0 = Offset(width * 0.2f, centerY), start1 = Offset(width * 0.8f, centerY),
                end0 = Offset(width * 0.35f, centerY), end1 = Offset(width * 0.65f, centerY),
                durationMillis = 400,
            )
        }
        compose.onNodeWithText("Selected: 1").assertIsDisplayed()
        item(0).assertIsSelected()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithContentDescription("Clear selection").assertDoesNotExist()
        compose.runOnIdle { assertTrue(opened.isEmpty()) }
    }

    @Test
    fun normalSwipesStillScrollWithoutSelectingOrOpeningMedia() {
        showGallery()
        val grid = compose.onNode(hasScrollAction())
        grid.performScrollToIndex(40)
        val before = compose.onAllNodes(thumbnails).fetchSemanticsNodes().map { it.id }
        grid.performTouchInput { swipeUp(durationMillis = 400) }
        assertTrue(compose.onAllNodes(thumbnails).fetchSemanticsNodes().any { it.id !in before })
        compose.onNodeWithContentDescription("Clear selection").assertDoesNotExist()
        compose.runOnIdle { assertTrue(opened.isEmpty()) }
    }

    @Test
    fun trashSelectionDeletesPermanentlyAfterConfirmation() {
        val trash = media.take(2).map { it.copy(isTrashed = true) }
        compose.setContent {
            NaarTheme {
                TrashScreen(
                    uiState = GalleryUiState(hasPermission = true, trashedMedia = trash),
                    onRequestPermission = {}, onMediaClick = { _, index -> opened += index },
                    selectionActions = MediaSelectionActions(onDelete = { deleted += it }),
                )
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodes(thumbnails).fetchSemanticsNodes().isNotEmpty() }
        select(0)
        item(1).performClick()
        compose.onNodeWithContentDescription("Delete").performClick()
        compose.onNodeWithText("Permanently delete 2 items? This cannot be undone.").assertIsDisplayed()
        compose.onNodeWithText("Delete permanently").performClick()
        compose.runOnIdle {
            assertEquals(listOf(trash), deleted)
            assertTrue(opened.isEmpty())
        }
    }
}
