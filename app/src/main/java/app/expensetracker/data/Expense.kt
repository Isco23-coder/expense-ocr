package app.expensetracker.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** One expense. Money is kept in satang (1/100 baht) so sums stay exact. */
@Entity(tableName = "expenses")
data class Expense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountSatang: Long,
    val category: String,
    val epochDay: Long,
    val note: String = "",
    val imagePath: String? = null,
    /** SHA-256 of the receipt file, used to spot the same picture added twice. */
    val imageHash: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY epochDay DESC, createdAt DESC")
    fun all(): Flow<List<Expense>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(expense: Expense): Long

    @Delete
    suspend fun delete(expense: Expense)

    @Query("SELECT * FROM expenses WHERE imagePath IS NOT NULL AND imageHash IS NULL")
    suspend fun missingHashes(): List<Expense>

    @Query("SELECT imageHash FROM expenses WHERE imageHash IS NOT NULL")
    suspend fun hashes(): List<String>

    @Query("SELECT imagePath FROM expenses WHERE imagePath IS NOT NULL")
    suspend fun imagePaths(): List<String>

    @Query("SELECT amountSatang FROM expenses WHERE epochDay = :day")
    suspend fun amountsOn(day: Long): List<Long>

    @Insert
    suspend fun insertAll(expenses: List<Expense>)

    @Query("UPDATE expenses SET imageHash = :hash WHERE id = :id")
    suspend fun setHash(id: Long, hash: String)
}
