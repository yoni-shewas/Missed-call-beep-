package com.pingback.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "tracked_applications")
data class TrackedApplicationEntity(
    @PrimaryKey
    @ColumnInfo(name = "package_name")
    val packageName: String,
    @ColumnInfo(name = "app_label")
    val appLabel: String,
    @ColumnInfo(name = "category")
    val category: String,
    @ColumnInfo(name = "is_monitored")
    val isMonitored: Boolean,
    @ColumnInfo(name = "is_paused")
    val isPaused: Boolean,
    @ColumnInfo(name = "first_detected_at_ms")
    val firstDetectedAtMs: Long,
    @ColumnInfo(name = "last_notification_at_ms")
    val lastNotificationAtMs: Long,
)

@Entity(
    tableName = "application_rules",
    foreignKeys = [
        ForeignKey(
            entity = TrackedApplicationEntity::class,
            parentColumns = ["package_name"],
            childColumns = ["package_name"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ApplicationRuleEntity(
    @PrimaryKey
    @ColumnInfo(name = "package_name")
    val packageName: String,
    @ColumnInfo(name = "repeat_interval_minutes")
    val repeatIntervalMinutes: Int,
    @ColumnInfo(name = "max_attempts")
    val maxAttempts: Int,
    @ColumnInfo(name = "sound_profile_id")
    val soundProfileId: String,
    @ColumnInfo(name = "vibration_enabled")
    val vibrationEnabled: Boolean,
    @ColumnInfo(name = "priority")
    val priority: String,
    @ColumnInfo(name = "stop_condition")
    val stopCondition: String,
    @ColumnInfo(name = "snooze_duration_minutes")
    val snoozeDurationMinutes: Int,
    @ColumnInfo(name = "allowed_categories_csv")
    val allowedCategoriesCsv: String,
    @ColumnInfo(name = "use_custom_rule")
    val useCustomRule: Boolean,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long,
)

@Entity(
    tableName = "active_reminders",
    indices = [
        Index(value = ["source_key_hash"], unique = true),
        Index(value = ["package_name"]),
        Index(value = ["next_reminder_at_ms"]),
    ],
)
data class ActiveReminderEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "source_key_hash")
    val sourceKeyHash: String,
    @ColumnInfo(name = "package_name")
    val packageName: String,
    @ColumnInfo(name = "app_label")
    val appLabel: String,
    @ColumnInfo(name = "category")
    val category: String,
    @ColumnInfo(name = "received_at_ms")
    val receivedAtMs: Long,
    @ColumnInfo(name = "last_updated_at_ms")
    val lastUpdatedAtMs: Long,
    @ColumnInfo(name = "next_reminder_at_ms")
    val nextReminderAtMs: Long?,
    @ColumnInfo(name = "snoozed_until_ms")
    val snoozedUntilMs: Long?,
    @ColumnInfo(name = "reminders_sent")
    val remindersSent: Int,
    @ColumnInfo(name = "max_attempts")
    val maxAttempts: Int,
    @ColumnInfo(name = "status")
    val status: String,
)

@Entity(
    tableName = "reminder_history",
    indices = [
        Index(value = ["event_at_ms"]),
        Index(value = ["package_name"]),
    ],
)
data class ReminderHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "reminder_id")
    val reminderId: String,
    @ColumnInfo(name = "package_name")
    val packageName: String,
    @ColumnInfo(name = "app_label")
    val appLabel: String,
    @ColumnInfo(name = "category")
    val category: String,
    @ColumnInfo(name = "event_type")
    val eventType: String,
    @ColumnInfo(name = "reminders_sent")
    val remindersSent: Int,
    @ColumnInfo(name = "received_at_ms")
    val receivedAtMs: Long,
    @ColumnInfo(name = "event_at_ms")
    val eventAtMs: Long,
    @ColumnInfo(name = "snoozed_until_ms")
    val snoozedUntilMs: Long?,
)

@Entity(tableName = "quiet_hours_schedules")
data class QuietHoursScheduleEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "enabled")
    val enabled: Boolean,
    @ColumnInfo(name = "active_days_csv")
    val activeDaysCsv: String,
    @ColumnInfo(name = "start_minute_of_day")
    val startMinuteOfDay: Int,
    @ColumnInfo(name = "end_minute_of_day")
    val endMinuteOfDay: Int,
    @ColumnInfo(name = "is_primary")
    val isPrimary: Boolean,
)

@Entity(tableName = "user_preferences")
data class UserPreferencesEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int = 1,
    @ColumnInfo(name = "global_monitoring_paused")
    val globalMonitoringPaused: Boolean,
    @ColumnInfo(name = "theme_mode")
    val themeMode: String,
    @ColumnInfo(name = "history_retention_days")
    val historyRetentionDays: Int,
    @ColumnInfo(name = "default_repeat_interval_minutes")
    val defaultRepeatIntervalMinutes: Int,
    @ColumnInfo(name = "default_max_attempts")
    val defaultMaxAttempts: Int,
    @ColumnInfo(name = "default_snooze_duration_minutes")
    val defaultSnoozeDurationMinutes: Int,
    @ColumnInfo(name = "default_sound_profile_id")
    val defaultSoundProfileId: String,
    @ColumnInfo(name = "default_vibration_enabled")
    val defaultVibrationEnabled: Boolean,
    @ColumnInfo(name = "default_priority")
    val defaultPriority: String,
    @ColumnInfo(name = "default_stop_condition")
    val defaultStopCondition: String,
    @ColumnInfo(name = "floating_icon_enabled")
    val floatingIconEnabled: Boolean,
)
