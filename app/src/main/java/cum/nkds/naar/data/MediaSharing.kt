package cum.nkds.naar.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import cum.nkds.naar.R

internal fun mediaShareIntent(media: List<GalleryMedia>): Intent {
    require(media.isNotEmpty())
    val types = media.map { it.mimeType }.distinct()
    val families = types.map { it.substringBefore('/') }.distinct()
    val mime = when {
        types.size == 1 -> types.first()
        families.size == 1 -> "${families.first()}/*"
        else -> "*/*"
    }
    return Intent(if (media.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
        type = mime
        if (media.size == 1) putExtra(Intent.EXTRA_STREAM, media.first().uri)
        else putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(media.map { it.uri }))
        clipData = ClipData.newRawUri(media.first().displayName, media.first().uri).apply {
            media.drop(1).forEach { addItem(ClipData.Item(it.uri)) }
        }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

internal fun shareMedia(context: Context, media: List<GalleryMedia>) {
    if (media.isEmpty()) return
    try {
        context.startActivity(Intent.createChooser(mediaShareIntent(media), context.getString(R.string.share_photo)))
    } catch (_: Exception) {
        Toast.makeText(context, R.string.share_media_error, Toast.LENGTH_LONG).show()
    }
}
