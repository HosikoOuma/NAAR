package cum.nkds.naar.data.tags

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "tags", indices = [Index(value = ["name"], unique = true)])
data class Tag(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val displayOrder: Long,
)

// The UUID is our identity. Locations and MediaStore row identities are only evidence.
// Missing media/permissions never delete this record or its assignments.
@Entity(
    tableName = "media_references",
    indices = [
        Index(value = ["originalPath"], unique = true),
        Index(value = ["volumeName", "relativePath", "displayName"]),
        Index(value = ["boundVolume", "boundMediaType", "boundStoreId"]),
    ],
)
data class MediaReference(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val originalPath: String? = null,
    val volumeName: String? = null,
    val relativePath: String? = null,
    val displayName: String,
    val sizeBytes: Long? = null,
    val mimeType: String? = null,
    val sha256: String? = null,
    val boundVolume: String? = null,
    val boundMediaType: String? = null,
    val boundStoreId: Long? = null,
    val boundStoreVersion: String? = null,
    val boundGenerationAdded: Long? = null,
)

@Entity(
    tableName = "media_tags",
    primaryKeys = ["mediaId", "tagId"],
    foreignKeys = [
        ForeignKey(
            entity = MediaReference::class, parentColumns = ["id"], childColumns = ["mediaId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = Tag::class, parentColumns = ["id"], childColumns = ["tagId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("tagId")],
)
data class MediaTag(val mediaId: String, val tagId: String)

data class TagSnapshot(
    val tags: List<Tag> = emptyList(),
    val media: List<MediaReference> = emptyList(),
    val assignments: List<MediaTag> = emptyList(),
)
