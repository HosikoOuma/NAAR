package cum.nkds.naar.data

import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import java.util.Locale

/** ExternalStorageProvider IDs describe local paths; other providers' IDs are opaque. */
internal fun localDocumentFolder(uri: Uri): MediaFolder {
    require(uri.scheme == "content" && uri.authority == "com.android.externalstorage.documents") {
        "Choose a folder in internal storage or on an SD card."
    }
    require(DocumentsContract.isTreeUri(uri)) { "Choose a folder using the system folder picker." }
    val id = if (uri.pathSegments.contains("document")) DocumentsContract.getDocumentId(uri)
        else DocumentsContract.getTreeDocumentId(uri)
    val volume = id.substringBefore(':')
    val path = id.substringAfter(':', "").trimEnd('/')
    require(volume.isNotBlank() && path.isNotBlank()) { "Choose a folder inside the storage volume." }
    return MediaFolder(
        volumeName = if (volume.equals("primary", ignoreCase = true)) MediaStore.VOLUME_EXTERNAL_PRIMARY else volume.lowercase(Locale.ROOT),
        relativePath = "$path/",
        documentUri = DocumentsContract.buildDocumentUriUsingTree(uri, id).toString(),
    )
}

internal fun MediaFolder.sameLocation(other: MediaFolder?): Boolean = other?.key == key
