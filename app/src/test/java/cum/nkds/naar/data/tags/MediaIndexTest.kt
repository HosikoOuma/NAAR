package cum.nkds.naar.data.tags

import org.junit.Assert.*
import org.junit.Test

class MediaIndexTest {
    private fun item(folder: String, id: Long = 1, generation: Long = 4) = IndexedMedia(
        "uri:$id", MediaLocation("external_primary", folder, "same.jpg"), "Image", id, "version", generation, 10, "image/jpeg",
    )

    @Test fun foldersAreSignificantAndFilenameAloneNeverMatches() {
        val index = MediaIndex(listOf(item("A/"), item("B/", 2)))
        assertEquals("uri:1", index.exact(MediaLocation.fromLegacyPath("/storage/emulated/0/A/same.jpg"))?.key)
        assertNull(index.exact(MediaLocation.fromLegacyPath("/storage/emulated/0/C/same.jpg")))
        assertEquals(2, index.nameCandidateCount("same.jpg"))
        assertNull(MediaIndex(listOf(item("A/"))).match(MediaReference(displayName = "same.jpg")))
    }

    @Test fun rowGenerationAndDatabaseVersionProtectAgainstReusedIds() {
        val original = item("A/")
        val reference = MediaReference(originalPath = "/storage/emulated/0/A/same.jpg", displayName = "same.jpg").boundTo(original)
        assertEquals("uri:1", MediaIndex(listOf(item("Moved/"))).match(reference)?.key)
        assertNull(MediaIndex(listOf(item("A/", generation = 5))).match(reference))
        assertNull(MediaIndex(listOf(original.copy(storeVersion = "rebuilt"))).match(reference))
        assertEquals(reference.originalPath, reference.boundTo(item("Moved/")).originalPath)
    }

    @Test fun ambiguousLocationsAreNotAutomaticallyBound() {
        assertNull(MediaIndex(listOf(item("A/"), item("A/", 2))).exact(item("A/").location))
        assertEquals("", MediaLocation.fromLegacyPath("/storage/emulated/0/root.jpg")?.folder)
        assertNull(MediaLocation.fromLegacyPath("/storage/emulated/0/A/../file.jpg"))
    }

    @Test fun exportedRowIdentityIsScopedToTheInstallationAndFallsBackToFullLocation() {
        val source = item("A/").copy(storeFingerprint = "install-one")
        val reference = MediaReference(
            originalPath = "/storage/emulated/0/A/same.jpg", displayName = "same.jpg",
        ).boundTo(source)

        val sameInstallAfterMove = MediaIndex(listOf(item("Moved/")), "install-one")
        assertEquals("uri:1", sameInstallAfterMove.match(reference)?.key)

        val otherInstallAtSameLocation = MediaIndex(listOf(item("A/")), "install-two")
        assertEquals("uri:1", otherInstallAtSameLocation.match(reference)?.key)

        val otherInstallAfterMove = MediaIndex(listOf(item("Moved/")), "install-two")
        assertNull(otherInstallAfterMove.match(reference))

        val changedSameInstall = MediaIndex(listOf(item("A/", generation = 5)), "install-one")
        assertNull(changedSameInstall.match(reference))
    }
}
