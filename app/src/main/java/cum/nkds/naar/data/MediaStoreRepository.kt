package cum.nkds.naar.data

import android.content.ContentResolver
import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaStoreRepository(
    private val contentResolver: ContentResolver,
) {
    suspend fun getMedia(access: MediaAccess): List<GalleryMedia> = withContext(Dispatchers.IO) {
        buildList {
            if (access.images) addAll(queryMedia(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, MediaType.Image))
            if (access.videos) addAll(queryMedia(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, MediaType.Video))
        }.sortedWith(compareByDescending<GalleryMedia> { it.dateTaken }.thenByDescending { it.id })
    }

    private fun queryMedia(collection: Uri, type: MediaType): List<GalleryMedia> {
        val projection = mutableListOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.MediaColumns.MIME_TYPE,
        ).apply {
            if (type == MediaType.Video) add(MediaStore.Video.Media.DURATION)
        }.toTypedArray()

        return contentResolver.query(
            collection,
            projection,
            null,
            null,
            "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media._ID} DESC",
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameColumn = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
            val addedColumn = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
            val takenColumn = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
            val widthColumn = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
            val heightColumn = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)
            val albumColumn = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val albumIdColumn = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_ID)
            val mimeColumn = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
            val durationColumn = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)

            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idColumn)
                    val addedAt = cursor.longOrZero(addedColumn) * 1_000L
                    val takenAt = cursor.longOrZero(takenColumn).takeIf { it > 0L } ?: addedAt

                    add(
                        GalleryMedia(
                            id = id,
                            uri = ContentUris.withAppendedId(collection, id),
                            displayName = cursor.stringOrDefault(nameColumn, "Untitled media"),
                            dateTaken = takenAt,
                            width = cursor.intOrZero(widthColumn),
                            height = cursor.intOrZero(heightColumn),
                            albumName = cursor.stringOrNull(albumColumn),
                            albumId = cursor.stringOrNull(albumIdColumn),
                            type = type,
                            mimeType = cursor.stringOrDefault(
                                mimeColumn,
                                if (type == MediaType.Video) "video/*" else "image/*",
                            ),
                            durationMs = cursor.longOrZero(durationColumn).coerceAtLeast(0L),
                        ),
                    )
                }
            }
        }.orEmpty()
    }
}

private fun android.database.Cursor.longOrZero(columnIndex: Int): Long =
    if (columnIndex >= 0 && !isNull(columnIndex)) getLong(columnIndex) else 0L

private fun android.database.Cursor.intOrZero(columnIndex: Int): Int =
    if (columnIndex >= 0 && !isNull(columnIndex)) getInt(columnIndex) else 0

private fun android.database.Cursor.stringOrNull(columnIndex: Int): String? =
    if (columnIndex >= 0 && !isNull(columnIndex)) getString(columnIndex) else null

private fun android.database.Cursor.stringOrDefault(columnIndex: Int, default: String): String =
    stringOrNull(columnIndex) ?: default
