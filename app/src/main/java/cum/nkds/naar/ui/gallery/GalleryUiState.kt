package cum.nkds.naar.ui.gallery

import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaAlbum

data class GalleryUiState(
    val hasPermission: Boolean = false,
    val canRequestMoreMedia: Boolean = false,
    val isLoading: Boolean = false,
    val hasError: Boolean = false,
    val media: List<GalleryMedia> = emptyList(),
) {
    val albums: List<MediaAlbum> by lazy(LazyThreadSafetyMode.NONE) {
        media
            .groupBy { it.albumId ?: it.albumName?.takeIf(String::isNotBlank) ?: UNKNOWN_ALBUM_ID }
            .map { (id, albumMedia) ->
                val name = albumMedia.first().albumName?.takeIf(String::isNotBlank)
                    ?: UNKNOWN_ALBUM_NAME
                MediaAlbum(id = id, name = name, media = albumMedia)
            }
            .sortedByDescending { album -> album.cover.dateTaken }
    }

    companion object {
        const val UNKNOWN_ALBUM_ID = "naar:unknown-album"
        const val UNKNOWN_ALBUM_NAME = "Other"
    }
}
