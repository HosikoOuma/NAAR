package cum.nkds.naar.data.history

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.GalleryPreferences
import cum.nkds.naar.data.MediaType
import cum.nkds.naar.ui.gallery.GalleryUiState
import cum.nkds.naar.ui.gallery.withHiddenFolders
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class MediaHistoryRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "history-test-${UUID.randomUUID()}"
    private val storage = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    private val preferences = GalleryPreferences(storage)

    @After
    fun cleanUp() {
        context.deleteSharedPreferences(name)
        context.deleteDatabase(name)
    }

    @Test
    fun revisitsMoveToTheTopWithoutDuplicatesAndSurviveReopening() = runBlocking {
        preferences.setSaveViewingHistory(true)
        var database = Room.databaseBuilder(context, MediaHistoryDatabase::class.java, name).build()
        try {
            var repository = MediaHistoryRepository(database, preferences)
            val photo = media(1)
            val video = media(2).copy(type = MediaType.Video, mimeType = "video/mp4")
            repository.record(photo, 100)
            repository.record(video, 200)
            repository.record(photo, 300)
            assertEquals(listOf(photo.key, video.key), repository.entries.first().map { it.mediaKey })
            database.close()
            database = Room.databaseBuilder(context, MediaHistoryDatabase::class.java, name).build()
            repository = MediaHistoryRepository(database, GalleryPreferences(storage))
            val restored = repository.entries.first()
            assertEquals(listOf(photo.key, video.key), restored.map { it.mediaKey })
            assertEquals(listOf(300L, 200L), restored.map { it.lastViewedAt })
            assertEquals(photo.storeVersion, restored.first().storeVersion)
            assertEquals(photo.generationAdded, restored.first().generationAdded)

            repository.clear()
            database.close()
            database = Room.databaseBuilder(context, MediaHistoryDatabase::class.java, name).build()
            assertTrue(database.history().observeEntries().first().isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun disablingHistoryKeepsExistingEntriesAndSkipsNewViewsIncludingTrash() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, MediaHistoryDatabase::class.java).build()
        try {
            val repository = MediaHistoryRepository(database, preferences)
            assertFalse(preferences.saveViewingHistory.value)
            repository.record(media(1), 50)
            assertTrue(repository.entries.first().isEmpty())
            preferences.setSaveViewingHistory(true)
            assertTrue(GalleryPreferences(storage).saveViewingHistory.value)
            repository.record(media(1), 100)
            preferences.setSaveViewingHistory(false)
            assertFalse(GalleryPreferences(storage).saveViewingHistory.value)
            repository.record(media(1), 200)
            repository.record(media(2), 200)
            assertEquals(listOf(MediaHistoryEntry(media(1).key, 100, "store", 1)), repository.entries.first())
            preferences.setSaveViewingHistory(true)
            repository.record(media(2).copy(isTrashed = true), 300)
            assertEquals(1, repository.entries.first().size)
            repository.record(media(2), 400)
            assertEquals(listOf(media(2).key, media(1).key), repository.entries.first().map { it.mediaKey })
        } finally {
            database.close()
        }
    }

    @Test
    fun hiddenTrashedMissingAndReplacedFilesDoNotAppearAndCanReturnWhenAvailable() {
        val photos = (1L..5L).map { media(it) }
        val entries = photos.map { MediaHistoryEntry(it.key, 100 - it.id, it.storeVersion, it.generationAdded) }
        val state = GalleryUiState(
            hasPermission = true,
            media = listOf(photos[0], photos[1].copy(albumId = "hidden"), photos[2].copy(isTrashed = true), photos[4].copy(generationAdded = 55)),
        ).withHiddenFolders(setOf("hidden"))
        assertEquals(listOf(photos[0]), entries.availableMedia(state.media).map { it.media })
        assertEquals(photos, entries.availableMedia(photos).map { it.media })
        assertTrue(entries.availableMedia(emptyList()).isEmpty())
        assertTrue(entries.availableMedia(listOf(photos[0].copy(storeVersion = "rebuilt"))).isEmpty())
    }

    private fun media(id: Long) = GalleryMedia(
        id = id, uri = Uri.parse("content://media/external/images/media/$id"), displayName = "$id.jpg",
        dateTaken = 100 - id, width = 32, height = 48, albumName = "Tests", albumId = "tests",
        type = MediaType.Image, mimeType = "image/jpeg", storeVersion = "store", generationAdded = id,
    )
}
