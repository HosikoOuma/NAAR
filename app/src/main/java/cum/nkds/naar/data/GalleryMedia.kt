package cum.nkds.naar.data

import android.net.Uri

enum class MediaType { Image, Video }

data class GalleryMedia(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val dateTaken: Long,
    val width: Int,
    val height: Int,
    val albumName: String?,
    val albumId: String?,
    val type: MediaType,
    val mimeType: String,
    val durationMs: Long = 0L,
) {
    // Image and video collections can contain the same numeric ID.
    val key: String get() = uri.toString()
    val isVideo: Boolean get() = type == MediaType.Video
}

data class MediaAlbum(
    val id: String,
    val name: String,
    val media: List<GalleryMedia>,
) {
    val cover: GalleryMedia
        get() = media.first()
}

data class MediaAccess(
    val images: Boolean = false,
    val videos: Boolean = false,
    val isLimited: Boolean = false,
) {
    val hasAccess: Boolean get() = images || videos
}
