package com.steppace.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** One row per calendar day. [date] is ISO yyyy-MM-dd; [hourly] is 24 comma-separated ints. */
@Entity(tableName = "daily_steps")
data class DailySteps(
    @PrimaryKey val date: String,
    val steps: Int,
    val distanceM: Double,
    val calories: Double,
    val activeSeconds: Long,
    val hourly: String,
    val goal: Int,
)

/** A recorded walk. [splitsSec] is comma-separated seconds per split of [splitUnitM] metres. */
@Entity(tableName = "walk_sessions")
data class WalkSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAtMs: Long,
    val durationSec: Long,
    val steps: Int,
    val distanceM: Double,
    val calories: Double,
    val avgPaceSecPerKm: Double?,
    val bestPaceSecPerKm: Double?,
    val avgCadenceSpm: Double?,
    val splitsSec: String,
    val splitUnitM: Double,
    /** Pace in seconds per km for each 10 s of moving time, comma separated; 0 means unknown. */
    val paceSeries: String = "",
) {
    val splits: List<Int>
        get() = if (splitsSec.isBlank()) emptyList() else splitsSec.split(",").mapNotNull { it.toIntOrNull() }

    val paceSamples: List<Int>
        get() = if (paceSeries.isBlank()) emptyList() else paceSeries.split(",").map { it.toIntOrNull() ?: 0 }
}

/** Lifetime sums over saved days; column aliases match the property names. */
data class StepTotals(val steps: Long, val activeSeconds: Long)

@Dao
interface StepDao {
    /** Totals for every saved day except [today], whose live numbers come from the tracker. */
    @Query(
        "SELECT COALESCE(SUM(steps), 0) AS steps, COALESCE(SUM(activeSeconds), 0) AS activeSeconds " +
            "FROM daily_steps WHERE date <> :today"
    )
    fun observeTotalsBefore(today: String): Flow<StepTotals>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDay(day: DailySteps)

    @Query("SELECT * FROM daily_steps WHERE date = :date")
    suspend fun getDay(date: String): DailySteps?

    @Query("SELECT * FROM daily_steps ORDER BY date DESC LIMIT :limit")
    fun observeRecentDays(limit: Int): Flow<List<DailySteps>>

    @Insert
    suspend fun insertSession(session: WalkSession): Long

    @Query("SELECT * FROM walk_sessions ORDER BY startedAtMs DESC LIMIT :limit")
    fun observeSessions(limit: Int): Flow<List<WalkSession>>

    @Delete
    suspend fun deleteSession(session: WalkSession)

    @Query("SELECT * FROM daily_steps WHERE date BETWEEN :fromDate AND :toDate ORDER BY date ASC")
    suspend fun daysBetween(fromDate: String, toDate: String): List<DailySteps>

    @Query("SELECT COUNT(*) FROM walk_sessions WHERE startedAtMs = :startedAtMs")
    suspend fun countSessionsAt(startedAtMs: Long): Int

    @Query("SELECT * FROM daily_steps ORDER BY date ASC")
    suspend fun allDays(): List<DailySteps>

    @Query("SELECT * FROM walk_sessions ORDER BY startedAtMs ASC")
    suspend fun allSessions(): List<WalkSession>
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE walk_sessions ADD COLUMN paceSeries TEXT NOT NULL DEFAULT ''")
    }
}

@Database(entities = [DailySteps::class, WalkSession::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun stepDao(): StepDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "steppace.db",
                ).addMigrations(MIGRATION_1_2).build().also { instance = it }
            }
    }
}
