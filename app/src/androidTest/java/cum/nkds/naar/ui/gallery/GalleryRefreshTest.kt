package cum.nkds.naar.ui.gallery

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.GalleryPreferences
import cum.nkds.naar.data.MediaAccess
import cum.nkds.naar.data.MediaCatalogue
import cum.nkds.naar.data.MediaType
import cum.nkds.naar.data.tags.TagDatabase
import cum.nkds.naar.data.tags.TagRepository
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class GalleryRefreshTest {
    @Test
    fun returningToTheAppReloadsSavedAndRemovedMediaWithTheSamePermissions() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        val preferenceName = "gallery-refresh-${UUID.randomUUID()}"
        val preferences = GalleryPreferences(app.getSharedPreferences(preferenceName, Context.MODE_PRIVATE))
        val database = Room.inMemoryDatabaseBuilder(app, TagDatabase::class.java).build()
        val store = ViewModelStore()
        val existing = media(1)
        val saved = media(2).copy(dateTaken = 1, dateAdded = 200)
        val catalogueContents = AtomicReference(listOf(existing))
        val queries = AtomicInteger()
        val catalogue = MediaCatalogue {
            queries.incrementAndGet()
            catalogueContents.get()
        }
        try {
            val model = withContext(Dispatchers.Main) {
                GalleryViewModel(app, catalogue, TagRepository(database), preferences).also { store.put("gallery", it) }
            }
            val collector = launch { model.uiState.collect {} }
            try {
                suspend fun await(expected: List<GalleryMedia>) = withTimeout(30_000) {
                    model.uiState.first { it.hasPermission && !it.isLoading && it.media == expected }
                }
                val access = MediaAccess(images = true, videos = true)
                withContext(Dispatchers.Main) { model.onAppResumed(access) }
                await(listOf(existing))
                assertEquals(1, queries.get())

                // Simulate another app saving a video while NAAR receives no change notification.
                catalogueContents.set(listOf(saved, existing))
                withContext(Dispatchers.Main) { model.onAppResumed(access) }
                await(listOf(saved, existing))
                assertEquals(2, queries.get())

                catalogueContents.set(listOf(saved))
                withContext(Dispatchers.Main) { model.onAppResumed(access) }
                await(listOf(saved))
                assertEquals(3, queries.get())

                withContext(Dispatchers.Main) { model.onAppResumed(MediaAccess()) }
                withTimeout(30_000) { model.uiState.first { !it.hasPermission && it.media.isEmpty() } }
                assertEquals(3, queries.get())
            } finally {
                collector.cancel()
            }
        } finally {
            withContext(Dispatchers.Main) { store.clear() }
            database.close()
            app.deleteSharedPreferences(preferenceName)
        }
    }

    private fun media(id: Long) = GalleryMedia(
        id = id,
        uri = Uri.parse("content://gallery-refresh/$id"),
        displayName = "$id.mp4",
        dateTaken = id,
        width = 320,
        height = 240,
        albumName = "Downloads",
        albumId = "downloads",
        type = MediaType.Video,
        mimeType = "video/mp4",
        volumeName = "external_primary",
        relativePath = "Download/",
    )
}
