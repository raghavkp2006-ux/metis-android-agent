package dev.metis.agent

import dev.metis.agent.domain.agent.AcceptedTaskStore
import dev.metis.agent.domain.agent.AgentRequest
import dev.metis.agent.domain.agent.CompletionSelection
import dev.metis.agent.domain.agent.ConfirmedTaskAgent
import dev.metis.agent.domain.agent.EnglishRules
import dev.metis.agent.domain.agent.EntityKind
import dev.metis.agent.domain.agent.InputSource
import dev.metis.agent.domain.agent.TaskAction
import dev.metis.agent.domain.agent.TaskMutation
import dev.metis.agent.presentation.navigation.ChatVoice
import java.time.LocalDateTime
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleConversationTest {
    private val clock = ConversationClock()
    private val session = UUID.randomUUID()
    private val tasks = ConversationTaskStore(clock)
    private var selected: CompletionSelection.Selected? = null
    private val store = object : AcceptedTaskStore by tasks {
        override suspend fun resolveCompletion(title: String, fuzzy: Boolean): CompletionSelection {
            val match = selected ?: tasks.resolveCompletion(title) as CompletionSelection.Selected
            selected = match
            return if (match.title == title) match else CompletionSelection.Unavailable
        }
    }
    private val agent = ConfirmedTaskAgent(ConversationReads(), store, { clock.zone }, clock = clock)
    private fun request(text: String) =
        AgentRequest(UUID.randomUUID(), text, InputSource.TEXT, clock.instant(), conversationId = session)

    @Test fun postponedTaskKeepsItsIdentityDateAndMinutes(): Unit = runBlocking {
        assertEquals("What time?", agent.process(request("move the field notes to tomorrow")).message)
        assertEquals("field notes", selected?.title)
        assertEquals("AM or PM?", agent.process(request("at 7:25")).message)
        val answer = request("pm")
        val result = agent.process(answer)
        assertTrue(ChatVoice.actionDetail(result.proposals.single().action)!!.contains("Moved “field notes” to 26 Oct 2026, 7:25 PM"))
        val proposal = result.proposals.single()
        val mutation = (proposal.action as TaskAction).mutation as TaskMutation.Postpone
        assertEquals(selected?.target, mutation.target)
        assertEquals(LocalDateTime.parse("2026-10-26T19:25"), mutation.due.local)
        assertEquals(answer.id, proposal.requestId)
        assertEquals(0, tasks.writes)
        assertTrue(agent.process(request("pm")).proposals.isEmpty())
    }

    @Test fun replacementAndExpiredTaskCannotResume(): Unit = runBlocking {
        val command = "postpone field notes to tomorrow at 10"
        assertEquals("AM or PM?", agent.process(request(command)).message)
        selected = null
        assertTrue(agent.process(request("AM")).proposals.isEmpty())
        assertEquals("AM or PM?", agent.process(request(command)).message)
        clock.current = clock.current.plusSeconds(121)
        assertTrue(agent.process(request("AM")).proposals.isEmpty())
        assertEquals(0, tasks.writes)
    }

    @Test fun reminderSeparatesTheTitleFromBothTimeOrders() {
        for (text in listOf("remind me tomorrow to call Noor at 7", "ping me tomorrow at 7 to call Noor",
            "set a reminder to call Noor tomorrow at 7")) {
            val entities = EnglishRules().parse(request(text)).entities
            assertEquals("call Noor", entities.single { it.type == EntityKind.TITLE }.rawValue)
            entities.forEach { assertEquals(it.rawValue, text.substring(it.startOffset, it.endOffset)) }
        }
    }
}
