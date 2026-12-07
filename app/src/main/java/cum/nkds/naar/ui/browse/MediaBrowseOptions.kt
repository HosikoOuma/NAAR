package cum.nkds.naar.ui.browse

import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaAlbum
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

enum class MediaSort { DateAdded, Date, Name, Size, Count }
enum class MediaKind { All, Photos, Videos }

data class MediaBrowseOptions(
    val sort: MediaSort = MediaSort.DateAdded,
    val reversed: Boolean = false,
    val kind: MediaKind = MediaKind.All,
    val date: Long? = null,
) {
    val hasDateFilter: Boolean get() = date != null
    val hasFilters: Boolean get() = kind != MediaKind.All || hasDateFilter

    fun clearFilters(): MediaBrowseOptions = copy(kind = MediaKind.All, date = null)
    fun forMedia(): MediaBrowseOptions = if (sort == MediaSort.Count) copy(sort = MediaSort.DateAdded) else this

    internal fun encode(): String = listOf(
        sort.name, reversed.toString(), kind.name, date?.toString().orEmpty(),
    ).joinToString(",")

    companion object {
        internal fun decode(value: String?): MediaBrowseOptions {
            val parts = value?.split(',').orEmpty()
            return MediaBrowseOptions(
                sort = MediaSort.entries.firstOrNull { it.name == parts.getOrNull(0) } ?: MediaSort.DateAdded,
                reversed = parts.getOrNull(1) == "true",
                kind = MediaKind.entries.firstOrNull { it.name == parts.getOrNull(2) } ?: MediaKind.All,
                // Older saved ranges restore as their first selected day.
                date = parts.getOrNull(3)?.toLongOrNull(),
            )
        }
    }
}

/** Date pickers use midnight UTC; media timestamps belong to the user's local calendar day. */
internal fun pickerMillis(day: Long): Long = LocalDate.ofEpochDay(day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
internal fun pickerDay(millis: Long): Long = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()

internal fun MediaBrowseOptions.dateBounds(zone: ZoneId): LongRange? {
    val selectedDate = date ?: return null
    val start = LocalDate.ofEpochDay(selectedDate).atStartOfDay(zone).toInstant().toEpochMilli()
    val exclusiveEnd = LocalDate.ofEpochDay(selectedDate).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    return start until exclusiveEnd
}

internal fun GalleryMedia.browseDate(sort: MediaSort): Long =
    if (sort == MediaSort.Date) dateTaken else dateAdded

internal fun browseMedia(
    media: List<GalleryMedia>,
    options: MediaBrowseOptions,
    zone: ZoneId = ZoneId.systemDefault(),
    query: String? = null,
    tagId: String? = null,
    mediaTags: Map<String, Set<String>> = emptyMap(),
    checkActive: () -> Unit = {},
): List<GalleryMedia> {
    val name = query?.trim()
    if (name != null && name.isEmpty()) return emptyList()
    val dates = options.dateBounds(zone)
    val filtered = media.filter { item ->
        checkActive()
        (options.kind == MediaKind.All || item.isVideo == (options.kind == MediaKind.Videos)) &&
            (dates == null || item.browseDate(options.sort) in dates) &&
            (name == null || (!item.isTrashed && item.displayName.contains(name, ignoreCase = true))) &&
            (tagId == null || tagId in mediaTags[item.key].orEmpty())
    }
    val byDate = compareByDescending<GalleryMedia> { it.dateTaken }.thenByDescending { it.id }.thenBy { it.key }
    val byAdded = compareByDescending<GalleryMedia> { it.dateAdded }.thenByDescending { it.id }.thenBy { it.key }
    val comparator = when (options.sort) {
        MediaSort.Date -> byDate
        MediaSort.DateAdded, MediaSort.Count -> byAdded
        MediaSort.Name -> compareBy<GalleryMedia, String>(String.CASE_INSENSITIVE_ORDER) { it.displayName }.then(byAdded)
        MediaSort.Size -> compareByDescending<GalleryMedia> { it.sizeBytes ?: -1L }.then(byAdded)
    }
    return filtered.sortedWith(if (options.reversed) comparator.reversed() else comparator).also { checkActive() }
}

internal fun browseAlbums(
    albums: List<MediaAlbum>,
    options: MediaBrowseOptions,
    zone: ZoneId = ZoneId.systemDefault(),
    checkActive: () -> Unit = {},
): List<MediaAlbum> {
    val mediaOptions = options.copy(
        sort = if (options.sort == MediaSort.Date) MediaSort.Date else MediaSort.DateAdded,
        reversed = false,
    )
    val filtered = albums.mapNotNull { album ->
        checkActive()
        val media = browseMedia(album.media, mediaOptions, zone, checkActive = checkActive)
        if (media.isNotEmpty() || (album.media.isEmpty() && !options.hasFilters)) album.copy(media = media) else null
    }
    val byDate = compareByDescending<MediaAlbum> { it.media.firstOrNull()?.browseDate(options.sort) ?: Long.MIN_VALUE }.thenBy { it.id }
    val comparator = when (options.sort) {
        MediaSort.DateAdded, MediaSort.Date, MediaSort.Size -> byDate
        MediaSort.Name -> compareBy<MediaAlbum, String>(String.CASE_INSENSITIVE_ORDER) { it.name }.then(byDate)
        MediaSort.Count -> compareByDescending<MediaAlbum> { it.media.size }.then(byDate)
    }
    return filtered.sortedWith(if (options.reversed) comparator.reversed() else comparator).also { checkActive() }
}
