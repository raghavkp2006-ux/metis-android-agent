package dev.metis.agent

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.metis.agent.domain.storage.SavedTask
import dev.metis.agent.domain.storage.TaskStatus
import dev.metis.agent.domain.agent.TaskAction
import dev.metis.agent.domain.agent.TaskMutation
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TaskActionScreenTest {
    @get:Rule(order = 0) val isolatedState = IsolatedAppStateRule()
    @get:Rule(order = 1) val composeRule = createAndroidComposeRule<MainActivity>()

    @org.junit.Before fun enterRedesignedFrontend() { composeRule.enterFrontend() }


    @Test
    fun taskCompletionShowsExactTitleAndChangesStatusImmediately() {
        val repository = PersonalStorage.repository(composeRule.activity)
        val title = "Synthetic completion ${UUID.randomUUID()}!"
        val task = SavedTask(title)
        val before = runBlocking { repository.foundation.actionRun.observe().first().map { it.metadata.id }.toSet() }
        runBlocking { repository.saveTask(task) }
        try {
            composeRule.enterFrontend()
            composeRule.onNodeWithTag("composer_input").performTextInput("complete task: $title")
            composeRule.onNodeWithTag("send_request").performClick()
            composeRule.onNodeWithText("Accept proposal").assertDoesNotExist()
            composeRule.awaitRequestText("Task completion verified on this device.", substring = true)
            assertTrue(runBlocking { repository.observeTasks().first()
                .single { it.metadata.id == task.metadata.id }.status == TaskStatus.COMPLETED })
            composeRule.onNodeWithTag("undo_created_task").performScrollTo().performClick()
            composeRule.awaitRequestText("Action undone and verified locally.", substring = true)
            assertTrue(runBlocking { repository.observeTasks().first()
                .single { it.metadata.id == task.metadata.id }.status == TaskStatus.OPEN })
        } finally {
            runBlocking {
                repository.observeTasks().first().singleOrNull { it.metadata.id == task.metadata.id }?.let {
                    repository.deleteTask(it.metadata.id, it.metadata.revision)
                }
                repository.foundation.actionRun.observe().first().filter { it.metadata.id !in before }.forEach {
                    repository.foundation.actionRun.delete(it.metadata.id, it.metadata.revision)
                }
            }
        }
    }

    @Test
    fun creatingAndUndoingUseOneVisibleTaskFlow() {
        val repository = PersonalStorage.repository(composeRule.activity)
        val title = "Synthetic task action ${UUID.randomUUID()}"
        val before = runBlocking { repository.foundation.actionRun.observe().first().map { it.metadata.id }.toSet() }
        try {
            composeRule.enterFrontend()
            composeRule.onNodeWithTag("composer_input").performTextInput("add a task to $title")
            composeRule.onNodeWithTag("send_request").performClick()
            composeRule.onNodeWithText("Accept proposal").assertDoesNotExist()
            composeRule.awaitRequestText("Task saved and verified on this device.", substring = true)
            composeRule.onNodeWithText("Task saved and verified on this device.", substring = true).performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("undo_created_task").performScrollTo().performClick()
            composeRule.awaitRequestText("Action undone and verified locally.", substring = true)
            composeRule.onNodeWithText("Action undone and verified locally.", substring = true)
                .performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("undo_created_task").assertDoesNotExist()
            assertTrue(runBlocking { repository.observeTasks().first().none { it.title == title } })
        } finally {
            runBlocking {
                repository.observeTasks().first().filter { it.title == title }.forEach {
                    repository.deleteTask(it.metadata.id, it.metadata.revision)
                }
                repository.foundation.actionRun.observe().first().filter { it.metadata.id !in before }.forEach {
                    repository.foundation.actionRun.delete(it.metadata.id, it.metadata.revision)
                }
            }
        }
    }
}
