package cum.nkds.naar.data.tags

import org.junit.Assert.*
import org.junit.Test

class BackupCodecTest {
    private val json = """{
        "allTags":["Cat","cat","unused"],
        "tagsMap":{
            "/storage/emulated/0/A/same.jpg":["Cat"],
            "/storage/emulated/0/B/same.jpg":["cat"],
            "/storage/emulated/0/Missing/moved.jpg":["Cat","cat"]
        }
    }"""

    @Test fun legacyPreservesOrderCaseUnusedTagsAndMissingReferences() {
        val backup = BackupCodec.read(json.reader())
        assertEquals(listOf("Cat", "cat", "unused"), backup.snapshot.tags.map { it.name })
        assertEquals(3, backup.snapshot.media.size)
        assertEquals(4, backup.snapshot.assignments.size)
        assertEquals(backup, BackupCodec.read(json.reader()))
        val index = MediaIndex(listOf(
            item("A/", "same.jpg", 1), item("B/", "same.jpg", 2), item("Moved/", "moved.jpg", 3),
        ))
        val report = analyzeBackup(backup, index)
        assertEquals(2, report.matched)
        assertEquals(2, report.matchedAssignments)
        assertEquals(1, report.unmatched)
        assertEquals(1, report.singleNameCandidate)
    }

    @Test fun rejectsInvalidOrAmbiguousDocumentsWithoutGuessing() {
        listOf(
            "", "{}", "null", "[]", """{"allTags":[],"tagsMap":{},"allTags":[]}""",
            """{"allTags":["tag"],"tagsMap":{"/a.jpg":["other"]}}""",
            """{"allTags":["tag"],"tagsMap":{"/a.jpg":["tag","tag"]}}""",
            """{"allTags":["tag","tag"],"tagsMap":{}}""",
            """{"allTags":[123],"tagsMap":{}}""",
            """{"schemaVersion":999,"tags":[]}""",
            """{"allTags":[],"tagsMap":{}} {}""",
            """{/*comment*/"allTags":[],"tagsMap":{}}""",
            """{"allTags":[],"tagsMap":{},}""",
        ).forEach { input ->
            try { BackupCodec.read(input.reader()); fail("Accepted invalid JSON: $input") } catch (_: Exception) { }
        }
    }

    @Test fun fullSizedCatalogueUsesLocationAndLeavesAllUnmatchedCandidatesUntouched() {
        val index = MediaIndex((0 until 61_837).map { item("Folder$it/", "same.jpg", it.toLong()) })
        val paths = (0 until 15_809).joinToString(",") { "\"/storage/emulated/0/Folder$it/same.jpg\":[\"tag\"]" }
        val backup = BackupCodec.read("""{"allTags":["tag","unused"],"tagsMap":{$paths}}""".reader())
        assertEquals(15_809, analyzeBackup(backup, index).matched)
        assertEquals(0, analyzeBackup(backup, MediaIndex(emptyList())).matched)
        assertEquals(15_809, analyzeBackup(backup, MediaIndex(emptyList())).unmatched)
    }

    private fun item(folder: String, name: String, id: Long) = IndexedMedia(
        "uri:$id", MediaLocation("external_primary", folder, name), "Image", id, "version", 1, 10, "image/jpeg",
    )
}
