package cum.nkds.naar.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.ExternalMediaActivity
import cum.nkds.naar.R
import cum.nkds.naar.external.TestMediaCallerActivity
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class ExternalMediaActivityTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val files = mutableListOf<File>()

    private fun photo(): File {
        val directory = context.cacheDir.resolve("updates").apply { mkdirs() }
        return File.createTempFile("external-viewer-test-", ".png", directory).also { file ->
            files += file
            val bitmap = Bitmap.createBitmap(32, 48, Bitmap.Config.ARGB_8888)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }

    private fun uri(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)

    private fun viewIntent(file: File) = Intent(Intent.ACTION_VIEW).apply {
        setClass(context, ExternalMediaActivity::class.java)
        setDataAndType(uri(file), "image/png")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun sendIntent(uri: Uri? = null) = Intent(Intent.ACTION_SEND).apply {
        setClass(context, ExternalMediaActivity::class.java)
        type = "image/png"
        if (uri != null) putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun awaitMedia(file: File) {
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasTestTag("viewer_media") and hasContentDescription(file.name)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("viewer_media").assertContentDescriptionEquals(file.name)
    }

    @After
    fun cleanUp() {
        files.forEach { it.delete() }
    }

    @Test
    fun opensContentUriWithInformationAndWithoutGalleryManagementActions() {
        val file = photo()
        ActivityScenario.launch<ExternalMediaActivity>(viewIntent(file)).use {
            awaitMedia(file)
            compose.onNodeWithContentDescription("Tags").assertDoesNotExist()
            compose.onNodeWithContentDescription("Delete").assertDoesNotExist()
            compose.onNodeWithContentDescription("File actions").assertDoesNotExist()
            compose.onNodeWithContentDescription("Share media").assertIsDisplayed()
            compose.onNodeWithText("Allow photo and video access").assertDoesNotExist()
            compose.onNodeWithTag("viewer_media").performTouchInput {
                swipeUp(startY = height * 0.65f, endY = height * 0.30f)
            }
            compose.onNodeWithText("image/png").assertIsDisplayed()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("32 × 48 px").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("32 × 48 px").assertIsDisplayed()
            compose.onNodeWithText("Done").performClick()
            compose.onNodeWithContentDescription("Back").performClick()
        }
    }

    @Test
    fun anotherAppsTemporaryReadGrantOpensTheFileAndBackReturnsToTheCaller() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val name = "caller-photo-${System.nanoTime()}.png"
        val uri = Uri.parse("content://cum.nkds.naar.test.externalmedia/$name")
        assertThrows(SecurityException::class.java) { context.contentResolver.openAssetFileDescriptor(uri, "r")?.close() }
        context.startActivity(Intent().apply {
            setClassName(instrumentation.context.packageName, TestMediaCallerActivity::class.java.name)
            putExtra("uri", uri.toString())
            putExtra("viewerPackage", context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        })
        try {
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasTestTag("viewer_media") and hasContentDescription(name))
                    .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
            context.contentResolver.openAssetFileDescriptor(uri, "r").use { assertNotNull(it) }
            compose.onNodeWithTag("viewer_media").performTouchInput {
                swipeUp(startY = height * 0.65f, endY = height * 0.30f)
            }
            compose.waitUntil(10_000) { compose.onAllNodesWithText("32 × 48 px").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("32 × 48 px").assertIsDisplayed()
            compose.onNodeWithText("Done").performClick()
            compose.onNodeWithContentDescription("Back").performClick()
            fun containsCaller(node: AccessibilityNodeInfo): Boolean {
                if (node.text?.toString() == "External media caller") return true
                return (0 until node.childCount).any { node.getChild(it)?.let(::containsCaller) == true }
            }
            compose.waitUntil(10_000) { instrumentation.uiAutomation.rootInActiveWindow?.let(::containsCaller) == true }
        } finally {
            instrumentation.uiAutomation.injectInputEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK), true)
            instrumentation.uiAutomation.injectInputEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK), true)
        }
    }

    @Test
    fun sharedCollectionKeepsTheSelectedPageAfterActivityRecreation() {
        val first = photo()
        val second = photo()
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            setClass(context, ExternalMediaActivity::class.java)
            type = "image/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(uri(first), uri(second)))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ActivityScenario.launch<ExternalMediaActivity>(intent).use { scenario ->
            awaitMedia(first)
            compose.onNodeWithText("1 of 2").assertDoesNotExist()
            compose.onRoot().performTouchInput { swipeLeft() }
            awaitMedia(second)
            compose.onNodeWithText("2 of 2").assertDoesNotExist()
            scenario.recreate()
            awaitMedia(second)
            compose.onNodeWithText("2 of 2").assertDoesNotExist()
        }
    }

    @Test
    fun newIntentReplacesTheCollectionAndSurvivesRecreation() {
        val first = photo()
        val second = photo()
        // ActivityScenario matches lifecycle events by action/data/type; change the stream extra
        // so it can keep tracking the activity after onNewIntent updates Activity.intent.
        ActivityScenario.launch<ExternalMediaActivity>(sendIntent(uri(first))).use { scenario ->
            awaitMedia(first)
            scenario.onActivity { activity ->
                activity.startActivity(sendIntent(uri(second)).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP))
            }
            awaitMedia(second)
            compose.onNode(hasTestTag("viewer_media") and hasContentDescription(first.name)).assertDoesNotExist()
            scenario.recreate()
            awaitMedia(second)
            compose.onNodeWithText("1 of 1").assertDoesNotExist()
        }
    }

    @Test
    fun missingAndUnsupportedInputShowsAnErrorAndCanBeClosed() {
        val intent = sendIntent()
        ActivityScenario.launch<ExternalMediaActivity>(intent).use { scenario ->
            val error = context.getString(R.string.external_media_error)
            compose.waitUntil(10_000) { compose.onAllNodesWithText(error).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(error).assertIsDisplayed()
            scenario.onActivity { activity ->
                activity.startActivity(sendIntent(Uri.parse("https://example.com/media.jpg")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                })
            }
            compose.onNodeWithText(error).assertIsDisplayed()
            compose.onNodeWithContentDescription("Back").performClick()
            scenario.onActivity { assertTrue(it.isFinishing) }
        }
    }
}
