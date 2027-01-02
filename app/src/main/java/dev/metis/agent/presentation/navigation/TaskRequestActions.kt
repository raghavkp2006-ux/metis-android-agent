package dev.metis.agent.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import dev.metis.agent.domain.agent.ActionReceipt
import dev.metis.agent.domain.agent.AgentResult
import dev.metis.agent.domain.agent.UndoCapability
import dev.metis.agent.presentation.designsystem.SecondaryButton

@Composable
internal fun TaskRequestActions(result: AgentResult, busy: Boolean, onUndo: (ActionReceipt) -> Unit) {
    result.completedActions.forEach { receipt ->
        if (receipt.outcome.undo == UndoCapability.LOCAL_REVISION_CHECKED) {
            SecondaryButton("Undo", { onUndo(receipt) }, Modifier.testTag("undo_created_task"), enabled = !busy)
        }
    }
}
