package dev.metis.agent.domain.agent

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** The time span stays verbatim in the parse. Only a complete future local time is normalized. */
@Suppress("ReturnCount") // Reject incomplete spans before resolving local time.
internal object ScheduleRules {
    private const val DAY = """(?:today|tomorrow|tomorow|kal|aaj|monday|tuesday|wednesday|""" +
        """thursday|friday|saturday|sunday|\d{4}-\d{2}-\d{2})"""
    private const val CLOCK = """\d{1,2}(?::\d{2})?(?: ?(?:am|pm)| baje)?"""
    private const val EVENING = "(?:(?:the |this )?evening|later tonight|tonight|shaam(?: ko)?)"
    private const val WHEN = "(?:$DAY(?: at $CLOCK)?|at $CLOCK|$EVENING)"
    private const val LEAD = "(?:(?:hey|um|uh|okay|ok) )?(?:please )?"
    private const val REMIND = "(?:(?:remind|remnd|reminde|ping) me|set (?:a )?reminder)"
    private const val ABOUT = "(?:to|about|abt)"
    private const val MOVE = "(?:postpone|postpne|move|mvoe|push|delay|shift)"
    private const val DAYS = "(?:one|two|three|four|five|six|seven|[1-9][0-9]?) days?"
    private val numbers = listOf("one", "two", "three", "four", "five", "six", "seven")

    private fun pattern(body: String) = Regex("""\s*$LEAD$body[?!.]?\s*""", RegexOption.IGNORE_CASE)

    private const val INVERTED_CLOCK_GROUP = 3
    private val inverted = pattern("$REMIND (?:on )?($DAY) $ABOUT (.+?) at ($CLOCK)")
    private val leading = pattern("$REMIND (?:on )?($WHEN) $ABOUT (.+?)")
    private val trailing = pattern("(?:$REMIND $ABOUT|don['’]?t let me forget(?: to)?) (.+?) ($WHEN)")
    private val hindi = pattern("(?:mujhe )?($DAY(?: $CLOCK)?|$CLOCK|$EVENING) (.+?)(?: ki| ka)? " +
        "(?:yaad (?:dilana|dilao|dila dena)|reminder lagao)")
    private val moves = listOf(
        pattern("$MOVE (?!task: )(?:the |my )?(.+?)(?: task)? (?:to|until|till) ($WHEN|next week)"),
        pattern("can (?:the |my )?(.+?)(?: task)? wait (?:until|till) ($DAY|next week)"),
        pattern("$MOVE (?:the |my )?(.+?)(?: task)? by ($DAYS)"),
        pattern("(.+?)(?: ko| wala task)? ($DAY|$EVENING)(?: pe| tak)? (?:daal do|postpone karo|shift karo)")
    )
    private val bare = Regex("""(?:1[0-2]|0?[1-9])(?::[0-5]\d)?""")
    private val invalidClock = Regex("""(?:at )?(?:00?|1[3-9]|[2-9]\d)(?::\d\d)? ?[ap]m""",
        RegexOption.IGNORE_CASE)
    private val clockOnly = Regex("(?:at )?$CLOCK", RegexOption.IGNORE_CASE)
    private val day = Regex(DAY, RegexOption.IGNORE_CASE)
    private val evening = Regex(EVENING, RegexOption.IGNORE_CASE)
    private val days = Regex(DAYS, RegexOption.IGNORE_CASE)
    private val vague = Regex("it|that|this|them|something|that one|the thing from before|all", RegexOption.IGNORE_CASE)

    fun parse(request: AgentRequest, zone: ZoneId): LanguageParse? {
        val text = request.text
        inverted.matchEntire(text)?.let { match ->
            val title = requireNotNull(match.groups[2])
            val start = requireNotNull(match.groups[1]).range.first
            val span = start..requireNotNull(match.groups[INVERTED_CLOCK_GROUP]).range.last
            return reminder(request, zone, title, MatchGroup(text.substring(span), span))
        }
        val move = moves.firstNotNullOfOrNull { it.matchEntire(text) }
        val prefix = if (move == null) leading.matchEntire(text) ?: hindi.matchEntire(text) else null
        val match = move ?: prefix ?: trailing.matchEntire(text) ?: return null
        val title = requireNotNull(match.groups[if (prefix == null) 1 else 2])
        val span = requireNotNull(match.groups[if (prefix == null) 2 else 1])
        if (move == null) return reminder(request, zone, title, span)
        if (vague.matches(title.value)) return LanguageParse(AgentIntent.UNKNOWN)
        return LanguageParse(AgentIntent.POSTPONE_TASK,
            listOf(entity(EntityKind.TASK, title), timeEntity(request, zone, span)))
    }

    private fun reminder(request: AgentRequest, zone: ZoneId, title: MatchGroup, span: MatchGroup) =
        if (vague.matches(title.value)) LanguageParse(AgentIntent.UNKNOWN)
        else LanguageParse(AgentIntent.CREATE_REMINDER,
            listOf(timeEntity(request, zone, span), entity(EntityKind.TITLE, title)))

    private fun timeEntity(request: AgentRequest, zone: ZoneId, span: MatchGroup): ExtractedEntity {
        val raw = span.value
        val date = date(request, raw, zone)
        val clock = raw.lowercase().substringAfterLast(" at ").removePrefix("at ")
        val resolved = date?.let { ReminderResolution.resolveOnDate(request, it, clock, zone) }
        return entity(EntityKind.TIME, span, resolved?.let { NormalizedValue.Time(it) })
    }

    fun date(request: AgentRequest, raw: String?, zone: ZoneId): LocalDate? {
        val today = request.timestamp.atZone(zone).toLocalDate()
        if (raw == null || evening.matches(raw) || clockOnly.matches(raw)) return today
        if (days.matches(raw)) {
            val count = raw.substringBefore(' ').lowercase()
            return today.plusDays(count.toLongOrNull() ?: (numbers.indexOf(count) + 1).toLong())
        }
        val token = raw.substringBefore(' ')
        if (!day.matches(token)) return null
        return ReminderResolution.resolveDate(request, if (token.equals("tomorow", true)) "tomorrow" else token, zone)
    }

    fun nextWeek(request: AgentRequest, reply: String, zone: ZoneId): LocalDate? {
        val monday = request.timestamp.atZone(zone).toLocalDate().with(TemporalAdjusters.next(DayOfWeek.MONDAY))
        val weekday = DayOfWeek.values().firstOrNull { it.name.equals(reply.trim(), true) } ?: return null
        return monday.with(weekday)
    }

    fun ambiguous(value: String?): String? {
        val text = value?.trim()?.lowercase() ?: return null
        val clock = text.substringAfterLast(" at ").removePrefix("at ").removeSuffix(" baje")
        val digits = if (text.endsWith(" baje") && day.matches(clock.substringBefore(' '))) {
            clock.substringAfterLast(' ')
        } else clock
        if (!bare.matches(digits) || (digits.indexOf(':') == 2)) return null
        return digits
    }

    fun answer(value: String, pending: String?): String? {
        if (EnglishRules.isNegated(value) || invalidClock.matches(value.trim())) return null
        val period = when (value.trim().lowercase()) {
            "am", "a.m.", "morning", "subah" -> "am"
            "pm", "p.m.", "evening", "shaam", "raat" -> "pm"
            else -> null
        }
        return if (pending != null && period != null) "$pending $period"
        else ReminderResolution.followUpTime(value)
    }

    fun question(hour: String?) = if (hour == null) ReminderResolution.TIME_QUESTION else "AM or PM?"
}
