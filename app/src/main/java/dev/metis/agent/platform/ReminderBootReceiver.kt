package dev.metis.agent.platform

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.metis.agent.AppIsolation
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/** BOOT_COMPLETED is delivered after credential storage is available. Never open an activity here. */
class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != RECHECK) return
        val operation = WorkManager.getInstance(context).enqueueUniqueWork(
            AppIsolation.name("metis-boot-recovery"),
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<ReminderRecoveryWorker>().build(),
        )
        // Keep the process alive until the enqueue transaction completes, not for the whole scan.
        val pending = goAsync()
        operation.result.addListener({ pending.finish() }, { it.run() })
    }
}

private const val RECHECK = "dev.metis.agent.RECHECK_ACCEPTED_REMINDERS"

class ReminderRecoveryWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = try {
        ReminderRuntime.store(applicationContext).restoreAfterBoot()?.let { scheduleCheck(it) }
        Result.success()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
    }

    // A queued job can remain ready without being dispatched. One replaceable inexact alarm
    // rechecks durable state after the earliest trigger. It carries no title or reminder ID.
    private fun scheduleCheck(trigger: Long) {
        val context = applicationContext
        val intent = Intent(context, ReminderBootReceiver::class.java).setAction(RECHECK)
        val pending = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        context.getSystemService(AlarmManager::class.java).setWindow(
            AlarmManager.RTC_WAKEUP, trigger + TimeUnit.MINUTES.toMillis(1),
            TimeUnit.MINUTES.toMillis(RECHECK_WINDOW_MINUTES), pending,
        )
    }

    private companion object {
        const val RECHECK_WINDOW_MINUTES = 10L
        const val MAX_RETRIES = 3
    }
}
