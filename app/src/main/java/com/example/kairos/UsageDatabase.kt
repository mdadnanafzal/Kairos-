package com.example.kairos

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * One row in the database: how one app was used on one day.
 * [day] is the date as text, like "2026-12-21". Together, day + packageName are unique.
 */
@Entity(tableName = "daily_usage", primaryKeys = ["day", "packageName"])
data class DailyUsage(
    val day: String,
    val packageName: String,
    val appName: String,   // saved so history still has a name if the app gets uninstalled
    val timeMs: Long,
    val opens: Int
)

/** A day we've finished saving. Needed because a day can have no usage at all. */
@Entity(tableName = "saved_days")
data class SavedDay(
    @PrimaryKey val day: String
)

/**
 * A category the user picked for an app by hand. It wins over the automatic one.
 * [category] is the Category name as text, e.g. "SOCIAL".
 */
@Entity(tableName = "category_overrides")
data class CategoryOverride(
    @PrimaryKey val packageName: String,
    val category: String
)

/** The user's daily time limit for one app. No row means no limit. */
@Entity(tableName = "app_limits")
data class AppLimit(
    @PrimaryKey val packageName: String,
    val minutes: Int
)

/**
 * The limit for all apps together, from [day] on, until the next row. 0 = no limit.
 * It lets a streak judge each day by the limit it had. One row per day: the last choice counts.
 */
@Entity(tableName = "daily_limit_changes")
data class DailyLimitChange(
    @PrimaryKey val day: String,
    val minutes: Int
)

/** The questions (queries) we can ask the database. */
@Dao
interface UsageDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUsage(rows: List<DailyUsage>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun markDaySaved(day: SavedDay)

    /** Saves a whole day at once: either everything is written, or nothing is. */
    @Transaction
    suspend fun saveDay(day: String, rows: List<DailyUsage>) {
        insertUsage(rows)
        markDaySaved(SavedDay(day))
    }

    @Query("SELECT day FROM saved_days")
    suspend fun getSavedDays(): List<String>

    @Query("SELECT * FROM daily_usage WHERE day = :day ORDER BY timeMs DESC")
    suspend fun getDay(day: String): List<DailyUsage>

    /** One summary line per saved day (total time, opens, apps used), newest day first. */
    @Query(
        """
        SELECT day, SUM(timeMs) AS totalMs, SUM(opens) AS opens, COUNT(*) AS apps
        FROM daily_usage GROUP BY day ORDER BY day DESC
        """
    )
    suspend fun getDaySummaries(): List<DaySummary>

    /** Each app's total time from [fromDay] ("yyyy-MM-dd") up to the latest saved day. */
    @Query(
        """
        SELECT packageName, SUM(timeMs) AS timeMs FROM daily_usage
        WHERE day >= :fromDay GROUP BY packageName
        """
    )
    suspend fun getAppTotalsSince(fromDay: String): List<AppTotal>

    @Query("SELECT * FROM category_overrides")
    suspend fun getCategoryOverrides(): List<CategoryOverride>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setCategoryOverride(override: CategoryOverride)

    @Query("DELETE FROM category_overrides WHERE packageName = :packageName")
    suspend fun removeCategoryOverride(packageName: String)

    @Query("SELECT * FROM app_limits")
    suspend fun getLimits(): List<AppLimit>

    @Query("SELECT * FROM app_limits WHERE packageName = :packageName")
    suspend fun getLimit(packageName: String): AppLimit?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setLimit(limit: AppLimit)

    @Query("DELETE FROM app_limits WHERE packageName = :packageName")
    suspend fun removeLimit(packageName: String)

    @Query("SELECT * FROM daily_limit_changes")
    suspend fun getDailyLimitChanges(): List<DailyLimitChange>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDailyLimitChange(change: DailyLimitChange)
}

/** Total time for one app over several days, built by getAppTotalsSince() (not a table). */
data class AppTotal(val packageName: String, val timeMs: Long)

/** Totals for one day, built by the getDaySummaries() query (not a table). */
data class DaySummary(
    val day: String,
    val totalMs: Long,
    val opens: Int,
    val apps: Int
)

/**
 * Version history:
 *  1: daily_usage, saved_days
 *  2: + category_overrides (step 2e)
 *  3: + app_limits (step 3b)
 *  4: + daily_limit_changes (step 5c)
 * When you change a table, raise the version AND add a Migration below,
 * otherwise the app crashes on phones that already have the old database.
 */
@Database(
    entities = [DailyUsage::class, SavedDay::class, CategoryOverride::class, AppLimit::class, DailyLimitChange::class],
    version = 4,
    exportSchema = false
)
abstract class UsageDatabase : RoomDatabase() {
    abstract fun usageDao(): UsageDao

    companion object {
        /** Version 1 -> 2: add the table for hand-picked categories. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `category_overrides` (" +
                        "`packageName` TEXT NOT NULL, `category` TEXT NOT NULL, " +
                        "PRIMARY KEY(`packageName`))"
                )
            }
        }

        /** Version 2 -> 3: add the table for daily app limits. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `app_limits` (" +
                        "`packageName` TEXT NOT NULL, `minutes` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`packageName`))"
                )
            }
        }

        /** Version 3 -> 4: add the table that remembers the daily limit over time. */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `daily_limit_changes` (" +
                        "`day` TEXT NOT NULL, `minutes` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`day`))"
                )
            }
        }

        @Volatile
        private var instance: UsageDatabase? = null

        /** Opens the database file (kairos.db) once and reuses it for the whole app. */
        fun get(context: Context): UsageDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    UsageDatabase::class.java,
                    "kairos.db"
                )
                    // Upgrades an existing database without losing the saved history
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
    }
}
