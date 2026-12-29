package com.pingback.core.database

import com.pingback.core.model.ActiveReminder
import com.pingback.core.model.ActiveReminderStatus
import com.pingback.core.model.AppRule
import com.pingback.core.model.HistoryEntry
import com.pingback.core.model.HistoryEventType
import com.pingback.core.model.MonitoringRepository
import com.pingback.core.model.NotificationCategory
import com.pingback.core.model.QuietHoursSchedule
import com.pingback.core.model.ReminderPriority
import com.pingback.core.model.SoundProfile
import com.pingback.core.model.StopCondition
import com.pingback.core.model.StorageStats
import com.pingback.core.model.ThemeMode
import com.pingback.core.model.TrackedApp
import com.pingback.core.model.UserPreferences
import java.time.DayOfWeek
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

@Singleton
class RoomMonitoringRepository @Inject constructor(
    private val trackedAppDao: TrackedApplicationDao,
    private val ruleDao: ApplicationRuleDao,
    private val activeReminderDao: ActiveReminderDao,
    private val historyDao: ReminderHistoryDao,
    private val quietHoursDao: QuietHoursScheduleDao,
    private val userPrefsDao: UserPreferencesDao,
) : MonitoringRepository {

    override fun observeTrackedApps(): Flow<List<TrackedApp>> =
        combine(
            trackedAppDao.observeAll(),
            ruleDao.observeAll(),
        ) { apps, rules ->
            val ruleMap = rules.associateBy { it.packageName }
            apps.map { it.toDomain(ruleMap[it.packageName]?.toDomain()) }
        }

    override fun observeTrackedApp(packageName: String): Flow<TrackedApp?> =
        combine(
            trackedAppDao.observeByPackage(packageName),
            ruleDao.observeByPackage(packageName),
        ) { app, rule ->
            app?.toDomain(rule?.toDomain())
        }

    override fun observeActiveReminders(): Flow<List<ActiveReminder>> =
        activeReminderDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeHistory(limit: Int): Flow<List<HistoryEntry>> =
        historyDao.observeRecent(limit).map { list -> list.map { it.toDomain() } }

    override fun observeRecentHistory(limit: Int): Flow<List<HistoryEntry>> =
        historyDao.observeRecent(limit).map { list -> list.map { it.toDomain() } }

    override fun observeQuietHoursSchedules(): Flow<List<QuietHoursSchedule>> =
        quietHoursDao.observeAll().map { list ->
            if (list.isEmpty()) listOf(QuietHoursSchedule()) else list.map { it.toDomain() }
        }

    override fun observeUserPreferences(): Flow<UserPreferences> =
        userPrefsDao.observe().map { it?.toDomain() ?: UserPreferences() }

    override fun observeStorageStats(): Flow<StorageStats> =
        combine(
            trackedAppDao.observeCount(),
            trackedAppDao.observeMonitoredCount(),
            activeReminderDao.observeCount(),
            historyDao.observeCount(),
        ) { tracked, monitored, active, history ->
            StorageStats(
                trackedAppsCount = tracked,
                monitoredAppsCount = monitored,
                activeRemindersCount = active,
                historyCount = history,
            )
        }

    override suspend fun getTrackedApp(packageName: String): TrackedApp? {
        val app = trackedAppDao.getByPackage(packageName) ?: return null
        val rule = ruleDao.getByPackage(packageName)?.toDomain()
        return app.toDomain(rule)
    }

    override suspend fun getTrackedAppsSnapshot(): List<TrackedApp> {
        val apps = trackedAppDao.getAllSnapshot()
        return apps.map { it.toDomain(ruleDao.getByPackage(it.packageName)?.toDomain()) }
    }

    override suspend fun upsertDiscoveredApp(
        packageName: String,
        appLabel: String,
        category: NotificationCategory,
        detectedAtMs: Long,
    ) {
        val inserted = trackedAppDao.insertIgnore(
            TrackedApplicationEntity(
                packageName = packageName,
                appLabel = appLabel,
                category = category.name,
                isMonitored = false,
                isPaused = false,
                firstDetectedAtMs = detectedAtMs,
                lastNotificationAtMs = detectedAtMs,
            ),
        )
        if (inserted == -1L) {
            trackedAppDao.updateMetadata(
                packageName = packageName,
                appLabel = appLabel,
                category = category.name,
                lastNotificationAtMs = detectedAtMs,
            )
        }
    }

    override suspend fun setAppMonitored(packageName: String, monitored: Boolean) {
        trackedAppDao.setMonitored(packageName, monitored)
    }

    override suspend fun setAppPaused(packageName: String, paused: Boolean) {
        trackedAppDao.setPaused(packageName, paused)
    }

    override suspend fun saveAppRule(rule: AppRule) {
        ruleDao.upsert(rule.toEntity())
    }

    override suspend fun getAppRule(packageName: String): AppRule? =
        ruleDao.getByPackage(packageName)?.toDomain()

    override suspend fun getActiveReminder(id: String): ActiveReminder? =
        activeReminderDao.getById(id)?.toDomain()

    override suspend fun getActiveRemindersSnapshot(): List<ActiveReminder> =
        activeReminderDao.getAllSnapshot().map { it.toDomain() }

    override suspend fun upsertActiveReminder(reminder: ActiveReminder) {
        activeReminderDao.upsert(reminder.toEntity())
    }

    override suspend fun deleteActiveReminder(id: String) {
        activeReminderDao.deleteById(id)
    }

    override suspend fun deleteAllActiveReminders() {
        activeReminderDao.deleteAll()
    }

    override suspend fun appendHistory(entry: HistoryEntry) {
        historyDao.insert(entry.toEntity())
    }

    override suspend fun pruneHistoryOlderThan(cutoffEpochMs: Long): Int =
        historyDao.deleteOlderThan(cutoffEpochMs)

    override suspend fun clearHistory() {
        historyDao.deleteAll()
    }

    override suspend fun getAllHistorySnapshot(): List<HistoryEntry> =
        historyDao.getAllSnapshot().map { it.toDomain() }

    override suspend fun getQuietHoursSnapshot(): List<QuietHoursSchedule> {
        val list = quietHoursDao.getAllSnapshot()
        return if (list.isEmpty()) listOf(QuietHoursSchedule()) else list.map { it.toDomain() }
    }

    override suspend fun saveQuietHoursSchedule(schedule: QuietHoursSchedule): Long {
        val entity = schedule.toEntity()
        return quietHoursDao.upsert(entity)
    }

    override suspend fun deleteQuietHoursSchedule(id: Long) {
        quietHoursDao.deleteNonPrimaryById(id)
    }

    override suspend fun getUserPreferencesSnapshot(): UserPreferences =
        userPrefsDao.get()?.toDomain() ?: UserPreferences()

    override suspend fun updateUserPreferences(transform: (UserPreferences) -> UserPreferences) {
        val current = getUserPreferencesSnapshot()
        userPrefsDao.upsert(transform(current).toEntity())
    }

    override suspend fun resetAllData() {
        activeReminderDao.deleteAll()
        historyDao.deleteAll()
        ruleDao.deleteAll()
        trackedAppDao.deleteAll()
        quietHoursDao.deleteAll()
        userPrefsDao.deleteAll()
        quietHoursDao.upsert(QuietHoursSchedule().toEntity())
        userPrefsDao.upsert(UserPreferences().toEntity())
    }
}

private fun TrackedApplicationEntity.toDomain(rule: AppRule?) = TrackedApp(
    packageName = packageName,
    appLabel = appLabel,
    category = runCatching { NotificationCategory.valueOf(category) }.getOrDefault(NotificationCategory.GENERAL),
    isMonitored = isMonitored,
    isPaused = isPaused,
    firstDetectedAtMs = firstDetectedAtMs,
    lastNotificationAtMs = lastNotificationAtMs,
    rule = rule,
)

private fun ApplicationRuleEntity.toDomain() = AppRule(
    packageName = packageName,
    repeatIntervalMinutes = repeatIntervalMinutes,
    maxAttempts = maxAttempts,
    soundProfile = SoundProfile.fromId(soundProfileId),
    vibrationEnabled = vibrationEnabled,
    priority = runCatching { ReminderPriority.valueOf(priority) }.getOrDefault(ReminderPriority.NORMAL),
    stopCondition = runCatching { StopCondition.valueOf(stopCondition) }.getOrDefault(StopCondition.WHEN_CLEARED),
    snoozeDurationMinutes = snoozeDurationMinutes,
    allowedCategories = allowedCategoriesCsv
        .split(',')
        .mapNotNull { token -> runCatching { NotificationCategory.valueOf(token) }.getOrNull() }
        .toSet()
        .ifEmpty { NotificationCategory.entries.toSet() },
    useCustomRule = useCustomRule,
    updatedAtMs = updatedAtMs,
)

private fun AppRule.toEntity() = ApplicationRuleEntity(
    packageName = packageName,
    repeatIntervalMinutes = repeatIntervalMinutes,
    maxAttempts = maxAttempts,
    soundProfileId = soundProfile.id,
    vibrationEnabled = vibrationEnabled,
    priority = priority.name,
    stopCondition = stopCondition.name,
    snoozeDurationMinutes = snoozeDurationMinutes,
    allowedCategoriesCsv = allowedCategories.joinToString(",") { it.name },
    useCustomRule = useCustomRule,
    updatedAtMs = updatedAtMs,
)

private fun ActiveReminderEntity.toDomain() = ActiveReminder(
    id = id,
    sourceKeyHash = sourceKeyHash,
    packageName = packageName,
    appLabel = appLabel,
    category = runCatching { NotificationCategory.valueOf(category) }.getOrDefault(NotificationCategory.GENERAL),
    receivedAtMs = receivedAtMs,
    lastUpdatedAtMs = lastUpdatedAtMs,
    nextReminderAtMs = nextReminderAtMs,
    snoozedUntilMs = snoozedUntilMs,
    remindersSent = remindersSent,
    maxAttempts = maxAttempts,
    status = runCatching { ActiveReminderStatus.valueOf(status) }.getOrDefault(ActiveReminderStatus.SCHEDULED),
)

private fun ActiveReminder.toEntity() = ActiveReminderEntity(
    id = id,
    sourceKeyHash = sourceKeyHash,
    packageName = packageName,
    appLabel = appLabel,
    category = category.name,
    receivedAtMs = receivedAtMs,
    lastUpdatedAtMs = lastUpdatedAtMs,
    nextReminderAtMs = nextReminderAtMs,
    snoozedUntilMs = snoozedUntilMs,
    remindersSent = remindersSent,
    maxAttempts = maxAttempts,
    status = status.name,
)

private fun ReminderHistoryEntity.toDomain() = HistoryEntry(
    id = id,
    reminderId = reminderId,
    packageName = packageName,
    appLabel = appLabel,
    category = runCatching { NotificationCategory.valueOf(category) }.getOrDefault(NotificationCategory.GENERAL),
    eventType = runCatching { HistoryEventType.valueOf(eventType) }.getOrDefault(HistoryEventType.CLEARED),
    remindersSent = remindersSent,
    receivedAtMs = receivedAtMs,
    eventAtMs = eventAtMs,
    snoozedUntilMs = snoozedUntilMs,
)

private fun HistoryEntry.toEntity() = ReminderHistoryEntity(
    id = id,
    reminderId = reminderId,
    packageName = packageName,
    appLabel = appLabel,
    category = category.name,
    eventType = eventType.name,
    remindersSent = remindersSent,
    receivedAtMs = receivedAtMs,
    eventAtMs = eventAtMs,
    snoozedUntilMs = snoozedUntilMs,
)

private fun QuietHoursScheduleEntity.toDomain() = QuietHoursSchedule(
    id = id,
    name = name,
    enabled = enabled,
    activeDays = activeDaysCsv
        .split(',')
        .mapNotNull { token -> runCatching { DayOfWeek.valueOf(token) }.getOrNull() }
        .toSet(),
    startMinuteOfDay = startMinuteOfDay,
    endMinuteOfDay = endMinuteOfDay,
    isPrimary = isPrimary,
)

private fun QuietHoursSchedule.toEntity() = QuietHoursScheduleEntity(
    id = if (isPrimary) 1L else id,
    name = name,
    enabled = enabled,
    activeDaysCsv = activeDays.joinToString(",") { it.name },
    startMinuteOfDay = startMinuteOfDay,
    endMinuteOfDay = endMinuteOfDay,
    isPrimary = isPrimary,
)

private fun UserPreferencesEntity.toDomain() = UserPreferences(
    globalMonitoringPaused = globalMonitoringPaused,
    themeMode = runCatching { ThemeMode.valueOf(themeMode) }.getOrDefault(ThemeMode.SYSTEM),
    historyRetentionDays = historyRetentionDays,
    defaultRepeatIntervalMinutes = defaultRepeatIntervalMinutes,
    defaultMaxAttempts = defaultMaxAttempts,
    defaultSnoozeDurationMinutes = defaultSnoozeDurationMinutes,
    defaultSoundProfile = SoundProfile.fromId(defaultSoundProfileId),
    defaultVibrationEnabled = defaultVibrationEnabled,
    defaultPriority = runCatching { ReminderPriority.valueOf(defaultPriority) }.getOrDefault(ReminderPriority.NORMAL),
    defaultStopCondition = runCatching { StopCondition.valueOf(defaultStopCondition) }.getOrDefault(StopCondition.WHEN_CLEARED),
    floatingIconEnabled = floatingIconEnabled,
)

private fun UserPreferences.toEntity() = UserPreferencesEntity(
    id = 1,
    globalMonitoringPaused = globalMonitoringPaused,
    themeMode = themeMode.name,
    historyRetentionDays = historyRetentionDays,
    defaultRepeatIntervalMinutes = defaultRepeatIntervalMinutes,
    defaultMaxAttempts = defaultMaxAttempts,
    defaultSnoozeDurationMinutes = defaultSnoozeDurationMinutes,
    defaultSoundProfileId = defaultSoundProfile.id,
    defaultVibrationEnabled = defaultVibrationEnabled,
    defaultPriority = defaultPriority.name,
    defaultStopCondition = defaultStopCondition.name,
    floatingIconEnabled = floatingIconEnabled,
)
