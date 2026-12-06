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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

class HiddenFoldersViewModelTest {
    @Test
    fun hidingAndInvertingUpdateAllCollectionsWithoutRescanningOrLosingTags() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        val preferenceName = "hidden-folders-vm-test-${UUID.randomUUID()}"
        val storage = app.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
        val preferences = GalleryPreferences(storage)
        val db = Room.inMemoryDatabaseBuilder(app, TagDatabase::class.java).build()
        val tags = TagRepository(db)
        val queries = AtomicInteger()
        val camera = media(1, "external_primary", "DCIM/Camera/")
        val cardCamera = media(2, "sd-card", "DCIM/Camera/")
        val trashed = media(3, "external_primary", "DCIM/Camera/").copy(isTrashed = true)
        val trashOnly = media(4, "external_primary", "Pictures/Old/").copy(isTrashed = true)
        val catalogue = object : MediaCatalogue {
            override suspend fun getMedia(access: MediaAccess): List<GalleryMedia> {
                queries.incrementAndGet()
                return listOf(camera, cardCamera)
            }

            override suspend fun getTrashedMedia(access: MediaAccess) = listOf(trashed, trashOnly)
        }
        val store = ViewModelStore()
        try {
            var vm = withContext(Dispatchers.Main) {
                GalleryViewModel(app, catalogue, tags, preferences).also { store.put("gallery", it) }
            }
            var collector = launch { vm.uiState.collect {} }
            suspend fun await(predicate: (GalleryUiState) -> Boolean) = withTimeout(30_000) {
                vm.uiState.first {
                    check(it.tagError == null) { it.tagError.orEmpty() }
                    predicate(it)
                }
            }
            withContext(Dispatchers.Main) { vm.onPermissionChanged(MediaAccess(images = true)) }
            await { it.media.size == 2 && it.trashedMedia.size == 2 }
            withContext(Dispatchers.Main) { vm.createTag("Saved") }
            val tag = await { it.tags.size == 1 }.tags.single()
            withContext(Dispatchers.Main) {
                vm.setTag(camera, tag.id, true)
                vm.selectTag(tag.id)
            }
            await { it.visibleMedia == listOf(camera) }

            withContext(Dispatchers.Main) { vm.setFolderHidden(camera.folderId, true) }
            val hidden = await { it.media == listOf(cardCamera) && it.visibleMedia.isEmpty() }
            assertEquals(listOf(cardCamera.folderId), hidden.albums.map { it.id })
            assertEquals(listOf(trashOnly), hidden.trashedMedia)
            assertEquals(3, hidden.availableFolders.size)
            assertTrue(tag.id in hidden.mediaTags[camera.key].orEmpty())
            assertEquals(1, tags.snapshot().assignments.size)
            assertEquals(1, queries.get())

            withContext(Dispatchers.Main) { vm.invertHiddenFolders(hidden.availableFolders.map { it.id }) }
            await { it.media == listOf(camera) && it.trashedMedia == listOf(trashed) && it.visibleMedia == listOf(camera) }
            assertEquals(1, queries.get())
            collector.cancel()
            withContext(Dispatchers.Main) { store.clear() }

            vm = withContext(Dispatchers.Main) {
                GalleryViewModel(app, catalogue, tags, GalleryPreferences(storage)).also { store.put("gallery", it) }
            }
            assertEquals(setOf(cardCamera.folderId, trashOnly.folderId), vm.uiState.value.hiddenFolderIds)
            collector = launch { vm.uiState.collect {} }
            withContext(Dispatchers.Main) { vm.onPermissionChanged(MediaAccess(images = true)) }
            await { it.media == listOf(camera) && tag.id in it.mediaTags[camera.key].orEmpty() }
            assertEquals(2, queries.get())
            assertEquals(1, tags.snapshot().assignments.size)
            withContext(Dispatchers.Main) {
                vm.invertHiddenFolders(listOf(cardCamera.folderId, trashOnly.folderId))
            }
            await { it.media.size == 2 && it.trashedMedia.size == 2 && it.hiddenFolderIds.isEmpty() }
            assertEquals(2, queries.get())
            collector.cancel()
        } finally {
            withContext(Dispatchers.Main) { store.clear() }
            db.close()
            app.deleteSharedPreferences(preferenceName)
        }
    }

    private fun media(id: Long, volume: String, path: String) = GalleryMedia(
        id = id,
        uri = Uri.parse("content://media/$volume/images/media/$id"),
        displayName = "$id.jpg",
        dateTaken = 100 - id,
        width = 1,
        height = 1,
        albumName = path.trimEnd('/').substringAfterLast('/'),
        albumId = path,
        type = MediaType.Image,
        mimeType = "image/jpeg",
        volumeName = volume,
        relativePath = path,
        sizeBytes = 10,
        storeVersion = "test-store",
        generationAdded = id,
    )
}
