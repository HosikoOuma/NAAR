package cum.nkds.naar.data

import android.net.Uri
import cum.nkds.naar.data.tags.IndexedMedia
import cum.nkds.naar.data.tags.MediaLocation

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
    val volumeName: String? = null,
    val relativePath: String? = null,
    val sizeBytes: Long? = null,
    val storeVersion: String? = null,
    val generationAdded: Long? = null,
    val isTrashed: Boolean = false,
    val dateAdded: Long = dateTaken,
) {
    // Image and video collections can contain the same numeric ID.
    val key: String get() = uri.toString()
    val isVideo: Boolean get() = type == MediaType.Video

    fun indexed(storeFingerprint: String? = null): IndexedMedia = IndexedMedia(
        key = key,
        location = volumeName?.let { volume -> relativePath?.let { MediaLocation(volume, it, displayName) } },
        type = type.name, storeId = id, storeVersion = storeVersion,
        generationAdded = generationAdded, sizeBytes = sizeBytes, mimeType = mimeType,
        storeFingerprint = storeFingerprint,
    )
}

data class MediaAlbum(
    val id: String,
    val name: String,
    val media: List<GalleryMedia>,
    val folder: MediaFolder? = media.firstOrNull()?.folderOrNull(),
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
