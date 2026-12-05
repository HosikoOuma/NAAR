package cum.nkds.naar.data

import android.graphics.ColorSpace
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaFormat
import android.os.Build

enum class MediaDynamicRange { Sdr, UltraHdr, Hlg, Pq }

data class ImageDisplayInfo(
    val dynamicRange: MediaDynamicRange,
    val colorSpace: String?,
    val isWideColorGamut: Boolean = false,
)

internal fun Drawable.imageDisplayInfo(): ImageDisplayInfo? {
    val bitmap = (this as? BitmapDrawable)?.bitmap ?: return null
    val space = bitmap.colorSpace
    val range = if (Build.VERSION.SDK_INT >= 34) {
        when {
            bitmap.hasGainmap() -> MediaDynamicRange.UltraHdr
            space == ColorSpace.get(ColorSpace.Named.BT2020_HLG) -> MediaDynamicRange.Hlg
            space == ColorSpace.get(ColorSpace.Named.BT2020_PQ) -> MediaDynamicRange.Pq
            else -> MediaDynamicRange.Sdr
        }
    } else {
        MediaDynamicRange.Sdr
    }
    return ImageDisplayInfo(range, space?.name, space?.isWideGamut == true)
}

internal fun videoDynamicRange(colorTransfer: Int?): MediaDynamicRange? = when (colorTransfer) {
    MediaFormat.COLOR_TRANSFER_HLG -> MediaDynamicRange.Hlg
    MediaFormat.COLOR_TRANSFER_ST2084 -> MediaDynamicRange.Pq
    MediaFormat.COLOR_TRANSFER_SDR_VIDEO, MediaFormat.COLOR_TRANSFER_LINEAR -> MediaDynamicRange.Sdr
    else -> null
}
