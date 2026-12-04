package cum.nkds.naar.data.tags

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test

class BackupImporterTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun database() = Room.inMemoryDatabaseBuilder(context, TagDatabase::class.java).build()
    private fun backup() = BackupCodec.read("""{
        "allTags":["Cat","cat","unused"],
        "tagsMap":{
            "/storage/emulated/0/A/same.jpg":["Cat"],
            "/storage/emulated/0/B/same.jpg":["cat"],
            "/storage/emulated/0/Missing/same.jpg":["Cat","cat"]
        }
    }""".reader())
    private fun index() = MediaIndex(listOf("A/", "B/").mapIndexed { number, folder ->
        IndexedMedia("uri:$number", MediaLocation("external_primary", folder, "same.jpg"), "Image", number.toLong(), "version", 1, 10, "image/jpeg")
    })

    @Test fun importIsAdditiveIdempotentAndDoesNotMixIdenticalNames() = runBlocking {
        val db = database()
        try {
            val repository = TagRepository(db)
            repository.createTag("existing")
            val original = repository.snapshot().tags.single()
            repository.setTag(index().media[0], index(), original.id, true)
            val importer = BackupImporter(db)
            val first = importer.merge(backup(), index())
            assertEquals(3, first.addedTags)
            assertEquals(2, first.addedReferences)
            assertEquals(1, first.existingReferences)
            assertEquals(4, first.addedAssignments)
            assertEquals(1, first.unmatchedReferences)
            val snapshot = repository.snapshot()
            val projection = TagProjection.build(snapshot, index())
            val cat = snapshot.tags.single { it.name == "Cat" }.id
            val lowerCat = snapshot.tags.single { it.name == "cat" }.id
            assertEquals(setOf(original.id, cat), projection.assignmentsByMedia["uri:0"])
            assertEquals(setOf(lowerCat), projection.assignmentsByMedia["uri:1"])
            val second = importer.merge(backup(), index())
            assertEquals(0, second.addedTags)
            assertEquals(0, second.addedReferences)
            assertEquals(0, second.addedAssignments)
            assertEquals(4, second.existingAssignments)
            assertEquals(snapshot, repository.snapshot())
            repository.reconcile(MediaIndex(emptyList()))
            assertEquals(snapshot, repository.snapshot())
            assertEquals(listOf("existing", "Cat", "cat", "unused"), snapshot.tags.map { it.name })
        } finally { db.close() }
    }

    @Test fun realJobCancellationAfterAWriteRollsBackAndKeepsExistingData() = runBlocking {
        val db = database()
        try {
            val repository = TagRepository(db)
            repository.createTag("original")
            val original = repository.snapshot()
            val media = (0 until 2_000).map { MediaReference(displayName = "$it.jpg") }
            val tag = Tag(name = "new", displayOrder = 0)
            val input = TagBackup(TagSnapshot(listOf(tag), media, media.map { MediaTag(it.id, tag.id) }))
            val operation = async(Dispatchers.Default) {
                val job = currentCoroutineContext().job
                BackupImporter(db).merge(input, MediaIndex(emptyList())) { _, _ -> job.cancel() }
            }
            try { operation.await(); fail("Expected cancellation") } catch (_: CancellationException) { }
            assertEquals(original, repository.snapshot())
        } finally { db.close() }
    }

    @Test fun badJsonCannotModifyTheDatabase() = runBlocking {
        val db = database()
        try {
            val repository = TagRepository(db)
            BackupImporter(db).merge(backup(), index())
            val before = repository.snapshot()
            try {
                val invalid = BackupCodec.read("""{"allTags":["bad"],"tagsMap":{"/bad.jpg":["undeclared"]}}""".reader())
                BackupImporter(db).merge(invalid, index())
                fail("Expected validation error")
            } catch (_: IllegalArgumentException) { }
            assertEquals(before, repository.snapshot())
        } finally { db.close() }
    }
}
