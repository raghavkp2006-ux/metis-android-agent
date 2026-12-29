package dev.metis.agent

import dev.metis.agent.domain.storage.DailyProgress
import dev.metis.agent.domain.storage.ProgressHistory
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressTest {
    private val today = LocalDate.of(2026, 1, 3)
    private val done = DailyProgress(1, 2, mapOf("a" to true, "b" to false))
    private val skip = DailyProgress(blocks = mapOf("a" to false))

    @Test fun skipsAreSeparateAndTodayHasGrace() {
        val history = ProgressHistory(today, mapOf(today to skip, today.minusDays(1) to done,
            today.minusDays(2) to done, today.plusDays(1) to done))
        assertEquals(2, history.current)
        assertEquals(2, history.best)
        assertEquals(1, history[today].skipped)
        assertEquals(8, history.review().total)
        assertEquals(2, history.review().active)
    }

    @Test fun rollingWeekExcludesPreviousWeekAndGapsBreakStreaks() {
        val history = ProgressHistory(today, mapOf(today.minusDays(6) to done,
            today.minusDays(7) to done, today.minusDays(8) to done, today to done))
        assertEquals(3, history.best)
        assertEquals(1, history.current)
        assertEquals(8, history.review().total)
        assertEquals(8, history.review(today.minusWeeks(1)).total)
        assertEquals(0, ProgressHistory(today, mapOf(today.minusDays(2) to done)).current)
        assertEquals(0, ProgressHistory(today, emptyMap()).best)
    }
}
