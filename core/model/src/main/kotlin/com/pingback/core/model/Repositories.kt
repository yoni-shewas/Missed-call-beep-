package com.pingback.core.model

import kotlinx.coroutines.flow.Flow

interface MonitoringRepository {
    fun observeTrackedApps(): Flow<List<TrackedApp>>
    fun observeTrackedApp(packageName: String): Flow<TrackedApp?>
    fun observeActiveReminders(): Flow<List<ActiveReminder>>
    fun observeHistory(limit: Int = 200): Flow<List<HistoryEntry>>
    fun observeRecentHistory(limit: Int = 3): Flow<List<HistoryEntry>>
    fun observeQuietHoursSchedules(): Flow<List<QuietHoursSchedule>>
    fun observeUserPreferences(): Flow<UserPreferences>
    fun observeStorageStats(): Flow<StorageStats>

    suspend fun getTrackedApp(packageName: String): TrackedApp?
    suspend fun getTrackedAppsSnapshot(): List<TrackedApp>
    suspend fun upsertDiscoveredApp(packageName: String, appLabel: String, category: NotificationCategory, detectedAtMs: Long)
    suspend fun setAppMonitored(packageName: String, monitored: Boolean)
    suspend fun setAppPaused(packageName: String, paused: Boolean)
    suspend fun saveAppRule(rule: AppRule)
    suspend fun getAppRule(packageName: String): AppRule?

    suspend fun getActiveReminder(id: String): ActiveReminder?
    suspend fun getActiveRemindersSnapshot(): List<ActiveReminder>
    suspend fun upsertActiveReminder(reminder: ActiveReminder)
    suspend fun deleteActiveReminder(id: String)
    suspend fun deleteAllActiveReminders()

    suspend fun appendHistory(entry: HistoryEntry)
    suspend fun pruneHistoryOlderThan(cutoffEpochMs: Long): Int
    suspend fun clearHistory()
    suspend fun getAllHistorySnapshot(): List<HistoryEntry>

    suspend fun getQuietHoursSnapshot(): List<QuietHoursSchedule>
    suspend fun saveQuietHoursSchedule(schedule: QuietHoursSchedule): Long
    suspend fun deleteQuietHoursSchedule(id: Long)

    suspend fun getUserPreferencesSnapshot(): UserPreferences
    suspend fun updateUserPreferences(transform: (UserPreferences) -> UserPreferences)

    suspend fun resetAllData()
}

interface AppShellPreferencesRepository {
    val onboardingCompleted: Flow<Boolean>
    val disclosureAccepted: Flow<Boolean>
    val cachedProVerified: Flow<Boolean>
    val lastOverlayDismissBatchAtMs: Flow<Long>
    val backgroundPatternStyle: Flow<BackgroundPatternStyle>
    val patternIntensity: Flow<PatternIntensity>
    val alarmStyleEnabled: Flow<Boolean>
    val alarmStylePackages: Flow<Set<String>>

    suspend fun setOnboardingCompleted(completed: Boolean)
    suspend fun setDisclosureAccepted(accepted: Boolean)
    suspend fun setCachedProVerified(verified: Boolean)
    suspend fun setLastOverlayDismissBatchAtMs(timestampMs: Long)
    suspend fun setBackgroundPatternStyle(style: BackgroundPatternStyle)
    suspend fun setPatternIntensity(intensity: PatternIntensity)
    suspend fun setAlarmStyleEnabled(enabled: Boolean)
    suspend fun setAppAlarmStyle(packageName: String, enabled: Boolean)
    suspend fun clearAllShellPrefs()
}

interface ReminderScheduler {
    fun scheduleReminder(reminderId: String, triggerAtMs: Long)
    fun cancelReminder(reminderId: String)
    fun cancelAll(reminderIds: List<String>)
    fun enqueueRetentionCleanup()
}

interface ReminderNotifier {
    fun ensureChannels()
    fun postReminder(
        reminder: ActiveReminder,
        rule: AppRule,
        soundProfile: SoundProfile,
        alarmStyle: Boolean = false,
    )
    fun postTestAlert(
        soundProfile: SoundProfile,
        vibrationEnabled: Boolean,
        alarmStyle: Boolean,
    ) {}
    fun cancelReminderNotification(reminderId: String)
    fun cancelAllReminderNotifications()
}

interface ReminderEngine {
    suspend fun onNotificationPosted(signal: NotificationSignal)
    suspend fun onNotificationRemoved(keyHash: String)
    suspend fun syncActiveNotifications(signals: List<NotificationSignal>)
    suspend fun onAlarmFired(reminderId: String)
    suspend fun checkOverdueReminders() {}
    suspend fun snoozeReminder(reminderId: String, durationMinutes: Int? = null)
    suspend fun dismissReminder(reminderId: String)
    suspend fun setGlobalPaused(paused: Boolean)
    suspend fun setAppPaused(packageName: String, paused: Boolean)
    suspend fun rescheduleAllActive()
}

interface PermissionChecker {
    fun status(): PermissionStatus
    fun isNotificationAccessGranted(): Boolean
    fun isPostNotificationsGranted(): Boolean
    fun canDrawOverlays(): Boolean
    fun isIgnoringBatteryOptimizations(): Boolean
    fun isBackgroundRestricted(): Boolean
    fun isFullScreenIntentAllowed(): Boolean = true
}

interface SoundPreviewPlayer {
    val playingProfile: Flow<SoundProfile?>
    val playbackProgress: Flow<Float>
    fun preview(profile: SoundProfile, withVibration: Boolean = true)
    fun stop()
}

interface AdsRepository {
    val adState: Flow<AdState>
    val bannerAdUnitId: String
    fun refreshConsentAndInitialize(activityHost: Any, onComplete: () -> Unit = {})
    fun showPrivacyOptionsForm(activityHost: Any, onDismissed: (String?) -> Unit = {})
}

interface BillingRepository {
    val proState: Flow<ProState>
    fun startConnectionAndRefresh()
    fun launchPurchaseFlow(activityHost: Any)
    fun restorePurchases()
}
