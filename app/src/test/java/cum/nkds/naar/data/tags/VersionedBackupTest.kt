package cum.nkds.naar.data.tags

import org.junit.Assert.*
import org.junit.Test
import java.io.StringWriter

class VersionedBackupTest {
    @Test fun versionedExportRetainsAllMetadataIncludingUnassignedAndUnavailableRecords() {
        val tag = Tag(name = "Mixed Case 🐈", displayOrder = 10)
        val unused = Tag(name = "unused", displayOrder = 20)
        val reference = MediaReference(
            originalPath = "/storage/emulated/0/Old/a.jpg", displayName = "renamed.jpg",
            volumeName = "external_primary", relativePath = "New/", sizeBytes = 100,
            mimeType = "image/jpeg", sha256 = "a".repeat(64), boundVolume = "external_primary",
            boundMediaType = "Image", boundStoreId = 7, boundStoreVersion = "test-version", boundGenerationAdded = 2,
        )
        val unmatched = MediaReference(originalPath = "/storage/ABCD-1234/Missing/b.mp4", displayName = "b.mp4")
        val snapshot = TagSnapshot(listOf(tag, unused), listOf(reference, unmatched), listOf(MediaTag(reference.id, tag.id), MediaTag(unmatched.id, tag.id)))
        val writer = StringWriter()
        BackupCodec.write(snapshot, writer)
        val restored = BackupCodec.read(writer.toString().reader())
        assertEquals(1, restored.schemaVersion)
        assertEquals(snapshot, restored.snapshot)
        assertEquals(2, analyzeBackup(restored, MediaIndex(emptyList())).unmatched)
    }

    @Test fun versionedValidationRejectsOrphanedAssignmentsAndFutureFormats() {
        listOf(
            """{"schemaVersion":2,"tags":[],"mediaReferences":[],"assignments":[]}""",
            """{"schemaVersion":1,"tags":[],"mediaReferences":[],"assignments":[{"mediaId":"missing","tagId":"missing"}]}""",
            """{"schemaVersion":"1","tags":[],"mediaReferences":[],"assignments":[]}""",
            """{"schemaVersion":1,"tags":[{"id":"a","name":"one","displayOrder":0},{"id":"b","name":"two","displayOrder":0}],"mediaReferences":[],"assignments":[]}""",
        ).forEach { json ->
            try { BackupCodec.read(json.reader()); fail("Invalid versioned backup was accepted") } catch (_: IllegalArgumentException) { }
        }
    }
}
