package cum.nkds.naar.ui.gallery

import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaAlbum
import cum.nkds.naar.data.tags.Tag
import java.util.LinkedHashMap

data class GalleryUiState(
    val hasPermission: Boolean = false,
    val canRequestMoreMedia: Boolean = false,
    val isLoading: Boolean = false,
    val hasError: Boolean = false,
    val media: List<GalleryMedia> = emptyList(),
    val trashedMedia: List<GalleryMedia> = emptyList(),
    val isLoadingTrash: Boolean = false,
    val hasTrashError: Boolean = false,
    val albums: List<MediaAlbum> = buildMediaAlbums(media),
    val isLoadingAlbums: Boolean = false,
    val tags: List<Tag> = emptyList(),
    val mediaTags: Map<String, Set<String>> = emptyMap(),
    val selectedTagId: String? = null,
    val visibleMedia: List<GalleryMedia> = media,
    val tagError: String? = null,
) {
    companion object {
        const val UNKNOWN_ALBUM_ID = "naar:unknown-album"
        const val UNKNOWN_ALBUM_NAME = "Other"
    }
}

internal fun buildMediaAlbums(media: List<GalleryMedia>): List<MediaAlbum> {
    data class AlbumContents(
        val name: String,
        val media: MutableList<GalleryMedia> = ArrayList(),
    )

    val grouped = LinkedHashMap<String, AlbumContents>()
    media.forEach { item ->
        val id = item.albumId ?: item.albumName?.takeIf(String::isNotBlank)
            ?: GalleryUiState.UNKNOWN_ALBUM_ID
        val contents = grouped.getOrPut(id) {
            AlbumContents(
                name = item.albumName?.takeIf(String::isNotBlank)
                    ?: GalleryUiState.UNKNOWN_ALBUM_NAME,
            )
        }
        contents.media += item
    }

    return grouped.map { (id, contents) ->
        MediaAlbum(id = id, name = contents.name, media = contents.media)
    }.sortedByDescending { album -> album.cover.dateTaken }
}
