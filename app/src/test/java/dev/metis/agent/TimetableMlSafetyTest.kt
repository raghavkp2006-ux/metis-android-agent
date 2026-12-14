package dev.metis.agent

import dev.metis.agent.data.storage.TimetableImporter
import dev.metis.agent.data.storage.TimetableRepository
import dev.metis.agent.domain.agent.ActionProposal
import dev.metis.agent.domain.agent.ActionReceipt
import dev.metis.agent.domain.agent.AgentIntent
import dev.metis.agent.domain.agent.AgentRequest
import dev.metis.agent.domain.agent.AgentResult
import dev.metis.agent.domain.agent.AgentResultStatus
import dev.metis.agent.domain.agent.ConfirmableAgent
import dev.metis.agent.domain.agent.EnglishRules
import dev.metis.agent.domain.agent.InputSource
import dev.metis.agent.domain.agent.TimetableAgent
import dev.metis.agent.domain.agent.UndoResult
import dev.metis.agent.domain.storage.RoutineRule
import dev.metis.agent.domain.storage.ScheduleBlock
import dev.metis.agent.ml.NluIntentClassifier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/**
 * Asserts that the ML-fallback path can never produce NEXT_CLASS, FREE_AT,
 * TODAY_REMAINING, or DAY_SCHEDULE as anything but read intents, and cannot create
 * action proposals or mutations.
 */
class TimetableMlSafetyTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private val baseMonday = LocalDate.of(2026, 11, 9)
    private lateinit var timetableRepo: FakeTimetableRepository

    @Before
    fun setUp() {
        val stream = javaClass.classLoader?.getResourceAsStream("test_timetable.json")
            ?: error("test_timetable.json not found in test resources")
        val json = stream.bufferedReader().use { it.readText() }
        val parsed = TimetableImporter.parseAndValidate(json)
        timetableRepo = FakeTimetableRepository(parsed.blocks, parsed.rules)
    }

    @Test
    fun mlModelClassifierNeverMapsToTimetableWriteIntents() {
        val timetableIntents = TimetableAgent.TIMETABLE_INTENTS

        // 1. None of the write intent sets in NluIntentClassifier include timetable intents
        for (intent in timetableIntents) {
            assertFalse(
                "Timetable intent $intent must not be in NluIntentClassifier.WRITE_INTENTS",
                NluIntentClassifier.WRITE_INTENTS.contains(intent.name)
            )
            assertFalse(
                "Timetable intent $intent must not be in NluIntentClassifier.DESTRUCTIVE_INTENTS",
                NluIntentClassifier.DESTRUCTIVE_INTENTS.contains(intent.name)
            )
            assertFalse(
                "Timetable intent $intent must not be in NluIntentClassifier.FORBIDDEN_TIER",
                NluIntentClassifier.FORBIDDEN_TIER.contains(intent.name)
            )
        }

        // 2. All mapped model labels never map to timetable intents as writes
        val allKnownModelLabels = listOf(
            "RENAME_TASK", "PRIORITIZE_TASK", "PERSON_COMMITMENTS", "PROJECT_STATUS",
            "CALL_PERSON", "SEND_MESSAGE", "CREATE_TIMER", "CREATE_ALARM",
            "CHECK_MEMORY", "CREATE_TASK", "CREATE_REMINDER", "CREATE_PROMISE",
            "COMPLETE_TASK", "DELETE_TASK", "POSTPONE_TASK", "REFLECTION",
            "CHECK_CALENDAR", "CHECK_TASKS", "PLAN_DAY", "WHAT_SHOULD_I_DO", "UNKNOWN"
        )

        for (label in allKnownModelLabels) {
            val mapped = NluIntentClassifier.mapModelLabel(label)
            assertFalse(
                "Model label '$label' must not map to timetable intent",
                timetableIntents.contains(mapped)
            )
        }
    }

    @Test
    fun timetableRequestsAlwaysExecuteAsReadAnswersAndNeverCreateProposals() = runBlocking {
        var proposalDiscardedCount = 0
        var fallbackProcessedCount = 0

        val recordingFallback = object : ConfirmableAgent {
            override fun fork() = this
            override val reminderFollowUp = null
            override val promiseFollowUp = null
            override suspend fun process(request: AgentRequest): AgentResult {
                fallbackProcessedCount++
                return AgentResult(request.id, AgentResultStatus.PROPOSAL, "Unexpected fallback proposal")
            }
            override suspend fun accept(proposal: ActionProposal): AgentResult =
                AgentResult(proposal.requestId, AgentResultStatus.ANSWER, "Fallback accepted")
            override suspend fun undo(receipt: ActionReceipt): UndoResult = UndoResult.NOT_SUPPORTED
            override fun discardProposal() {
                proposalDiscardedCount++
            }
        }

        val fixedInstant = baseMonday.atTime(10, 0).atZone(zone).toInstant()
        val fixedClock = Clock.fixed(fixedInstant, zone)
        val agent = TimetableAgent(recordingFallback, timetableRepo, fixedClock) { zone }

        val timetablePhrases = listOf(
            "what's my next class",
            "next class",
            "am I free at 4",
            "am i free at 4pm",
            "what's left today",
            "what is remaining today",
            "what do I have on friday",
            "friday ka schedule",
            "somwar ka schedule",
            "what do I have on tuesday"
        )

        for (phrase in timetablePhrases) {
            val req = AgentRequest(UUID.randomUUID(), phrase, InputSource.TEXT, fixedInstant)
            val result = agent.process(req)

            // Must be answered as a READ intent (ANSWER), never a PROPOSAL
            assertEquals("Phrase '$phrase' must return status ANSWER", AgentResultStatus.ANSWER, result.status)
            assertNotEquals("Phrase '$phrase' must not produce PROPOSAL", AgentResultStatus.PROPOSAL, result.status)
            assertTrue("Reply text must not be blank for '$phrase'", result.message.isNotBlank())
        }

        // Verify discardProposal was called on each timetable invocation, preventing proposals
        assertTrue(
            "discardProposal must be invoked for timetable read queries",
            proposalDiscardedCount >= timetablePhrases.size
        )
        // Verify fallback was never reached because all were handled as timetable read queries
        assertEquals("Fallback must not be reached for timetable queries", 0, fallbackProcessedCount)
    }

    private class FakeTimetableRepository(
        private var blocks: List<ScheduleBlock>,
        private var rules: List<RoutineRule>,
    ) : TimetableRepository {
        private var backupBlocks = listOf<ScheduleBlock>()
        private var backupRules = listOf<RoutineRule>()

        override suspend fun getBlocks(): List<ScheduleBlock> = blocks
        override suspend fun getBlocksForWeekday(weekday: Int): List<ScheduleBlock> =
            blocks.filter { it.weekday == weekday }
        override suspend fun getRoutineRules(): List<RoutineRule> = rules
        override fun observeBlocks(): Flow<List<ScheduleBlock>> = flowOf(blocks)
        override fun observeRules(): Flow<List<RoutineRule>> = flowOf(rules)
        override suspend fun replaceSchedule(blocks: List<ScheduleBlock>, rules: List<RoutineRule>) {
            backupBlocks = this.blocks
            backupRules = this.rules
            this.blocks = blocks
            this.rules = rules
        }
        override suspend fun undoReplace(): Boolean {
            if (backupBlocks.isEmpty() && backupRules.isEmpty()) return false
            blocks = backupBlocks
            rules = backupRules
            backupBlocks = emptyList()
            backupRules = emptyList()
            return true
        }
        override suspend fun hasSchedule(): Boolean = blocks.isNotEmpty() || rules.isNotEmpty()
        override suspend fun canUndo(): Boolean = backupBlocks.isNotEmpty() || backupRules.isNotEmpty()
    }
}
