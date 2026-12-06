package cum.nkds.naar.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import cum.nkds.naar.data.MediaAlbum
import cum.nkds.naar.data.MediaFolder
import cum.nkds.naar.ui.gallery.GalleryUiState
import cum.nkds.naar.ui.gallery.withHiddenFolders
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.Rule
import org.junit.Test

class HiddenFoldersNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun settingsOpensFolderSelectionAndGalleryTabReturnsToTheGallery() {
        val camera = folder("DCIM/Camera/")
        val pictures = folder("Pictures/Saved/")
        val library = GalleryUiState(hasPermission = true, albums = listOf(camera, pictures))
        var hidden by mutableStateOf(emptySet<String>())
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            NaarTheme {
                NaarNavigation(
                    uiState = library.withHiddenFolders(hidden),
                    onRequestPermission = {},
                    onSetFolderHidden = { id, checked -> hidden = if (checked) hidden + id else hidden - id },
                    onInvertHiddenFolders = { ids -> hidden = ids.toSet() - hidden },
                )
            }
        }

        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Hidden folders").performClick()
        compose.onNodeWithText("Camera").assertIsOff().performClick().assertIsOn()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Camera").assertIsOn()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Hidden folders").assertIsDisplayed().performClick()
        compose.onNodeWithText("Invert selection").performClick()
        compose.onNodeWithText("Camera").assertIsOff()
        compose.onNodeWithText("Saved").assertIsOn()

        compose.onNode(hasText("Gallery") and hasClickAction()).performClick()
        compose.onNodeWithContentDescription("Settings").assertIsDisplayed()
        compose.onNode(hasText("Albums") and hasClickAction()).performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("Camera")).fetchSemanticsNodes().size == 1
        }
        compose.onNodeWithText("Camera").assertIsDisplayed()
        compose.onNodeWithText("Saved").assertDoesNotExist()

        compose.onNode(hasText("Gallery") and hasClickAction()).performClick()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNode(hasText("Gallery") and hasClickAction()).performClick()
        compose.onNodeWithContentDescription("Settings").assertIsDisplayed()
    }

    private fun folder(path: String): MediaAlbum {
        val folder = MediaFolder("external_primary", path)
        return MediaAlbum(folder.key, folder.name, emptyList(), folder)
    }
}
