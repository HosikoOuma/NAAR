package cum.nkds.naar.data.tags

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update

@Dao
interface TagDao {
    @Query("SELECT * FROM tags ORDER BY displayOrder, id")
    suspend fun tags(): List<Tag>

    @Query("SELECT * FROM media_references ORDER BY id")
    suspend fun media(): List<MediaReference>

    @Query("SELECT * FROM media_references WHERE volumeName = :volume AND relativePath = :folder AND displayName = :name")
    suspend fun referencesAt(volume: String, folder: String, name: String): List<MediaReference>

    @Query("SELECT * FROM media_references WHERE boundVolume = :volume AND boundMediaType = :type AND boundStoreId = :id AND boundStoreVersion = :version AND boundGenerationAdded = :generation")
    suspend fun referencesByIdentity(volume: String, type: String, id: Long, version: String, generation: Long): List<MediaReference>

    @Query("SELECT * FROM media_tags ORDER BY mediaId, tagId")
    suspend fun assignments(): List<MediaTag>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTags(tags: List<Tag>): List<Long>

    @Update
    suspend fun updateTags(tags: List<Tag>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMedia(media: List<MediaReference>)

    @Update
    suspend fun updateMedia(media: List<MediaReference>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAssignments(assignments: List<MediaTag>): List<Long>

    @Query("DELETE FROM media_tags WHERE mediaId = :mediaId AND tagId = :tagId")
    suspend fun removeAssignment(mediaId: String, tagId: String)

    @Query("DELETE FROM media_tags WHERE tagId = :tagId")
    suspend fun removeTagAssignments(tagId: String)

    @Query("DELETE FROM tags WHERE id = :tagId")
    suspend fun deleteTag(tagId: String)
}

@Database(entities = [Tag::class, MediaReference::class, MediaTag::class], version = 1, exportSchema = true)
abstract class TagDatabase : RoomDatabase() {
    abstract fun tags(): TagDao

    companion object {
        fun open(context: Context): TagDatabase = Room.databaseBuilder(
            context.applicationContext, TagDatabase::class.java, "naar-tags.db",
        ).build()
        // Add explicit migrations when increasing version. Never enable destructive fallback.
    }
}
