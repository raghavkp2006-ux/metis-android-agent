package dev.metis.agent.data.storage

import androidx.room.withTransaction
import dev.metis.agent.domain.agent.ActionProposal
import dev.metis.agent.domain.agent.ActionRejectedException
import dev.metis.agent.domain.agent.AgentRequest
import dev.metis.agent.domain.agent.AutonomyLevel
import dev.metis.agent.domain.agent.Capability
import dev.metis.agent.domain.agent.CapabilitySnapshot
import dev.metis.agent.domain.agent.CreateReminderAction
import dev.metis.agent.domain.agent.ProposalPolicy
import dev.metis.agent.domain.agent.ResolvedContext
import dev.metis.agent.domain.agent.SafeErrorCode
import dev.metis.agent.domain.agent.ValidationResult
import dev.metis.agent.domain.storage.RecordMetadata
import dev.metis.agent.domain.storage.SavedActionAudit
import dev.metis.agent.domain.storage.SavedActionRun
import dev.metis.agent.domain.storage.SavedPerson
import dev.metis.agent.domain.storage.SavedReminder
import java.time.Clock
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.first
import org.json.JSONObject

@Suppress("TooManyFunctions") // Keep the contact link inside the existing reminder acceptance transaction.
internal class ReminderActionRecords(
    val repository: LocalPersonalRepository,
    val database: PersonalDatabase,
    codec: RecordCodec,
    val clock: Clock,
) {
    private val runs = ActionRunCodec(codec)
    private val reminders = ReminderCodec(codec)

    suspend fun load(id: UUID) = runs.decode(requireNotNull(database.actionRun().find(id.toString())))
    suspend fun reminder(id: String) = database.reminder().find(id)?.let(reminders::decode)
    suspend fun autonomy(): AutonomyLevel {
        val levels = database.userProfile().autonomyLevels()
        return if (levels.size > 1 || levels.singleOrNull() == 0) AutonomyLevel.ANSWER_ONLY else AutonomyLevel.SUGGEST
    }

    suspend fun context(request: AgentRequest, notifications: Boolean): ResolvedContext {
        val now = clock.instant()
        return ResolvedContext(now, ZoneId.systemDefault(), autonomy(), CapabilitySnapshot(now,
            setOf(Capability.LOCAL_READ, Capability.LOCAL_WRITE, Capability.REMINDER_SCHEDULE) +
                if (notifications) setOf(Capability.NOTIFICATIONS) else emptySet()),
            screenContext = request.screenContext, conversationId = request.conversationId)
    }

    suspend fun reserve(proposal: ActionProposal, confirmation: UUID, available: Boolean) {
        require(proposal.action is CreateReminderAction)
        database.withTransaction {
            val old = database.actionRun().findByKey(proposal.action.identity.idempotencyKey.toString())
            if (old != null) {
                require(ReminderActionEncoding.matches(runs.decode(old), proposal))
            } else {
                val request = AgentRequest(proposal.requestId, "Accepted reminder",
                    dev.metis.agent.domain.agent.InputSource.TEXT,
                    clock.instant())
                when (val result = ProposalPolicy().reviewProposal(proposal, context(request, available))) {
                    is ValidationResult.Invalid -> throw ActionRejectedException(result.code, result.userMessage)
                    ValidationResult.Valid -> Unit
                }
                val data = JSONObject(ReminderActionEncoding.payload(proposal, confirmation))
                if (data.getLong("triggerAt") <= clock.millis()) {
                    throw ActionRejectedException(SafeErrorCode.STALE,
                        "The reminder time has passed. Request a new time.")
                }
                val id = ReminderActionEncoding.reminderId(proposal.action.identity.id).toString()
                val at = clock.millis()
                val action = proposal.action
                savePersonLink(action, at)
                repository.foundation.reminder.save(SavedReminder(data.getString("title"), data.getLong("triggerAt"),
                    data.getString("local"), data.getString("zone"), "APPROXIMATE", "PENDING",
                    proposal.action.identity.idempotencyKey.toString(), personId = action.personId?.toString(),
                    metadata = RecordMetadata(id = id, createdAt = at)))
                val run = SavedActionRun(proposal.requestId.toString(), proposal.id.toString(),
                    proposal.action.identity.idempotencyKey.toString(), "CREATE_REMINDER", data.toString(), "MEDIUM",
                    "PENDING", at, "UNVERIFIED", entityType = "REMINDER", entityId = id,
                    metadata = RecordMetadata(id = proposal.action.identity.id.toString(), createdAt = at))
                repository.foundation.actionRun.save(run)
                audit(run, "CONFIRM", "The reminder request passed scheduling policy checks.")
            }
        }
    }

    private suspend fun savePersonLink(action: CreateReminderAction, at: Long) {
        val personId = action.personId?.toString() ?: return
        val personName = requireNotNull(action.personName)
        val people = repository.foundation.person.observe().first()
        val existing = people.singleOrNull { it.metadata.id == personId }
        val key = action.contactLookupKey
        if (key == null) {
            if (existing?.displayName?.equals(personName, true) != true) rejectPerson()
            return
        }
        if (people.any { it.metadata.id != personId && it.contactLookupKey == key }) rejectPerson()
        if (existing != null) {
            if (existing.contactLookupKey != null && existing.contactLookupKey != key) rejectPerson()
            if (existing.contactLookupKey == null) {
                if (!existing.displayName.equals(personName, true)) rejectPerson()
                repository.foundation.person.save(existing.copy(contactLookupKey = key))
            }
        } else {
            if (people.any { it.displayName.equals(personName, true) }) rejectPerson()
            repository.foundation.person.save(SavedPerson.fromContact(personName, key,
                RecordMetadata(id = personId, createdAt = at)))
        }
    }

    suspend fun audit(run: SavedActionRun, decision: String, reason: String) {
        val confirmation = JSONObject(run.payload).optString("confirmation").takeIf { it.isNotBlank() }
        repository.foundation.actionAudit.save(SavedActionAudit(run.metadata.id, clock.millis(), "REMINDER_ACTIONS_V1",
            autonomy().ordinal, "{\"precision\":\"APPROXIMATE\"}", decision, reason,
            "{\"source\":\"LOCAL_PLATFORM_CHECK\"}", confirmation))
    }

    suspend fun fail(run: SavedActionRun, reminder: SavedReminder, code: String): SavedActionRun {
        val state = if (code == "DENIED") "DENIED" else "FAILED"
        repository.foundation.reminder.save(reminder.copy(schedulingState = state))
        val failed = run.copy(status = "FAILED", safeErrorCode = code, finishedAt = maxOf(run.startedAt,
            clock.millis()))
        repository.foundation.actionRun.save(failed)
        audit(failed, "DENY", "No verified reminder registration: expired, unavailable or denied by current policy.")
        return failed
    }

    suspend fun unavailable(run: SavedActionRun, reminder: SavedReminder, allowed: Boolean) {
        val id = ReminderActionEncoding.deliveryId(UUID.fromString(run.metadata.id)).toString()
        if (database.actionRun().find(id) == null) {
            val at = maxOf(run.startedAt, clock.millis())
            val outcome = SavedActionRun(run.requestId, UUID.randomUUID().toString(), id, "CREATE_REMINDER",
                JSONObject().put("operation", "REMINDER_UNAVAILABLE_V1").toString(), "MEDIUM", "UNKNOWN", at,
                "UNVERIFIED", finishedAt = at, safeErrorCode = if (allowed) "OUTCOME_UNKNOWN" else "DENIED",
                entityType = "REMINDER", entityId = reminder.metadata.id,
                metadata = RecordMetadata(id = id, createdAt = at))
            repository.foundation.actionRun.save(outcome)
            audit(outcome, "DENY", "Registered reminder is no longer available; no replacement was made.")
        }
    }

    /** Boot and delayed workers must both see the exact registration the user can still undo. */
    @Suppress("ReturnCount") // Reject missing, stale and cancelled records before decoding a receipt.
    suspend fun activeRegistration(reminder: SavedReminder): SavedActionRun? {
        if (reminder.schedulingState != "SCHEDULED" || reminder.deliveredAt != null) return null
        val actions = database.actionRun()
        val row = actions.findByKey(reminder.idempotencyKey) ?: return null
        val id = UUID.fromString(row.metadata.id)
        if (actions.find(ReminderActionEncoding.undoId(id).toString()) != null) return null
        val run = load(id)
        return run.takeIf {
            it.actionType == "CREATE_REMINDER" && it.status == "SUCCEEDED" &&
                it.verification == "VERIFIED_PLATFORM" && it.safeErrorCode != "PERSONAL_DATA_REMOVED" &&
                it.receipt?.let { json -> JSONObject(json).optLong("revision", -1) } == reminder.metadata.revision &&
                sameReminder(it, reminder)
        }
    }

    fun sameReminder(run: SavedActionRun, reminder: SavedReminder): Boolean {
        val data = ReminderActionEncoding.data(run)
        return reminder.metadata.id == run.entityId && reminder.idempotencyKey == run.idempotencyKey &&
            reminder.title == data.getString("title") && reminder.triggerAt == data.getLong("triggerAt") &&
            reminder.localDateTime == data.getString("local") && reminder.zoneId == data.getString("zone") &&
            reminder.precision == "APPROXIMATE" && reminder.taskId == null &&
            reminder.personId == data.optString("personId").takeIf { it.isNotBlank() && it != "null" }
    }

    private fun rejectPerson(): Nothing = throw ActionRejectedException(SafeErrorCode.STALE,
        "The selected person changed. Request a new reminder.")
}
