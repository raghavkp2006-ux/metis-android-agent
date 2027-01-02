package dev.metis.agent.data.storage

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// Preserve ciphertext and the original task ID used as authenticated encryption context.
@Entity(tableName = "task_trash", primaryKeys = ["actionId"])
data class TrashedTask(val actionId: String, val expiresAt: Long, @Embedded val task: TaskEntity)

@Entity(tableName = "task_trash_blocks", primaryKeys = ["actionId", "id"],
    foreignKeys = [ForeignKey(entity = TrashedTask::class, parentColumns = ["actionId"],
        childColumns = ["actionId"], onDelete = ForeignKey.CASCADE)])
data class TrashedBlock(val actionId: String, @Embedded val block: ScheduleEntity)

internal const val TRASH_VERSION = 11
internal const val BLOCK_TRASH_VERSION = 12
internal const val TRASH_DURATION_MS = 30L * 24 * 60 * 60 * 1000

object TrashMigration : Migration(PROGRESS_VERSION, TRASH_VERSION) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE task_trash (
                actionId TEXT NOT NULL PRIMARY KEY, expiresAt INTEGER NOT NULL,
                id TEXT NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL,
                revision INTEGER NOT NULL, title BLOB NOT NULL, notes BLOB, due_at INTEGER,
                due_zone_id TEXT, estimated_seconds INTEGER, priority INTEGER NOT NULL,
                status TEXT NOT NULL, completed_at INTEGER, project_id TEXT, goal_id TEXT,
                recurrence_rule TEXT, recurrence_zone_id TEXT
            )
        """)
    }
}

object BlockTrashMigration : Migration(TRASH_VERSION, BLOCK_TRASH_VERSION) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE task_trash_blocks (
                actionId TEXT NOT NULL, id TEXT NOT NULL, created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL, revision INTEGER NOT NULL, plan_id TEXT NOT NULL,
                task_id TEXT, title BLOB NOT NULL, start_at INTEGER NOT NULL, end_at INTEGER NOT NULL,
                zone_id TEXT NOT NULL, status TEXT NOT NULL, reason BLOB NOT NULL,
                routine_id TEXT, score_components_json BLOB,
                PRIMARY KEY(actionId, id),
                FOREIGN KEY(actionId) REFERENCES task_trash(actionId) ON DELETE CASCADE
            )
        """)
    }
}
