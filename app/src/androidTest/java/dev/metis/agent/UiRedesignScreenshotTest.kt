@file:Suppress("MagicNumber") // Fixed synthetic fixtures and 1.0x/1.5x font scales for visual regression.

package dev.metis.agent

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.metis.agent.domain.agent.ActionIdentity
import dev.metis.agent.domain.agent.ActionProposal
import dev.metis.agent.domain.agent.ActionReceipt
import dev.metis.agent.domain.agent.ActionStatus
import dev.metis.agent.domain.agent.ActionType
import dev.metis.agent.domain.agent.AgentResult
import dev.metis.agent.domain.agent.AgentResultStatus
import dev.metis.agent.domain.agent.OutcomeVerification
import dev.metis.agent.domain.agent.ReceiptOutcome
import dev.metis.agent.domain.agent.RiskLevel
import dev.metis.agent.domain.agent.TaskAction
import dev.metis.agent.domain.agent.TaskMutation
import dev.metis.agent.domain.agent.UndoCapability
import dev.metis.agent.domain.storage.RecordMetadata
import dev.metis.agent.domain.storage.SavedSchedule
import dev.metis.agent.domain.storage.SavedTask
import dev.metis.agent.domain.storage.ScheduleStatus
import dev.metis.agent.presentation.designsystem.AgentTheme
import dev.metis.agent.presentation.navigation.ConversationOrigin
import dev.metis.agent.presentation.navigation.ConversationTurn
import dev.metis.agent.presentation.navigation.MetisAppShell
import dev.metis.agent.presentation.navigation.RecordsUiState
import dev.metis.agent.presentation.navigation.RequestUiState
import dev.metis.agent.presentation.navigation.ShellUiState
import dev.metis.agent.presentation.navigation.WelcomeScreen
import dev.metis.agent.presentation.navigation.Workspace
import java.io.File
import java.time.Instant
import java.util.UUID
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UiRedesignScreenshotTest {
    @get:Rule(order = 0) val isolatedState = IsolatedAppStateRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<DesignSystemTestActivity>()

    @Test
    fun captureWelcomeAndMainScreensAt100And150FontScale() {
        val showWelcome = mutableStateOf(true)
        val workspace = mutableStateOf(Workspace.CHAT)
        val request = mutableStateOf(RequestUiState())
        val fontScale = mutableFloatStateOf(1.0f)
        val records = sampleRecords()
        val activeRequest = sampleActiveChatRequest()

        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale.floatValue)) {
                AgentTheme {
                    if (showWelcome.value) {
                        Box(Modifier.fillMaxSize()) { WelcomeScreen {} }
                    } else {
                        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                            MetisAppShell(
                                state = ShellUiState(workspace = workspace.value),
                                request = request.value,
                                onSelect = { workspace.value = it },
                                onDraft = {},
                                onSubmit = {},
                                onNewChat = {},
                                onAccept = {},
                                onUndo = {},
                                onReject = {},
                                onBack = {},
                                onPrivacy = {},
                                records = records,
                                onReload = {},
                                onSearch = {},
                                onSearchMore = {},
                                onMemoryFilter = {},
                                onEntity = {},
                            )
                        }
                    }
                }
            }
        }

        listOf(1.0f to "100", 1.5f to "150").forEach { (scale, tag) ->
            compose.runOnIdle {
                fontScale.floatValue = scale
                showWelcome.value = true
            }
            capture("ui-welcome-$tag.png")

            compose.runOnIdle {
                showWelcome.value = false
                workspace.value = Workspace.CHAT
                request.value = RequestUiState()
            }
            capture("ui-chat-empty-$tag.png")

            compose.runOnIdle { request.value = activeRequest }
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("Accept proposal").fetchSemanticsNodes().isNotEmpty()
            }
            capture("ui-chat-active-$tag.png")

            compose.runOnIdle {
                request.value = RequestUiState()
                workspace.value = Workspace.PLAN
            }
            capture("ui-plan-$tag.png")

            compose.runOnIdle { workspace.value = Workspace.TODAY }
            capture("ui-tasks-today-$tag.png")

            compose.runOnIdle { workspace.value = Workspace.ACTIVITY }
            capture("ui-history-$tag.png")

            compose.runOnIdle { workspace.value = Workspace.SETTINGS }
            capture("ui-settings-$tag.png")
        }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        val file = File(compose.activity.filesDir, name)
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun sampleRecords(): RecordsUiState {
        val now = 1_797_400_000_000L
        val zone = "Asia/Kolkata"
        return RecordsUiState(
            loading = false,
            tasks = listOf(
                SavedTask(
                    title = "Submit DSP lab report",
                    metadata = RecordMetadata(id = "00000000-0000-0000-0000-000000000101", createdAt = now),
                    dueAt = now + 3_600_000L,
                    dueZoneId = zone,
                    priority = 2,
                ),
                SavedTask(
                    title = "Review RF antenna notes",
                    metadata = RecordMetadata(id = "00000000-0000-0000-0000-000000000102", createdAt = now),
                    priority = 1,
                ),
            ),
            schedules = listOf(
                SavedSchedule(
                    title = "Deep work: DSP assignment",
                    startAt = now + 7_200_000L,
                    endAt = now + 10_800_000L,
                    zoneId = zone,
                    reason = "Accepted local block",
                    status = ScheduleStatus.ACCEPTED,
                ),
            ),
        )
    }

    private fun sampleActiveChatRequest(): RequestUiState {
        val now = Instant.parse("2026-12-16T12:00:00Z")
        val turn1Id = UUID.fromString("00000000-0000-0000-0000-000000000201")
        val turn2Id = UUID.fromString("00000000-0000-0000-0000-000000000202")
        val receipt = ActionReceipt(
            id = UUID.fromString("00000000-0000-0000-0000-000000000203"),
            identity = ActionIdentity(
                id = UUID.fromString("00000000-0000-0000-0000-000000000204"),
                requestId = turn1Id,
                idempotencyKey = UUID.fromString("00000000-0000-0000-0000-000000000205"),
            ),
            actionType = ActionType.TASK,
            outcome = ReceiptOutcome(
                status = ActionStatus.SUCCEEDED,
                startedAt = now,
                finishedAt = now.plusSeconds(1),
                verification = OutcomeVerification.VERIFIED_LOCAL,
                undo = UndoCapability.LOCAL_REVISION_CHECKED,
            ),
            reason = "Saved locally",
        )
        val turn1Result = AgentResult(
            requestId = turn1Id,
            status = AgentResultStatus.ANSWER,
            message = "Created task: Review RF antenna notes.",
            completedActions = listOf(receipt),
        )
        val proposal = ActionProposal(
            id = UUID.fromString("00000000-0000-0000-0000-000000000206"),
            action = TaskAction(
                identity = ActionIdentity(
                    id = UUID.fromString("00000000-0000-0000-0000-000000000207"),
                    requestId = turn2Id,
                    idempotencyKey = UUID.fromString("00000000-0000-0000-0000-000000000208"),
                ),
                mutation = TaskMutation.Create("Prepare lab slides"),
            ),
            risk = RiskLevel.R1,
            reason = "Explicit task request",
            evidence = emptyList(),
            requiresConfirmation = true,
            createdAt = now,
            expiresAt = now.plusSeconds(300),
        )
        val turn2Result = AgentResult(
            requestId = turn2Id,
            status = AgentResultStatus.PROPOSAL,
            message = "Ready to create this local task.",
            proposals = listOf(proposal),
        )
        return RequestUiState(
            turns = listOf(
                ConversationTurn(turn1Id, "Add task Review RF antenna notes", ConversationOrigin(Workspace.CHAT),
                    result = turn1Result),
                ConversationTurn(turn2Id, "Add task Prepare lab slides", ConversationOrigin(Workspace.CHAT),
                    result = turn2Result),
            ),
            activeRequestId = turn2Id,
            result = turn2Result,
        )
    }
}
