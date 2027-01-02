package dev.metis.agent.data.storage

import dev.metis.agent.domain.agent.ReminderHistoryEntry
import java.util.UUID
import kotlinx.coroutines.flow.combine
import org.json.JSONObject

internal object ReminderHistoryMapping {
    fun observe(repository: LocalPersonalRepository, clock: java.time.Clock) = combine(
        repository.foundation.actionRun.observe(), repository.foundation.reminder.observe()) { runs, reminders ->
        val ids = runs.mapTo(mutableSetOf()) { it.metadata.id }
        val trash = runs.mapNotNull { run ->
            val deadline = run.trashDeadline() ?: return@mapNotNull null
            if (restoreId(run.metadata.id) in ids) null else run.entityId to deadline
        }.toMap()
        val byId = reminders.associateBy { it.metadata.id }
        runs.filter { it.actionType == "CREATE_REMINDER" && it.safeErrorCode != "PERSONAL_DATA_REMOVED" &&
            JSONObject(it.payload).optString("operation") == ReminderActionEncoding.OPERATION }.mapNotNull { run ->
            val until = trash[run.entityId]
            if (until != null && until <= clock.millis()) return@mapNotNull null
            val data = ReminderActionEncoding.data(run)
            val reminder = byId[run.entityId]
            val scheduled = until == null && run.status == "SUCCEEDED" && reminder?.schedulingState == "SCHEDULED"
            ReminderHistoryEntry(UUID.fromString(run.metadata.id), UUID.fromString(requireNotNull(run.entityId)),
                data.getString("title"), "${data.getString("local")} (${data.getString("zone")}) · approximate",
                if (until != null) "TRASHED" else reminder?.schedulingState ?: "PERSONAL_DATA_REMOVED",
                run.status == "PENDING",
                if (scheduled) ReminderActionEncoding.receipt(run) else null)
        }
    }
}
