package cum.nkds.naar.ui.updates

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import cum.nkds.naar.data.updates.AppRelease
import cum.nkds.naar.data.updates.ReleaseApk
import cum.nkds.naar.data.updates.UpdateCheckResult
import cum.nkds.naar.ui.screens.SettingsScreen
import cum.nkds.naar.ui.theme.NaarTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

class AppUpdateFlowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val release = AppRelease("1.1", "NAAR 1.1", "Fixed gallery scrolling.",
        "https://github.com/HosikoOuma/NAAR/releases/tag/v1.1",
        ReleaseApk("NAAR.apk", "https://github.com/HosikoOuma/NAAR/releases/download/v1.1/NAAR.apk", 1024))

    @Test
    fun settingsRunsManualCheckAndReopensTheAvailableUpdate() {
        var checks = 0
        var state by mutableStateOf(AppUpdateUiState(currentVersion = "1.0"))
        compose.setContent {
            NaarTheme {
                SettingsScreen(
                    onBack = {},
                    updateState = state,
                    onCheckForUpdates = { checks++; state = state.copy(isChecking = true) },
                    onShowUpdate = { state = state.copy(showDialog = true) },
                )
                AppUpdateDialog(state, onDismiss = { state = state.copy(showDialog = false) }, onDownload = {}, onInstall = {}, onOpenRelease = {})
            }
        }
        compose.onNodeWithText("Check for updates").performScrollTo().performClick()
        compose.onNodeWithText("Check for updates").assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(1, checks)
            state = state.copy(isChecking = false, result = UpdateCheckResult.Available(release))
        }
        compose.onNodeWithText("View update").performScrollTo().performClick()
        compose.onNodeWithText("Fixed gallery scrolling.").assertIsDisplayed()
        compose.onNodeWithText("Download APK").assertIsDisplayed()
        compose.onNodeWithText("Later").performClick()
        compose.onNodeWithText("Download APK").assertDoesNotExist()
        compose.onNodeWithText("View update").performScrollTo().performClick()
        compose.onNodeWithText("Download APK").assertIsDisplayed()
    }

    @Test
    fun dialogShowsDownloadProgressAndOffersOnlyTheCompletedApkToInstall() {
        var installed: File? = null
        var state by mutableStateOf(AppUpdateUiState(result = UpdateCheckResult.Available(release), showDialog = true))
        compose.setContent {
            NaarTheme {
                AppUpdateDialog(
                    state,
                    onDismiss = { state = state.copy(showDialog = false) },
                    onDownload = { state = state.copy(isDownloading = true, downloadProgress = 0.5f) },
                    onInstall = { installed = it },
                    onOpenRelease = {},
                )
            }
        }
        compose.onNodeWithText("Download APK").performClick()
        compose.onNodeWithText("Downloading update… 50%").assertIsDisplayed()
        compose.onNodeWithText("Install update").assertDoesNotExist()
        compose.onNodeWithText("Cancel").assertIsDisplayed()
        val apk = File("update.apk")
        compose.runOnIdle { state = state.copy(isDownloading = false, downloadedApk = apk) }
        compose.onNodeWithText("Install update").performClick()
        compose.runOnIdle { assertEquals(apk, installed) }
    }

    @Test
    fun releaseWithoutCompatibleApkOpensItsGitHubPage() {
        var opened = 0
        compose.setContent {
            NaarTheme {
                AppUpdateDialog(
                    AppUpdateUiState(result = UpdateCheckResult.Available(release.copy(apk = null)), showDialog = true),
                    onDismiss = {}, onDownload = {}, onInstall = {}, onOpenRelease = { opened++ },
                )
            }
        }
        compose.onNodeWithText("Download APK").assertDoesNotExist()
        compose.onNodeWithText("Open on GitHub").performClick()
        compose.runOnIdle { assertEquals(1, opened) }
    }
}
