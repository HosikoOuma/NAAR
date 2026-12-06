package cum.nkds.naar.data

import android.app.WallpaperManager
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import cum.nkds.naar.R

internal fun setPhotoAsWallpaper(context: Context, media: GalleryMedia): Boolean {
    if (media.isVideo || media.isTrashed) return false
    return try {
        val intent = WallpaperManager.getInstance(context).getCropAndSetWallpaperIntent(media.uri).apply {
            clipData = ClipData.newRawUri(media.displayName, media.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        Toast.makeText(context, R.string.set_wallpaper_error, Toast.LENGTH_LONG).show()
        false
    }
}
