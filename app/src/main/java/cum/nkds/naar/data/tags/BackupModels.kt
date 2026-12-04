package cum.nkds.naar.data.tags

data class TagBackup(val snapshot: TagSnapshot, val schemaVersion: Int? = null)

data class BackupAnalysis(
    val tags: Int,
    val references: Int,
    val assignments: Int,
    val matched: Int,
    val matchedAssignments: Int,
    val unmatched: Int,
    val singleNameCandidate: Int,
    val multipleNameCandidates: Int,
    val noNameCandidates: Int,
)

fun analyzeBackup(backup: TagBackup, index: MediaIndex): BackupAnalysis {
    val matched = backup.snapshot.media.filter { index.match(it) != null }.mapTo(HashSet()) { it.id }
    val unmatched = backup.snapshot.media.filter { it.id !in matched }
    return BackupAnalysis(
        tags = backup.snapshot.tags.size,
        references = backup.snapshot.media.size,
        assignments = backup.snapshot.assignments.size,
        matched = matched.size,
        matchedAssignments = backup.snapshot.assignments.count { it.mediaId in matched },
        unmatched = unmatched.size,
        singleNameCandidate = unmatched.count { index.nameCandidateCount(it.displayName) == 1 },
        multipleNameCandidates = unmatched.count { index.nameCandidateCount(it.displayName) > 1 },
        noNameCandidates = unmatched.count { index.nameCandidateCount(it.displayName) == 0 },
    )
}

data class ImportReport(
    val addedTags: Int,
    val existingTags: Int,
    val addedReferences: Int,
    val existingReferences: Int,
    val addedAssignments: Int,
    val existingAssignments: Int,
    val unmatchedReferences: Int,
)
