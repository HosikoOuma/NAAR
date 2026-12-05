package cum.nkds.naar.data

import android.content.Context
import android.graphics.ImageDecoder
import coil.ImageLoader
import coil.decode.BitmapFactoryDecoder
import coil.decode.Decoder
import coil.decode.ImageDecoderDecoder
import coil.fetch.SourceResult
import coil.request.ImageRequest
import coil.request.Options

/** Posters stay still in grids and adjacent pages; the current image can animate. */
internal fun mediaImageRequest(context: Context, media: GalleryMedia, animate: Boolean): ImageRequest =
    ImageRequest.Builder(context)
        .data(media.uri)
        // A cached poster must never replace an animated drawable in the viewer.
        .setParameter("naar:image-mode", if (animate) "viewer" else "poster")
        .apply {
            if (!media.isVideo) {
                decoderFactory(if (animate) ViewerImageDecoder else PosterImageDecoder)
            }
        }
        .build()

private val PosterImageDecoder = BitmapFactoryDecoder.Factory()

private object ViewerImageDecoder : Decoder.Factory {
    override fun create(result: SourceResult, options: Options, imageLoader: ImageLoader): Decoder? {
        // Keep Coil's fallback for formats the platform ImageDecoder cannot handle.
        val mimeType = result.mimeType
        if (mimeType != null && !ImageDecoder.isMimeTypeSupported(mimeType)) return null
        // ImageDecoder handles animation, EXIF orientation and Ultra HDR gain maps natively.
        return ImageDecoderDecoder(result.source, options)
    }
}
