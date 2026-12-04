package cum.nkds.naar.data.tags

data class MediaLocation(val volume: String, val folder: String, val name: String) {
    companion object {
        fun fromLegacyPath(path: String): MediaLocation? {
            val prefix = "/storage/emulated/0/"
            if (!path.startsWith(prefix)) return null
            val relative = path.removePrefix(prefix)
            if (relative.isEmpty() || relative.endsWith('/') || relative.split('/').any { it == ".." || it == "." || it.isEmpty() }) return null
            val separator = relative.lastIndexOf('/')
            return MediaLocation(
                "external_primary",
                if (separator < 0) "" else relative.substring(0, separator + 1),
                relative.substring(separator + 1),
            )
        }
    }
}

data class StoreIdentity(
    val volume: String,
    val type: String,
    val id: Long,
    val version: String,
    val generationAdded: Long,
)

data class IndexedMedia(
    val key: String,
    val location: MediaLocation?,
    val type: String,
    val storeId: Long,
    val storeVersion: String?,
    val generationAdded: Long?,
    val sizeBytes: Long?,
    val mimeType: String?,
    val storeFingerprint: String? = null,
) {
    val identity: StoreIdentity? get() = location?.volume?.let { volume ->
        storeVersion?.let { version ->
            val scopedVersion = storeFingerprint?.let { "$it|$version" } ?: version
            generationAdded?.takeIf { it > 0 }?.let { StoreIdentity(volume, type, storeId, scopedVersion, it) }
        }
    }
}

fun MediaReference.location(): MediaLocation? = volumeName?.let { volume ->
    relativePath?.let { MediaLocation(volume, it, displayName) }
}

fun MediaReference.identity(): StoreIdentity? {
    return StoreIdentity(
        boundVolume ?: return null,
        boundMediaType ?: return null,
        boundStoreId ?: return null,
        boundStoreVersion ?: return null,
        boundGenerationAdded?.takeIf { it > 0 } ?: return null,
    )
}

fun MediaReference.boundTo(media: IndexedMedia): MediaReference = copy(
    volumeName = media.location?.volume ?: volumeName,
    relativePath = media.location?.folder ?: relativePath,
    displayName = media.location?.name ?: displayName,
    sizeBytes = media.sizeBytes ?: sizeBytes,
    mimeType = media.mimeType ?: mimeType,
    boundVolume = media.location?.volume,
    boundMediaType = media.type,
    boundStoreId = media.storeId,
    boundStoreVersion = media.identity?.version,
    boundGenerationAdded = media.generationAdded,
)

// Built once per catalogue, never once per reference or thumbnail.
class MediaIndex(source: List<IndexedMedia>, val storeFingerprint: String? = null) {
    val media: List<IndexedMedia> = source.map { item ->
        if (storeFingerprint == null || item.storeFingerprint == storeFingerprint) item
        else item.copy(storeFingerprint = storeFingerprint)
    }
    private val mediaByKey = media.associateBy { it.key }
    private val locations = media.filter { it.location != null }.groupBy { it.location!! }
    private val identities = media.filter { it.identity != null }.groupBy { it.identity!! }
    private val names = media.filter { it.location != null }.groupingBy { it.location!!.name }.eachCount()

    fun exact(location: MediaLocation?): IndexedMedia? = locations[location]?.singleOrNull()
    fun mediaForKey(key: String): IndexedMedia? = mediaByKey[key]
    fun nameCandidateCount(name: String): Int = names[name] ?: 0

    fun match(reference: MediaReference): IndexedMedia? {
        val identity = reference.identity()
        val identityIsLocal = identity != null && if (storeFingerprint == null) {
            '|' !in identity.version
        } else {
            identity.version.startsWith("$storeFingerprint|")
        }
        if (identityIsLocal && identity != null) {
            // A row ID is trustworthy only within the same MediaStore database version,
            // with its original generation. This supports renames/moves within that row.
            val sameRow = identities[identity]?.singleOrNull()
            if (sameRow != null && (reference.sizeBytes == null || sameRow.sizeBytes == reference.sizeBytes)) {
                return sameRow
            }
            // A same-install identity is stronger evidence than a path. If it no
            // longer agrees, do not silently fall back to a possibly reused path.
            return null
        }
        // MediaStore IDs from other installs cannot be compared. Use the full
        // location for cross-device backup matching instead.
        return exact(reference.location())?.takeIf {
            (reference.sizeBytes == null || reference.sizeBytes == it.sizeBytes) &&
                (reference.mimeType == null || reference.mimeType == it.mimeType)
        }
    }
}
