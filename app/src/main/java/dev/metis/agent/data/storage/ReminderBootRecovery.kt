package dev.metis.agent.data.storage

import androidx.room.withTransaction
import dev.metis.agent.domain.agent.AutonomyLevel
import dev.metis.agent.domain.agent.ReminderPlatform
import dev.metis.agent.domain.agent.ReminderWorkState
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
        val run = records.activeRegistration(reminder) ?: return null
        val deliveryId = ReminderActionEncoding.deliveryId(UUID.fromString(run.metadata.id))
        if (records.database.actionRun().find(deliveryId.toString()) != null || platform.posted(id)) return null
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
}
