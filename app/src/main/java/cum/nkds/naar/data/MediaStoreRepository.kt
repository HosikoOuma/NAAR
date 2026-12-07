package cum.nkds.naar.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import cum.nkds.naar.R
import cum.nkds.naar.localization.localizedString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

fun interface MediaCatalogue {
    suspend fun getMedia(access: MediaAccess): List<GalleryMedia>

    suspend fun getTrashedMedia(access: MediaAccess): List<GalleryMedia> = emptyList()
}

class MediaStoreRepository(
    private val context: Context,
) : MediaCatalogue {
    private val contentResolver: ContentResolver = context.contentResolver
    override suspend fun getMedia(access: MediaAccess): List<GalleryMedia> = withContext(Dispatchers.IO) {
        val media = ArrayList<GalleryMedia>()
        for (volume in MediaStore.getExternalVolumeNames(context)) {
            currentCoroutineContext().ensureActive()
            val version = MediaStore.getVersion(context, volume)
            if (access.images) {
                queryMedia(MediaStore.Images.Media.getContentUri(volume), MediaType.Image, version, media)
            }
            if (access.videos) {
                queryMedia(MediaStore.Video.Media.getContentUri(volume), MediaType.Video, version, media)
            }
        }
        media.sortWith(compareByDescending<GalleryMedia> { it.dateAdded }.thenByDescending { it.id })
        media
    }

    override suspend fun getTrashedMedia(access: MediaAccess): List<GalleryMedia> = withContext(Dispatchers.IO) {
        val media = ArrayList<GalleryMedia>()
        for (volume in MediaStore.getExternalVolumeNames(context)) {
            currentCoroutineContext().ensureActive()
            val version = MediaStore.getVersion(context, volume)
            if (access.images) {
                queryMedia(MediaStore.Images.Media.getContentUri(volume), MediaType.Image, version, media, trashed = true)
            }
            if (access.videos) {
                queryMedia(MediaStore.Video.Media.getContentUri(volume), MediaType.Video, version, media, trashed = true)
            }
        }
        media.sortWith(compareByDescending<GalleryMedia> { it.dateAdded }.thenByDescending { it.id })
        media
    }

    private suspend fun queryMedia(
        collection: Uri,
        type: MediaType,
        version: String,
        destination: MutableList<GalleryMedia>,
        trashed: Boolean = false,
    ) {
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
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.VOLUME_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.GENERATION_ADDED,
        ).apply {
            if (type == MediaType.Video) add(MediaStore.Video.Media.DURATION)
        }.toTypedArray()

        val queryArguments = if (trashed) {
            Bundle().apply {
                putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
                putString(
                    ContentResolver.QUERY_ARG_SQL_SELECTION,
                    "${MediaStore.MediaColumns.IS_TRASHED} = ?",
                )
                putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf("1"))
            }
        } else {
            null
        }

        val untitledMedia = context.localizedString(R.string.untitled_media)
        contentResolver.query(collection, projection, queryArguments, null)?.use { cursor ->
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
            val folderColumn = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
            val volumeColumn = cursor.getColumnIndex(MediaStore.MediaColumns.VOLUME_NAME)
            val sizeColumn = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
            val generationColumn = cursor.getColumnIndex(MediaStore.MediaColumns.GENERATION_ADDED)

            while (cursor.moveToNext()) {
                currentCoroutineContext().ensureActive()
                val id = cursor.getLong(idColumn)
                val addedAt = cursor.longOrZero(addedColumn) * 1_000L
                val takenAt = cursor.longOrZero(takenColumn).takeIf { it > 0L } ?: addedAt

                destination.add(
                    GalleryMedia(
                        id = id,
                        uri = ContentUris.withAppendedId(collection, id),
                        displayName = cursor.stringOrDefault(nameColumn, untitledMedia),
                        dateTaken = takenAt,
                        dateAdded = addedAt.takeIf { it > 0L } ?: takenAt,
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
                        relativePath = cursor.stringOrNull(folderColumn),
                        volumeName = cursor.stringOrNull(volumeColumn),
                        sizeBytes = cursor.longOrNull(sizeColumn),
                        generationAdded = cursor.longOrNull(generationColumn),
                        storeVersion = version,
                        isTrashed = trashed,
                    ),
                )
            }
        }
    }
}

private fun android.database.Cursor.longOrNull(columnIndex: Int): Long? =
    if (columnIndex >= 0 && !isNull(columnIndex)) getLong(columnIndex) else null

private fun android.database.Cursor.longOrZero(columnIndex: Int): Long =
    if (columnIndex >= 0 && !isNull(columnIndex)) getLong(columnIndex) else 0L

private fun android.database.Cursor.intOrZero(columnIndex: Int): Int =
    if (columnIndex >= 0 && !isNull(columnIndex)) getInt(columnIndex) else 0

private fun android.database.Cursor.stringOrNull(columnIndex: Int): String? =
    if (columnIndex >= 0 && !isNull(columnIndex)) getString(columnIndex) else null

private fun android.database.Cursor.stringOrDefault(columnIndex: Int, default: String): String =
    stringOrNull(columnIndex) ?: default
