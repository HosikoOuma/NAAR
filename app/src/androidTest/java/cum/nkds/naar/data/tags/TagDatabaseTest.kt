package cum.nkds.naar.data.tags

import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class TagDatabaseTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun assignmentsAreUniqueAndSurviveReopeningWithoutMediaPermission() = runBlocking {
        val name = "test-tags-${UUID.randomUUID()}.db"
        var db = Room.databaseBuilder(context, TagDatabase::class.java, name).build()
        try {
            val used = Tag(name = "Cat", displayOrder = 0)
            val unused = Tag(name = "cat", displayOrder = 1)
            val media = MediaReference(originalPath = "/storage/emulated/0/missing.jpg", displayName = "missing.jpg")
            val link = MediaTag(media.id, used.id)
            db.withTransaction {
                db.tags().insertTags(listOf(used, unused))
                db.tags().insertMedia(listOf(media))
                db.tags().insertAssignments(listOf(link, link))
            }
            db.close()
            db = Room.databaseBuilder(context, TagDatabase::class.java, name).build()
            assertEquals(listOf("Cat", "cat"), db.tags().tags().map { it.name })
            assertEquals(listOf(media), db.tags().media())
            assertEquals(listOf(link), db.tags().assignments())
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun cancellationRollsBackTheWholeTransaction() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, TagDatabase::class.java).build()
        try {
            val original = Tag(name = "existing", displayOrder = 0)
            db.tags().insertTags(listOf(original))
            try {
                db.withTransaction {
                    db.tags().insertTags(listOf(Tag(name = "cancelled", displayOrder = 1)))
                    throw CancellationException("Synthetic cancellation")
                }
                fail("Expected cancellation")
            } catch (_: CancellationException) {
                assertEquals(listOf(original), db.tags().tags())
            }
        } finally {
            db.close()
        }
    }
}
