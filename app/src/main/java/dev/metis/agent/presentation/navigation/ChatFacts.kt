package dev.metis.agent.presentation.navigation

import dev.metis.agent.data.storage.LocalPersonalRepository
import dev.metis.agent.domain.storage.TaskStatus
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/** One local snapshot per relevant turn. A missing snapshot never means zero. */
class ChatFacts(val name: String?, val blocks: Int?, val pending: Int, val streak: Int)

internal suspend fun LocalPersonalRepository.chatFacts(clock: Clock = Clock.systemDefaultZone()): ChatFacts {
    val today = LocalDate.now(clock)
    val profile = foundation.userProfile.observe().first().singleOrNull { it.active }
    val pending = observeTasks().first().count { it.status == TaskStatus.OPEN }
    val blocks = database.schedule().dayCount(today.dayOfWeek.value)
    val history = progressHistory(today, clock.zone, progress.tasks().first(), progress.habits().first(),
        progress.checkins().first())
    return ChatFacts(profile?.displayName, blocks, pending, history.current)
}
