package cum.nkds.naar.data

/** A directory on a storage volume, optionally accessed through a granted document tree. */
data class MediaFolder(val volumeName: String, val relativePath: String, val documentUri: String? = null) {
    init {
        require(volumeName.isNotBlank())
        require(relativePath.endsWith('/') && relativePath.dropLast(1).split('/').all(::isSafeMediaPathSegment))
    }

    val key: String get() = "$volumeName:$relativePath"
    val name: String get() = relativePath.trimEnd('/').substringAfterLast('/')

    fun accepts(media: List<GalleryMedia>): Boolean = documentUri != null || media.all { item ->
        relativePath.substringBefore('/') in when (item.type) {
            MediaType.Image -> setOf("DCIM", "Pictures", "Download")
            MediaType.Video -> setOf("DCIM", "Movies", "Pictures", "Download")
        }
    }
}

private fun isSafeMediaPathSegment(name: String): Boolean =
    name.isNotEmpty() && name != "." && name != ".." &&
        name.none { it == '/' || it == '\\' || it == ':' || it.code < 32 || it.code == 127 }

internal fun isValidMediaFolderName(name: String): Boolean =
    name.isNotBlank() && name == name.trim() && name != "." && name != ".." &&
        !name.startsWith('.') && name.toByteArray(Charsets.UTF_8).size <= 255 &&
        name.none { it == '/' || it == '\\' || it == ':' || it.code < 32 || it.code == 127 }

internal fun uniqueMediaName(original: String, exists: (String) -> Boolean): String {
    if (!exists(original)) return original
    val dot = original.lastIndexOf('.').takeIf { it > 0 } ?: original.length
    val stem = original.substring(0, dot)
    val extension = original.substring(dot)
    for (number in 1..100_000) {
        val suffix = " ($number)$extension"
        var prefix = stem
        while ((prefix + suffix).toByteArray(Charsets.UTF_8).size > 255 && prefix.isNotEmpty()) {
            prefix = prefix.substring(0, prefix.offsetByCodePoints(prefix.length, -1))
        }
        val candidate = prefix + suffix
        if (!exists(candidate)) return candidate
    }
    error("Could not find an unused filename.")
}

fun GalleryMedia.folderOrNull(): MediaFolder? {
    val volume = volumeName ?: return null
    val path = relativePath?.trim('/')?.takeIf { it.isNotBlank() } ?: return null
    return runCatching { MediaFolder(volume, "$path/") }.getOrNull()
}

enum class MediaTransferMode { Move, Copy }
