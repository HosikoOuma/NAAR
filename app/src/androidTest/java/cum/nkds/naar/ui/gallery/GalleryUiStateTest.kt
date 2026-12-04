package cum.nkds.naar.ui.gallery

import android.net.Uri
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaType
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
