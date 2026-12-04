package cum.nkds.naar.data.tags

import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

class BackupImporter(private val database: TagDatabase) {
    /** All mutations, including binding updates, commit together or roll back together. */
    suspend fun merge(
        backup: TagBackup,
        index: MediaIndex,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): ImportReport = withContext(Dispatchers.IO) {
        database.withTransaction {
            val dao = database.tags()
            val existingTags = dao.tags()
            val tagsByName = existingTags.associateBy { it.name }.toMutableMap()
            val tagsById = existingTags.associateBy { it.id }
            val tagIds = HashMap<String, String>()
            val newTags = ArrayList<Tag>()
            var order = existingTags.maxOfOrNull { it.displayOrder } ?: -1
            backup.snapshot.tags.forEach { incoming ->
                currentCoroutineContext().ensureActive()
                require(tagsById[incoming.id]?.name?.let { it == incoming.name } != false) { "Conflicting tag identifier." }
                val target = tagsByName[incoming.name] ?: incoming.copy(
                    displayOrder = if (existingTags.isEmpty()) incoming.displayOrder else Math.addExact(order, 1).also { order = it },
                ).also { newTags.add(it); tagsByName[it.name] = it }
                tagIds[incoming.id] = target.id
            }

            val existingMedia = dao.media()
            val byId = existingMedia.associateBy { it.id }.toMutableMap()
            val byPath = existingMedia.filter { it.originalPath != null }.associateBy { it.originalPath!! }.toMutableMap()
            // Merge imported legacy paths into references already attached to the
            // same currently visible item instead of creating parallel references.
            val byResolvedKey = existingMedia.mapNotNull { reference ->
                index.match(reference)?.key?.let { it to reference }
            }.groupBy({ it.first }, { it.second })
            val mediaIds = HashMap<String, String>()
            val newMedia = ArrayList<MediaReference>()
            val updatedMedia = ArrayList<MediaReference>()
            backup.snapshot.media.forEach { incoming ->
                currentCoroutineContext().ensureActive()
                val sameId = byId[incoming.id]
                val samePath = incoming.originalPath?.let(byPath::get)
                require(sameId == null || samePath == null || sameId.id == samePath.id) { "Conflicting media identifiers." }
                val previous = sameId ?: samePath ?: index.match(incoming)?.key?.let { byResolvedKey[it]?.firstOrNull() }
                require(previous?.originalPath == null || incoming.originalPath == null || previous.originalPath == incoming.originalPath) {
                    "Conflicting original media paths."
                }
                val combined = previous?.copy(
                    originalPath = previous.originalPath ?: incoming.originalPath,
                    volumeName = previous.volumeName ?: incoming.volumeName,
                    relativePath = previous.relativePath ?: incoming.relativePath,
                    sizeBytes = previous.sizeBytes ?: incoming.sizeBytes,
                    mimeType = previous.mimeType ?: incoming.mimeType,
                    sha256 = previous.sha256 ?: incoming.sha256,
                ) ?: incoming
                val target = index.match(combined)?.let(combined::boundTo) ?: combined
                if (previous == null) newMedia.add(target) else if (previous != target) updatedMedia.add(target)
                byId[target.id] = target
                target.originalPath?.let { byPath[it] = target }
                mediaIds[incoming.id] = target.id
            }

            suspend fun checkpoint() { currentCoroutineContext().ensureActive(); yield() }
            newTags.chunked(400).forEach { dao.insertTags(it); checkpoint() }
            var written = 0
            newMedia.chunked(400).forEach {
                dao.insertMedia(it)
                written += it.size
                onProgress(written, newMedia.size)
                checkpoint()
            }
            updatedMedia.chunked(400).forEach { dao.updateMedia(it); checkpoint() }
            val assignments = backup.snapshot.assignments.map { incoming ->
                currentCoroutineContext().ensureActive()
                MediaTag(mediaIds.getValue(incoming.mediaId), tagIds.getValue(incoming.tagId))
            }
            var addedAssignments = 0
            assignments.chunked(400).forEach { batch ->
                addedAssignments += dao.insertAssignments(batch).count { it != -1L }
                checkpoint()
            }
            val unmatched = backup.snapshot.media.count { index.match(byId.getValue(mediaIds.getValue(it.id))) == null }
            currentCoroutineContext().ensureActive()
            ImportReport(
                addedTags = newTags.size, existingTags = backup.snapshot.tags.size - newTags.size,
                addedReferences = newMedia.size, existingReferences = backup.snapshot.media.size - newMedia.size,
                addedAssignments = addedAssignments, existingAssignments = assignments.size - addedAssignments,
                unmatchedReferences = unmatched,
            )
        }
    }
}
