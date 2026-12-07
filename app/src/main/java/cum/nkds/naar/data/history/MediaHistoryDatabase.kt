package cum.nkds.naar.data.history

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "media_history", indices = [Index("lastViewedAt")])
data class MediaHistoryEntry(
    @PrimaryKey val mediaKey: String,
    val lastViewedAt: Long,
    val storeVersion: String? = null,
    val generationAdded: Long? = null,
)

@Dao
interface MediaHistoryDao {
    @Query("SELECT * FROM media_history ORDER BY lastViewedAt DESC, rowid DESC")
    fun observeEntries(): Flow<List<MediaHistoryEntry>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun record(entry: MediaHistoryEntry)

    @Query("DELETE FROM media_history")
    suspend fun clear()
}

@Database(entities = [MediaHistoryEntry::class], version = 1, exportSchema = true)
abstract class MediaHistoryDatabase : RoomDatabase() {
    abstract fun history(): MediaHistoryDao

    companion object {
        fun open(context: Context): MediaHistoryDatabase = Room.databaseBuilder(
            context.applicationContext, MediaHistoryDatabase::class.java, "naar-history.db",
        ).build()
    }
}
