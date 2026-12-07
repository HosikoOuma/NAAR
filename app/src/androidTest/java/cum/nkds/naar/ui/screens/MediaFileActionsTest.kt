package cum.nkds.naar.ui.screens

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaAlbum
import cum.nkds.naar.data.MediaFolder
import cum.nkds.naar.data.MediaTransferMode
import cum.nkds.naar.data.MediaType
import cum.nkds.naar.ui.browse.MediaSelectionActions
import cum.nkds.naar.ui.components.MediaFileDialogs
import cum.nkds.naar.ui.gallery.GalleryUiState
import cum.nkds.naar.ui.gallery.MediaFilesUiState
import cum.nkds.naar.ui.gallery.MediaTransferRequest
import cum.nkds.naar.ui.gallery.albumsWithCreatedFolders
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class MediaFileActionsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val media = GalleryMedia(1, Uri.parse("content://cum.nkds.naar.file-test/1"), "example.png", 100,
        200, 200, "Test", "test", MediaType.Image, "image/png")
    private val folder = MediaFolder("external_primary", "DCIM/Empty test folder/")

    @Test fun selectionPassesTheSelectedMediaToMoveAndCopy() {
        var moved: List<GalleryMedia>? = null
        var copied: List<GalleryMedia>? = null
        compose.setContent { NaarTheme {
            GalleryScreen(
                GalleryUiState(hasPermission = true, media = listOf(media)), {}, { _, _ -> },
                selectionActions = MediaSelectionActions(onMove = { moved = it }, onCopy = { copied = it }),
            )
        } }
        waitForMedia()
        compose.onNodeWithContentDescription(media.displayName).performSemanticsAction(SemanticsActions.OnLongClick) { it() }
        compose.onNodeWithContentDescription("File actions").performClick()
        compose.onNodeWithText("Move to folder").performClick()
        compose.runOnIdle { assertEquals(listOf(media), moved) }
        compose.onNodeWithContentDescription("File actions").performClick()
        compose.onNodeWithText("Copy to folder").performClick()
        compose.runOnIdle { assertEquals(listOf(media), copied) }
    }

    @Test fun destinationPickerIncludesEmptyCreatedFoldersAndNewFolderAction() {
        var chosen: MediaFolder? = null
        var creating = false
        compose.setContent { NaarTheme {
            MediaFileDialogs(
                MediaFilesUiState(request = MediaTransferRequest(listOf(media), MediaTransferMode.Copy)),
                listOf(folder), { chosen = it }, { creating = true }, {}, {}, {}, {}, {},
            )
        } }
        capture("media-folder-picker")
        compose.onNodeWithText("Create folder").performClick()
        compose.runOnIdle { assertTrue(creating) }
        compose.onNodeWithText(folder.name).performClick()
        compose.runOnIdle { assertEquals(folder, chosen) }
    }

    @Test fun destinationPickerBrowsesDeviceFoldersEvenWhenThereAreNoAlbums() {
        var browsing = false
        compose.setContent { NaarTheme {
            MediaFileDialogs(
                state = MediaFilesUiState(request = MediaTransferRequest(listOf(media), MediaTransferMode.Copy)),
                folders = emptyList(), onChooseFolder = {}, onCreateFolder = {}, onSaveFolder = {},
                onDismissTransfer = {}, onDismissCreateFolder = {},
                onBrowseFolders = { browsing = true }, onChooseFolderParent = {},
            )
        } }
        compose.onNodeWithText("Browse device folders").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(browsing) }
    }

    @Test fun folderCreationShowsAndChangesTheSelectedParent() {
        var choosingParent = false
        compose.setContent { NaarTheme {
            MediaFileDialogs(
                state = MediaFilesUiState(showCreateFolder = true, createFolderParent = MediaFolder("external_primary", "Documents/Travel/")),
                folders = emptyList(), onChooseFolder = {}, onCreateFolder = {}, onSaveFolder = {},
                onDismissTransfer = {}, onDismissCreateFolder = {}, onBrowseFolders = {},
                onChooseFolderParent = { choosingParent = true },
            )
        } }
        compose.onNode(hasText("Documents/Travel/", substring = true)).assertIsDisplayed()
        compose.onNodeWithText("Choose parent folder").performClick()
        compose.runOnIdle { assertTrue(choosingParent) }
    }

    @Test fun folderCreationRejectsTraversalAndSubmitsTheName() {
        var submitted: String? = null
        val state = MediaFilesUiState(showCreateFolder = true)
        compose.setContent { NaarTheme {
            MediaFileDialogs(state, emptyList(), {}, {}, { submitted = it }, {}, {}, {}, {})
        } }
        compose.onNode(hasText("Create folder") and hasClickAction()).assertIsNotEnabled()
        compose.onNodeWithText("Folder name").performTextInput("../escape")
        compose.onNode(hasText("Create folder") and hasClickAction()).assertIsNotEnabled()
        compose.onNodeWithText("Folder name").performTextReplacement("Holiday")
        capture("media-create-folder")
        compose.onNode(hasText("Create folder") and hasClickAction()).performClick()
        compose.runOnIdle { assertEquals("Holiday", submitted) }
    }

    @Test fun emptyCreatedFolderAppearsAndOpensFromTheFoldersScreen() {
        var opened: MediaAlbum? = null
        var created = false
        val albums = albumsWithCreatedFolders(emptyList(), listOf(folder))
        compose.setContent { NaarTheme {
            AlbumsScreen(GalleryUiState(hasPermission = true, albums = albums), {}, { opened = it }, onCreateFolder = { created = true })
        } }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(folder.name)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(folder.name).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(folder, opened?.folder) }
        compose.onNodeWithContentDescription("Create folder").performClick()
        compose.runOnIdle { assertTrue(created) }
    }

    @Test fun trashSelectionDoesNotOfferFileTransfers() {
        val trashed = media.copy(isTrashed = true)
        compose.setContent { NaarTheme {
            TrashScreen(GalleryUiState(hasPermission = true, trashedMedia = listOf(trashed)), {}, { _, _ -> })
        } }
        waitForMedia()
        compose.onNodeWithContentDescription(trashed.displayName).performSemanticsAction(SemanticsActions.OnLongClick) { it() }
        compose.onNodeWithContentDescription("File actions").performClick()
        compose.onNodeWithText("Info").assertIsDisplayed()
        compose.onNodeWithText("Move to folder").assertDoesNotExist()
        compose.onNodeWithText("Copy to folder").assertDoesNotExist()
    }

    @Test fun viewerOffersMoveAndCopyForTheCurrentFile() {
        var moved: GalleryMedia? = null
        var copied: GalleryMedia? = null
        compose.setContent { NaarTheme(darkTheme = true) {
            ViewerScreen(listOf(media), false, 0, onBack = {}, onMoveMedia = { moved = it }, onCopyMedia = { copied = it })
        } }
        compose.onNodeWithContentDescription("File actions").performClick()
        capture("media-viewer-actions")
        compose.onNodeWithText("Move to folder").performClick()
        compose.onNodeWithContentDescription("File actions").performClick()
        compose.onNodeWithText("Copy to folder").performClick()
        compose.runOnIdle {
            assertEquals(media, moved)
            assertEquals(media, copied)
        }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        // Dialogs and menus live in separate windows; capture the composed display.
        val bitmap = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        java.io.File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "$name.png").outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun waitForMedia() {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasContentDescription(media.displayName)).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
