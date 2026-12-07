package cum.nkds.naar

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import coil.decode.ImageDecoderDecoder
import coil.memory.MemoryCache
import cum.nkds.naar.data.GalleryPreferences
import cum.nkds.naar.data.history.MediaHistoryDatabase
import cum.nkds.naar.data.history.MediaHistoryRepository
import cum.nkds.naar.data.tags.TagDatabase
import cum.nkds.naar.data.tags.TagRepository

class NaarApplication : Application(), ImageLoaderFactory {
    val tagRepository by lazy { TagRepository(TagDatabase.open(this)) }
    val galleryPreferences by lazy {
        GalleryPreferences(getSharedPreferences("gallery_preferences", MODE_PRIVATE))
    }
    val mediaHistoryRepository by lazy { MediaHistoryRepository(MediaHistoryDatabase.open(this), galleryPreferences) }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components {
            add(ImageDecoderDecoder.Factory())
            add(VideoFrameDecoder.Factory())
        }
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.1)
                .build()
        }
        .build()
}
