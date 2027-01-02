package dev.metis.agent.data.storage

import androidx.room.withTransaction
import dev.metis.agent.domain.agent.ActionReceipt
import dev.metis.agent.domain.agent.ActionType
import dev.metis.agent.domain.agent.UndoResult
import dev.metis.agent.domain.storage.RecordMetadata
import dev.metis.agent.domain.storage.SavedActionAudit
import dev.metis.agent.domain.storage.SavedActionRun
import java.util.UUID
import org.json.JSONObject

/** Validate every dependency before deleting anything. The undo run is the durable replay marker. */
internal suspend fun LocalPersonalRepository.undoCreation(
    supplied: ActionReceipt, type: ActionType, codec: RecordCodec, now: Long,
    receipt: (SavedActionRun) -> ActionReceipt, remove: suspend (SavedActionRun) -> Boolean,
): UndoResult = database.withTransaction {
    if (supplied.actionType != type) return@withTransaction UndoResult.NOT_SUPPORTED
    val actionId = supplied.identity.id.toString()
    val id = UUID.nameUUIDFromBytes("undo:$type:$actionId".toByteArray()).toString()
    val dao = database.actionRun()
    val runs = ActionRunCodec(codec)
    val original = dao.find(actionId)?.let(runs::decode) ?: return@withTransaction UndoResult.CONFLICT
    if (original.actionType != type.name || original.requestId != supplied.requestId.toString() ||
        original.idempotencyKey != supplied.identity.idempotencyKey.toString()) return@withTransaction UndoResult.CONFLICT
    dao.find(id)?.let {
        return@withTransaction if (JSONObject(runs.decode(it).payload).optString("receipt") == supplied.id.toString())
            UndoResult.UNDONE else UndoResult.CONFLICT
    }
    val levels = database.userProfile().autonomyLevels()
    if (levels.size > 1 || levels.singleOrNull() == 0) return@withTransaction UndoResult.FAILED
    if (original.status != "SUCCEEDED" || original.verification != "VERIFIED_LOCAL" ||
        !TaskReceiptBinding.matches(receipt(original), supplied) || !remove(original))
        return@withTransaction UndoResult.CONFLICT
    val undo = SavedActionRun(original.requestId, UUID.randomUUID().toString(), id, type.name,
        JSONObject().put("operation", "UNDO_$type").put("receipt", supplied.id).toString(),
        "MEDIUM", "SUCCEEDED", now, "VERIFIED_LOCAL", finishedAt = now,
        receipt = JSONObject().put("id", id).toString(), metadata = RecordMetadata(id, now))
    foundation.actionRun.save(undo)
    foundation.actionAudit.save(SavedActionAudit(id, now, "LOCAL_UNDO_V1", 1,
        """{"capabilities":["LOCAL_WRITE"]}""", "ALLOW", "User requested undo. Removal verified locally.",
        """{"verification":"VERIFIED_LOCAL"}""", UUID.randomUUID().toString()))
    UndoResult.UNDONE
}
