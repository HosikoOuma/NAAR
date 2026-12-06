package cum.nkds.naar.data

import org.junit.Assert.*
import org.junit.Test

class MediaFolderTest {
    @Test fun rejectsUnsafeAndOversizedFolderNames() {
        listOf("", " ", ".", "..", ".hidden", "../Photos", "a/b", "a\\b", "a:b", "Photos\n", " a", "a ", "a\u0000b", "я".repeat(128))
            .forEach { assertFalse(it, isValidMediaFolderName(it)) }
        listOf("Photos", "Мои фото", "旅行 2026", "Photo.album", "я".repeat(127))
            .forEach { assertTrue(it, isValidMediaFolderName(it)) }
    }

    @Test fun findsUnusedNamesWithoutLosingTheExtension() {
        val existing = setOf("photo.jpg", "photo (1).jpg", "photo (2).jpg")
        assertEquals("photo (3).jpg", uniqueMediaName("photo.jpg", existing::contains))
        assertEquals("movie.tar (1).gz", uniqueMediaName("movie.tar.gz") { it == "movie.tar.gz" })
        assertEquals("file (1)", uniqueMediaName("file") { it == "file" })
        assertEquals("photo.jpg", uniqueMediaName("photo.jpg") { false })
    }

    @Test fun conflictSuffixStillFitsTheFilesystemByteLimit() {
        val original = "я".repeat(125) + ".jpg"
        val renamed = uniqueMediaName(original) { it == original }
        assertTrue(renamed.endsWith(" (1).jpg"))
        assertTrue(renamed.toByteArray(Charsets.UTF_8).size <= 255)
        val emoji = "📷".repeat(62) + ".png"
        val renamedEmoji = uniqueMediaName(emoji) { it == emoji }
        assertTrue(renamedEmoji.endsWith(" (1).png"))
        assertTrue(renamedEmoji.toByteArray(Charsets.UTF_8).size <= 255)
        assertFalse(renamedEmoji.contains('\uFFFD'))
    }

    @Test fun directoriesCannotEscapeTheirStorageVolume() {
        listOf("/DCIM/", "DCIM/../", "DCIM//", "DCIM", "").forEach { path ->
            try { MediaFolder("external_primary", path); fail("Accepted $path") } catch (_: IllegalArgumentException) { }
        }
        assertEquals("Photos", MediaFolder("external_primary", "DCIM/Photos/").name)
    }

    @Test fun documentGrantAllowsDestinationsOutsideTheMediaDirectories() {
        val folder = MediaFolder("external_primary", "Documents/Empty/Nested/", "content://granted-tree")
        assertTrue(folder.accepts(emptyList()))
        assertTrue(folder.sameLocation(MediaFolder("external_primary", "Documents/Empty/Nested/")))
        assertFalse(folder.sameLocation(MediaFolder("external_primary", "Documents/Other/")))
        assertFalse(folder.sameLocation(MediaFolder("sd-card", folder.relativePath)))
        assertEquals(".hidden", MediaFolder("external_primary", "Documents/.hidden/").name)
    }
}
