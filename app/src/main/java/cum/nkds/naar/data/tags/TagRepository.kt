package cum.nkds.naar.data.tags

import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class TagRepository(val database: TagDatabase) {
    private val dao = database.tags()

    fun observeSnapshot(): Flow<TagSnapshot> = database.invalidationTracker
        .createFlow("tags", "media_references", "media_tags", emitInitialState = true)
        .conflate()
        .map { snapshot() }
        .flowOn(Dispatchers.IO)

    suspend fun snapshot(): TagSnapshot = withContext(Dispatchers.IO) {
        database.withTransaction { TagSnapshot(dao.tags(), dao.media(), dao.assignments()) }
    }

    suspend fun createTag(name: String) = withContext(Dispatchers.IO) {
        require(name.isNotBlank()) { "Enter a tag name." }
        require(name.length <= 512) { "Tag names can contain up to 512 characters." }
        database.withTransaction {
            val tags = dao.tags()
            require(tags.none { it.name == name }) { "A tag with this name already exists." }
            dao.insertTags(listOf(Tag(name = name, displayOrder = Math.addExact(tags.maxOfOrNull { it.displayOrder } ?: -1, 1))))
        }
    }

    suspend fun deleteTag(tagId: String) = withContext(Dispatchers.IO) {
        database.withTransaction {
            dao.removeTagAssignments(tagId)
            dao.deleteTag(tagId)
        }
    }

    suspend fun setTag(media: IndexedMedia, index: MediaIndex, tagId: String, assigned: Boolean) =
        setTags(listOf(media), index, tagId, assigned)

    suspend fun setTags(media: List<IndexedMedia>, index: MediaIndex, tagId: String, assigned: Boolean) = withContext(Dispatchers.IO) {
        database.withTransaction {
            require(dao.tags().any { it.id == tagId }) { "This tag no longer exists." }
            media.distinctBy { it.key }.forEach { item ->
                currentCoroutineContext().ensureActive()
                setTagAssignment(index.mediaForKey(item.key) ?: item, index, tagId, assigned)
            }
        }
    }

    private suspend fun setTagAssignment(currentMedia: IndexedMedia, index: MediaIndex, tagId: String, assigned: Boolean) {
        require(currentMedia.location != null) { "This media has no reliable storage location yet. Refresh the gallery and try again." }
        val location = requireNotNull(currentMedia.location)
        val candidates = LinkedHashMap<String, MediaReference>()
        dao.referencesAt(location.volume, location.folder, location.name).forEach { candidates[it.id] = it }
        currentMedia.identity?.let { identity ->
            dao.referencesByIdentity(
                identity.volume, identity.type, identity.id, identity.version, identity.generationAdded,
            ).forEach { candidates[it.id] = it }
        }
        val references = candidates.values.filter { index.match(it)?.key == currentMedia.key }
        if (assigned) {
            val reference = references.firstOrNull() ?: MediaReference(
                displayName = location.name,
            ).boundTo(currentMedia).also { dao.insertMedia(listOf(it)) }
            dao.insertAssignments(listOf(MediaTag(reference.id, tagId)))
        } else {
            // Several historical paths may now resolve to one file. Remove from all.
            references.forEach { dao.removeAssignment(it.id, tagId) }
        }
    }

    /** Preserve assignments when an explicit move changes a file's path or MediaStore row. */
    suspend fun relocate(source: IndexedMedia, destination: IndexedMedia) = withContext(Dispatchers.IO) {
        val sourceIndex = MediaIndex(listOf(source), source.storeFingerprint)
        database.withTransaction {
            val candidates = LinkedHashMap<String, MediaReference>()
            source.location?.let { location ->
                dao.referencesAt(location.volume, location.folder, location.name).forEach { candidates[it.id] = it }
            }
            source.identity?.let { identity ->
                dao.referencesByIdentity(identity.volume, identity.type, identity.id, identity.version, identity.generationAdded)
                    .forEach { candidates[it.id] = it }
            }
            val updates = candidates.values.filter { sourceIndex.match(it)?.key == source.key }
                .map { it.boundTo(destination) }
            updates.chunked(400).forEach { dao.updateMedia(it) }
        }
    }

    suspend fun reconcile(index: MediaIndex) = withContext(Dispatchers.IO) {
        database.withTransaction {
            val updates = dao.media().mapNotNull { reference ->
                currentCoroutineContext().ensureActive()
                index.match(reference)?.let(reference::boundTo)?.takeIf { it != reference }
            }
            updates.chunked(400).forEach {
                currentCoroutineContext().ensureActive()
                dao.updateMedia(it)
            }
        }
    }
}

data class TagProjection(
    val tags: List<Tag> = emptyList(),
    val assignmentsByMedia: Map<String, Set<String>> = emptyMap(),
) {
    companion object {
        fun build(snapshot: TagSnapshot, index: MediaIndex): TagProjection {
            val keysByReference = snapshot.media.mapNotNull { reference ->
                index.match(reference)?.let { reference.id to it.key }
            }.toMap()
            val assignments = HashMap<String, MutableSet<String>>()
            snapshot.assignments.forEach { link ->
                keysByReference[link.mediaId]?.let { key -> assignments.getOrPut(key) { HashSet() }.add(link.tagId) }
            }
            return TagProjection(snapshot.tags, assignments)
        }
    }
}
