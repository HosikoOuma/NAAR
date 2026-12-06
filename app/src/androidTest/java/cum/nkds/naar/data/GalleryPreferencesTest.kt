package cum.nkds.naar.data

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

class GalleryPreferencesTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "hidden-folders-test-${UUID.randomUUID()}"
    private val storage = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    @After
    fun cleanUp() {
        context.deleteSharedPreferences(name)
    }

    @Test
    fun folderVisibilityPersistsWithoutChangingOtherPreferences() {
        val preferences = GalleryPreferences(storage)
        assertEquals(emptySet<String>(), preferences.hiddenFolderIds.value)
        preferences.setGridColumns(4)
        preferences.setFolderHidden("external_primary:DCIM/Camera/", true)
        preferences.setFolderHidden("external_primary:Pictures/Private/", true)
        preferences.setFolderHidden("external_primary:DCIM/Camera/", false)

        val restored = GalleryPreferences(storage)
        assertEquals(setOf("external_primary:Pictures/Private/"), restored.hiddenFolderIds.value)
        assertEquals(4, restored.gridColumns.value)
    }

    @Test
    fun inversionTogglesEachListedFolderOnceAndPreservesUnavailableFolders() {
        val preferences = GalleryPreferences(storage)
        preferences.setFolderHidden("card:Pictures/Offline/", true)
        preferences.setFolderHidden("external_primary:DCIM/Camera/", true)
        val folders = listOf("external_primary:DCIM/Camera/", "card:DCIM/Camera/", "card:DCIM/Camera/")

        preferences.invertHiddenFolders(folders)
        assertEquals(
            setOf("card:Pictures/Offline/", "card:DCIM/Camera/"),
            preferences.hiddenFolderIds.value,
        )
        preferences.invertHiddenFolders(folders)
        assertEquals(
            setOf("card:Pictures/Offline/", "external_primary:DCIM/Camera/"),
            GalleryPreferences(storage).hiddenFolderIds.value,
        )
        preferences.invertHiddenFolders(emptyList())
        assertEquals(2, preferences.hiddenFolderIds.value.size)
    }
}
