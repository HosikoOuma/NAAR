package cum.nkds.naar.data.tags

import android.os.Looper
import android.net.Uri
import android.util.Log
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test
import java.io.StringWriter
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class BackupRestoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun database() = Room.inMemoryDatabaseBuilder(context, TagDatabase::class.java).build()

    @Test fun exportRestoresIntoAnEmptyDatabaseAndRepeatRestoreIsIdempotent() = runBlocking<Unit> {
        val first = database()
        val second = database()
        try {
            val backup = BackupCodec.read("""{
                "allTags":["Used","used","unused"],
                "tagsMap":{"/storage/emulated/0/A/a.jpg":["Used","used"],"/storage/emulated/0/Missing/a.jpg":["used"]}
            }""".reader())
            BackupImporter(first).merge(backup, MediaIndex(emptyList()))
            val snapshot = TagRepository(first).snapshot()
            val output = StringWriter()
            BackupCodec.write(snapshot, output)
            val restored = BackupCodec.read(output.toString().reader())
            val importer = BackupImporter(second)
            val report = importer.merge(restored, MediaIndex(emptyList()))
            assertEquals(2, report.unmatchedReferences)
            assertEquals(snapshot, TagRepository(second).snapshot())
            importer.merge(restored, MediaIndex(emptyList()))
            assertEquals(snapshot, TagRepository(second).snapshot())
            // Importing the original old format after restoring its versioned export is safe too.
            assertEquals(0, importer.merge(backup, MediaIndex(emptyList())).addedAssignments)
            assertEquals(snapshot, TagRepository(second).snapshot())
        } finally { first.close(); second.close() }
    }

    @Test fun largeImportKeepsMainThreadResponsive() = runBlocking<Unit> {
        val db = database()
        val restoredDb = database()
        val document = File.createTempFile("large-database-backup-test-", ".json", context.cacheDir)
        val ticks = AtomicInteger()
        val heartbeat = launch(Dispatchers.Main) { while (true) { ticks.incrementAndGet(); delay(16) } }
        try {
            val started = System.nanoTime()
            val import = async(Dispatchers.Default) {
                val names = (0 until 44).joinToString(",") { "\"tag_$it\"" }
                val paths = (0 until 15_809).joinToString(",") { number ->
                    val assigned = if (number < 9_316) "\"tag_0\",\"tag_1\"" else "\"tag_0\""
                    "\"/storage/emulated/0/F$number/same.jpg\":[$assigned]"
                }
                val backup = BackupCodec.read("""{"allTags":[$names],"tagsMap":{$paths}}""".reader())
                val index = MediaIndex((0 until 61_837).map { number ->
                    IndexedMedia("uri:$number", MediaLocation("external_primary", "F$number/", "same.jpg"), "Image", number.toLong(), "test-version", 1, 10, "image/jpeg")
                })
                assertFalse(Looper.getMainLooper().isCurrentThread)
                assertEquals(15_809, analyzeBackup(backup, index).matched)
                BackupImporter(db).merge(backup, index) { _, _ -> assertFalse(Looper.getMainLooper().isCurrentThread) }
            }
            val report = import.await()
            assertEquals(44, report.addedTags)
            assertEquals(15_809, report.addedReferences)
            assertEquals(25_125, report.addedAssignments)
            assertEquals(0, report.unmatchedReferences)
            val repository = TagRepository(db)
            val snapshot = BackupExporter(context, repository).export(Uri.fromFile(document))
            val exported = withContext(Dispatchers.IO) {
                document.reader(Charsets.UTF_8).use { BackupCodec.read(it) }
            }
            BackupImporter(restoredDb).merge(exported, MediaIndex(emptyList()))
            assertEquals(snapshot, TagRepository(restoredDb).snapshot())
            assertTrue("Main thread heartbeat must continue during import", ticks.get() > 1)
            Log.i("NAAR-BackupTest", "Synthetic large import/export/restore: ${(System.nanoTime() - started) / 1_000_000} ms; main thread ticks: ${ticks.get()}")
        } finally { heartbeat.cancelAndJoin(); document.delete(); db.close(); restoredDb.close() }
    }

    @Test fun documentExportIncludesEveryTableAndRestoresWithoutMediaAccess() = runBlocking<Unit> {
        val first = database()
        val second = database()
        val document = File.createTempFile("database-backup-test-", ".json", context.cacheDir)
        try {
            val used = Tag(name = "Used 🐈", displayOrder = 3)
            val unused = Tag(name = "unused", displayOrder = 7)
            val references = listOf(
                MediaReference(
                    originalPath = "/storage/emulated/0/Old/a.jpg", displayName = "renamed.jpg",
                    volumeName = "external_primary", relativePath = "New/", sizeBytes = 100,
                    mimeType = "image/jpeg", sha256 = "a".repeat(64), boundVolume = "external_primary",
                    boundMediaType = "Image", boundStoreId = 7, boundStoreVersion = "installation|version", boundGenerationAdded = 2,
                ),
                MediaReference(originalPath = "/storage/ABCD-1234/Missing/b.mp4", displayName = "b.mp4"),
                MediaReference(displayName = "unassigned.jpg"),
            )
            first.tags().insertTags(listOf(used, unused))
            first.tags().insertMedia(references)
            first.tags().insertAssignments(references.take(2).map { MediaTag(it.id, used.id) })
            val source = TagRepository(first)
            val before = source.snapshot()
            val exported = BackupExporter(context, source).export(Uri.fromFile(document))
            assertEquals(before, exported)
            assertEquals(before, source.snapshot())
            val backup = document.reader(Charsets.UTF_8).use { BackupCodec.read(it) }
            assertEquals(before, backup.snapshot)
            val importer = BackupImporter(second)
            importer.merge(backup, MediaIndex(emptyList()))
            assertEquals(before, TagRepository(second).snapshot())
            val repeated = importer.merge(backup, MediaIndex(emptyList()))
            assertEquals(0, repeated.addedTags)
            assertEquals(0, repeated.addedReferences)
            assertEquals(0, repeated.addedAssignments)
            assertEquals(before, TagRepository(second).snapshot())
        } finally { document.delete(); first.close(); second.close() }
    }

    @Test fun failedDocumentWriteLeavesDatabaseIntact() = runBlocking<Unit> {
        val db = database()
        val directory = File(context.cacheDir, "missing-backup-directory-${System.nanoTime()}")
        try {
            val repository = TagRepository(db)
            repository.createTag("preserved")
            val before = repository.snapshot()
            try {
                BackupExporter(context, repository).export(Uri.fromFile(File(directory, "backup.json")))
                fail("Expected document write failure")
            } catch (_: java.io.FileNotFoundException) { }
            assertEquals(before, repository.snapshot())
        } finally { db.close() }
    }
}
