@file:Suppress("MagicNumber") // Fixed 40-char typing and 30-item scroll workload for gfxinfo comparison.

package dev.metis.agent

import android.os.ParcelFileDescriptor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.metis.agent.domain.agent.AgentResult
import dev.metis.agent.domain.agent.AgentResultStatus
import dev.metis.agent.presentation.designsystem.AgentTheme
import dev.metis.agent.presentation.navigation.AgentApp
import dev.metis.agent.presentation.navigation.ConversationOrigin
import dev.metis.agent.presentation.navigation.ConversationTurn
import dev.metis.agent.presentation.navigation.MetisAppShell
import dev.metis.agent.presentation.navigation.RecordsUiState
import dev.metis.agent.presentation.navigation.RequestUiState
import dev.metis.agent.presentation.navigation.ShellUiState
import dev.metis.agent.presentation.navigation.ShellViewModel
import dev.metis.agent.presentation.navigation.Workspace
import java.io.File
import java.util.UUID
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UiRedesignPerfBenchmarkTest {
    @get:Rule(order = 0) val isolatedState = IsolatedAppStateRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<DesignSystemTestActivity>()

    @Test
    fun benchmarkTyping40CharsGfxinfo() {
        val model = ShellViewModel(SavedStateHandle())
        compose.setContent { AgentApp(viewModel = model) }
        compose.waitForIdle()
        if (compose.onAllNodesWithTag("welcome_start").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithTag("welcome_start").performScrollTo().performClick()
            compose.waitForIdle()
        }
        resetGfxInfo()
        val input = compose.onNodeWithTag("composer_input")
        val sample = "Remind me tomorrow at 8am to call Rahul!"
        for (ch in sample) {
            input.performTextInput(ch.toString())
            compose.waitForIdle()
        }
        File(compose.activity.filesDir, "gfxinfo-typing.txt").writeText(dumpGfxInfo())
    }

    @Test
    fun benchmarkScroll30TurnsGfxinfo() {
        val turns = (1..30).map { idx ->
            val id = UUID.nameUUIDFromBytes("turn-$idx".toByteArray())
            ConversationTurn(
                id = id,
                text = "Synthetic turn $idx: check my tasks and schedule for today",
                origin = ConversationOrigin(Workspace.CHAT),
                result = AgentResult(
                    requestId = id,
                    status = AgentResultStatus.ANSWER,
                    message = "Synthetic reply $idx with local summary details and status.",
                ),
            )
        }
        compose.setContent {
            AgentTheme {
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    MetisAppShell(
                        state = ShellUiState(workspace = Workspace.CHAT),
                        request = RequestUiState(turns = turns),
                        onSelect = {},
                        onDraft = {},
                        onSubmit = {},
                        onNewChat = {},
                        onAccept = {},
                        onUndo = {},
                        onReject = {},
                        onBack = {},
                        onPrivacy = {},
                        records = RecordsUiState(loading = false),
                        onReload = {},
                        onSearch = {},
                        onSearchMore = {},
                        onMemoryFilter = {},
                        onEntity = {},
                    )
                }
            }
        }
        compose.waitForIdle()
        resetGfxInfo()
        val list = compose.onNodeWithTag("chat_messages")
        repeat(5) {
            list.performTouchInput { swipeDown(durationMillis = 250) }
            compose.waitForIdle()
        }
        repeat(5) {
            list.performTouchInput { swipeUp(durationMillis = 250) }
            compose.waitForIdle()
        }
        File(compose.activity.filesDir, "gfxinfo-scroll.txt").writeText(dumpGfxInfo())
    }

    private fun resetGfxInfo() {
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("dumpsys gfxinfo dev.metis.agent.capabilitytest reset")
        pfd.close()
    }

    private fun dumpGfxInfo(): String {
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("dumpsys gfxinfo dev.metis.agent.capabilitytest")
        return ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().use { it.readText() }
    }
}
