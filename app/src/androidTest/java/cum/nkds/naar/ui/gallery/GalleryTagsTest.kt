package cum.nkds.naar.ui.gallery

import android.app.Application
import android.net.Uri
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaAccess
import cum.nkds.naar.data.MediaCatalogue
import cum.nkds.naar.data.MediaType
import cum.nkds.naar.data.tags.TagDatabase
import cum.nkds.naar.data.tags.TagRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class GalleryTagsTest {
    @Test fun tagsPersistAcrossViewModelsAndNeverRescanTheCatalogue() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        val db = Room.inMemoryDatabaseBuilder(app, TagDatabase::class.java).build()
        val repository = TagRepository(db)
        val queries = AtomicInteger()
        val media = GalleryMedia(
            id = 1, uri = Uri.parse("content://media/external_primary/images/media/1"), displayName = "test.jpg",
            dateTaken = 1, width = 1, height = 1, albumName = "Tests", albumId = "tests",
            type = MediaType.Image, mimeType = "image/jpeg", volumeName = "external_primary",
            relativePath = "Tests/", sizeBytes = 10, storeVersion = "test-store", generationAdded = 1,
        )
        val trashedMedia = media.copy(
            id = 2,
            uri = Uri.parse("content://media/external_primary/images/media/2"),
            isTrashed = true,
        )
        val catalogue = object : MediaCatalogue {
            override suspend fun getMedia(access: MediaAccess): List<GalleryMedia> {
                queries.incrementAndGet()
                return listOf(media)
            }

            override suspend fun getTrashedMedia(access: MediaAccess): List<GalleryMedia> = listOf(trashedMedia)
        }
        val store = ViewModelStore()
        try {
            var vm = withContext(Dispatchers.Main) { GalleryViewModel(app, catalogue, repository).also { store.put("gallery", it) } }
            var collector = launch { vm.uiState.collect {} }
            suspend fun await(stage: String, predicate: (GalleryUiState) -> Boolean): GalleryUiState = try {
                // Room startup and UI dispatch can exceed 10 seconds on the software emulator.
                withTimeout(60_000) {
                    vm.uiState.first {
                        check(it.tagError == null) { "$stage: ${it.tagError}" }
                        predicate(it)
                    }
                }
            } catch (timeout: TimeoutCancellationException) {
                throw AssertionError("Timed out at $stage; current state: ${vm.uiState.value}", timeout)
            }
            withContext(Dispatchers.Main) { vm.onPermissionChanged(MediaAccess(images = true)) }
            await("initial catalogue") {
                it.media == listOf(media) && it.trashedMedia == listOf(trashedMedia) && !it.hasTrashError
            }
            withContext(Dispatchers.Main) { vm.createTag("Saved") }
            val tag = await("create tag") { it.tags.size == 1 }.tags.single()
            withContext(Dispatchers.Main) { vm.setTag(media, tag.id, true); vm.selectTag(tag.id) }
            await("assign tag and filter") { it.visibleMedia.size == 1 && tag.id in it.mediaTags[media.key].orEmpty() }
            assertEquals(1, queries.get())
            withContext(Dispatchers.Main) { vm.onPermissionChanged(MediaAccess()) }
            await("revoke media access") { !it.hasPermission }
            assertEquals(1, repository.snapshot().assignments.size)
            collector.cancel()
            withContext(Dispatchers.Main) { store.clear() }
            vm = withContext(Dispatchers.Main) { GalleryViewModel(app, catalogue, repository).also { store.put("gallery", it) } }
            collector = launch { vm.uiState.collect {} }
            withContext(Dispatchers.Main) { vm.onPermissionChanged(MediaAccess(images = true)) }
            await("restore view model") { tag.id in it.mediaTags[media.key].orEmpty() }
            assertEquals(2, queries.get())
            withContext(Dispatchers.Main) { vm.selectTag(tag.id); vm.setTag(media, tag.id, false) }
            await("unassign tag") { it.selectedTagId == tag.id && it.visibleMedia.isEmpty() && it.mediaTags[media.key].isNullOrEmpty() }
            assertTrue(repository.snapshot().assignments.isEmpty())
            assertEquals(2, queries.get())
            withContext(Dispatchers.Main) { vm.setTag(media, tag.id, true) }
            await("reassign tag") { tag.id in it.mediaTags[media.key].orEmpty() }
            withContext(Dispatchers.Main) { vm.deleteTag(tag.id) }
            await("delete tag and reset filter") { it.tags.isEmpty() && it.selectedTagId == null && it.visibleMedia == listOf(media) && it.mediaTags[media.key].isNullOrEmpty() }
            assertTrue(repository.snapshot().assignments.isEmpty())
            assertEquals(1, repository.snapshot().media.size)
            assertEquals(2, queries.get())
            collector.cancel()
        } finally {
            withContext(Dispatchers.Main) { store.clear() }
            db.close()
        }
    }
}
