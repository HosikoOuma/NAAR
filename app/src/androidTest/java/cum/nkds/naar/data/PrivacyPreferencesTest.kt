package cum.nkds.naar.data

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class PrivacyPreferencesTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "privacy-preferences-test-${UUID.randomUUID()}"
    private val storage = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    @After
    fun cleanUp() {
        context.deleteSharedPreferences(name)
    }

    @Test
    fun blurSettingsPersistIndependently() {
        val preferences = GalleryPreferences(storage)
        preferences.setBlurPreviews(true)
        preferences.setBlurFolders(false)
        preferences.setBlurTrash(true)
        preferences.setFolderBlurred("external_primary:Pictures/Private/", true)

        val restored = GalleryPreferences(storage)
        assertTrue(restored.blurPreviews.value)
        assertEquals(false, restored.blurFolders.value)
        assertTrue(restored.blurTrash.value)
        assertEquals(setOf("external_primary:Pictures/Private/"), restored.blurredFolderIds.value)
    }
}
