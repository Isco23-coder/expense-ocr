package app.expensetracker.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** One expense. Money is kept in hundredths (satang, pyas) so sums stay exact. */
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
    /** Which wallet it belongs to: a currency code. Wallets never mix. */
    @ColumnInfo(defaultValue = "THB") val profile: String = "THB",
    /** The time of payment read from the slip ("21:04"). */
    val time: String? = null,
    /** The bank or wallet the slip came from. */
    val app: String? = null,
)

/** The time an expense was paid: read from the slip, or the "· 14:12" a statement import put in the note. */
fun Expense.paidTime(): String? = time ?: Regex("""·\s*(\d{1,2}:\d{2})\s*$""").find(note)?.groupValues?.get(1)

private fun minutesOf(t: String): Int? = Regex("""^(\d{1,2}):(\d{2})""").find(t)?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }

/** How far apart two "HH:mm" times are in minutes, or null when either is unknown. */
fun minutesApart(a: String?, b: String?): Int? {
    val x = a?.let(::minutesOf) ?: return null
    val y = b?.let(::minutesOf) ?: return null
    return kotlin.math.abs(x - y)
}

/** Two payments of the same amount on the same day are one payment unless their times are known and differ. */
fun sameMoment(a: String?, b: String?, withinMinutes: Int = 5): Boolean = (minutesApart(a, b) ?: 0) <= withinMinutes

/** What one wallet spent over a range of days. */
data class ProfileSum(val profile: String, val total: Long)

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses WHERE profile = :profile ORDER BY epochDay DESC, createdAt DESC")
    fun all(profile: String): Flow<List<Expense>>

    @Query("SELECT profile, SUM(amountSatang) AS total FROM expenses WHERE epochDay BETWEEN :from AND :to GROUP BY profile")
    fun totals(from: Long, to: Long): Flow<List<ProfileSum>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(expense: Expense): Long

    @Delete
    suspend fun delete(expense: Expense)

    @Query("SELECT * FROM expenses WHERE imagePath IS NOT NULL AND imageHash IS NULL")
    suspend fun missingHashes(): List<Expense>

    @Query("SELECT * FROM expenses ORDER BY id")
    suspend fun everything(): List<Expense>

    @Query("SELECT imageHash FROM expenses WHERE imageHash IS NOT NULL")
    suspend fun hashes(): List<String>

    @Query("SELECT imagePath FROM expenses WHERE imagePath IS NOT NULL")
    suspend fun imagePaths(): List<String>

    @Query("SELECT amountSatang FROM expenses WHERE epochDay = :day AND profile = :profile")
    suspend fun amountsOn(day: Long, profile: String): List<Long>

    @Query("SELECT * FROM expenses WHERE epochDay = :day AND profile = :profile")
    suspend fun savedOn(day: Long, profile: String): List<Expense>

    @Query("SELECT * FROM expenses WHERE epochDay BETWEEN :from AND :to AND profile = :profile")
    suspend fun savedBetween(from: Long, to: Long, profile: String): List<Expense>

    @Query("SELECT * FROM expenses WHERE id IN (:ids)")
    suspend fun byIds(ids: List<Long>): List<Expense>

    /** Adds and removes together, or changes nothing. */
    @Transaction
    suspend fun apply(add: List<Expense>, remove: List<Expense>) {
        remove.forEach { delete(it) }
        insertAll(add)
    }

    /** All of them or none: one transaction. */
    @Insert
    suspend fun insertAll(expenses: List<Expense>)

    @Query("SELECT * FROM expenses WHERE imagePath IS NOT NULL AND time IS NULL AND app IS NULL")
    suspend fun unreadDetails(): List<Expense>

    /** Fills in what the slip showed. A note you wrote is kept; the shop only goes into an empty note. */
    @Query("UPDATE expenses SET time = :time, app = :bank, note = CASE WHEN note = '' THEN :shop ELSE note END WHERE id = :id")
    suspend fun setDetails(id: Long, time: String?, bank: String?, shop: String)

    @Query("UPDATE expenses SET imageHash = :hash WHERE id = :id")
    suspend fun setHash(id: Long, hash: String)
}
