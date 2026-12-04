package cum.nkds.naar.data.tags

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter
import java.io.Reader
import java.io.Writer
import java.util.UUID

/** Strict, bounded parsing: duplicate object keys and trailing data are errors. */
object BackupCodec {
    fun read(source: Reader, checkpoint: () -> Unit = {}): TagBackup {
        var characters = 0L
        val bounded = object : java.io.FilterReader(source) {
            override fun read(): Int = super.read().also { if (it >= 0) count(1) }
            override fun read(buffer: CharArray, offset: Int, length: Int): Int =
                super.read(buffer, offset, length).also { if (it > 0) count(it) }
            fun count(amount: Int) {
                characters += amount
                require(characters <= 32L * 1024 * 1024) { "Backup exceeds the 32 MiB text limit." }
                checkpoint()
            }
        }
        val reader = JsonReader(bounded).apply { strictness = Strictness.STRICT }
        var nodes = 0
        fun element(depth: Int): JsonElement {
            checkpoint()
            require(depth <= 24 && ++nodes <= 2_000_000) { "Backup is too complex." }
            return when (reader.peek()) {
                JsonToken.BEGIN_OBJECT -> JsonObject().apply {
                    reader.beginObject()
                    while (reader.hasNext()) {
                        val key = reader.nextName()
                        require(!has(key)) { "Duplicate JSON key: $key" }
                        add(key, element(depth + 1))
                    }
                    reader.endObject()
                }
                JsonToken.BEGIN_ARRAY -> JsonArray().apply {
                    reader.beginArray()
                    while (reader.hasNext()) add(element(depth + 1))
                    reader.endArray()
                }
                JsonToken.STRING -> JsonPrimitive(reader.nextString().also {
                    require(it.length <= 65_536) { "A backup string is too long." }
                })
                JsonToken.NUMBER -> {
                    val value = reader.nextString()
                    require(value.length <= 20) { "JSON integer is out of range." }
                    JsonPrimitive(requireNotNull(value.toLongOrNull()) { "Expected a JSON integer in range." })
                }
                JsonToken.BOOLEAN -> JsonPrimitive(reader.nextBoolean())
                JsonToken.NULL -> { reader.nextNull(); JsonNull.INSTANCE }
                else -> error("Expected a JSON value.")
            }
        }
        val root = element(0).objectValue()
        require(reader.peek() == JsonToken.END_DOCUMENT) { "Unexpected data after JSON." }
        return if (root.has("schemaVersion")) VersionedBackupCodec.read(root, checkpoint) else readLegacy(root, checkpoint)
    }

    fun write(snapshot: TagSnapshot, destination: Writer, checkpoint: () -> Unit = {}) =
        VersionedBackupCodec.write(snapshot, destination, checkpoint)


    private fun readLegacy(root: JsonObject, checkpoint: () -> Unit): TagBackup {
        require(root.keySet() == setOf("allTags", "tagsMap")) { "Expected allTags and tagsMap." }
        val names = root.required("allTags").arrayValue().map { it.stringValue() }
        require(names.all { it.isNotBlank() && it.length <= 512 } && names.toSet().size == names.size) {
            "Tag names must be non-empty, unique, and no longer than 512 characters."
        }
        val tags = names.mapIndexed { order, name -> Tag(stableId("tag", name), name, order.toLong()) }
        val tagsByName = tags.associateBy { it.name }
        val media = ArrayList<MediaReference>()
        val links = ArrayList<MediaTag>()
        root.required("tagsMap").objectValue().entrySet().forEach { (path, values) ->
            checkpoint()
            require(path.startsWith('/') && !path.endsWith('/')) { "Expected an absolute media file path." }
            val location = MediaLocation.fromLegacyPath(path)
            val reference = MediaReference(
                id = stableId("path", path), originalPath = path,
                volumeName = location?.volume, relativePath = location?.folder,
                displayName = location?.name ?: path.substringAfterLast('/'),
            )
            media.add(reference)
            val assignedNames = values.arrayValue().map { it.stringValue() }
            require(assignedNames.toSet().size == assignedNames.size) { "Duplicate assignment for $path" }
            assignedNames.forEach { name ->
                val tag = requireNotNull(tagsByName[name]) { "Assignment uses an undeclared tag: $name" }
                links.add(MediaTag(reference.id, tag.id))
            }
        }
        return TagBackup(TagSnapshot(tags, media, links))
    }

    private fun stableId(kind: String, value: String): String =
        UUID.nameUUIDFromBytes("naar:legacy:$kind:$value".toByteArray(Charsets.UTF_8)).toString()
}

internal fun JsonElement.objectValue(): JsonObject {
    require(isJsonObject) { "Expected a JSON object." }
    return asJsonObject
}

internal fun JsonElement.arrayValue(): JsonArray {
    require(isJsonArray) { "Expected a JSON array." }
    return asJsonArray
}

internal fun JsonElement.stringValue(): String {
    require(isJsonPrimitive && asJsonPrimitive.isString) { "Expected a JSON string." }
    return asString
}

internal fun JsonObject.required(name: String): JsonElement = requireNotNull(get(name)) { "Missing field: $name" }
