package cum.nkds.naar.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaBlurSettingsTest {
    private val cameraFolder = "external_primary:DCIM/Camera/"
    private val privateFolder = "external_primary:Pictures/Private/"

    @Test
    fun eachToggleOnlyAffectsItsPreviewSurface() {
        val settings = MediaBlurSettings(
            blurPreviews = false,
            blurFolders = true,
            blurTrash = true,
            blurredFolderIds = emptySet(),
        )

        assertFalse(settings.shouldBlur(isTrashed = false, folderId = cameraFolder))
        assertTrue(settings.shouldBlur(isTrashed = false, folderId = cameraFolder, folderCover = true))
        assertTrue(settings.shouldBlur(isTrashed = true, folderId = cameraFolder))
    }

    @Test
    fun selectedFolderBlursOnlyItsMediaAcrossPreviewSurfaces() {
        val settings = MediaBlurSettings(
            blurPreviews = false,
            blurFolders = false,
            blurTrash = false,
            blurredFolderIds = setOf(cameraFolder),
        )

        assertTrue(settings.shouldBlur(isTrashed = false, folderId = cameraFolder))
        assertTrue(settings.shouldBlur(isTrashed = false, folderId = cameraFolder, folderCover = true))
        assertFalse(settings.shouldBlur(isTrashed = false, folderId = privateFolder))
    }
}
