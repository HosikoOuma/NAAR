package cum.nkds.naar.ui.gallery

import android.net.Uri
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaType
import cum.nkds.naar.data.MediaFolder
import org.junit.Assert.assertEquals
import org.junit.Test

class GalleryUiStateTest {
    @Test
    fun mediaIsGroupedByAlbumAndAlbumsFollowTheirNewestItem() {
        val media = listOf(
            media(id = 4, dateTaken = 400, albumId = "downloads", albumName = "Downloads"),
            media(id = 3, dateTaken = 300, albumId = "camera", albumName = "Camera"),
            media(id = 2, dateTaken = 200, albumId = "camera", albumName = "Camera"),
            media(id = 1, dateTaken = 100, albumId = null, albumName = null),
        )

        val albums = buildMediaAlbums(media)

        assertEquals(listOf("downloads", "camera", GalleryUiState.UNKNOWN_ALBUM_ID), albums.map { it.id })
        assertEquals(listOf("Downloads", "Camera", GalleryUiState.UNKNOWN_ALBUM_NAME), albums.map { it.name })
        assertEquals(listOf(3L, 2L), albums[1].media.map { it.id })
        assertEquals(4L, albums[0].cover.id)
    }

    @Test
    fun hidingUsesTheFullFolderPathAndVolumeAndKeepsAllFoldersAvailableInSettings() {
        val camera = media(1, 400, "camera", "Camera").copy(
            volumeName = "external_primary", relativePath = "DCIM/Camera/",
        )
        val sameName = camera.copy(id = 2, relativePath = "Pictures/Camera/")
        val otherVolume = camera.copy(id = 3, volumeName = "sd-card")
        val trashedCamera = camera.copy(id = 4, isTrashed = true)
        val trashOnly = camera.copy(id = 5, relativePath = "Pictures/Old/", isTrashed = true)
        val empty = MediaFolder("external_primary", "Pictures/Empty/")
        val original = GalleryUiState(
            media = listOf(camera, sameName, otherVolume),
            trashedMedia = listOf(trashedCamera, trashOnly),
            albums = albumsWithCreatedFolders(buildMediaAlbums(listOf(camera, sameName, otherVolume)), listOf(empty)),
        )

        val hidden = original.withHiddenFolders(setOf(camera.folderId, empty.key))

        assertEquals(listOf(sameName, otherVolume), hidden.media)
        assertEquals(hidden.media, hidden.visibleMedia)
        assertEquals(listOf(trashOnly), hidden.trashedMedia)
        assertEquals(listOf(sameName.folderId, otherVolume.folderId), hidden.albums.map { it.id })
        assertEquals(
            setOf(camera.folderId, sameName.folderId, otherVolume.folderId, trashOnly.folderId, empty.key),
            hidden.availableFolders.map { it.id }.toSet(),
        )
        assertEquals(3, original.media.size)
        assertEquals(2, original.trashedMedia.size)
        assertEquals(original.media, original.withHiddenFolders(emptySet()).media)
    }

    @Test
    fun foldersWithoutPathMetadataUseTheSameFallbackAsAlbums() {
        val known = media(1, 200, "known", "Known")
        val unknown = media(2, 100, null, null)
        val state = GalleryUiState(media = listOf(known, unknown))

        val hidden = state.withHiddenFolders(setOf("known", GalleryUiState.UNKNOWN_ALBUM_ID))

        assertEquals(emptyList<GalleryMedia>(), hidden.media)
        assertEquals(emptyList<GalleryMedia>(), hidden.visibleMedia)
        assertEquals(emptyList<String>(), hidden.albums.map { it.id })
        assertEquals(2, hidden.availableFolders.size)
    }

    private fun media(
        id: Long,
        dateTaken: Long,
        albumId: String?,
        albumName: String?,
    ) = GalleryMedia(
        id = id,
        uri = Uri.parse("content://media/external/images/media/$id"),
        displayName = "$id.jpg",
        dateTaken = dateTaken,
        width = 1,
        height = 1,
        albumName = albumName,
        albumId = albumId,
        type = MediaType.Image,
        mimeType = "image/jpeg",
    )
}
