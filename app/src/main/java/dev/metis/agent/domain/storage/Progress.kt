package dev.metis.agent.domain.storage

import java.time.LocalDate
import java.time.DayOfWeek

data class DailyProgress(
    val tasks: Int = 0,
    val habits: Int = 0,
    val blocks: Map<String, Boolean> = emptyMap(),
) {
    val done = blocks.values.count { it }
    val skipped = blocks.size - done
    val total = tasks + habits + done
}

data class WeeklyReview(val start: LocalDate, val days: List<DailyProgress>) {
    val active = days.count { it.total > 0 }
    val total = days.sumOf { it.total }
}

class ProgressHistory(val today: LocalDate, private val days: Map<LocalDate, DailyProgress>) {
    operator fun get(date: LocalDate) = days[date] ?: DailyProgress()

    private val active = days.keys.filter { it <= today && get(it).total > 0 }.sorted()
    val current: Int
    val best: Int

    init {
        var longest = 0
        var run = 0
        var last: LocalDate? = null
        for (date in active) {
            run = if (last == date.minusDays(1)) run + 1 else 1
            longest = maxOf(longest, run)
            last = date
        }
        best = longest
        current = if (last == today || last == today.minusDays(1)) run else 0
    }

    fun review(end: LocalDate = today): WeeklyReview {
        val start = end.minusWeeks(1).plusDays(1)
        return WeeklyReview(start, List(DayOfWeek.values().size) { get(start.plusDays(it.toLong())) })
    }
}
