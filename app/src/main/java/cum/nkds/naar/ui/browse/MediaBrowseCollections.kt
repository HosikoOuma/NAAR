package cum.nkds.naar.ui.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import cum.nkds.naar.data.GalleryMedia
import cum.nkds.naar.data.MediaAlbum
import java.time.ZoneId
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

// Keep only the last result per navigation entry. Returning from the viewer can draw the grid
// immediately, while catalogue or filter changes still rebuild the collection off the main thread.
internal class MediaBrowseCache : ViewModel() {
    var media: CachedMedia? = null
    var albums: CachedAlbums? = null
}

internal data class MediaBrowseRequest(
    val media: List<GalleryMedia>,
    val options: MediaBrowseOptions,
    val query: String?,
    val tagId: String?,
    val mediaTags: Map<String, Set<String>>,
    val zone: ZoneId,
    val shuffleSeed: Long?,
)

internal data class CachedMedia(val request: MediaBrowseRequest, val results: List<GalleryMedia>)
internal data class AlbumBrowseRequest(val albums: List<MediaAlbum>, val options: MediaBrowseOptions, val zone: ZoneId)
internal data class CachedAlbums(val request: AlbumBrowseRequest, val results: List<MediaAlbum>)

@Composable
internal fun rememberBrowseMedia(
    media: List<GalleryMedia>,
    options: MediaBrowseOptions,
    query: String? = null,
    tagId: String? = null,
    mediaTags: Map<String, Set<String>> = emptyMap(),
    shuffleSeed: Long? = null,
): State<List<GalleryMedia>?> {
    val name = query?.trim()
    val zone = ZoneId.systemDefault()
    val cache: MediaBrowseCache = viewModel()
    val request = remember(media, options, name, tagId, mediaTags, zone, shuffleSeed) {
        MediaBrowseRequest(media, options, name, tagId, mediaTags, zone, shuffleSeed)
    }
    // Never leave click targets from an older filter or order on screen while rebuilding the list.
    val results = remember(request) {
        mutableStateOf(cache.media?.takeIf { it.request == request }?.results
            ?: if (media.isEmpty() || name == "") emptyList() else null)
    }
    LaunchedEffect(results) {
        if (results.value != null) return@LaunchedEffect
        val filtered = withContext(Dispatchers.Default) {
            val context = currentCoroutineContext()
            val sorted = browseMedia(media, options, zone, name, tagId, mediaTags) { context.ensureActive() }
            if (shuffleSeed != null) sorted.shuffled(Random(shuffleSeed)) else sorted
        }
        cache.media = CachedMedia(request, filtered)
        results.value = filtered
    }
    return results
}

@Composable
internal fun rememberBrowseAlbums(
    albums: List<MediaAlbum>,
    options: MediaBrowseOptions,
): State<List<MediaAlbum>?> {
    val zone = ZoneId.systemDefault()
    val cache: MediaBrowseCache = viewModel()
    val request = remember(albums, options, zone) { AlbumBrowseRequest(albums, options, zone) }
    val results = remember(request) {
        mutableStateOf(cache.albums?.takeIf { it.request == request }?.results
            ?: if (albums.isEmpty()) emptyList() else null)
    }
    LaunchedEffect(results) {
        if (results.value != null) return@LaunchedEffect
        val filtered = withContext(Dispatchers.Default) {
            val context = currentCoroutineContext()
            browseAlbums(albums, options, zone) { context.ensureActive() }
        }
        cache.albums = CachedAlbums(request, filtered)
        results.value = filtered
    }
    return results
}
