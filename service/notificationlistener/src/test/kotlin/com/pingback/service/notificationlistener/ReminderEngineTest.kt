package com.pingback.service.notificationlistener

import com.pingback.core.model.ActiveReminder
import com.pingback.core.model.ActiveReminderStatus
import com.pingback.core.model.AppRule
import com.pingback.core.model.AppShellPreferencesRepository
import com.pingback.core.model.HistoryEntry
import com.pingback.core.model.HistoryEventType
import com.pingback.core.model.MonitoringRepository
import com.pingback.core.model.NotificationCategory
import com.pingback.core.model.NotificationSignal
import com.pingback.core.model.QuietHoursSchedule
import com.pingback.core.model.ReminderNotifier
import com.pingback.core.model.ReminderScheduler
import com.pingback.core.model.SoundProfile
import com.pingback.core.model.StopCondition
import com.pingback.core.model.StorageStats
import com.pingback.core.model.TrackedApp
import com.pingback.core.model.UserPreferences
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderEngineTest {

    private val utc = ZoneId.of("UTC")
    private var fakeNow = LocalDateTime.of(2026, 12, 29, 10, 0).atZone(utc).toInstant().toEpochMilli()

    private class FakeRepository : MonitoringRepository {
        val apps = MutableStateFlow<Map<String, TrackedApp>>(emptyMap())
        val rules = MutableStateFlow<Map<String, AppRule>>(emptyMap())
        val active = MutableStateFlow<Map<String, ActiveReminder>>(emptyMap())
        val history = MutableStateFlow<List<HistoryEntry>>(emptyList())
        val quiet = MutableStateFlow<List<QuietHoursSchedule>>(listOf(QuietHoursSchedule()))
        val prefs = MutableStateFlow(UserPreferences())

        override fun observeTrackedApps(): Flow<List<TrackedApp>> = apps.map { it.values.toList() }
        override fun observeTrackedApp(packageName: String): Flow<TrackedApp?> = apps.map { it[packageName] }
        override fun observeActiveReminders(): Flow<List<ActiveReminder>> = active.map { it.values.toList() }
        override fun observeHistory(limit: Int): Flow<List<HistoryEntry>> = history.map { it.take(limit) }
        override fun observeRecentHistory(limit: Int): Flow<List<HistoryEntry>> = history.map { it.take(limit) }
        override fun observeQuietHoursSchedules(): Flow<List<QuietHoursSchedule>> = quiet
        override fun observeUserPreferences(): Flow<UserPreferences> = prefs
        override fun observeStorageStats(): Flow<StorageStats> = active.map { StorageStats() }

        override suspend fun getTrackedApp(packageName: String): TrackedApp? =
            apps.value[packageName]?.copy(rule = rules.value[packageName])
        override suspend fun getTrackedAppsSnapshot(): List<TrackedApp> = apps.value.values.toList()
        override suspend fun upsertDiscoveredApp(packageName: String, appLabel: String, category: NotificationCategory, detectedAtMs: Long) {
            val cur = apps.value[packageName]
            apps.value = apps.value + (packageName to (cur?.copy(appLabel = appLabel, lastNotificationAtMs = detectedAtMs)
                ?: TrackedApp(packageName, appLabel, category, false, false, detectedAtMs, detectedAtMs)))
        }
        override suspend fun setAppMonitored(packageName: String, monitored: Boolean) {
            apps.value[packageName]?.let { apps.value = apps.value + (packageName to it.copy(isMonitored = monitored)) }
        }
        override suspend fun setAppPaused(packageName: String, paused: Boolean) {
            apps.value[packageName]?.let { apps.value = apps.value + (packageName to it.copy(isPaused = paused)) }
        }
        override suspend fun saveAppRule(rule: AppRule) { rules.value = rules.value + (rule.packageName to rule) }
        override suspend fun getAppRule(packageName: String): AppRule? = rules.value[packageName]
        override suspend fun getActiveReminder(id: String): ActiveReminder? = active.value[id]
        override suspend fun getActiveRemindersSnapshot(): List<ActiveReminder> = active.value.values.toList()
        override suspend fun upsertActiveReminder(reminder: ActiveReminder) { active.value = active.value + (reminder.id to reminder) }
        override suspend fun deleteActiveReminder(id: String) { active.value = active.value - id }
        override suspend fun deleteAllActiveReminders() { active.value = emptyMap() }
        override suspend fun appendHistory(entry: HistoryEntry) { history.value = listOf(entry) + history.value }
        override suspend fun pruneHistoryOlderThan(cutoffEpochMs: Long): Int = 0
        override suspend fun clearHistory() { history.value = emptyList() }
        override suspend fun getAllHistorySnapshot(): List<HistoryEntry> = history.value
        override suspend fun getQuietHoursSnapshot(): List<QuietHoursSchedule> = quiet.value
        override suspend fun saveQuietHoursSchedule(schedule: QuietHoursSchedule): Long {
            quiet.value = listOf(schedule)
            return schedule.id
        }
        override suspend fun deleteQuietHoursSchedule(id: Long) {}
        override suspend fun getUserPreferencesSnapshot(): UserPreferences = prefs.value
        override suspend fun updateUserPreferences(transform: (UserPreferences) -> UserPreferences) { prefs.value = transform(prefs.value) }
        override suspend fun resetAllData() {}
    }

    private class FakeShellPrefs : AppShellPreferencesRepository {
        override val onboardingCompleted = MutableStateFlow(true)
        override val disclosureAccepted = MutableStateFlow(true)
        override val cachedProVerified = MutableStateFlow(false)
        override val lastOverlayDismissBatchAtMs = MutableStateFlow(0L)
        override val backgroundPatternStyle = MutableStateFlow(com.pingback.core.model.BackgroundPatternStyle.HARMONIC)
        override val patternIntensity = MutableStateFlow(com.pingback.core.model.PatternIntensity.BALANCED)
        override val alarmStyleEnabled = MutableStateFlow(false)
        override val alarmStylePackages = MutableStateFlow<Set<String>>(emptySet())
        override suspend fun setOnboardingCompleted(completed: Boolean) {}
        override suspend fun setDisclosureAccepted(accepted: Boolean) {}
        override suspend fun setCachedProVerified(verified: Boolean) { cachedProVerified.value = verified }
        override suspend fun setLastOverlayDismissBatchAtMs(timestampMs: Long) {}
        override suspend fun setBackgroundPatternStyle(style: com.pingback.core.model.BackgroundPatternStyle) { backgroundPatternStyle.value = style }
        override suspend fun setPatternIntensity(intensity: com.pingback.core.model.PatternIntensity) { patternIntensity.value = intensity }
        override suspend fun setAlarmStyleEnabled(enabled: Boolean) { alarmStyleEnabled.value = enabled }
        override suspend fun setAppAlarmStyle(packageName: String, enabled: Boolean) {
            alarmStylePackages.value = if (enabled) alarmStylePackages.value + packageName else alarmStylePackages.value - packageName
        }
        override suspend fun clearAllShellPrefs() {}
    }

    private class FakeScheduler : ReminderScheduler {
        val scheduled = mutableMapOf<String, Long>()
        val canceled = mutableListOf<String>()
        override fun scheduleReminder(reminderId: String, triggerAtMs: Long) { scheduled[reminderId] = triggerAtMs }
        override fun cancelReminder(reminderId: String) { scheduled.remove(reminderId); canceled += reminderId }
        override fun cancelAll(reminderIds: List<String>) { reminderIds.forEach(::cancelReminder) }
        override fun enqueueRetentionCleanup() {}
    }

    private class FakeNotifier : ReminderNotifier {
        val posted = mutableListOf<String>()
        val postedSounds = mutableListOf<SoundProfile>()
        val postedAlarmFlags = mutableListOf<Boolean>()
        val canceled = mutableListOf<String>()
        override fun ensureChannels() {}
        override fun postReminder(
            reminder: ActiveReminder,
            rule: AppRule,
            soundProfile: SoundProfile,
            alarmStyle: Boolean,
        ) {
            posted += reminder.id
            postedSounds += soundProfile
            postedAlarmFlags += alarmStyle
        }
        override fun cancelReminderNotification(reminderId: String) { canceled += reminderId }
        override fun cancelAllReminderNotifications() {}
    }

    private fun createEngine(
        repo: FakeRepository = FakeRepository(),
        shellPrefs: FakeShellPrefs = FakeShellPrefs(),
        scheduler: FakeScheduler = FakeScheduler(),
        notifier: FakeNotifier = FakeNotifier(),
    ): Triple<ReminderEngineImpl, FakeRepository, Pair<FakeScheduler, FakeNotifier>> {
        val engine = ReminderEngineImpl(repo, shellPrefs, scheduler, notifier).apply {
            nowProvider = { fakeNow }
            zoneProvider = { utc }
        }
        return Triple(engine, repo, scheduler to notifier)
    }

    @Test
    fun unselectedAppIsDiscoveredButNotScheduled() = runTest {
        val (engine, repo, sn) = createEngine()
        val signal = NotificationSignal("hash1", "com.slack", "Slack", NotificationCategory.MESSAGE, fakeNow)

        engine.onNotificationPosted(signal)

        assertNotNull(repo.getTrackedApp("com.slack"))
        assertTrue(repo.getActiveRemindersSnapshot().isEmpty())
        assertTrue(sn.first.scheduled.isEmpty())
    }

    @Test
    fun duplicateUpdatesAreIdempotentAndPreserveCountAndSchedule() = runTest {
        val (engine, repo, sn) = createEngine()
        repo.upsertDiscoveredApp("com.whatsapp", "WhatsApp", NotificationCategory.MESSAGE, fakeNow)
        repo.setAppMonitored("com.whatsapp", true)

        val signal = NotificationSignal("hash-dup", "com.whatsapp", "WhatsApp", NotificationCategory.MESSAGE, fakeNow)
        engine.onNotificationPosted(signal)
        val initialTrigger = sn.first.scheduled["hash-dup"]
        assertNotNull(initialTrigger)

        // Fire first reminder
        fakeNow += 5 * 60_000L
        engine.onAlarmFired("hash-dup")
        assertEquals(1, sn.second.posted.size)

        // App updates same notification key
        fakeNow += 60_000L
        engine.onNotificationPosted(signal)
        val stored = repo.getActiveReminder("hash-dup")
        assertEquals(1, stored?.remindersSent)
        assertEquals(1, sn.second.posted.size)
    }

    @Test
    fun lifecycleFromPostToFireToRemovalStopsReminders() = runTest {
        val (engine, repo, sn) = createEngine()
        repo.upsertDiscoveredApp("com.whatsapp", "WhatsApp", NotificationCategory.MESSAGE, fakeNow)
        repo.setAppMonitored("com.whatsapp", true)
        repo.saveAppRule(AppRule("com.whatsapp", repeatIntervalMinutes = 5, maxAttempts = 2, stopCondition = StopCondition.AFTER_MAX_ATTEMPTS, useCustomRule = true))

        engine.onNotificationPosted(NotificationSignal("k1", "com.whatsapp", "WhatsApp", NotificationCategory.MESSAGE, fakeNow))
        assertNotNull(repo.getActiveReminder("k1"))

        fakeNow += 5 * 60_000L
        engine.onAlarmFired("k1")
        assertEquals(1, repo.getActiveReminder("k1")?.remindersSent)

        fakeNow += 5 * 60_000L
        engine.onAlarmFired("k1")
        // Max attempts (2) reached with AFTER_MAX_ATTEMPTS removes active reminder
        assertNull(repo.getActiveReminder("k1"))
        assertEquals(2, sn.second.posted.size)
        assertTrue(repo.history.value.any { it.eventType == HistoryEventType.MAX_REACHED })
    }

    @Test
    fun snoozeAndDismissCancelAndRecordHistory() = runTest {
        val (engine, repo, sn) = createEngine()
        repo.upsertDiscoveredApp("com.phone", "Phone", NotificationCategory.MISSED_CALL, fakeNow)
        repo.setAppMonitored("com.phone", true)

        engine.onNotificationPosted(NotificationSignal("p1", "com.phone", "Phone", NotificationCategory.MISSED_CALL, fakeNow))
        engine.snoozeReminder("p1", durationMinutes = 15)

        val snoozed = repo.getActiveReminder("p1")
        assertEquals(ActiveReminderStatus.SNOOZED, snoozed?.status)
        assertEquals(fakeNow + 15 * 60_000L, sn.first.scheduled["p1"])
        assertTrue(repo.history.value.any { it.eventType == HistoryEventType.SNOOZED })

        engine.dismissReminder("p1")
        assertNull(repo.getActiveReminder("p1"))
        assertTrue(sn.second.canceled.contains("p1"))
        assertTrue(repo.history.value.any { it.eventType == HistoryEventType.DISMISSED })
    }

    @Test
    fun globalPauseAndResumeReconcilesActiveReminders() = runTest {
        val (engine, repo, sn) = createEngine()
        repo.upsertDiscoveredApp("com.mail", "Gmail", NotificationCategory.EMAIL, fakeNow)
        repo.setAppMonitored("com.mail", true)
        engine.onNotificationPosted(NotificationSignal("m1", "com.mail", "Gmail", NotificationCategory.EMAIL, fakeNow))

        engine.setGlobalPaused(true)
        assertEquals(ActiveReminderStatus.PAUSED, repo.getActiveReminder("m1")?.status)
        assertNull(sn.first.scheduled["m1"])

        engine.setGlobalPaused(false)
        assertEquals(ActiveReminderStatus.SCHEDULED, repo.getActiveReminder("m1")?.status)
        assertNotNull(sn.first.scheduled["m1"])
    }

    @Test
    fun syncActiveNotificationsClearsStaleAndKeepsActive() = runTest {
        val (engine, repo, sn) = createEngine()
        repo.upsertDiscoveredApp("com.whatsapp", "WhatsApp", NotificationCategory.MESSAGE, fakeNow)
        repo.setAppMonitored("com.whatsapp", true)

        engine.onNotificationPosted(NotificationSignal("stale", "com.whatsapp", "WhatsApp", NotificationCategory.MESSAGE, fakeNow))
        engine.onNotificationPosted(NotificationSignal("alive", "com.whatsapp", "WhatsApp", NotificationCategory.MESSAGE, fakeNow))

        engine.syncActiveNotifications(
            listOf(
                NotificationSignal("alive", "com.whatsapp", "WhatsApp", NotificationCategory.MESSAGE, fakeNow),
                NotificationSignal("new-one", "com.whatsapp", "WhatsApp", NotificationCategory.MESSAGE, fakeNow),
            ),
        )

        assertNull(repo.getActiveReminder("stale"))
        assertNotNull(repo.getActiveReminder("alive"))
        assertNotNull(repo.getActiveReminder("new-one"))
        assertTrue(sn.first.canceled.contains("stale"))
        assertTrue(repo.history.value.any { it.reminderId == "stale" && it.eventType == HistoryEventType.CLEARED })
    }

    @Test
    fun manualOnlyStopConditionIgnoresNotificationRemoval() = runTest {
        val (engine, repo, _) = createEngine()
        repo.upsertDiscoveredApp("com.phone", "Phone", NotificationCategory.MISSED_CALL, fakeNow)
        repo.setAppMonitored("com.phone", true)
        repo.saveAppRule(AppRule("com.phone", stopCondition = StopCondition.MANUAL_ONLY, useCustomRule = true))

        engine.onNotificationPosted(NotificationSignal("call1", "com.phone", "Phone", NotificationCategory.MISSED_CALL, fakeNow))
        engine.onNotificationRemoved("call1")
        assertNotNull(repo.getActiveReminder("call1"))

        engine.dismissReminder("call1")
        assertNull(repo.getActiveReminder("call1"))
    }

    @Test
    fun unmonitoringAndAppPauseCancelScheduledAlarms() = runTest {
        val (engine, repo, sn) = createEngine()
        repo.upsertDiscoveredApp("com.chat", "Chat", NotificationCategory.MESSAGE, fakeNow)
        repo.setAppMonitored("com.chat", true)
        engine.onNotificationPosted(NotificationSignal("c1", "com.chat", "Chat", NotificationCategory.MESSAGE, fakeNow))
        assertNotNull(sn.first.scheduled["c1"])

        engine.setAppPaused("com.chat", true)
        assertEquals(ActiveReminderStatus.PAUSED, repo.getActiveReminder("c1")?.status)
        assertNull(sn.first.scheduled["c1"])

        engine.setAppPaused("com.chat", false)
        assertEquals(ActiveReminderStatus.SCHEDULED, repo.getActiveReminder("c1")?.status)
        assertNotNull(sn.first.scheduled["c1"])

        repo.setAppMonitored("com.chat", false)
        engine.rescheduleAllActive()
        assertNull(repo.getActiveReminder("c1"))
        assertTrue(sn.second.canceled.contains("c1"))
    }

    @Test
    fun alarmFiredInsideQuietHoursDefersInsteadOfPosting() = runTest {
        val (engine, repo, sn) = createEngine()
        repo.upsertDiscoveredApp("com.whatsapp", "WhatsApp", NotificationCategory.MESSAGE, fakeNow)
        repo.setAppMonitored("com.whatsapp", true)
        repo.saveQuietHoursSchedule(
            QuietHoursSchedule(
                enabled = true,
                activeDays = java.time.DayOfWeek.entries.toSet(),
                startMinuteOfDay = 22 * 60,
                endMinuteOfDay = 7 * 60,
            ),
        )
        engine.onNotificationPosted(NotificationSignal("q1", "com.whatsapp", "WhatsApp", NotificationCategory.MESSAGE, fakeNow))

        // Advance time into quiet hours (23:00 UTC)
        fakeNow = LocalDateTime.of(2026, 12, 29, 23, 0).atZone(utc).toInstant().toEpochMilli()
        engine.onAlarmFired("q1")

        assertTrue(sn.second.posted.isEmpty())
        val deferred = repo.getActiveReminder("q1")
        assertEquals(ActiveReminderStatus.DEFERRED_QUIET_HOURS, deferred?.status)
        assertEquals(
            LocalDateTime.of(2026, 12, 30, 7, 0).atZone(utc).toInstant().toEpochMilli(),
            deferred?.nextReminderAtMs,
        )
    }

    @Test
    fun proSoundDowngradesWhenNotProAndPersistsWhenPro() = runTest {
        val shell = FakeShellPrefs()
        val (engine, repo, sn) = createEngine(shellPrefs = shell)
        repo.upsertDiscoveredApp("com.app", "App", NotificationCategory.GENERAL, fakeNow)
        repo.setAppMonitored("com.app", true)
        repo.saveAppRule(AppRule("com.app", soundProfile = SoundProfile.CRYSTAL_PULSE, useCustomRule = true))

        engine.onNotificationPosted(NotificationSignal("s1", "com.app", "App", NotificationCategory.GENERAL, fakeNow))
        fakeNow += 5 * 60_000L
        engine.onAlarmFired("s1")
        assertEquals(SoundProfile.SOFT_CHIME, sn.second.postedSounds.last())

        shell.setCachedProVerified(true)
        fakeNow += 5 * 60_000L
        engine.onAlarmFired("s1")
        assertEquals(SoundProfile.CRYSTAL_PULSE, sn.second.postedSounds.last())
    }

    @Test
    fun proCategoryFilterBlocksUnselectedCategory() = runTest {
        val shell = FakeShellPrefs().apply { setCachedProVerified(true) }
        val (engine, repo, _) = createEngine(shellPrefs = shell)
        repo.upsertDiscoveredApp("com.dialer", "Phone", NotificationCategory.MISSED_CALL, fakeNow)
        repo.setAppMonitored("com.dialer", true)
        repo.saveAppRule(
            AppRule(
                "com.dialer",
                allowedCategories = setOf(NotificationCategory.MISSED_CALL),
                useCustomRule = true,
            ),
        )

        engine.onNotificationPosted(NotificationSignal("gen", "com.dialer", "Phone", NotificationCategory.GENERAL, fakeNow))
        assertNull(repo.getActiveReminder("gen"))

        engine.onNotificationPosted(NotificationSignal("mc", "com.dialer", "Phone", NotificationCategory.MISSED_CALL, fakeNow))
        assertNotNull(repo.getActiveReminder("mc"))
    }

    @Test
    fun missingReminderOnAlarmOrRemovalIsSafeNoOp() = runTest {
        val (engine, _, sn) = createEngine()
        engine.onAlarmFired("does-not-exist")
        assertTrue(sn.first.canceled.contains("does-not-exist"))
        engine.onNotificationRemoved("unknown-hash")
        assertTrue(sn.second.posted.isEmpty())
    }

    @Test
    fun rescheduleAllActiveDefersExistingFutureSnoozeOutOfQuietHours() = runTest {
        val (engine, repo, sn) = createEngine()
        repo.upsertDiscoveredApp("com.whatsapp", "WhatsApp", NotificationCategory.MESSAGE, fakeNow)
        repo.setAppMonitored("com.whatsapp", true)
        engine.onNotificationPosted(NotificationSignal("snz", "com.whatsapp", "WhatsApp", NotificationCategory.MESSAGE, fakeNow))

        // Snooze to 22:30 UTC
        fakeNow = LocalDateTime.of(2026, 12, 29, 22, 0).atZone(utc).toInstant().toEpochMilli()
        engine.snoozeReminder("snz", durationMinutes = 30)
        assertEquals(fakeNow + 30 * 60_000L, repo.getActiveReminder("snz")?.snoozedUntilMs)

        // Enable quiet hours 22:00 - 07:00
        repo.saveQuietHoursSchedule(
            QuietHoursSchedule(
                enabled = true,
                activeDays = java.time.DayOfWeek.entries.toSet(),
                startMinuteOfDay = 22 * 60,
                endMinuteOfDay = 7 * 60,
            ),
        )
        engine.rescheduleAllActive()

        val expectedEnd = LocalDateTime.of(2026, 12, 30, 7, 0).atZone(utc).toInstant().toEpochMilli()
        assertEquals(ActiveReminderStatus.SNOOZED, repo.getActiveReminder("snz")?.status)
        assertEquals(expectedEnd, sn.first.scheduled["snz"])
    }

    @Test
    fun checkOverdueReminders_firesDelayedReminderImmediatelyAndRespectsAlarmStyle() = runTest {
        val shell = FakeShellPrefs()
        val (engine, repo, sn) = createEngine(shellPrefs = shell)
        repo.upsertDiscoveredApp("com.phone", "Phone", NotificationCategory.MISSED_CALL, fakeNow)
        repo.setAppMonitored("com.phone", true)
        shell.setAppAlarmStyle("com.phone", true)

        engine.onNotificationPosted(NotificationSignal("ov1", "com.phone", "Phone", NotificationCategory.MISSED_CALL, fakeNow))
        assertTrue(sn.second.posted.isEmpty())

        // Simulate phone waking up after Doze delayed alarm past due time (12 minutes later)
        fakeNow += 12 * 60_000L
        engine.checkOverdueReminders()

        assertEquals(listOf("ov1"), sn.second.posted)
        assertEquals(listOf(true), sn.second.postedAlarmFlags)
        assertEquals(1, repo.getActiveReminder("ov1")?.remindersSent)
    }
}
