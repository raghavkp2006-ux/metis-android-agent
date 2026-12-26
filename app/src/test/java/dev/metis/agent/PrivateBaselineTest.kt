package dev.metis.agent

import dev.metis.agent.domain.agent.AcceptedExternalActionStore
import dev.metis.agent.domain.agent.Action
import dev.metis.agent.domain.agent.ActionProposal
import dev.metis.agent.domain.agent.ActionReceipt
import dev.metis.agent.domain.agent.AgentIntent
import dev.metis.agent.domain.agent.AgentRequest
import dev.metis.agent.domain.agent.AgentResult
import dev.metis.agent.domain.agent.AgentResultStatus
import dev.metis.agent.domain.agent.AutonomyLevel
import dev.metis.agent.domain.agent.CallAction
import dev.metis.agent.domain.agent.Capability
import dev.metis.agent.domain.agent.CapabilitySnapshot
import dev.metis.agent.domain.agent.ConfirmedExternalActionAgent
import dev.metis.agent.domain.agent.ConfirmedPromiseAgent
import dev.metis.agent.domain.agent.ConfirmedReminderAgent
import dev.metis.agent.domain.agent.ConfirmedTaskAgent
import dev.metis.agent.domain.agent.CreateAlarmAction
import dev.metis.agent.domain.agent.CreatePromiseAction
import dev.metis.agent.domain.agent.CreateReminderAction
import dev.metis.agent.domain.agent.CreateTimerAction
import dev.metis.agent.domain.agent.EnglishRules
import dev.metis.agent.domain.agent.EntityKind
import dev.metis.agent.domain.agent.ExtractedEntity
import dev.metis.agent.domain.agent.FieldChange
import dev.metis.agent.domain.agent.InputSource
import dev.metis.agent.domain.agent.MessageAction
import dev.metis.agent.domain.agent.NormalizedValue
import dev.metis.agent.domain.agent.ReadCandidate
import dev.metis.agent.domain.agent.ResolvedContext
import dev.metis.agent.domain.agent.TaskAction
import dev.metis.agent.domain.agent.TaskMutation
import dev.metis.agent.ml.NluIntentClassifier
import dev.metis.agent.presentation.navigation.ConversationOrigin
import dev.metis.agent.presentation.navigation.RequestViewModel
import dev.metis.agent.presentation.navigation.Workspace
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/**
 * PowerShell: set $env:METIS_A1 to 'template', 'dev' or 'held' for one invocation, then unset it.
 * .\gradlew.bat :app:testDebugUnitTest --tests dev.metis.agent.PrivateBaselineTest --rerun
 * Files in .private-a1/ are local only. Reports are create-only to preserve the first baseline.
 * UTF-8 TSV. Keep variants of a scenario together. Blank context means a fresh standalone turn.
 * For follow-ups put earlier turns in context separated by |. Label the final turn in context.
 * proposal is the one permitted proposal kind, or NONE for reads, ambiguity and non-commands.
 * Optional expected values are scored independently. Use ISO dates and 24-hour HH:mm at the
 * fixed ConversationClock instant (2026-10-25 06:00 UTC). Leave unscored fields empty.
 * Change the suggested labels as needed. Never put real examples in the test source.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PrivateBaselineTest {
    private val app = File(requireNotNull(System.getProperty("metis.projectDir")))
    private val local = requireNotNull(app.parentFile).resolve(".private-a1")
    private val original = "intent\tproposal\tstyle\tcontext\tphrase"
    private val slots = listOf("person", "task_title", "date", "time")
    private val header = original + slots.joinToString("") { "\texpected_$it" }
    private val styles = listOf("english", "hinglish", "typo", "mixed", "casual")
    private val actions = setOf("CREATE_TASK", "COMPLETE_TASK", "UPDATE_TASK", "POSTPONE_TASK",
        "DELETE_TASK", "CREATE_REMINDER", "CREATE_PROMISE", "CREATE_ALARM", "CREATE_TIMER",
        "CALL_PERSON", "SEND_MESSAGE")
    private val topics = actions + listOf("CHECK_TASKS", "CHECK_MEMORY", "CHECK_CALENDAR",
        "WHAT_DID_I_PROMISE", "PLAN_DAY", "WHAT_SHOULD_I_DO", "EMOTIONAL_SUPPORT", "UNKNOWN", "UNSUPPORTED")

    @Before fun setup() {
        val model = app.resolve("src/main/assets/nlu_intent_model.json").inputStream().use {
            NluIntentClassifier.fromInputStream(it)
        }
        NluIntentClassifier.resetCacheForTesting(model)
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After fun cleanup() {
        Dispatchers.resetMain()
        NluIntentClassifier.resetCacheForTesting()
    }

    private fun template(repeats: Int) = buildString {
        appendLine(header)
        for (intent in topics) repeat(repeats) {
            for (style in styles) {
                val proposal = if (intent in actions) intent else "NONE"
                appendLine("$intent\t$proposal\t$style\t\t" + "\t".repeat(slots.size))
            }
        }
    }

    private class Case(val intent: AgentIntent, val proposal: String, val style: String,
                       val context: List<String>, val phrase: String, val expected: List<String>)

    private fun parse(rows: List<String>): List<Case> {
        val columns = rows.firstOrNull()?.removePrefix("\uFEFF")
        require(columns == original || columns == header) { "Expected the template header" }
        return rows.drop(1).mapIndexedNotNull { index, line ->
            val fields = line.split('\t').map { it.trim() }
            val error = "Check TSV row ${index + 2}"
            require(fields.size in 5..(if (columns == original) 5 else 5 + slots.size)) { error }
            val (label, proposal, style) = fields
            val context = fields[3]
            val phrase = fields[4]
            val expected = slots.indices.map { fields.getOrNull(5 + it).orEmpty() }
            if (phrase.isEmpty() && context.isEmpty() && expected.all { it.isEmpty() }) return@mapIndexedNotNull null
            val date = expected[2]
            val time = expected[3]
            require(date.isEmpty() || (date.length == 10 && runCatching { LocalDate.parse(date) }.isSuccess)) { error }
            require(time.isEmpty() || (time.length == 5 && runCatching { LocalTime.parse(time) }.isSuccess)) { error }
            val intent = requireNotNull(AgentIntent.entries.find { it.name == label }) { error }
            require(style in styles && (proposal == "NONE" || proposal in actions && proposal == label)) { error }
            val turns = if (context.isEmpty()) emptyList() else context.split('|').map { it.trim() }
            require((turns + phrase).all { it.length in 1..4000 }) { error }
            return@mapIndexedNotNull Case(intent, proposal, style, turns, phrase, expected)
        }
    }

    @Test fun localEvaluation() {
        val mode = System.getenv("METIS_A1")
        assumeTrue("Private evaluation requires explicit opt-in", mode != null)
        if (mode == "template") {
            local.mkdirs()
            for ((split, repeats) in mapOf("dev" to 2, "held" to 1)) {
                Files.write(local.resolve("$split.tsv").toPath(), template(repeats).toByteArray(), CREATE_NEW)
            }
            return
        }
        require(mode == "dev" || mode == "held")
        val output = local.resolve("$mode-counts.tsv").toPath()
        check(!Files.exists(output)) { "Baseline already exists. Refusing to overwrite." }
        val cases = parse(local.resolve("$mode.tsv").readLines())
        require(cases.isNotEmpty()) { "No filled rows" }
        if (mode == "held") {
            val development = parse(local.resolve("dev.tsv").readLines())
            checkSplit(development, cases)
        }
        val report = try {
            score(cases)
        } catch (_: Exception) {
            // Parser and agent exceptions can contain private input. Do not propagate their messages.
            error("Private evaluation failed. No report written.")
        }
        Files.write(output, report.toByteArray(), CREATE_NEW)
    }

    private fun checkSplit(development: List<Case>, held: List<Case>) {
        fun key(row: Case) = (row.context + row.phrase).joinToString("|").lowercase()
            .replace(Regex("\\s+"), " ")
        val seen = development.map(::key).toSet()
        require(seen.isNotEmpty() && held.none { key(it) in seen }) {
            "Fill development first and keep scenarios separate across splits."
        }
    }

    // The classifier sees the final text only. Score contextual turns via the chat path separately.
    private class Outcome(val sample: Case, val intent: AgentIntent?, val proposals: List<String>,
                          results: List<AgentResult>, val writes: Int, actual: List<String?>) {
        val followUp = results.any { it.followUp != null }
        val failed = results.isEmpty() || results.any { it.status == AgentResultStatus.FAILED }
        val wrongProposals = proposals.size - if (sample.proposal in proposals) 1 else 0
        val matches = sample.expected.mapIndexed { index, value ->
            if (value.isEmpty()) null else value.equals(actual[index]?.trim(), ignoreCase = true)
        }
    }

    private fun score(samples: List<Case>): String {
        val results = samples.map { evaluate(it) }
        return buildString {
            appendLine("group\trows\tstandalone\tcorrect_intents\tcontextual\tproposals\tfalse_proposals" +
                "\tmissing_proposals\tclarifications\tfailures\tfake_writes" +
                slots.joinToString("") { "\t${it}_labeled\t${it}_correct" })
            fun counts(label: String, rows: List<Outcome>) {
                appendLine(listOf(label, rows.size, rows.count { it.intent != null },
                    rows.count { it.intent == it.sample.intent }, rows.count { it.intent == null },
                    rows.sumOf { it.proposals.size }, rows.sumOf { it.wrongProposals },
                    rows.count { it.sample.proposal != "NONE" && it.sample.proposal !in it.proposals },
                    rows.count { it.followUp }, rows.count { it.failed }, rows.sumOf { it.writes }
                ).joinToString("\t") + slots.indices.joinToString("") { i ->
                    "\t${rows.count { it.matches[i] != null }}\t${rows.count { it.matches[i] == true }}"
                })
            }
            counts("TOTAL", results)
            results.groupBy { it.sample.intent }.forEach { (intent, rows) -> counts(intent.name, rows) }
            styles.forEach { style -> counts(style, results.filter { it.sample.style == style }) }
        }
    }

    private fun evaluate(sample: Case): Outcome {
        val clock = ConversationClock()
        val taskStore = ConversationTaskStore(clock)
        val actions = ConversationActionStore(taskStore, clock)
        val tasks = ConfirmedTaskAgent(ConversationReads(), taskStore, { clock.zone },
            localCalendar = true, readCandidate = ReadCandidate.V16, clock = clock)
        val reminders = ConfirmedReminderAgent(tasks, actions, { clock.zone }, clock)
        val promises = ConfirmedPromiseAgent(reminders, actions, { clock.zone }, clock)
        val externalStore = object : AcceptedExternalActionStore {
            var writes = 0
            override suspend fun context(request: AgentRequest) = ResolvedContext(
                clock.instant(), clock.zone, AutonomyLevel.SUGGEST,
                CapabilitySnapshot(clock.instant(), setOf(Capability.TIMER, Capability.CLOCK_ALARM,
                    Capability.DIALER, Capability.MESSAGE_COMPOSER)),
                screenContext = request.screenContext, conversationId = request.conversationId
            )
            override suspend fun accept(proposal: ActionProposal, confirmationId: UUID): ActionReceipt {
                writes++
                error("Unexpected external acceptance")
            }
        }
        val agent = ConfirmedExternalActionAgent(promises, externalStore, zone = { clock.zone }, clock = clock)
        val chat = RequestViewModel(agent, clock, reminders, promiseClarification = promises)
        val rules = EnglishRules(ReadCandidate.V16) { clock.zone }
        val request = AgentRequest(UUID.randomUUID(), sample.phrase, InputSource.TEXT, clock.instant())
        val predicted = if (sample.context.isEmpty()) runBlocking { rules.classify(request).intent } else null
        for (turn in sample.context + sample.phrase) {
            chat.submit(turn, ConversationOrigin(Workspace.CHAT))
            check(!chat.uiState.value.busy)
        }
        val state = chat.uiState.value
        val results = listOfNotNull(state.result) + state.parts
        val proposals = results.flatMap { result -> result.proposals.map { it.action } }
        val actual = if (sample.expected.all { it.isEmpty() } || proposals.size > 1) {
            List(slots.size) { null }
        } else {
            val entities = runBlocking { rules.extract(request) }
            values(entities, proposals.singleOrNull(), clock.zone)
        }
        return Outcome(sample, predicted, proposals.map(::kind), results,
            taskStore.writes + actions.writes.size + externalStore.writes, actual)
    }

    // Prefer the resolved proposal for follow-ups. No guessing dates from raw text or the labels.
    private fun values(entities: List<ExtractedEntity>, action: Action?, zone: ZoneId): List<String?> {
        val person = personValue(entities, action)
        val title = titleValue(entities, action)
        val temporal = entities.singleOrNull { it.type == EntityKind.TIME }?.normalizedValue
        val resolved = resolvedTime(action, temporal, zone)
        val date = (action as? CreatePromiseAction)?.dueDate?.toString() ?: resolved?.toLocalDate()?.toString()
            ?: (temporal as? NormalizedValue.Text)?.value
        return listOf(person, title, date, resolved?.toLocalTime()?.toString()?.take(5))
    }

    private fun personValue(entities: List<ExtractedEntity>, action: Action?): String? {
        val person = entities.singleOrNull { it.type == EntityKind.PERSON }?.rawValue
        return when (action) {
            is CreatePromiseAction -> action.personName
            is CreateReminderAction -> action.personName ?: person
            is CallAction -> action.targetLabel
            is MessageAction -> action.recipient
            else -> person
        }
    }

    private fun titleValue(entities: List<ExtractedEntity>, action: Action?): String? {
        fun raw(kind: EntityKind) = entities.singleOrNull { it.type == kind }?.rawValue
        val mutation = (action as? TaskAction)?.mutation
        return when (action) {
            is CreateReminderAction -> action.title
            is CreatePromiseAction -> action.description
            is MessageAction, is CallAction -> null
            else -> when (mutation) {
                is TaskMutation.Create -> mutation.title
                is TaskMutation.Update -> (mutation.patch.title as? FieldChange.Set)?.value ?: raw(EntityKind.TASK)
                else -> raw(EntityKind.TITLE) ?: raw(EntityKind.TASK)
            }
        }
    }

    private fun resolvedTime(action: Action?, temporal: NormalizedValue?, zone: ZoneId): java.time.LocalDateTime? {
        val mutation = (action as? TaskAction)?.mutation
        return when (action) {
            is CreateReminderAction -> action.trigger.local
            is CreateAlarmAction -> action.trigger.local
            is CreatePromiseAction -> action.dueAt?.atZone(zone)?.toLocalDateTime()
            else -> when (mutation) {
                is TaskMutation.Create -> mutation.due?.local
                is TaskMutation.Postpone -> mutation.due.local
                else -> (temporal as? NormalizedValue.Time)?.value?.local
            }
        }
    }

    private fun kind(action: Action): String = when (action) {
        is TaskAction -> when (action.mutation) {
            is TaskMutation.Create -> "CREATE_TASK"
            is TaskMutation.Complete -> "COMPLETE_TASK"
            is TaskMutation.Update -> "UPDATE_TASK"
            is TaskMutation.Postpone -> "POSTPONE_TASK"
            is TaskMutation.Delete -> "DELETE_TASK"
        }
        is CreateAlarmAction -> "CREATE_ALARM"
        is CreateTimerAction -> "CREATE_TIMER"
        is CallAction -> "CALL_PERSON"
        is MessageAction -> "SEND_MESSAGE"
        else -> action.type.name
    }

    @Test fun syntheticExamples() {
        check(template(2).lines().dropLast(1).size == 201)
        check(template(1).lines().dropLast(1).size == 101)
        check(parse(template(1).trimEnd('\n').lines()).isEmpty())
        val report = score(parse(listOf(header,
            "CREATE_TASK\tCREATE_TASK\tenglish\t\tadd a task to review canary",
            "CREATE_TASK\tNONE\tcasual\t\tadd a task to read",
            "COMPLETE_TASK\tCOMPLETE_TASK\tenglish\tadd a task to read\tcomplete it",
            "UNKNOWN\tNONE\tcasual\t\tdon't delete canary 12345",
            "NEXT_CLASS\tNONE\thinglish\t\tagli class kab hai",
            "DAY_SCHEDULE\tNONE\ttypo\t\tshow timetable for wensday"
        )))
        check("canary" !in report && "12345" !in report)
        check("CREATE_TASK\t2\t2\t2\t0\t2\t1\t0\t0\t0\t0" in report)
        check("COMPLETE_TASK\t1\t0\t0\t1\t1\t0\t0\t0\t0\t0" in report)
        check("NEXT_CLASS\t1\t1\t1\t" in report)
        check("DAY_SCHEDULE\t1\t1\t1\t" in report)
    }

    @Test fun optionalLabelsAreIndependentAndPrivate() {
        val report = score(parse(listOf(header,
            "CREATE_TASK\tCREATE_TASK\tenglish\t\tadd a task to review canary\t\tReview Canary",
            "CREATE_TASK\tCREATE_TASK\tenglish\t\tadd a task to exercise\t\tread",
            "CREATE_TASK\tCREATE_TASK\tenglish\t\tadd a task to rest",
            "WHAT_DID_I_PROMISE\tNONE\tenglish\t\twhat did I promise Canary\tcanary",
            "CREATE_REMINDER\tCREATE_REMINDER\tenglish\tremind me tomorrow to study\t8 pm\t\tstudy\t2026-10-26\t20:00",
            "CREATE_REMINDER\tCREATE_REMINDER\tenglish\t\tremind me tomorrow at 8 pm to study\t\t\t2026-10-25\t20:00"
        )))
        fun counts(label: String) = report.lines().single { it.startsWith("$label\t") }.split('\t').takeLast(8)
        check(counts("CREATE_TASK") == "0 0 2 1 0 0 0 0".split(' '))
        check(counts("WHAT_DID_I_PROMISE") == "1 1 0 0 0 0 0 0".split(' '))
        check(counts("CREATE_REMINDER") == "0 0 1 1 2 1 2 2".split(' '))
        check(counts("TOTAL") == "1 1 3 2 2 1 2 2".split(' '))
        check("canary" !in report.lowercase() && "2026-" !in report && "20:00" !in report)
        check(parse(listOf(original, "UNKNOWN\tNONE\ttypo\t\thello")).size == 1)
        for (invalid in listOf("2026-02-30\t", "\t24:00")) {
            val error = runCatching { parse(listOf(header, "UNKNOWN\tNONE\tcasual\t\thello\t\t\t$invalid")) }
            check(error.exceptionOrNull()?.message == "Check TSV row 2")
        }
    }

    @Test fun rejectsOverlapAndNeverEchoesInvalidLabels() {
        val first = parse(listOf(header, "UNKNOWN\tNONE\tcasual\t\tjust checking"))
        val second = parse(listOf(header, "UNKNOWN\tNONE\tmixed\t\tJust   checking"))
        check(runCatching { checkSplit(first, second) }.exceptionOrNull() is IllegalArgumentException)
        val error = runCatching { parse(listOf(header, "canary\tNONE\tty po\t\t12345")) }.exceptionOrNull()
        check(error?.message == "Check TSV row 2")
    }
}
