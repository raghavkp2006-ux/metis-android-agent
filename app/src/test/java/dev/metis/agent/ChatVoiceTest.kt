package dev.metis.agent

import dev.metis.agent.domain.agent.ActionIdentity
import dev.metis.agent.domain.agent.ActionProposal
import dev.metis.agent.domain.agent.AgentResult
import dev.metis.agent.domain.agent.AgentResultStatus
import dev.metis.agent.domain.agent.FollowUpQuestion
import dev.metis.agent.domain.agent.REQUEST_UNSUPPORTED_MESSAGE
import dev.metis.agent.domain.agent.RiskLevel
import dev.metis.agent.domain.agent.TaskAction
import dev.metis.agent.domain.agent.TaskMutation
import dev.metis.agent.presentation.navigation.ChatLanguage
import dev.metis.agent.presentation.navigation.ChatFacts
import dev.metis.agent.presentation.navigation.ChatVoice
import java.time.Instant
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatVoiceTest {
    private val id = UUID.randomUUID()
    private val facts = ChatFacts("Noor", 1, 0, 4)

    private fun question(field: String, message: String = "Please clarify", choices: List<String> = emptyList()) =
        AgentResult(id, AgentResultStatus.FOLLOW_UP, message, followUp =
            FollowUpQuestion(UUID.randomUUID(), id, message, setOf(field), choices))

    @Test fun onlyWholeSocialTurnsReadContext() {
        val result = question("read scope / person / topic / filters")
        val hi = ChatVoice.reply("  HI! ", result, facts)
        assertTrue(hi.text.contains("Noor"))
        assertTrue(hi.text.contains("1 block today and 0 open tasks"))
        assertTrue(ChatVoice.reply("What's my streak?", result, facts).text.contains("4 days"))
        assertFalse(ChatVoice.needsFacts("hi, delete my task", result))
        assertFalse(ChatVoice.needsFacts("hi", question("person")))
        assertFalse(ChatVoice.needsFacts("thanks", result))
        assertFalse(ChatVoice.reply("hi", result).text.any(Char::isDigit))
        assertFalse(ChatVoice.reply("my streak", result).text.contains("0"))
    }

    @Test fun socialVariationsUseWholeTurnsOnly() {
        val result = question("intent")
        for (text in listOf("hii", "HEYYY!", "hellooo Metis")) {
            assertTrue(ChatVoice.needsFacts(text, result))
            assertEquals(ChatVoice.reply("hi", result, facts), ChatVoice.reply(text, result, facts))
        }
        for (text in listOf("what u can do for me", "wat can u do", "kya kar sakte ho",
            "hey, what  can U do for me?", "aap kya kya kar sakte hain")) {
            assertEquals(text, ChatVoice.reply("help", result), ChatVoice.reply(text, result))
        }
        assertEquals(ChatVoice.reply("thanks", result), ChatVoice.reply("Thx Metis!", result))
        assertEquals("add task Call U!", ChatLanguage.command("Heyy, Metis! add task Call U!"))
        assertEquals("don't remind me", ChatLanguage.command("hi don't remind me"))
        assertEquals("hire a cab", ChatLanguage.command("hire a cab"))
        assertFalse(ChatVoice.needsFacts("hi do it", result))
        assertFalse(ChatVoice.reply("what can you do tomorrow", result) == ChatVoice.reply("help", result))
    }

    @Test fun noImportedScheduleIsDifferentFromAnEmptyDay() {
        val result = question("intent")
        val missing = ChatVoice.reply("hi", result, ChatFacts(null, null, 2, 0))
        assertTrue(missing.text.contains("No timetable imported"))
        assertFalse(missing.text.contains("0 blocks"))
        assertTrue(ChatVoice.reply("hi", result, ChatFacts(null, 0, 2, 0)).text.contains("0 blocks today"))
    }

    @Test fun vagueUnsupportedAndFailedHaveDraftsAndNoProposal() {
        val unsupported = AgentResult(id, AgentResultStatus.UNSUPPORTED, REQUEST_UNSUPPORTED_MESSAGE)
        for (result in listOf(unsupported, question("intent"), question("capability"),
            AgentResult(id, AgentResultStatus.FAILED, "I couldn’t check your tasks."))) {
            val reply = ChatVoice.reply("do it", result)
            assertTrue(reply.drafts.distinct().size in 2..3)
            assertTrue(result.proposals.isEmpty())
            assertFalse(reply.drafts.any { it.contains("accept", true) })
        }
    }

    @Test fun fallbackVariesAcrossTurnsAndStaysStableOnRedraw() {
        val result = question("intent")
        val replies = (0..2).map { ChatVoice.reply("hmm", result, turn = it) }
        assertEquals(3, replies.map { it.text }.distinct().size)
        assertEquals(replies.first(), ChatVoice.reply("hmm", result, turn = 0))
        assertTrue(replies.all { it.drafts.size in 2..3 })
    }

    @Test fun questionsKeepTheirIdsAndOriginalChoices() {
        val period = question("postpone", "AM or PM?")
        val original = period.followUp
        val reply = ChatVoice.reply("9", period)
        assertEquals(listOf("AM", "PM"), reply.drafts)
        assertTrue(reply.text.contains("deadline"))
        assertSame(original, period.followUp)
        val choice = question("selection", "Which person?", listOf("Noor", "Noor S"))
        assertTrue(ChatVoice.reply("hi", choice, facts).drafts.isEmpty())
        assertEquals(listOf("Noor", "Noor S"), choice.followUp?.suggestedChoices)
    }

    @Test fun proposalStillRequiresCanonicalAcceptance() {
        val action = TaskAction(ActionIdentity(UUID.randomUUID(), id, UUID.randomUUID()), TaskMutation.Create("Read"))
        val proposal = ActionProposal(UUID.randomUUID(), action, RiskLevel.R1, "Review", emptyList(), true,
            Instant.EPOCH, Instant.EPOCH.plusSeconds(60))
        val result = AgentResult(id, AgentResultStatus.PROPOSAL, "Review", listOf(proposal))
        val reply = ChatVoice.reply("hi", result, facts)
        assertTrue(reply.drafts.isEmpty())
        assertTrue(reply.text.contains("Read"))
        assertTrue(reply.text.contains("accept or cancel"))
        assertSame(proposal, result.proposals.single())
        assertTrue(proposal.requiresConfirmation)
        assertTrue(result.completedActions.isEmpty())
    }

    @Test fun preserveWarningsAndNeverDescribeDenialAsSuccess() {
        val bounded = "Matching saved tasks (OPEN):\nShowing a bounded excerpt; more saved content may exist."
        val result = AgentResult(id, AgentResultStatus.ANSWER, bounded)
        assertTrue(ChatVoice.reply("show my tasks", result).text.contains(bounded))
        val denied = AgentResult(id, AgentResultStatus.DENIED, "No action was proposed for a negated request.")
        assertTrue(ChatVoice.reply("Don't delete the report", denied).text.contains("won’t delete"))
        assertTrue(denied.proposals.isEmpty())
    }
}
