package dev.metis.agent

import dev.metis.agent.domain.agent.AgentOrchestrator
import dev.metis.agent.domain.agent.AgentRequest
import dev.metis.agent.domain.agent.AgentResult
import dev.metis.agent.domain.agent.AgentResultStatus
import dev.metis.agent.presentation.navigation.RequestViewModel
import dev.metis.agent.presentation.navigation.ShellDestination
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

internal fun RequestViewModel.awaitRequests() = runBlocking {
    withTimeout(5000) { idle.first { it } }
    check(!uiState.value.busy)
}

@OptIn(ExperimentalCoroutinesApi::class)
class RequestQueueTest {
    @Before fun init() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun reset() = Dispatchers.resetMain()

    private val gate = CompletableDeferred<Unit>()
    private val calls = mutableListOf<String>()
    private val model by lazy {
        RequestViewModel(object : AgentOrchestrator {
            override suspend fun process(request: AgentRequest): AgentResult {
                calls += request.text
                gate.await()
                return AgentResult(request.id, AgentResultStatus.ANSWER, request.text)
            }
        })
    }

    @Test fun boundedFifoPreservesAllAdmittedTurns() {
        val expected = (0..8).map { "request $it" }
        expected.forEach { assertTrue(model.submit(it, ShellDestination.AGENT)) }
        assertTrue(model.uiState.value.queueFull)
        assertFalse(model.submit("overflow", ShellDestination.AGENT))
        assertFalse(model.idle.value)
        gate.complete(Unit)
        model.awaitRequests()
        assertFalse(model.uiState.value.queueFull)
        assertEquals(expected, calls)
        assertEquals(expected, model.uiState.value.turns.map { it.result?.message })
    }

    @Test fun resetDiscardsQueuedText() {
        model.submit("first", ShellDestination.AGENT)
        model.submit("queued", ShellDestination.AGENT)
        model.dismiss()
        gate.complete(Unit)
        model.awaitRequests()
        assertTrue(model.uiState.value.turns.isEmpty())
        assertFalse("queued" in calls)
    }
}

internal fun RequestViewModel.submitAndWait(
    text: String,
    origin: dev.metis.agent.presentation.navigation.ConversationOrigin,
) {
    check(submit(text, origin))
    awaitRequests()
}
