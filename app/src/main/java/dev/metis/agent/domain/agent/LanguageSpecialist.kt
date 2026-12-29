@file:Suppress("MagicNumber", "MaxLineLength", "CyclomaticComplexMethod")

package dev.metis.agent.domain.agent

import java.time.ZoneId
import java.util.UUID

internal const val GENERIC_UNSUPPORTED_MESSAGE = "This request is not supported yet. No action was taken."

/** Narrow read port: parsing has no mutation or Android executor dependency. */
interface AgentReadPort {
    suspend fun tasks(scope: ReadScopeV15.Tasks, now: Long, zone: ZoneId): SpecialistResult =
        SpecialistResult.Unsupported("Scoped task lookup is unavailable.")
    suspend fun memories(scope: ReadScopeV15.Memories, now: Long, zone: ZoneId): SpecialistResult =
        SpecialistResult.Unsupported("Scoped memory lookup is unavailable.")
    suspend fun promises(scope: ReadScopeV15.Promises, now: Long, zone: ZoneId): SpecialistResult =
        SpecialistResult.Unsupported("Scoped promise lookup is unavailable.")
    suspend fun calendar(scope: ReadScopeV15.Calendar, now: Long, zone: ZoneId): SpecialistResult =
        SpecialistResult.Unsupported("Scoped calendar lookup is unavailable.")
    suspend fun projectStatus(scope: ReadScopeV15.ProjectStatus, now: Long, zone: ZoneId): SpecialistResult =
        SpecialistResult.Unsupported("Scoped project status lookup is unavailable.")
    suspend fun tasks(): String
    suspend fun memories(query: String, at: Long): String
    suspend fun promises(person: String): SpecialistResult
    suspend fun calendar(scope: CalendarReadScope, now: Long, zone: ZoneId): SpecialistResult =
        SpecialistResult.Unsupported("Local calendar access is unavailable in this request path.")
}

class LanguageSpecialist(
    private val reads: AgentReadPort, private val localCalendar: Boolean = false,
    private val readCandidate: ReadCandidate = ReadCandidate.V12,
) : AgentSpecialist {
    override suspend fun respond(request: ParsedRequest): SpecialistResult {
        if (request.prediction.intent in ReadSafetyV12.intents) {
            readCandidate.validate(request)?.let { return it }
        }
        return if (readCandidate.scoped && request.readScope != null) scoped(request)
            else respondValidated(request)
    }

    private suspend fun scoped(request: ParsedRequest): SpecialistResult {
        val now = request.context.now.toEpochMilli()
        val zone = request.context.zoneId
        return when (val scope = requireNotNull(request.readScope)) {
            is ReadScopeV15.Tasks -> reads.tasks(scope, now, zone)
            is ReadScopeV15.Memories -> reads.memories(scope, now, zone)
            is ReadScopeV15.Promises -> reads.promises(scope, now, zone)
            is ReadScopeV15.Calendar -> if (localCalendar) reads.calendar(scope, now, zone)
                else SpecialistResult.Unsupported("Calendar access is unavailable. Your free time is unknown.")
            is ReadScopeV15.ProjectStatus -> reads.projectStatus(scope, now, zone)
        }
    }

    private suspend fun respondValidated(request: ParsedRequest): SpecialistResult = when (request.prediction.intent) {
        AgentIntent.CHECK_TASKS -> {
            val scope = request.readScope
            if (scope is ReadScopeV15.ProjectStatus) {
                reads.projectStatus(scope, request.context.now.toEpochMilli(), request.context.zoneId)
            } else {
                SpecialistResult.Answer(reads.tasks())
            }
        }
        AgentIntent.CHECK_MEMORY -> {
            val query = request.entities.firstOrNull { it.type == EntityKind.MEMORY }?.let {
                (it.normalizedValue as? NormalizedValue.Text)?.value ?: it.rawValue
            }
            if (query.isNullOrBlank()) {
                SpecialistResult.Clarification("What would you like to search your memory for?", setOf("query"))
            } else {
                SpecialistResult.Answer(reads.memories(query, request.context.now.toEpochMilli()))
            }
        }
        AgentIntent.WHAT_DID_I_PROMISE -> {
            val person = request.entities.firstOrNull { it.type == EntityKind.PERSON }?.rawValue
            if (person.isNullOrBlank()) {
                SpecialistResult.Clarification("Who do you want to check promises for?", setOf("person"))
            } else {
                reads.promises(person)
            }
        }
        AgentIntent.CHECK_CALENDAR -> if (localCalendar) reads.calendar(
            CalendarReadScope.parse(request.request.text), request.context.now.toEpochMilli(), request.context.zoneId)
        else SpecialistResult.Unsupported("Calendar access is unavailable. Your free time is unknown.")
        AgentIntent.CREATE_REMINDER -> reminder(request)
        AgentIntent.CREATE_TASK -> SpecialistResult.Unsupported(
            "I understood a task request. Task creation is not available yet. No data was saved.")
        AgentIntent.CREATE_TIMER -> timer(request)
        AgentIntent.CREATE_ALARM -> alarm(request)
        else -> SpecialistResult.Unsupported(GENERIC_UNSUPPORTED_MESSAGE)
    }

    private fun timer(request: ParsedRequest): SpecialistResult {
        val durationEntity = request.entities.firstOrNull { it.type == EntityKind.DURATION }
        val duration = durationEntity?.normalizedValue as? NormalizedValue.Duration
        return if (duration == null) {
            SpecialistResult.Clarification("Use a timer duration from 1 second to 1 day.", setOf("duration"))
        } else if (Capability.TIMER !in request.context.capabilities.available) {
            SpecialistResult.Unsupported(
                "I understood a timer request. Timer creation is not available yet. No action was taken."
            )
        } else {
            val label = request.entities.firstOrNull { it.type == EntityKind.TITLE }?.rawValue ?: "Timer"
            val identity = ActionIdentity(UUID.randomUUID(), request.request.id, UUID.randomUUID())
            val reason = if (request.prediction.isUnderstoodByLm) {
                "Start a timer for ${duration.seconds} seconds. Understood by language model (${(request.prediction.confidence * 100).toInt()}%)."
            } else {
                "Start a timer for ${duration.seconds} seconds."
            }
            SpecialistResult.Suggestion(
                CreateTimerAction(identity, duration.seconds, label),
                reason
            )
        }
    }

    private fun alarm(request: ParsedRequest): SpecialistResult {
        val timeEntity = request.entities.firstOrNull { it.type == EntityKind.TIME }
        val parsed = timeEntity?.normalizedValue as? NormalizedValue.Time
        val now = maxOf(request.context.now, request.request.timestamp)
        val time = parsed?.value?.let {
            if (parsed.nextOccurrence) AlarmResolution.occurrence(now, null, it.local.toLocalTime(), it.zone, now)
            else it.takeIf { trigger -> trigger.instant > now }
        }
        return if (time == null) {
            SpecialistResult.Clarification("What future time should I use for the alarm? Include AM or PM.", setOf("alarm_time"))
        } else if (Capability.CLOCK_ALARM !in request.context.capabilities.available) {
            SpecialistResult.Unsupported(
                "I understood an alarm request. Alarm creation is not available yet. No action was taken."
            )
        } else {
            val label = request.entities.firstOrNull { it.type == EntityKind.TITLE }?.rawValue ?: "Alarm"
            val identity = ActionIdentity(UUID.randomUUID(), request.request.id, UUID.randomUUID())
            val reason = if (request.prediction.isUnderstoodByLm) {
                "Set alarm for ${time.local.toLocalTime()}. Understood by language model (${(request.prediction.confidence * 100).toInt()}%)."
            } else {
                "Set alarm for ${time.local.toLocalTime()}."
            }
            SpecialistResult.Suggestion(
                CreateAlarmAction(identity, time, label),
                reason
            )
        }
    }

    private fun reminder(request: ParsedRequest): SpecialistResult {
        val timeEntity = request.entities.firstOrNull { it.type == EntityKind.TIME }
        val time = timeEntity?.normalizedValue as? NormalizedValue.Time
        val title = request.entities.firstOrNull { it.type == EntityKind.TITLE }
        val dateAvailable = timeEntity == null || ReminderResolution.resolveDate(request.request,
            timeEntity.rawValue, request.context.zoneId) != null
        val missing = buildSet {
            if (time == null) add("date/time")
            if (title == null) add("title")
        }
        return when {
            time == null && title != null && dateAvailable ->
                SpecialistResult.Clarification(ReminderResolution.TIME_QUESTION, setOf("time"))
            missing.isNotEmpty() -> SpecialistResult.Clarification(
                "Specify a future date, time with AM/PM or HH:mm, and what to remember. " +
                    "Ambiguous or invalid local times need clarification.", missing)
            else -> {
                val trigger = requireNotNull(time).value
                SpecialistResult.Unsupported("I understood a reminder for ${trigger.local} (${trigger.zone}). " +
                    "Reminder scheduling is not available yet. Nothing was saved or scheduled.")
            }
        }
    }
}

/** Snapshot uses the request's fixed time and one captured zone for both extraction and resolution. */
fun languageAgentOrchestrator(
    reads: AgentReadPort, zone: () -> ZoneId = { ZoneId.systemDefault() },
): AgentOrchestrator =
    object : AgentOrchestrator {
        override suspend fun process(request: AgentRequest): AgentResult {
            val capturedZone = zone()
            val rules = EnglishRules { capturedZone }
            val contexts = object : ContextBuilder {
                override suspend fun snapshot(request: AgentRequest) = ResolvedContext(request.timestamp,
                    capturedZone, AutonomyLevel.ANSWER_ONLY,
                    CapabilitySnapshot(request.timestamp, setOf(Capability.LOCAL_READ)),
                    screenContext = request.screenContext, conversationId = request.conversationId)
            }
            return LocalAgentOrchestrator(rules, rules, contexts, LanguageSpecialist(reads), ProposalPolicy())
                .process(request)
        }
    }
