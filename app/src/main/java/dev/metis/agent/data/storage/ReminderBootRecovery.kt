package dev.metis.agent.data.storage

import androidx.room.withTransaction
import dev.metis.agent.domain.agent.AutonomyLevel
import dev.metis.agent.domain.agent.ReminderPlatform
import dev.metis.agent.domain.agent.ReminderWorkState
import dev.metis.agent.domain.storage.SavedReminder
import java.util.UUID
import kotlinx.coroutines.flow.first

/** Recover verified registrations only. Return the earliest future trigger for one inexact recheck. */
internal class ReminderBootRecovery(
    private val records: ReminderActionRecords,
    private val platform: ReminderPlatform,
) {
    suspend fun restore(): Long? {
        val delivery = ReminderDelivery(records, platform)
        val scheduled = records.repository.foundation.reminder.observe().first()
            .filter { it.schedulingState == "SCHEDULED" }
        var next: Long? = null
        for (candidate in scheduled) {
            val id = UUID.fromString(candidate.metadata.id)
            // Serialize the final check and enqueue with cancellation. Preserve the original receipt
            // and its revision so that undo still works after a replacement registration.
            val trigger = records.database.withTransaction { recover(id) } ?: continue
            if (trigger <= records.clock.millis()) delivery.deliver(id)
            else next = minOf(next ?: trigger, trigger)
        }
        return next
    }

    @Suppress("ReturnCount") // Reject stale, posted and unauthorized records before touching the queue.
    private suspend fun recover(id: UUID): Long? {
        val reminder = records.reminder(id.toString()) ?: return null
        if (!accepted(reminder) || platform.posted(id)) return null
        if (records.autonomy() != AutonomyLevel.SUGGEST || !platform.notificationsAvailable()) return null
        when (platform.registration(id)?.state ?: ReminderWorkState.ABSENT) {
            ReminderWorkState.ABSENT -> if (reminder.triggerAt > records.clock.millis()) {
                platform.schedule(id, reminder.triggerAt)
            }
            ReminderWorkState.QUEUED -> Unit // The OS can defer even a ready job past its trigger.
            else -> return null
        }
        return reminder.triggerAt
    }

    @Suppress("ReturnCount") // Check scheduling state and missing action before decoding the receipt.
    private suspend fun accepted(reminder: SavedReminder): Boolean {
        if (reminder.schedulingState != "SCHEDULED" || reminder.deliveredAt != null) return false
        val actions = records.database.actionRun()
        val row = actions.findByKey(reminder.idempotencyKey) ?: return false
        val actionId = UUID.fromString(row.metadata.id)
        val run = records.load(actionId)
        return run.actionType == "CREATE_REMINDER" && run.status == "SUCCEEDED" &&
            run.verification == "VERIFIED_PLATFORM" && run.receipt != null &&
            run.safeErrorCode != "PERSONAL_DATA_REMOVED" && records.sameReminder(run, reminder) &&
            actions.find(ReminderActionEncoding.undoId(actionId).toString()) == null &&
            actions.find(ReminderActionEncoding.deliveryId(actionId).toString()) == null
    }
}
