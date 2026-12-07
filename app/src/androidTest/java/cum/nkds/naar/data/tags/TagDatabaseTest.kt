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

    @Test fun deletingATagRemovesEveryAssignmentAndKeepsOtherUserData() = runBlocking {
        val name = "test-delete-tag-${UUID.randomUUID()}.db"
        var db = Room.databaseBuilder(context, TagDatabase::class.java, name).build()
        try {
            val removed = Tag(name = "Cat", displayOrder = 0)
            val kept = Tag(name = "cat", displayOrder = 1)
            val unused = Tag(name = "unused", displayOrder = 2)
            val media = listOf(
                MediaReference(displayName = "available.jpg"),
                MediaReference(originalPath = "/storage/emulated/0/missing.jpg", displayName = "missing.jpg"),
            )
            db.withTransaction {
                db.tags().insertTags(listOf(removed, kept, unused))
                db.tags().insertMedia(media)
                db.tags().insertAssignments(media.map { MediaTag(it.id, removed.id) } + MediaTag(media[0].id, kept.id))
            }
            val repository = TagRepository(db)
            repository.deleteTag(removed.id)
            repository.deleteTag(removed.id)
            db.close()
            db = Room.databaseBuilder(context, TagDatabase::class.java, name).build()
            val after = TagRepository(db).snapshot()
            assertEquals(listOf(kept, unused), after.tags)
            assertEquals(media.toSet(), after.media.toSet())
            assertEquals(listOf(MediaTag(media[0].id, kept.id)), after.assignments)
            TagRepository(db).deleteTag(unused.id)
            assertEquals(listOf(kept), db.tags().tags())
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun renamingAndReorderingTagsPreservesTheirAssignments() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, TagDatabase::class.java).build()
        try {
            val first = Tag(name = "First", displayOrder = 0)
            val second = Tag(name = "Second", displayOrder = 1)
            val third = Tag(name = "Third", displayOrder = 2)
            val media = MediaReference(displayName = "photo.jpg")
            db.withTransaction {
                db.tags().insertTags(listOf(first, second, third))
                db.tags().insertMedia(listOf(media))
                db.tags().insertAssignments(listOf(MediaTag(media.id, second.id)))
            }
            val repository = TagRepository(db)

            repository.renameTag(second.id, "Renamed")
            try {
                repository.renameTag(first.id, "Renamed")
                fail("Expected duplicate names to be rejected")
            } catch (_: TagEditException) {
                assertEquals("Renamed", repository.snapshot().tags.first { it.id == second.id }.name)
            }

            repository.moveTag(third.id, -1)
            assertEquals(listOf(first.id, third.id, second.id), repository.snapshot().tags.map { it.id })
            repository.moveTag(first.id, -1) // Moving past the first position is a no-op.
            assertEquals(listOf(first.id, third.id, second.id), repository.snapshot().tags.map { it.id })
            val afterMove = repository.snapshot()
            assertEquals(listOf(0L, 1L, 2L), afterMove.tags.map { it.displayOrder })
            assertEquals(listOf(MediaTag(media.id, second.id)), afterMove.assignments)
        } finally {
            db.close()
        }
    }

    @Test fun batchTaggingUpdatesAllMediaAndRollsBackIfAnyTargetIsInvalid() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, TagDatabase::class.java).build()
        try {
            val tag = Tag(name = "Batch", displayOrder = 0)
            db.tags().insertTags(listOf(tag))
            val targets = (1L..3L).map { id ->
                IndexedMedia(
                    key = "media-$id", location = MediaLocation("external_primary", "Tests/", "$id.jpg"),
                    type = "image", storeId = id, storeVersion = "test", generationAdded = id,
                    sizeBytes = 100, mimeType = "image/jpeg",
                )
            }
            val index = MediaIndex(targets)
            val repository = TagRepository(db)
            repository.setTags(targets + targets.first(), index, tag.id, true)
            assertEquals(3, repository.snapshot().assignments.size)
            repository.setTags(targets.take(2), index, tag.id, false)
            assertEquals(1, repository.snapshot().assignments.size)
            val before = repository.snapshot()
            val invalid = targets[1].copy(key = "invalid", location = null)
            try {
                repository.setTags(listOf(targets[0], invalid), index, tag.id, true)
                fail("Expected an invalid storage location to reject the whole batch")
            } catch (_: IllegalArgumentException) {
                assertEquals(before, repository.snapshot())
            }
        } finally {
            db.close()
        }
    }
}
