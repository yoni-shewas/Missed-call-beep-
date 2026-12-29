package com.pingback.core.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.pingback.core.model.HistoryRetentionCalculator
import com.pingback.core.model.MonitoringRepository
import com.pingback.core.model.ReminderEngine
import com.pingback.core.model.ReminderScheduler
import dagger.Binds
import dagger.Module
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object SchedulerConstants {
    const val ACTION_REMINDER_ALARM = "com.pingback.action.REMINDER_ALARM"
    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    const val RETENTION_WORK_NAME = "pingback_history_retention_cleanup"
}

/**
 * Schedules strictly inexact one-shot alarms via AlarmManager.
 * Does NOT request SCHEDULE_EXACT_ALARM or USE_EXACT_ALARM.
 */
@Singleton
class AlarmManagerReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : ReminderScheduler {

    private val alarmManager: AlarmManager?
        get() = context.getSystemService(AlarmManager::class.java)

    override fun scheduleReminder(reminderId: String, triggerAtMs: Long) {
        val am = alarmManager ?: return
        val safeTrigger = triggerAtMs.coerceAtLeast(System.currentTimeMillis() + 5_000L)
        val pending = buildPendingIntent(reminderId, create = true) ?: return
        am.cancel(pending)
        runCatching {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pending)
        }.onFailure {
            runCatching {
                am.set(AlarmManager.RTC_WAKEUP, safeTrigger, pending)
            }
        }
    }

    override fun cancelReminder(reminderId: String) {
        val pending = buildPendingIntent(reminderId, create = false) ?: return
        alarmManager?.cancel(pending)
        pending.cancel()
    }

    override fun cancelAll(reminderIds: List<String>) {
        reminderIds.forEach { cancelReminder(it) }
    }

    override fun enqueueRetentionCleanup() {
        val request = PeriodicWorkRequestBuilder<RetentionCleanupWorker>(
            repeatInterval = 24,
            repeatIntervalTimeUnit = TimeUnit.HOURS,
        ).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            SchedulerConstants.RETENTION_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    private fun buildPendingIntent(reminderId: String, create: Boolean): PendingIntent? {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = SchedulerConstants.ACTION_REMINDER_ALARM
            data = Uri.parse("pingback://alarm/${Uri.encode(reminderId)}")
            putExtra(SchedulerConstants.EXTRA_REMINDER_ID, reminderId)
        }
        val flags = if (create) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        }
        val requestCode = (reminderId.hashCode() and 0x7FFFFFFF).coerceAtLeast(1)
        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }
}

@AndroidEntryPoint
class ReminderAlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var reminderEngine: ReminderEngine

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != SchedulerConstants.ACTION_REMINDER_ALARM) return
        val reminderId = intent.getStringExtra(SchedulerConstants.EXTRA_REMINDER_ID) ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                reminderEngine.onAlarmFired(reminderId)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

@AndroidEntryPoint
class BootCompletedReceiver : BroadcastReceiver() {
    @Inject lateinit var reminderEngine: ReminderEngine
    @Inject lateinit var reminderScheduler: ReminderScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                reminderScheduler.enqueueRetentionCleanup()
                reminderEngine.rescheduleAllActive()
            } finally {
                pendingResult.finish()
            }
        }
    }
}

@HiltWorker
class RetentionCleanupWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val repository: MonitoringRepository,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = repository.getUserPreferencesSnapshot()
        val cutoff = HistoryRetentionCalculator.cutoffEpochMs(
            nowMs = System.currentTimeMillis(),
            retentionDays = prefs.historyRetentionDays,
        )
        if (cutoff != null) {
            repository.pruneHistoryOlderThan(cutoff)
        }
        return Result.success()
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class SchedulerModule {
    @Binds
    @Singleton
    abstract fun bindReminderScheduler(impl: AlarmManagerReminderScheduler): ReminderScheduler
}
