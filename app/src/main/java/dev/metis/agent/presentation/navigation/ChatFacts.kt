package dev.metis.agent.presentation.navigation

import dev.metis.agent.data.storage.LocalPersonalRepository
import dev.metis.agent.domain.storage.TaskStatus
import kotlinx.coroutines.flow.first

/** One local snapshot per relevant turn. A missing snapshot never means zero. */
class ChatFacts(val name: String?, val blocks: Int, val pending: Int, val streak: Int)

internal suspend fun LocalPersonalRepository.chatFacts(): ChatFacts {
    val profile = foundation.userProfile.observe().first().singleOrNull { it.active }
    val pending = observeTasks().first().count { it.status == TaskStatus.OPEN }
    return chatProgress(profile?.displayName, pending)
}
