package dev.metis.agent.domain.agent

import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** Bind a short reply to the exact task revision selected before asking for the time. */
internal data class PostponeQuestion(
    val selection: CompletionSelection.Selected,
    val date: LocalDate?,
    val hour: String?,
    val zone: ZoneId,
) {
    private val prompt get() = if (date == null) "Which date?" else ScheduleRules.question(hour)

    private fun ask(request: AgentRequest, state: PendingClarificationState) =
        AgentResult(request.id, AgentResultStatus.FOLLOW_UP, prompt,
            followUp = FollowUpQuestion(state.questionId, request.id, prompt, setOf("postpone")))

    @Suppress("ComplexCondition")
    private fun valid(request: AgentRequest, active: PendingClarificationState, currentZone: ZoneId) =
        currentZone == zone &&
        active.sessionId == request.conversationId && request.id != active.originalRequestId &&
            request.id != active.lastAnswerId && request.timestamp >= active.createdAt &&
            !active.isExpired(request.timestamp) && !EnglishRules.isNegated(request.text)

    @Suppress("ReturnCount")
    suspend fun answer(request: AgentRequest, active: PendingClarificationState, registry: ClarificationRegistry,
        currentZone: ZoneId, resume: suspend (AgentRequest) -> AgentResult): AgentResult {
        val denied = AgentResult(request.id, AgentResultStatus.DENIED, "Submit a fresh postponement request.")
        if (!valid(request, active, currentZone)) {
            registry.consume(active)
            return denied
        }
        val bare = ScheduleRules.ambiguous(request.text)
        val updated = when {
            date == null -> ScheduleRules.nextWeek(request.copy(timestamp = active.createdAt), request.text, zone)
                ?.let { copy(date = it) }
            bare != null && hour == null -> copy(hour = bare)
            else -> null
        }
        if (updated != null) {
            val next = active.decrementTurn(answerId = request.id).copy(payload = updated, prompt = updated.prompt)
            return if (registry.replace(active, next)) updated.ask(request, next) else denied
        }
        if (!registry.consume(active) || date == null || bare != null) return denied
        val time = ScheduleRules.answer(request.text, hour) ?: return denied
        val due = ReminderResolution.resolveOnDate(request, date, time, zone) ?: return denied
        val text = "postpone task: ${selection.title} until $date at ${due.local.toLocalTime()}"
        return resume(request.copy(text = text))
    }

    companion object {
        private const val LIFETIME = 120L
        private const val MAX_TURNS = 3

        fun begin(request: AgentRequest, raw: String, selected: CompletionSelection.Selected, zone: ZoneId,
            registry: ClarificationRegistry): AgentResult? {
            val date = ScheduleRules.date(request, raw, zone)
            if (date == null && !raw.equals("next week", true)) return null
            val question = PostponeQuestion(selected, date, ScheduleRules.ambiguous(raw), zone)
            val state = PendingClarificationState(ClarificationDomain.TASK, "postpone",
                createdAt = request.timestamp, expiresAt = request.timestamp.plusSeconds(LIFETIME),
                turnsRemaining = MAX_TURNS, originalRequestId = request.id, sessionId = request.conversationId,
                prompt = question.prompt, payload = question)
            registry.requestSlot(state)
            return question.ask(request, state)
        }
    }
}
