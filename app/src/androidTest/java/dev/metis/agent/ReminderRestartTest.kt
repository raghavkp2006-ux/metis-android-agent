package dev.metis.agent

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkManager
import dev.metis.agent.data.storage.LocalAgentReads
import dev.metis.agent.domain.agent.AgentRequest
import dev.metis.agent.domain.agent.ConfirmedReminderAgent
import dev.metis.agent.domain.agent.ConfirmedTaskAgent
import dev.metis.agent.domain.agent.InputSource
import dev.metis.agent.domain.agent.ReminderWorkState
import dev.metis.agent.platform.AndroidReminderPlatform
import dev.metis.agent.platform.ReminderRuntime
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.Assume.assumeTrue
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/** Host also invokes these methods separately with process stop + emulator reboot between them. */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
@RunWith(AndroidJUnit4::class)
class ReminderRestartTest {
    private val stage get() = InstrumentationRegistry.getArguments().getString("rebootStage")

    @Test fun stage1RegisterForHostRestart(): Unit = runBlocking {
        assumeTrue(stage == "1")
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        requireTestNotifications()
        val repository = PersonalStorage.repository(context)
        val agent = ConfirmedReminderAgent(ConfirmedTaskAgent(LocalAgentReads(repository), repository.taskActions),
            ReminderRuntime.store(context))
        val result = agent.process(AgentRequest(UUID.randomUUID(), "remind me tomorrow at 23:00 to Synthetic restart probe",
            InputSource.TEXT, Instant.now()))
        val receipt = agent.accept(result.proposals.single()).completedActions.single()
        val id = receipt.affectedEntities.single().id.toString()
        val platform = AndroidReminderPlatform(context)
        val store = ReminderRuntime.store(context)
        val other = agent.process(AgentRequest(UUID.randomUUID(), "remind me tomorrow at 22:00 to Synthetic undo",
            InputSource.TEXT, Instant.now()))
        val undone = agent.accept(other.proposals.single()).completedActions.single()
        assertEquals(dev.metis.agent.domain.agent.UndoResult.UNDONE, store.undo(undone))
        // Simulate a lost registration. Only the boot receiver should put it back.
        platform.cancel(UUID.fromString(id))
        WorkManager.getInstance(context).pruneWork().result.get()
        assertTrue(platform.registration(UUID.fromString(id)) == null)
        val prefs = context.getSharedPreferences("restart-probe", android.content.Context.MODE_PRIVATE)
        assertTrue(prefs.edit().putString("undone", undone.identity.id.toString())
            .putString("reminder", id).putString("action", receipt.identity.id.toString()).commit())
    }

    @Test fun stage2VerifyAndCleanAfterHostRestart(): Unit = runBlocking {
        assumeTrue(stage == "2")
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = context.getSharedPreferences("restart-probe", android.content.Context.MODE_PRIVATE)
        val id = UUID.fromString(requireNotNull(prefs.getString("reminder", null)))
        val action = UUID.fromString(requireNotNull(prefs.getString("action", null)))
        val repository = PersonalStorage.repository(context)
        val store = ReminderRuntime.store(context)
        try {
            assertEquals(ReminderWorkState.QUEUED, AndroidReminderPlatform(context).registration(id)?.state)
            val undone = UUID.fromString(prefs.getString("undone", null))
            val cancelled = store.history().first().single { it.actionId == undone }
            assertEquals("CANCELLED", cancelled.status)
            val platform = AndroidReminderPlatform(context)
            assertTrue(platform.registration(cancelled.reminderId) == null)
            assertTrue(!platform.posted(cancelled.reminderId))
            store.reconcile()
            val entry = store.history().first().single { it.actionId == action }
            assertEquals("SCHEDULED", entry.status)
            assertTrue(entry.receipt != null)
            assertTrue(!AndroidReminderPlatform(context).posted(id))
        } finally {
            store.cancel(action)
            repository.foundation.reminder.observe().first().filter { it.title == "Synthetic undo" }.forEach {
                repository.foundation.reminder.delete(it.metadata.id, it.metadata.revision)
            }
            repository.foundation.reminder.observe().first().single { it.metadata.id == id.toString() }.let {
                repository.foundation.reminder.delete(it.metadata.id, it.metadata.revision)
            }
            repository.foundation.actionRun.observe().first().filter {
                it.metadata.id == action.toString() || it.payload.contains(action.toString())
            }.forEach { repository.foundation.actionRun.delete(it.metadata.id, it.metadata.revision) }
            assertTrue(prefs.edit().clear().commit())
        }
    }
}
