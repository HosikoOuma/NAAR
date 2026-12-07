package cum.nkds.naar.data.history

import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.GalleryPreferences
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class MediaHistoryRepository(
    database: MediaHistoryDatabase,
    private val preferences: GalleryPreferences,
) {
    private val dao = database.history()
    private val mutex = Mutex()
    val entries = dao.observeEntries()

    suspend fun record(media: GalleryMedia, viewedAt: Long = System.currentTimeMillis()) = mutex.withLock {
        if (!preferences.saveViewingHistory.value || media.isTrashed) return@withLock
        dao.record(MediaHistoryEntry(media.key, viewedAt, media.storeVersion, media.generationAdded))
    }

    suspend fun clear() = mutex.withLock { dao.clear() }
}

data class ViewedMedia(val media: GalleryMedia, val lastViewedAt: Long)

/** Resolve only against the current visible catalogue, preserving the history's order. */
fun List<MediaHistoryEntry>.availableMedia(media: List<GalleryMedia>): List<ViewedMedia> {
    val available = media.associateBy { it.key }
    return mapNotNull { entry ->
        val item = available[entry.mediaKey] ?: return@mapNotNull null
        // MediaStore can reuse IDs after rebuilding its catalogue or replacing a file.
        if (item.isTrashed ||
            (entry.storeVersion != null && entry.storeVersion != item.storeVersion) ||
            (entry.generationAdded != null && entry.generationAdded != item.generationAdded)
        ) return@mapNotNull null
        ViewedMedia(item, entry.lastViewedAt)
    }
}
