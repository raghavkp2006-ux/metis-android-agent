package dev.metis.agent.data.storage

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

// No foreign key to the replaceable weekly template. Import and undo must retain history.
@Entity(tableName = "block_checkins", primaryKeys = ["day", "blockId"])
data class BlockCheckin(val day: String, val blockId: String, val done: Boolean)

data class HabitCount(val day: String, val total: Int)

@Dao
interface ProgressDao {
    @Upsert
    suspend fun save(checkin: BlockCheckin)

    @Query("DELETE FROM block_checkins WHERE day = :day AND blockId = :id")
    suspend fun clear(day: String, id: String)

    @Query("SELECT * FROM block_checkins")
    fun checkins(): Flow<List<BlockCheckin>>

    @Query("SELECT completed_at FROM tasks WHERE status = 'COMPLETED' AND completed_at IS NOT NULL")
    fun tasks(): Flow<List<Long>>

    @Query("""
        SELECT c.local_date AS day, COUNT(*) AS total FROM daily_checkins c
        JOIN habit_ticks t ON c.id = t.checkin_id WHERE t.completed = 1 GROUP BY c.local_date
    """)
    fun habits(): Flow<List<HabitCount>>
}

internal const val PROGRESS_VERSION = 10

object ProgressMigration : Migration(ScheduleMigration.NEW_VERSION, PROGRESS_VERSION) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE block_checkins (
                day TEXT NOT NULL, blockId TEXT NOT NULL, done INTEGER NOT NULL,
                PRIMARY KEY(day, blockId)
            )
        """)
    }
}
