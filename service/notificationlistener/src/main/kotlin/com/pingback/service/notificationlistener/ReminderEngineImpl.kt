package com.pingback.service.notificationlistener

import com.pingback.core.model.ActiveReminder
import com.pingback.core.model.ActiveReminderStatus
import com.pingback.core.model.AppShellPreferencesRepository
import com.pingback.core.model.FilterDecision
import com.pingback.core.model.HistoryEntry
import com.pingback.core.model.HistoryEventType
import com.pingback.core.model.MonitoringRepository
import com.pingback.core.model.NotificationFilter
import com.pingback.core.model.NotificationSignal
import com.pingback.core.model.QuietHoursCalculator
import com.pingback.core.model.ReminderEngine
import com.pingback.core.model.ReminderNotifier
import com.pingback.core.model.ReminderPolicyEvaluator
import com.pingback.core.model.ReminderScheduler
import com.pingback.core.model.ScheduleDecision
import com.pingback.core.model.StopCondition
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Coordinates notification intake, idempotent reminder tracking, quiet hours deferral,
 * snooze/dismiss transitions, pause/resume, and reboot rescheduling.
 *
 * Intentionally stores zero notification titles, message bodies, or phone numbers.
 */
@Singleton
class ReminderEngineImpl @Inject constructor(
    private val repository: MonitoringRepository,
    private val shellPrefs: AppShellPreferencesRepository,
    private val scheduler: ReminderScheduler,
    private val notifier: ReminderNotifier,
) : ReminderEngine {

    private val mutex = Mutex()
    internal var nowProvider: () -> Long = { System.currentTimeMillis() }
    internal var zoneProvider: () -> ZoneId = { ZoneId.systemDefault() }

    override suspend fun onNotificationPosted(signal: NotificationSignal) = mutex.withLock {
        onNotificationPostedLocked(signal)
    }

    private suspend fun onNotificationPostedLocked(signal: NotificationSignal) {
        if (!NotificationFilter.shouldDiscover(signal)) return

        val now = nowProvider()
        repository.upsertDiscoveredApp(
            packageName = signal.packageName,
            appLabel = signal.appLabel,
            category = signal.category,
            detectedAtMs = signal.postedAtMs.coerceAtMost(now),
        )

        val trackedApp = repository.getTrackedApp(signal.packageName) ?: return
        val prefs = repository.getUserPreferencesSnapshot()
        val effectiveRule = prefs.toEffectiveRule(trackedApp.rule, signal.packageName)
        val isPro = shellPrefs.cachedProVerified.first()

        val decision = NotificationFilter.evaluate(
            signal = signal,
            trackedApp = trackedApp,
            effectiveRule = effectiveRule,
            isProUnlocked = isPro,
        )
        if (decision != FilterDecision.Accept) return

        val existing = repository.getActiveReminder(signal.keyHash)
        if (existing != null) {
            // Idempotent notification update: preserve reminder count and schedule.
            val updated = existing.copy(
                appLabel = signal.appLabel,
                category = signal.category,
                lastUpdatedAtMs = now,
                maxAttempts = effectiveRule.maxAttempts,
            )
            repository.upsertActiveReminder(updated)
            return
        }

        val quietSchedules = repository.getQuietHoursSnapshot()
        val scheduleDecision = ReminderPolicyEvaluator.computeNextSchedule(
            nowMs = now,
            remindersSentSoFar = 0,
            rule = effectiveRule,
            globalPaused = prefs.globalMonitoringPaused,
            appPaused = trackedApp.isPaused,
            quietSchedules = quietSchedules,
            zoneId = zoneProvider(),
        )

        val (nextTrigger, status) = when (scheduleDecision) {
            is ScheduleDecision.ScheduleAt -> scheduleDecision.triggerAtMs to scheduleDecision.status
            ScheduleDecision.HoldPaused -> null to ActiveReminderStatus.PAUSED
            ScheduleDecision.StopMaxAttempts -> null to ActiveReminderStatus.MAX_REACHED
        }

        val reminder = ActiveReminder(
            id = signal.keyHash,
            sourceKeyHash = signal.keyHash,
            packageName = signal.packageName,
            appLabel = signal.appLabel,
            category = signal.category,
            receivedAtMs = signal.postedAtMs.coerceAtMost(now),
            lastUpdatedAtMs = now,
            nextReminderAtMs = nextTrigger,
            snoozedUntilMs = null,
            remindersSent = 0,
            maxAttempts = effectiveRule.maxAttempts,
            status = status,
        )
        repository.upsertActiveReminder(reminder)
        if (nextTrigger != null) {
            scheduler.scheduleReminder(reminder.id, nextTrigger)
        }
    }

    override suspend fun onNotificationRemoved(keyHash: String) = mutex.withLock {
        onNotificationRemovedLocked(keyHash)
    }

    private suspend fun onNotificationRemovedLocked(keyHash: String) {
        val existing = repository.getActiveReminder(keyHash) ?: return
        val prefs = repository.getUserPreferencesSnapshot()
        val trackedApp = repository.getTrackedApp(existing.packageName)
        val rule = prefs.toEffectiveRule(trackedApp?.rule, existing.packageName)

        if (rule.stopCondition == StopCondition.MANUAL_ONLY) {
            return
        }

        scheduler.cancelReminder(existing.id)
        notifier.cancelReminderNotification(existing.id)
        repository.deleteActiveReminder(existing.id)
        repository.appendHistory(
            HistoryEntry(
                reminderId = existing.id,
                packageName = existing.packageName,
                appLabel = existing.appLabel,
                category = existing.category,
                eventType = HistoryEventType.CLEARED,
                remindersSent = existing.remindersSent,
                receivedAtMs = existing.receivedAtMs,
                eventAtMs = nowProvider(),
            ),
        )
    }

    override suspend fun syncActiveNotifications(signals: List<NotificationSignal>) = mutex.withLock {
        val validSignals = signals.filter { NotificationFilter.shouldDiscover(it) }
        val activeHashes = validSignals.map { it.keyHash }.toSet()

        // Remove stale reminders whose source notifications were dismissed while disconnected.
        val existingReminders = repository.getActiveRemindersSnapshot()
        for (reminder in existingReminders) {
            if (reminder.sourceKeyHash !in activeHashes) {
                onNotificationRemovedLocked(reminder.sourceKeyHash)
            }
        }

        // Reconcile currently active notifications idempotently.
        for (signal in validSignals) {
            onNotificationPostedLocked(signal)
        }
        rescheduleAllActiveLocked()
    }

    override suspend fun onAlarmFired(reminderId: String) = mutex.withLock {
        onAlarmFiredLocked(reminderId)
    }

    override suspend fun checkOverdueReminders() = mutex.withLock {
        val now = nowProvider()
        val activeList = repository.getActiveRemindersSnapshot()
        for (reminder in activeList) {
            val dueAt = reminder.nextReminderAtMs ?: continue
            if (dueAt <= now &&
                reminder.status != ActiveReminderStatus.PAUSED &&
                reminder.status != ActiveReminderStatus.MAX_REACHED
            ) {
                onAlarmFiredLocked(reminder.id)
            }
        }
    }

    private suspend fun onAlarmFiredLocked(reminderId: String) {
        val existing = repository.getActiveReminder(reminderId) ?: run {
            scheduler.cancelReminder(reminderId)
            return
        }

        val trackedApp = repository.getTrackedApp(existing.packageName)
        if (trackedApp == null || !trackedApp.isMonitored) {
            scheduler.cancelReminder(existing.id)
            notifier.cancelReminderNotification(existing.id)
            repository.deleteActiveReminder(existing.id)
            return
        }

        val now = nowProvider()
        val prefs = repository.getUserPreferencesSnapshot()
        val rule = prefs.toEffectiveRule(trackedApp.rule, existing.packageName)

        if (prefs.globalMonitoringPaused || trackedApp.isPaused) {
            repository.upsertActiveReminder(
                existing.copy(
                    nextReminderAtMs = null,
                    status = ActiveReminderStatus.PAUSED,
                    lastUpdatedAtMs = now,
                ),
            )
            return
        }

        val quietSchedules = repository.getQuietHoursSnapshot()
        val quietEnd = QuietHoursCalculator.activeWindowEnd(
            instant = Instant.ofEpochMilli(now),
            schedules = quietSchedules,
            zoneId = zoneProvider(),
        )
        if (quietEnd != null) {
            val endMs = quietEnd.toEpochMilli()
            repository.upsertActiveReminder(
                existing.copy(
                    nextReminderAtMs = endMs,
                    snoozedUntilMs = null,
                    status = ActiveReminderStatus.DEFERRED_QUIET_HOURS,
                    lastUpdatedAtMs = now,
                ),
            )
            scheduler.scheduleReminder(existing.id, endMs)
            return
        }

        if (rule.maxAttempts > 0 && existing.remindersSent >= rule.maxAttempts) {
            handleMaxReached(existing, rule.stopCondition, now)
            return
        }

        val newCount = existing.remindersSent + 1
        val delivered = existing.copy(
            remindersSent = newCount,
            snoozedUntilMs = null,
            lastUpdatedAtMs = now,
            maxAttempts = rule.maxAttempts,
        )

        val isPro = shellPrefs.cachedProVerified.first()
        val effectiveSound = if (rule.soundProfile.isPro && !isPro) {
            prefs.defaultSoundProfile.takeIf { !it.isPro } ?: com.pingback.core.model.SoundProfile.SOFT_CHIME
        } else {
            rule.soundProfile
        }
        val globalAlarm = shellPrefs.alarmStyleEnabled.first()
        val appAlarmPackages = shellPrefs.alarmStylePackages.first()
        val useAlarmStyle = globalAlarm || existing.packageName in appAlarmPackages

        notifier.postReminder(delivered, rule, effectiveSound, alarmStyle = useAlarmStyle)
        repository.appendHistory(
            HistoryEntry(
                reminderId = delivered.id,
                packageName = delivered.packageName,
                appLabel = delivered.appLabel,
                category = delivered.category,
                eventType = HistoryEventType.REMINDER_SENT,
                remindersSent = newCount,
                receivedAtMs = delivered.receivedAtMs,
                eventAtMs = now,
            ),
        )

        if (ReminderPolicyEvaluator.shouldStopAfterDelivery(newCount, rule)) {
            handleMaxReached(delivered, rule.stopCondition, now)
            return
        }

        val nextDecision = ReminderPolicyEvaluator.computeNextSchedule(
            nowMs = now,
            remindersSentSoFar = newCount,
            rule = rule,
            globalPaused = false,
            appPaused = false,
            quietSchedules = quietSchedules,
            zoneId = zoneProvider(),
        )
        when (nextDecision) {
            is ScheduleDecision.ScheduleAt -> {
                repository.upsertActiveReminder(
                    delivered.copy(
                        nextReminderAtMs = nextDecision.triggerAtMs,
                        status = nextDecision.status,
                    ),
                )
                scheduler.scheduleReminder(delivered.id, nextDecision.triggerAtMs)
            }
            ScheduleDecision.StopMaxAttempts -> handleMaxReached(delivered, rule.stopCondition, now)
            ScheduleDecision.HoldPaused -> {
                repository.upsertActiveReminder(
                    delivered.copy(
                        nextReminderAtMs = null,
                        status = ActiveReminderStatus.PAUSED,
                    ),
                )
            }
        }
    }

    private suspend fun handleMaxReached(
        reminder: ActiveReminder,
        stopCondition: StopCondition,
        nowMs: Long,
    ) {
        scheduler.cancelReminder(reminder.id)
        repository.appendHistory(
            HistoryEntry(
                reminderId = reminder.id,
                packageName = reminder.packageName,
                appLabel = reminder.appLabel,
                category = reminder.category,
                eventType = HistoryEventType.MAX_REACHED,
                remindersSent = reminder.remindersSent,
                receivedAtMs = reminder.receivedAtMs,
                eventAtMs = nowMs,
            ),
        )
        if (stopCondition == StopCondition.AFTER_MAX_ATTEMPTS) {
            repository.deleteActiveReminder(reminder.id)
        } else {
            repository.upsertActiveReminder(
                reminder.copy(
                    nextReminderAtMs = null,
                    snoozedUntilMs = null,
                    status = ActiveReminderStatus.MAX_REACHED,
                    lastUpdatedAtMs = nowMs,
                ),
            )
        }
    }

    override suspend fun snoozeReminder(reminderId: String, durationMinutes: Int?) = mutex.withLock {
        val existing = repository.getActiveReminder(reminderId) ?: return@withLock
        val now = nowProvider()
        val prefs = repository.getUserPreferencesSnapshot()
        val trackedApp = repository.getTrackedApp(existing.packageName)
        val rule = prefs.toEffectiveRule(trackedApp?.rule, existing.packageName)
        val quietSchedules = repository.getQuietHoursSnapshot()

        val minutes = durationMinutes ?: rule.snoozeDurationMinutes
        val targetMs = ReminderPolicyEvaluator.computeSnoozeTarget(
            nowMs = now,
            snoozeMinutes = minutes,
            quietSchedules = quietSchedules,
            zoneId = zoneProvider(),
        )

        notifier.cancelReminderNotification(existing.id)
        scheduler.scheduleReminder(existing.id, targetMs)

        repository.upsertActiveReminder(
            existing.copy(
                nextReminderAtMs = targetMs,
                snoozedUntilMs = targetMs,
                status = ActiveReminderStatus.SNOOZED,
                lastUpdatedAtMs = now,
            ),
        )
        repository.appendHistory(
            HistoryEntry(
                reminderId = existing.id,
                packageName = existing.packageName,
                appLabel = existing.appLabel,
                category = existing.category,
                eventType = HistoryEventType.SNOOZED,
                remindersSent = existing.remindersSent,
                receivedAtMs = existing.receivedAtMs,
                eventAtMs = now,
                snoozedUntilMs = targetMs,
            ),
        )
    }

    override suspend fun dismissReminder(reminderId: String) = mutex.withLock {
        val existing = repository.getActiveReminder(reminderId) ?: return@withLock
        scheduler.cancelReminder(existing.id)
        notifier.cancelReminderNotification(existing.id)
        repository.deleteActiveReminder(existing.id)
        repository.appendHistory(
            HistoryEntry(
                reminderId = existing.id,
                packageName = existing.packageName,
                appLabel = existing.appLabel,
                category = existing.category,
                eventType = HistoryEventType.DISMISSED,
                remindersSent = existing.remindersSent,
                receivedAtMs = existing.receivedAtMs,
                eventAtMs = nowProvider(),
            ),
        )
    }

    override suspend fun setGlobalPaused(paused: Boolean) {
        repository.updateUserPreferences { it.copy(globalMonitoringPaused = paused) }
        rescheduleAllActive()
    }

    override suspend fun setAppPaused(packageName: String, paused: Boolean) {
        repository.setAppPaused(packageName, paused)
        rescheduleAllActive()
    }

    override suspend fun rescheduleAllActive() = mutex.withLock {
        rescheduleAllActiveLocked()
    }

    private suspend fun rescheduleAllActiveLocked() {
        val now = nowProvider()
        val prefs = repository.getUserPreferencesSnapshot()
        val quietSchedules = repository.getQuietHoursSnapshot()
        val activeList = repository.getActiveRemindersSnapshot()

        for (reminder in activeList) {
            val trackedApp = repository.getTrackedApp(reminder.packageName)
            if (trackedApp == null || !trackedApp.isMonitored) {
                scheduler.cancelReminder(reminder.id)
                notifier.cancelReminderNotification(reminder.id)
                repository.deleteActiveReminder(reminder.id)
                continue
            }
            if (prefs.globalMonitoringPaused || trackedApp.isPaused) {
                scheduler.cancelReminder(reminder.id)
                repository.upsertActiveReminder(
                    reminder.copy(
                        nextReminderAtMs = null,
                        status = ActiveReminderStatus.PAUSED,
                        lastUpdatedAtMs = now,
                    ),
                )
                continue
            }
            if (reminder.status == ActiveReminderStatus.MAX_REACHED) {
                scheduler.cancelReminder(reminder.id)
                continue
            }

            val rule = prefs.toEffectiveRule(trackedApp.rule, reminder.packageName)
            val existingDue = reminder.nextReminderAtMs
            if (existingDue != null && existingDue <= now &&
                reminder.status != ActiveReminderStatus.PAUSED &&
                reminder.status != ActiveReminderStatus.MAX_REACHED
            ) {
                // Fire overdue reminders right away instead of pushing them forward a full interval.
                onAlarmFiredLocked(reminder.id)
                continue
            }

            val existingSnooze = reminder.snoozedUntilMs
            if (existingSnooze != null && existingSnooze > now) {
                val quietEnd = QuietHoursCalculator.activeWindowEnd(
                    instant = Instant.ofEpochMilli(existingSnooze),
                    schedules = quietSchedules,
                    zoneId = zoneProvider(),
                )
                val target = quietEnd?.toEpochMilli() ?: existingSnooze
                repository.upsertActiveReminder(
                    reminder.copy(nextReminderAtMs = target, status = ActiveReminderStatus.SNOOZED),
                )
                scheduler.scheduleReminder(reminder.id, target)
                continue
            }

            val nextDecision = ReminderPolicyEvaluator.computeNextSchedule(
                nowMs = now,
                remindersSentSoFar = reminder.remindersSent,
                rule = rule,
                globalPaused = false,
                appPaused = false,
                quietSchedules = quietSchedules,
                zoneId = zoneProvider(),
            )
            when (nextDecision) {
                is ScheduleDecision.ScheduleAt -> {
                    val trigger = if (
                        reminder.nextReminderAtMs != null &&
                        reminder.nextReminderAtMs!! > now &&
                        reminder.status != ActiveReminderStatus.PAUSED &&
                        reminder.status != ActiveReminderStatus.DEFERRED_QUIET_HOURS
                    ) {
                        val quietEnd = QuietHoursCalculator.activeWindowEnd(
                            instant = Instant.ofEpochMilli(reminder.nextReminderAtMs!!),
                            schedules = quietSchedules,
                            zoneId = zoneProvider(),
                        )
                        quietEnd?.toEpochMilli() ?: reminder.nextReminderAtMs!!
                    } else {
                        nextDecision.triggerAtMs
                    }
                    val status = if (
                        QuietHoursCalculator.isInQuietHours(
                            Instant.ofEpochMilli(now),
                            quietSchedules,
                            zoneProvider(),
                        )
                    ) {
                        ActiveReminderStatus.DEFERRED_QUIET_HOURS
                    } else {
                        nextDecision.status
                    }
                    repository.upsertActiveReminder(
                        reminder.copy(
                            nextReminderAtMs = trigger,
                            snoozedUntilMs = null,
                            status = status,
                            lastUpdatedAtMs = now,
                        ),
                    )
                    scheduler.scheduleReminder(reminder.id, trigger)
                }
                ScheduleDecision.StopMaxAttempts -> handleMaxReached(reminder, rule.stopCondition, now)
                ScheduleDecision.HoldPaused -> {
                    scheduler.cancelReminder(reminder.id)
                    repository.upsertActiveReminder(
                        reminder.copy(nextReminderAtMs = null, status = ActiveReminderStatus.PAUSED),
                    )
                }
            }
        }
    }
}
