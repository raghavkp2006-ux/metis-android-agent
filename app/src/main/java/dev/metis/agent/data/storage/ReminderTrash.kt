package dev.metis.agent.data.storage

import androidx.room.withTransaction
import dev.metis.agent.domain.storage.SavedActionRun
import dev.metis.agent.domain.storage.RecordMetadata
import java.util.UUID
import kotlinx.coroutines.flow.first
import org.json.JSONObject

/** Trash is an optional field on the encrypted cancellation record. Never remove the undo marker. */
internal class ReminderTrash(private val records: ReminderActionRecords) {
    suspend fun restore(actionId: UUID): Boolean = records.database.withTransaction {
        val id = ReminderActionEncoding.undoId(actionId)
        if (records.database.actionRun().find(id.toString()) == null) return@withTransaction false
        val undo = records.load(id)
        val until = undo.trashDeadline() ?: return@withTransaction false
        val reminder = undo.entityId?.let { records.reminder(it) } ?: return@withTransaction false
        if (records.clock.millis() >= until || reminder.schedulingState != "CANCELLED") return@withTransaction false
        // Terminal action payloads are immutable. Append a local history receipt instead.
        val restoreId = restoreId(undo.metadata.id)
        if (records.database.actionRun().find(restoreId) != null) return@withTransaction false
        val now = records.clock.millis()
        val restored = undo.copy(proposalId = UUID.randomUUID().toString(), idempotencyKey = restoreId,
            payload = JSONObject().put("operation", "RESTORE_CANCELLED_HISTORY_V1")
                .put("actionId", actionId).toString(),
            startedAt = now, finishedAt = now, verification = "VERIFIED_LOCAL",
            receipt = JSONObject().put("id", restoreId).toString(),
            metadata = RecordMetadata(id = restoreId, createdAt = now))
        records.repository.foundation.actionRun.save(restored)
        records.audit(restored, "ALLOW", "Reminder history restored. Registration remains cancelled.")
        true
    }

    suspend fun purgeExpired() {
        val foundation = records.repository.foundation
        val candidates = foundation.actionRun.observe().first().filter {
            (it.trashDeadline() ?: Long.MAX_VALUE) <= records.clock.millis()
        }
        for (candidate in candidates) records.database.withTransaction {
            val reminder = candidate.entityId?.let { records.reminder(it) } ?: return@withTransaction
            if (records.database.actionRun().find(restoreId(candidate.metadata.id)) != null) return@withTransaction
            val current = records.load(UUID.fromString(candidate.metadata.id))
            val until = current.trashDeadline() ?: return@withTransaction
            if (records.clock.millis() >= until && reminder.schedulingState == "CANCELLED") {
                foundation.reminder.delete(reminder.metadata.id, reminder.metadata.revision)
            }
        }
    }
}

internal fun SavedActionRun.trashDeadline(): Long? =
    if (actionType == "CANCEL_REMINDER" && safeErrorCode != "PERSONAL_DATA_REMOVED")
        JSONObject(payload).optLong("trashUntil").takeIf { it > 0 } else null

internal fun restoreId(undoId: String): String =
    UUID.nameUUIDFromBytes("restore-reminder-history:$undoId".toByteArray(Charsets.UTF_8)).toString()
