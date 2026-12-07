package cum.nkds.naar.ui.browse

import android.net.Uri
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaAlbum
import cum.nkds.naar.data.MediaType
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaBrowseCollectionsTest {
    @Test
    fun sortsByDateNameAndSizeWithStableTiesAndExactlyReversesTheList() {
        val media = listOf(media(1, "beta.jpg", 10), media(2, "Alpha.jpg", 50), media(3, "alpha.jpg", null))
        for ((sort, expected) in listOf(
            MediaSort.DateAdded to listOf(3L, 2L, 1L),
            MediaSort.Date to listOf(3L, 2L, 1L),
            MediaSort.Name to listOf(3L, 2L, 1L),
            MediaSort.Size to listOf(2L, 1L, 3L),
        )) {
            assertEquals(expected, browseMedia(media, MediaBrowseOptions(sort = sort)).map { it.id })
            assertEquals(expected.reversed(), browseMedia(media, MediaBrowseOptions(sort = sort, reversed = true)).map { it.id })
        }
    }

    @Test
    fun combinesTypeDatesNameAndTagAndKeepsTrashInItsOwnCollection() {
        val day = LocalDate.of(2026, 6, 15).toEpochDay()
        val start = pickerMillis(day)
        val photo = media(1, "trip.jpg").copy(dateTaken = start, dateAdded = start)
        val video = media(2, "TRIP.mp4", video = true).copy(dateTaken = start + 86_399_999, dateAdded = start + 86_399_999)
        val nextDay = video.copy(id = 3, uri = Uri.parse("content://browse-test/3"), dateTaken = start + 86_400_000, dateAdded = start + 86_400_000)
        val trash = video.copy(id = 4, uri = Uri.parse("content://browse-test/4"), isTrashed = true)
        val options = MediaBrowseOptions(kind = MediaKind.Videos, date = day)
        assertEquals(listOf(video), browseMedia(listOf(photo, nextDay, video, trash), options, ZoneOffset.UTC, query = "trip"))
        assertEquals(listOf(trash), browseMedia(listOf(trash), options, ZoneOffset.UTC))
        assertEquals(listOf(photo), browseMedia(listOf(photo, video), options.clearFilters(), query = "trip", tagId = "saved", mediaTags = mapOf(photo.key to setOf("saved"))))
    }

    @Test
    fun folderFiltersUpdateCountsCoversAndDatesAndRemoveEmptyFolders() {
        val photo = media(3, "new.jpg")
        val firstVideo = media(1, "old.mp4", video = true)
        val secondVideo = media(2, "middle.mp4", video = true)
        val albums = listOf(
            MediaAlbum("mixed", "Mixed", listOf(photo, firstVideo)),
            MediaAlbum("video", "Video", listOf(secondVideo, firstVideo.copy(id = 4))),
            MediaAlbum("photo", "Photo", listOf(photo)),
        )
        val filtered = browseAlbums(albums, MediaBrowseOptions(sort = MediaSort.Count, kind = MediaKind.Videos))
        assertEquals(listOf("video", "mixed"), filtered.map { it.id })
        assertEquals(listOf(2, 1), filtered.map { it.media.size })
        assertEquals(secondVideo, filtered.first().cover)
        assertEquals(listOf("mixed", "video"), browseAlbums(albums, MediaBrowseOptions(sort = MediaSort.Date, reversed = true, kind = MediaKind.Videos)).map { it.id })
    }

    @Test
    fun newlySavedVideosComeFirstEvenWhenTheirCaptureDatesAreOlder() {
        val existing = media(1, "camera.jpg").copy(dateTaken = 200, dateAdded = 100)
        val downloaded = media(2, "download.mp4", video = true).copy(dateTaken = 10, dateAdded = 300)
        val downloadedAgain = media(3, "another.mp4", video = true).copy(dateTaken = 20, dateAdded = 300)
        val media = listOf(existing, downloaded, downloadedAgain)

        assertEquals(listOf(3L, 2L, 1L), browseMedia(media, MediaBrowseOptions()).map { it.id })
        assertEquals(listOf(1L, 2L, 3L), browseMedia(media, MediaBrowseOptions(reversed = true)).map { it.id })
        assertEquals(listOf(1L, 3L, 2L), browseMedia(media, MediaBrowseOptions(sort = MediaSort.Date)).map { it.id })

        val albums = listOf(
            MediaAlbum("camera", "Camera", listOf(existing)),
            MediaAlbum("downloads", "Downloads", listOf(downloaded, downloadedAgain)),
        )
        val recentAlbums = browseAlbums(albums, MediaBrowseOptions())
        assertEquals(listOf("downloads", "camera"), recentAlbums.map { it.id })
        assertEquals(downloadedAgain, recentAlbums.first().cover)
        assertEquals(listOf("camera", "downloads"), browseAlbums(albums, MediaBrowseOptions(sort = MediaSort.Date)).map { it.id })
    }

    @Test
    fun filteringTodayIncludesAnOldVideoSavedTodayWhenSortedByDateAdded() {
        val day = LocalDate.of(2026, 12, 7).toEpochDay()
        val today = pickerMillis(day)
        val savedToday = media(1, "download.mp4", video = true).copy(dateTaken = today - 86_400_000, dateAdded = today + 1000)
        val takenToday = media(2, "camera.jpg").copy(dateTaken = today + 1000, dateAdded = today - 86_400_000)
        val media = listOf(savedToday, takenToday)

        assertEquals(listOf(savedToday), browseMedia(media, MediaBrowseOptions(date = day), ZoneOffset.UTC))
        assertEquals(listOf(takenToday), browseMedia(media, MediaBrowseOptions(sort = MediaSort.Date, date = day), ZoneOffset.UTC))
    }

    private fun media(id: Long, name: String, size: Long? = 10, video: Boolean = false) = GalleryMedia(
        id = id,
        uri = Uri.parse("content://browse-test/$id"),
        displayName = name,
        dateTaken = id,
        width = 32,
        height = 32,
        albumName = "Tests",
        albumId = "tests",
        type = if (video) MediaType.Video else MediaType.Image,
        mimeType = if (video) "video/mp4" else "image/jpeg",
        sizeBytes = size,
    )
}
