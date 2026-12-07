package cum.nkds.naar.data

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShufflePreferencesTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "shuffle-test-${UUID.randomUUID()}"
    private val storage = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    @After
    fun cleanUp() {
        context.deleteSharedPreferences(name)
    }

    @Test
    fun shuffleIsHiddenByDefaultAndItsVisibilityPersists() {
        val preferences = GalleryPreferences(storage)
        assertFalse(preferences.showShuffleButton.value)
        preferences.setGridColumns(3)
        preferences.setShowShuffleButton(true)
        assertTrue(preferences.showShuffleButton.value)

        val restored = GalleryPreferences(storage)
        assertTrue(restored.showShuffleButton.value)
        assertEquals(3, restored.gridColumns.value)
        restored.setShowShuffleButton(false)
        assertFalse(GalleryPreferences(storage).showShuffleButton.value)
    }
}
