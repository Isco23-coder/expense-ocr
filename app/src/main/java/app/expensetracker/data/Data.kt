package app.expensetracker.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
)

@Dao
interface PendingDao {
    @Query("SELECT * FROM pending ORDER BY postedAt")
    fun all(): Flow<List<Pending>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(p: Pending): Long

    @Query("DELETE FROM pending WHERE id = :id")
    suspend fun delete(id: Long)
}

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

@Database(entities = [Expense::class, Pending::class], version = 3, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): ExpenseDao
    abstract fun pending(): PendingDao

    companion object {
        @Volatile private var instance: AppDb? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE expenses ADD COLUMN imageHash TEXT")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `pending` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`sourceKey` TEXT NOT NULL, `app` TEXT NOT NULL, `amountSatang` INTEGER NOT NULL, " +
                        "`epochDay` INTEGER NOT NULL, `merchant` TEXT NOT NULL, `category` TEXT, " +
                        "`text` TEXT NOT NULL, `postedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_pending_sourceKey` ON `pending` (`sourceKey`)")
            }
        }

        fun get(context: Context): AppDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDb::class.java, "expenses.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build().also { instance = it }
        }
    }
}
