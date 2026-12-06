package cum.nkds.naar.data.tags

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class TagRelocationTest {
    @Test fun explicitCrossVolumeMoveKeepsAssignmentsOnTheNewRow() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, TagDatabase::class.java).build()
        try {
            val repository = TagRepository(database)
            repository.createTag("Test tag")
            val tag = repository.snapshot().tags.single()
            val source = IndexedMedia("old", MediaLocation("external_primary", "DCIM/Source/", "photo.jpg"),
                "Image", 10, "version", 10, 123, "image/jpeg", "installation")
            repository.setTag(source, MediaIndex(listOf(source), "installation"), tag.id, true)
            val destination = source.copy(key = "new", storeId = 42, generationAdded = 42,
                location = MediaLocation("sdcard", "DCIM/Destination/", "photo (1).jpg"))
            repository.relocate(source, destination)
            val snapshot = repository.snapshot()
            val projection = TagProjection.build(snapshot, MediaIndex(listOf(destination), "installation"))
            assertEquals(setOf(tag.id), projection.assignmentsByMedia["new"])
            assertEquals(1, snapshot.assignments.size)
            assertEquals(destination.location, snapshot.media.single().location())
            val reusedPath = source.copy(key = "unrelated", storeId = 99, generationAdded = 99)
            assertTrue(TagProjection.build(snapshot, MediaIndex(listOf(reusedPath), "installation")).assignmentsByMedia.isEmpty())
        } finally { database.close() }
    }
}
