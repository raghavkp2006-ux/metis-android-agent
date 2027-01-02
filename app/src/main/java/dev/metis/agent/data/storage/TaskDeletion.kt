package dev.metis.agent.data.storage

import dev.metis.agent.domain.agent.ActionIdentity
import dev.metis.agent.domain.agent.ActionReceipt
import dev.metis.agent.domain.agent.ActionStatus
import dev.metis.agent.domain.agent.ActionType
import dev.metis.agent.domain.agent.OutcomeVerification
import dev.metis.agent.domain.agent.ReceiptOutcome
import dev.metis.agent.domain.agent.UndoCapability
import dev.metis.agent.domain.storage.RecordMetadata
import dev.metis.agent.domain.storage.SavedActionRun
import java.time.Instant
import java.util.UUID
import org.json.JSONObject

/** Deletion and its generic outcome commit together. Personal reservation/history is privacy-scrubbed. */
internal class TaskDeletion(
    private val repository: LocalPersonalRepository,
    private val database: PersonalDatabase,
    private val codec: RecordCodec,
) {
    private val runs = ActionRunCodec(codec)

    suspend fun completed(original: SavedActionRun): ActionReceipt? {
        val outcome = database.actionRun().find(outcomeId(original.metadata.id).toString())?.let(runs::decode)
        return outcome?.let { receipt(original, it) }
    }

    suspend fun execute(original: SavedActionRun, data: JSONObject, at: Long): ActionReceipt {
        val taskId = data.getString("taskId")
        check(database.records().taskDeletionLinks(taskId) == 0)
        val task = requireNotNull(database.records().task(taskId))
        database.records().purgeTrash("", at)
        database.records().trash(TrashedTask(original.metadata.id, at + TRASH_DURATION_MS, task))
        PlannerPrivacy.taskBlocks(database.openHelper.writableDatabase, codec, taskId).forEach { id ->
            val block = requireNotNull(database.records().schedule(id))
            database.records().trashBlock(TrashedBlock(original.metadata.id, block))
        }
        repository.deleteTask(taskId, data.getLong("revision"))
        check(database.records().task(taskId) == null)
        val id = outcomeId(original.metadata.id).toString()
        val outcome = SavedActionRun(original.requestId, original.proposalId, id, "TASK",
            JSONObject().put("operation", OPERATION).put("originalActionId", original.metadata.id).toString(),
            "CRITICAL", "SUCCEEDED", original.startedAt, "VERIFIED_LOCAL", finishedAt = at,
            receipt = JSONObject().put("id", id).toString(), metadata = RecordMetadata(id = id, createdAt = at))
        repository.foundation.actionRun.save(outcome)
        repository.foundation.actionAudit.save(dev.metis.agent.domain.storage.SavedActionAudit(id, at,
            "TASK_ACTIONS_V1", 1, "{\"capabilities\":[\"LOCAL_WRITE\"]}", "ALLOW",
            "Task moved to encrypted trash for 30 days.",
            "{\"verification\":\"VERIFIED_ABSENCE\"}", data.getString("confirmationId")))
        return receipt(original, outcome)
    }

    /** Caller holds the same transaction for the restore, receipt and audit. */
    suspend fun restore(actionId: String, now: Long): String? {
        val dao = database.records()
        dao.purgeTrash("", now)
        val task = dao.trashed(actionId)?.task ?: return null
        val meta = task.metadata
        if (dao.task(meta.id) != null) return null
        val blocks = dao.trashedBlocks(actionId).map { it.block }
        if (blocks.any { dao.schedule(it.metadata.id) != null ||
                dao.overlapCandidates(it.startAt, it.endAt, 1).isNotEmpty() }) return null
        val planning = database.planning()
        dao.insert(task.copy(metadata = meta.copy(revision = meta.revision + 1,
            updatedAt = maxOf(meta.updatedAt, now)),
            projectId = task.projectId?.takeIf { planning.project(it) != null },
            goalId = task.goalId?.takeIf { planning.goal(it) != null }))
        blocks.forEach { block ->
            dao.insert(block.copy(metadata = block.metadata.copy(revision = block.metadata.revision + 1,
                updatedAt = maxOf(block.metadata.updatedAt, now))))
            check(dao.schedule(block.metadata.id) != null)
        }
        check(codec.decode(requireNotNull(dao.task(meta.id))).title == codec.decode(task).title)
        dao.purgeTrash(actionId, now)
        return meta.id
    }

    fun receipt(original: SavedActionRun, outcome: SavedActionRun) = ActionReceipt(
        UUID.fromString(outcome.metadata.id), ActionIdentity(UUID.fromString(original.metadata.id),
            UUID.fromString(original.requestId), UUID.fromString(original.idempotencyKey)), ActionType.TASK,
        ReceiptOutcome(ActionStatus.SUCCEEDED, Instant.ofEpochMilli(outcome.startedAt),
            Instant.ofEpochMilli(requireNotNull(outcome.finishedAt)), OutcomeVerification.VERIFIED_LOCAL,
            UndoCapability.LOCAL_REVISION_CHECKED), "Task moved to Trash. Restore it within 30 days.")

    companion object {
        const val OPERATION = "TASK_DELETE_OUTCOME_V1"
        fun outcomeId(id: String): UUID = UUID.nameUUIDFromBytes("delete-outcome:$id".toByteArray(Charsets.UTF_8))
    }
}
