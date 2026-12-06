package cum.nkds.naar.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.GalleryPreferences
import cum.nkds.naar.ui.gallery.folderId

data class MediaBlurSettings(
    val blurPreviews: Boolean,
    val blurFolders: Boolean,
    val blurTrash: Boolean,
    val blurredFolderIds: Set<String>,
) {
    fun shouldBlur(media: GalleryMedia, folderCover: Boolean = false): Boolean =
        shouldBlur(media.isTrashed, media.folderId, folderCover)

    internal fun shouldBlur(isTrashed: Boolean, folderId: String, folderCover: Boolean = false): Boolean =
        (if (folderCover) blurFolders else blurPreviews) ||
            (isTrashed && blurTrash) || folderId in blurredFolderIds
}

@Composable
fun rememberMediaBlurSettings(preferences: GalleryPreferences): MediaBlurSettings {
    val blurPreviews by preferences.blurPreviews.collectAsStateWithLifecycle()
    val blurFolders by preferences.blurFolders.collectAsStateWithLifecycle()
    val blurTrash by preferences.blurTrash.collectAsStateWithLifecycle()
    val blurredFolderIds by preferences.blurredFolderIds.collectAsStateWithLifecycle()
    return remember(blurPreviews, blurFolders, blurTrash, blurredFolderIds) {
        MediaBlurSettings(blurPreviews, blurFolders, blurTrash, blurredFolderIds)
    }
}
