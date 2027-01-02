package dev.metis.agent

import dev.metis.agent.domain.agent.AcceptedTaskStore
import dev.metis.agent.domain.agent.ActionProposal
import dev.metis.agent.domain.agent.ActionReceipt
import dev.metis.agent.domain.agent.ActionRejectedException
import dev.metis.agent.domain.agent.AgentRequest
import dev.metis.agent.domain.agent.AgentResultStatus
import dev.metis.agent.domain.agent.Capability
import dev.metis.agent.domain.agent.CapabilitySnapshot
import dev.metis.agent.domain.agent.ConfirmedTaskAgent
import dev.metis.agent.domain.agent.ProposalPolicy
import dev.metis.agent.domain.agent.ResolvedContext
import dev.metis.agent.domain.agent.ValidationResult
import dev.metis.agent.presentation.navigation.ConversationOrigin
import dev.metis.agent.presentation.navigation.RequestViewModel
import dev.metis.agent.presentation.navigation.Workspace
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TwoCardIndependenceTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun eachWriteRechecksPolicyEvenWhenTheOtherFails() {
        for (denied in 1..2) {
            val clock = ConversationClock()
            val store = RecheckingTwoCardStore(clock, denied)
            val model = RequestViewModel(ConfirmedTaskAgent(ConversationReads(), store, { clock.zone }), clock)
            model.submitAndWait("add a task to read and add a task to write", ConversationOrigin(Workspace.CHAT))
            val state = model.uiState.value
            val results = listOf(requireNotNull(state.result), state.parts.single())
            assertEquals(2, store.attempts.distinct().size)
            assertEquals(AgentResultStatus.DENIED, results[denied - 1].status)
            assertEquals(store.receipts.single(), results[2 - denied].completedActions.single())
        }
    }
}

private class RecheckingTwoCardStore(private val clock: ConversationClock, private val denied: Int,
    private val base: ConversationTaskStore = ConversationTaskStore(clock)) : AcceptedTaskStore by base {
    val receipts = mutableListOf<ActionReceipt>()
    val attempts = mutableListOf<UUID>()
    private val contexts = mutableMapOf<UUID, ResolvedContext>()

    override suspend fun context(request: AgentRequest) = base.context(request).also { contexts[request.id] = it }

    override suspend fun accept(proposal: ActionProposal, confirmationId: UUID): ActionReceipt {
        attempts.add(proposal.action.identity.id)
        val prior = requireNotNull(contexts[proposal.requestId])
        val capabilities = if (attempts.size == denied)
            prior.capabilities.available - Capability.LOCAL_WRITE else prior.capabilities.available
        val refreshed = ResolvedContext(clock.instant(), prior.zoneId, prior.autonomy,
            CapabilitySnapshot(clock.instant(), capabilities), screenContext = prior.screenContext,
            conversationId = prior.conversationId, referencedEntities = prior.referencedEntities)
        val review = ProposalPolicy().reviewProposal(proposal, refreshed)
        if (review is ValidationResult.Invalid) throw ActionRejectedException(review.code, review.userMessage)
        return base.accept(proposal, confirmationId).also(receipts::add)
    }
}
