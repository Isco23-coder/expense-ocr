package app.expensetracker.data

import androidx.room.Dao
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** A payment caught from a bank or wallet notification, waiting for the person to confirm it. */
@Entity(tableName = "pending", indices = [Index(value = ["sourceKey"], unique = true)])
data class Pending(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Identifies one notification so a re-posted one is not caught twice. */
    val sourceKey: String,
    val app: String,
    val amountSatang: Long,
    val epochDay: Long,
    val merchant: String,
    val category: String?,
    val text: String,
    val postedAt: Long,
    @ColumnInfo(defaultValue = "THB") val profile: String = "THB",
)

@Dao
interface PendingDao {
    @Query("SELECT * FROM pending WHERE profile = :profile ORDER BY postedAt")
    fun all(profile: String): Flow<List<Pending>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(p: Pending): Long

    @Query("DELETE FROM pending WHERE id = :id")
    suspend fun delete(id: Long)
}
