package com.pingback.core.model

import java.time.DayOfWeek

enum class NotificationCategory(val label: String) {
    MISSED_CALL("Missed calls"),
    MESSAGE("Messages"),
    EMAIL("Emails"),
    GENERAL("General"),
}

enum class StopCondition(val label: String, val subtitle: String) {
    WHEN_CLEARED("When notification is cleared", "Stop when you open or swipe it away"),
    AFTER_MAX_ATTEMPTS("After maximum attempts", "Stop once reminder limit is reached"),
    MANUAL_ONLY("Until dismissed manually", "Keep active until you dismiss in PingBack"),
}

enum class ReminderPriority(val label: String, val description: String) {
    LOW("Low", "Quiet reminder without heads-up pop-in"),
    NORMAL("Normal", "Standard Android reminder alert"),
    HIGH("High", "Prominent alert when allowed by DND"),
}

enum class ThemeMode(val label: String, val subtitle: String) {
    SYSTEM("System", "Follow the Android appearance"),
    LIGHT("Light", "Always use the light palette"),
    DARK("Dark", "Always use the dark palette"),
}

enum class BackgroundPatternStyle(
    val id: String,
    val label: String,
    val subtitle: String,
    val mathCaption: String,
) {
    HARMONIC(
        id = "harmonic",
        label = "Harmonic waves",
        subtitle = "Damped sine arcs and resonance rings",
        mathCaption = "rₙ = r₀ · φⁿ · e⁻ᵅˣ sin(ωx)",
    ),
    LISSAJOUS(
        id = "lissajous",
        label = "Lissajous curves",
        subtitle = "Layered parametric interference ribbons",
        mathCaption = "(sin(3t + δ), sin(4t))",
    ),
    FIBONACCI(
        id = "fibonacci",
        label = "Golden spiral",
        subtitle = "Phyllotaxis constellation & golden arcs",
        mathCaption = "θ = n · 137.508°  ·  r = c√n",
    ),
    MINIMAL(
        id = "minimal",
        label = "Minimal solid",
        subtitle = "Pure canvas with zero background texture",
        mathCaption = "Flat surface",
    ),
    ;

    companion object {
        fun fromId(id: String?): BackgroundPatternStyle =
            entries.firstOrNull { it.id == id } ?: HARMONIC
    }
}

enum class PatternIntensity(
    val id: String,
    val label: String,
    val alphaMultiplier: Float,
) {
    SUBTLE("subtle", "Subtle", 0.75f),
    BALANCED("balanced", "Balanced", 1.0f),
    ARTISTIC("artistic", "Artistic", 1.45f),
    ;

    companion object {
        fun fromId(id: String?): PatternIntensity =
            entries.firstOrNull { it.id == id } ?: BALANCED
    }
}

enum class HistoryRetentionOption(val days: Int, val label: String) {
    DAYS_7(7, "7 days"),
    DAYS_14(14, "14 days"),
    DAYS_30(30, "30 days"),
    DAYS_90(90, "90 days"),
    KEEP_FOREVER(-1, "Until cleared"),
    ;

    companion object {
        fun fromDays(days: Int): HistoryRetentionOption =
            entries.firstOrNull { it.days == days } ?: DAYS_30
    }
}

enum class SoundProfile(
    val id: String,
    val displayName: String,
    val description: String,
    val durationSec: Float,
    val hasAudio: Boolean,
    val hasVibration: Boolean,
    val isPro: Boolean = false,
) {
    CLASSIC_BEEP(
        id = "classic_beep",
        displayName = "Classic beep",
        description = "Short and crisp",
        durationSec = 0.6f,
        hasAudio = true,
        hasVibration = true,
    ),
    SOFT_CHIME(
        id = "soft_chime",
        displayName = "Soft chime",
        description = "A gentle two-note sound",
        durationSec = 1.2f,
        hasAudio = true,
        hasVibration = true,
    ),
    STRONG_ALERT(
        id = "strong_alert",
        displayName = "Strong alert",
        description = "A sharper repeating tone",
        durationSec = 1.6f,
        hasAudio = true,
        hasVibration = true,
    ),
    VIBRATION_ONLY(
        id = "vibration_only",
        displayName = "Vibration only",
        description = "Haptic pulse, no audio",
        durationSec = 0.8f,
        hasAudio = false,
        hasVibration = true,
    ),
    SILENT(
        id = "silent",
        displayName = "Silent",
        description = "No audio or vibration",
        durationSec = 0.0f,
        hasAudio = false,
        hasVibration = false,
    ),
    CRYSTAL_PULSE(
        id = "crystal_pulse",
        displayName = "Crystal pulse",
        description = "Bright harmonic chime",
        durationSec = 1.4f,
        hasAudio = true,
        hasVibration = true,
        isPro = true,
    ),
    DOUBLE_PING(
        id = "double_ping",
        displayName = "Double ping",
        description = "Two crisp rising notes",
        durationSec = 1.0f,
        hasAudio = true,
        hasVibration = true,
        isPro = true,
    ),
    WARM_BELL(
        id = "warm_bell",
        displayName = "Warm bell",
        description = "Soft resonant bell tone",
        durationSec = 1.8f,
        hasAudio = true,
        hasVibration = true,
        isPro = true,
    ),
    ;

    companion object {
        val coreProfiles: List<SoundProfile> = entries.filter { !it.isPro }
        val proProfiles: List<SoundProfile> = entries.filter { it.isPro }

        fun fromId(id: String?): SoundProfile =
            entries.firstOrNull { it.id == id } ?: SOFT_CHIME
    }
}

enum class ActiveReminderStatus {
    SCHEDULED,
    SNOOZED,
    DEFERRED_QUIET_HOURS,
    PAUSED,
    MAX_REACHED,
}

enum class HistoryEventType {
    REMINDER_SENT,
    SNOOZED,
    CLEARED,
    DISMISSED,
    MAX_REACHED,
}

data class AppRule(
    val packageName: String,
    val repeatIntervalMinutes: Int = 5,
    val maxAttempts: Int = 5,
    val soundProfile: SoundProfile = SoundProfile.SOFT_CHIME,
    val vibrationEnabled: Boolean = true,
    val priority: ReminderPriority = ReminderPriority.NORMAL,
    val stopCondition: StopCondition = StopCondition.WHEN_CLEARED,
    val snoozeDurationMinutes: Int = 15,
    val allowedCategories: Set<NotificationCategory> = NotificationCategory.entries.toSet(),
    val useCustomRule: Boolean = false,
    val updatedAtMs: Long = 0L,
)

data class TrackedApp(
    val packageName: String,
    val appLabel: String,
    val category: NotificationCategory,
    val isMonitored: Boolean,
    val isPaused: Boolean,
    val firstDetectedAtMs: Long,
    val lastNotificationAtMs: Long,
    val rule: AppRule? = null,
)

data class ActiveReminder(
    val id: String,
    val sourceKeyHash: String,
    val packageName: String,
    val appLabel: String,
    val category: NotificationCategory,
    val receivedAtMs: Long,
    val lastUpdatedAtMs: Long,
    val nextReminderAtMs: Long?,
    val snoozedUntilMs: Long?,
    val remindersSent: Int,
    val maxAttempts: Int,
    val status: ActiveReminderStatus,
)

data class HistoryEntry(
    val id: Long = 0L,
    val reminderId: String,
    val packageName: String,
    val appLabel: String,
    val category: NotificationCategory,
    val eventType: HistoryEventType,
    val remindersSent: Int,
    val receivedAtMs: Long,
    val eventAtMs: Long,
    val snoozedUntilMs: Long? = null,
)

data class QuietHoursSchedule(
    val id: Long = 1L,
    val name: String = "Primary schedule",
    val enabled: Boolean = false,
    val activeDays: Set<DayOfWeek> = setOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
    ),
    val startMinuteOfDay: Int = 22 * 60,
    val endMinuteOfDay: Int = 7 * 60,
    val isPrimary: Boolean = true,
) {
    val spansMidnight: Boolean get() = endMinuteOfDay <= startMinuteOfDay
}

data class UserPreferences(
    val globalMonitoringPaused: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val historyRetentionDays: Int = HistoryRetentionOption.DAYS_30.days,
    val defaultRepeatIntervalMinutes: Int = 5,
    val defaultMaxAttempts: Int = 5,
    val defaultSnoozeDurationMinutes: Int = 15,
    val defaultSoundProfile: SoundProfile = SoundProfile.SOFT_CHIME,
    val defaultVibrationEnabled: Boolean = true,
    val defaultPriority: ReminderPriority = ReminderPriority.NORMAL,
    val defaultStopCondition: StopCondition = StopCondition.WHEN_CLEARED,
    val floatingIconEnabled: Boolean = false,
) {
    fun toEffectiveRule(appRule: AppRule?, packageName: String): AppRule {
        return appRule?.takeIf { it.useCustomRule } ?: AppRule(
            packageName = packageName,
            repeatIntervalMinutes = defaultRepeatIntervalMinutes,
            maxAttempts = defaultMaxAttempts,
            soundProfile = defaultSoundProfile,
            vibrationEnabled = defaultVibrationEnabled,
            priority = defaultPriority,
            stopCondition = defaultStopCondition,
            snoozeDurationMinutes = defaultSnoozeDurationMinutes,
            allowedCategories = NotificationCategory.entries.toSet(),
            useCustomRule = false,
        )
    }
}

/**
 * Minimal, privacy-preserving snapshot of an Android notification event.
 * Intentionally excludes notification titles, message bodies, tickers,
 * conversation content, phone numbers, and contact identities.
 */
data class NotificationSignal(
    val keyHash: String,
    val packageName: String,
    val appLabel: String,
    val category: NotificationCategory,
    val postedAtMs: Long,
    val isOngoing: Boolean = false,
    val isGroupSummary: Boolean = false,
    val isForegroundService: Boolean = false,
    val isSelf: Boolean = false,
)

data class ReminderInsights(
    val totalRemindersSent: Int = 0,
    val clearedCount: Int = 0,
    val dismissedCount: Int = 0,
    val snoozedCount: Int = 0,
    val averageClearMinutes: Int? = null,
    val topAppLabel: String? = null,
    val dailySentLast7Days: List<Int> = List(7) { 0 },
)

data class PermissionStatus(
    val notificationAccessGranted: Boolean,
    val postNotificationsGranted: Boolean,
    val overlayPermissionGranted: Boolean,
    val ignoringBatteryOptimizations: Boolean,
    val backgroundRestricted: Boolean,
)

data class StorageStats(
    val trackedAppsCount: Int = 0,
    val monitoredAppsCount: Int = 0,
    val activeRemindersCount: Int = 0,
    val historyCount: Int = 0,
)

data class ProState(
    val isProUnlocked: Boolean = false,
    val formattedPrice: String? = null,
    val productTitle: String? = null,
    val isLoading: Boolean = false,
    val statusMessage: String? = null,
    val isError: Boolean = false,
    val billingAvailable: Boolean = true,
)

data class AdState(
    val isSdkInitialized: Boolean = false,
    val canRequestAds: Boolean = false,
    val privacyOptionsRequired: Boolean = false,
    val isBannerConfigured: Boolean = false,
)
