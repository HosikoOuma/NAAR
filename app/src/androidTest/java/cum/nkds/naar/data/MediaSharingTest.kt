package cum.nkds.naar.data

import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@Suppress("DEPRECATION")
class MediaSharingTest {
    private fun media(id: Long, mime: String) = GalleryMedia(
        id = id, uri = Uri.parse("content://media/external_primary/images/media/$id"),
        displayName = "item-$id", dateTaken = id, width = 100, height = 100,
        albumId = "tests", albumName = "Tests", mimeType = mime,
        type = if (mime.startsWith("video/")) MediaType.Video else MediaType.Image,
    )

    @Test
    fun oneFileUsesSingleStreamAndGrantsReadAccess() {
        val photo = media(1, "image/jpeg")
        val intent = mediaShareIntent(listOf(photo))
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("image/jpeg", intent.type)
        assertEquals(photo.uri, intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        assertEquals(photo.uri, intent.clipData!!.getItemAt(0).uri)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun multipleFilesUseTheCommonMimeAndGrantEveryUri() {
        val photos = listOf(media(1, "image/jpeg"), media(2, "image/png"))
        val intent = mediaShareIntent(photos)
        assertEquals(Intent.ACTION_SEND_MULTIPLE, intent.action)
        assertEquals("image/*", intent.type)
        assertEquals(photos.map { it.uri }, intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM))
        assertEquals(photos.map { it.uri }, (0 until intent.clipData!!.itemCount).map { intent.clipData!!.getItemAt(it).uri })
        assertEquals("*/*", mediaShareIntent(photos + media(3, "video/mp4")).type)
    }

    @Test
    fun sharingPreservesSelectionOrderInBothStreamsAndClipData() {
        val selected = listOf(media(8, "image/jpeg"), media(2, "image/jpeg"), media(6, "video/mp4"))
        val intent = mediaShareIntent(selected)
        val expected = selected.map { it.uri }
        assertEquals(expected, intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM))
        val clip = requireNotNull(intent.clipData)
        assertEquals(expected, (0 until clip.itemCount).map { clip.getItemAt(it).uri })
    }
}
