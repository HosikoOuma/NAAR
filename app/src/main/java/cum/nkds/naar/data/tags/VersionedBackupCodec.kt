package cum.nkds.naar.data.tags

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.stream.JsonWriter
import java.io.Writer

internal object VersionedBackupCodec {
    const val VERSION = 1

    fun read(root: JsonObject, checkpoint: () -> Unit): TagBackup {
        require(root.required("schemaVersion").longValue() == VERSION.toLong()) { "Unsupported backup schemaVersion." }
        require(root.keySet() == setOf("schemaVersion", "tags", "mediaReferences", "assignments")) { "Unexpected backup fields." }
        val tags = root.required("tags").arrayValue().map { element ->
            checkpoint()
            val value = element.objectValue()
            Tag(value.required("id").identifier(), value.required("name").stringValue().also {
                require(it.isNotBlank() && it.length <= 512) { "Invalid tag name." }
            }, value.required("displayOrder").longValue().also { require(it >= 0) { "Invalid tag order." } })
        }.sortedBy { it.displayOrder }
        require(tags.map { it.id }.toSet().size == tags.size) { "Duplicate tag identifier." }
        require(tags.map { it.name }.toSet().size == tags.size) { "Duplicate tag name." }
        require(tags.map { it.displayOrder }.toSet().size == tags.size) { "Duplicate tag order." }
        val media = root.required("mediaReferences").arrayValue().map { element ->
            checkpoint()
            val value = element.objectValue()
            MediaReference(
                id = value.required("id").identifier(),
                originalPath = value.optionalString("originalPath"),
                volumeName = value.optionalString("volumeName"),
                relativePath = value.optionalString("relativePath"),
                displayName = value.required("displayName").stringValue(),
                sizeBytes = value.optionalLong("sizeBytes"),
                mimeType = value.optionalString("mimeType"),
                sha256 = value.optionalString("sha256"),
                boundVolume = value.optionalString("boundVolume"),
                boundMediaType = value.optionalString("boundMediaType"),
                boundStoreId = value.optionalLong("boundStoreId"),
                boundStoreVersion = value.optionalString("boundStoreVersion"),
                boundGenerationAdded = value.optionalLong("boundGenerationAdded"),
            ).also { reference ->
                require(reference.displayName.isNotBlank() && '/' !in reference.displayName) { "Invalid media name." }
                require(reference.originalPath?.let { it.startsWith('/') && !it.endsWith('/') } != false) { "Invalid original path." }
                require(reference.sizeBytes?.let { it >= 0 } != false) { "Invalid file size." }
                require(reference.boundStoreId?.let { it >= 0 } != false) { "Invalid MediaStore ID." }
                require(reference.boundGenerationAdded?.let { it >= 0 } != false) { "Invalid generation." }
                require(reference.sha256?.matches(Regex("[a-fA-F0-9]{64}")) != false) { "Invalid SHA-256." }
                require(reference.volumeName?.isNotBlank() != false && reference.boundVolume?.isNotBlank() != false) { "Invalid volume." }
                reference.relativePath?.let { folder ->
                    require(folder.isEmpty() || (!folder.startsWith('/') && folder.endsWith('/') &&
                        folder.dropLast(1).split('/').all { it.isNotEmpty() && it != "." && it != ".." })) { "Invalid relative folder." }
                }
                require((reference.volumeName == null) == (reference.relativePath == null)) { "Incomplete media location." }
                require(reference.boundMediaType == null || reference.boundMediaType in setOf("Image", "Video")) { "Invalid media type." }
            }
        }
        require(media.map { it.id }.toSet().size == media.size) { "Duplicate media identifier." }
        val paths = media.mapNotNull { it.originalPath }
        require(paths.toSet().size == paths.size) { "Duplicate original path." }
        val tagIds = tags.mapTo(HashSet()) { it.id }
        val mediaIds = media.mapTo(HashSet()) { it.id }
        val assignments = root.required("assignments").arrayValue().map { element ->
            checkpoint()
            val value = element.objectValue()
            MediaTag(value.required("mediaId").identifier(), value.required("tagId").identifier()).also {
                require(it.mediaId in mediaIds && it.tagId in tagIds) { "Assignment references an undeclared tag or media." }
            }
        }
        require(assignments.toSet().size == assignments.size) { "Duplicate assignment." }
        return TagBackup(TagSnapshot(tags, media, assignments), VERSION)
    }

    fun write(snapshot: TagSnapshot, destination: Writer, checkpoint: () -> Unit) {
        val writer = JsonWriter(destination).apply { serializeNulls = true; setIndent("  ") }
        writer.beginObject().name("schemaVersion").value(VERSION)
        writer.name("tags").beginArray()
        snapshot.tags.forEach { tag ->
            checkpoint()
            writer.beginObject().name("id").value(tag.id).name("name").value(tag.name)
                .name("displayOrder").value(tag.displayOrder).endObject()
        }
        writer.endArray().name("mediaReferences").beginArray()
        snapshot.media.forEach { media ->
            checkpoint()
            writer.beginObject()
                .name("id").value(media.id)
                .name("originalPath").value(media.originalPath)
                .name("volumeName").value(media.volumeName)
                .name("relativePath").value(media.relativePath)
                .name("displayName").value(media.displayName)
                .name("sizeBytes").value(media.sizeBytes)
                .name("mimeType").value(media.mimeType)
                .name("sha256").value(media.sha256)
                .name("boundVolume").value(media.boundVolume)
                .name("boundMediaType").value(media.boundMediaType)
                .name("boundStoreId").value(media.boundStoreId)
                .name("boundStoreVersion").value(media.boundStoreVersion)
                .name("boundGenerationAdded").value(media.boundGenerationAdded)
                .endObject()
        }
        writer.endArray().name("assignments").beginArray()
        snapshot.assignments.forEach { link ->
            checkpoint()
            writer.beginObject().name("mediaId").value(link.mediaId).name("tagId").value(link.tagId).endObject()
        }
        writer.endArray().endObject()
        writer.flush()
    }
}

private fun JsonElement.identifier(): String = stringValue().also {
    require(it.isNotBlank() && it.length <= 128) { "Invalid identifier." }
}

private fun JsonElement.longValue(): Long {
    require(isJsonPrimitive && asJsonPrimitive.isNumber) { "Expected an integer." }
    return requireNotNull(asString.toLongOrNull()) { "Expected an integer in range." }
}

private fun JsonObject.optionalString(name: String): String? = get(name)?.takeUnless { it.isJsonNull }?.stringValue()
private fun JsonObject.optionalLong(name: String): Long? = get(name)?.takeUnless { it.isJsonNull }?.longValue()
