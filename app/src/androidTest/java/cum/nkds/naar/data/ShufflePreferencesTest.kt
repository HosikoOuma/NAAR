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
    fun shuffleIsShownByDefaultAndItsVisibilityPersists() {
        val preferences = GalleryPreferences(storage)
        assertTrue(preferences.showShuffleButton.value)
        preferences.setGridColumns(3)
        preferences.setShowShuffleButton(false)
        assertFalse(preferences.showShuffleButton.value)

        val restored = GalleryPreferences(storage)
        assertFalse(restored.showShuffleButton.value)
        assertEquals(3, restored.gridColumns.value)
        restored.setShowShuffleButton(true)
        assertTrue(GalleryPreferences(storage).showShuffleButton.value)
    }
}
