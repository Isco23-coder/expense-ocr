package app.expensetracker.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Expense::class, Pending::class], version = 5, exportSchema = false)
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

        /** Everything saved so far is Baht: it goes into the Baht wallet. */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE expenses ADD COLUMN profile TEXT NOT NULL DEFAULT 'THB'")
                db.execSQL("ALTER TABLE pending ADD COLUMN profile TEXT NOT NULL DEFAULT 'THB'")
            }
        }

        /** Slips now keep the time of payment and the bank or wallet. */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE expenses ADD COLUMN time TEXT")
                db.execSQL("ALTER TABLE expenses ADD COLUMN app TEXT")
            }
        }

        fun get(context: Context): AppDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDb::class.java, "expenses.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .build().also { instance = it }
        }
    }
}
