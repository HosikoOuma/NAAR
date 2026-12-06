package cum.nkds.naar.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cum.nkds.naar.data.MediaAlbum
import cum.nkds.naar.data.MediaFolder
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HiddenFoldersScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun checkedFoldersRemainListedAndInversionCanBeRepeated() {
        val camera = folder("DCIM/Camera/")
        val privateFolder = folder("Pictures/Private/")
        var hidden by mutableStateOf(setOf(camera.id))
        compose.setContent {
            NaarTheme {
                HiddenFoldersScreen(
                    folders = listOf(camera, privateFolder),
                    hiddenFolderIds = hidden,
                    onSetFolderHidden = { id, checked -> hidden = if (checked) hidden + id else hidden - id },
                    onInvertSelection = { hidden = setOf(camera.id, privateFolder.id) - hidden },
                    onBack = {},
                )
            }
        }

        compose.onNodeWithText("Camera").assertIsOn()
        compose.onNodeWithText("Private").assertIsOff().performClick().assertIsOn()
        compose.onNodeWithText("Hidden: 2 of 2").assertIsDisplayed()
        compose.onNodeWithText("Invert selection").performClick()
        compose.onNodeWithText("Camera").assertIsOff()
        compose.onNodeWithText("Private").assertIsOff()
        compose.onNodeWithText("Invert selection").performClick()
        compose.onNodeWithText("Camera").assertIsOn().performClick().assertIsOff()
        compose.onNodeWithText("Private").assertIsOn()
        compose.runOnIdle { assertEquals(setOf(privateFolder.id), hidden) }
    }

    @Test
    fun noFoldersDisablesInversion() {
        compose.setContent {
            NaarTheme {
                HiddenFoldersScreen(emptyList(), emptySet(), { _, _ -> }, {}, {})
            }
        }
        compose.onNodeWithText("No folders to hide").assertIsDisplayed()
        compose.onNodeWithText("Invert selection").assertIsNotEnabled()
    }

    @Test
    fun limitedAccessCanBeManagedWithoutLosingTheFolderList() {
        compose.setContent {
            NaarTheme {
                HiddenFoldersScreen(
                    folders = listOf(folder("DCIM/Camera/")),
                    hiddenFolderIds = emptySet(),
                    onSetFolderHidden = { _, _ -> },
                    onInvertSelection = {},
                    onBack = {},
                    canRequestMoreMedia = true,
                )
            }
        }
        compose.onNodeWithText("Manage access").assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithText("Camera").assertIsOff()
    }

    @Test
    fun folderSelectionAndInversionRemainReachableInAShortWindow() {
        val camera = folder("DCIM/Camera/")
        var hidden by mutableStateOf(emptySet<String>())
        compose.setContent {
            NaarTheme {
                Box(Modifier.fillMaxWidth().height(320.dp)) {
                    HiddenFoldersScreen(
                        folders = listOf(camera),
                        hiddenFolderIds = hidden,
                        onSetFolderHidden = { id, checked -> hidden = if (checked) hidden + id else hidden - id },
                        onInvertSelection = { hidden = setOf(camera.id) - hidden },
                        onBack = {},
                    )
                }
            }
        }
        compose.onNodeWithText("Camera").performScrollTo().assertIsDisplayed().performClick().assertIsOn()
        compose.onNodeWithText("Invert selection").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("Camera").performScrollTo().assertIsOff()
    }

    private fun folder(path: String): MediaAlbum {
        val folder = MediaFolder("external_primary", path)
        return MediaAlbum(folder.key, folder.name, emptyList(), folder)
    }
}
