package com.pingback.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackedApplicationDao {
    @Query("SELECT * FROM tracked_applications ORDER BY is_monitored DESC, app_label COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<TrackedApplicationEntity>>

    @Query("SELECT * FROM tracked_applications WHERE package_name = :packageName LIMIT 1")
    fun observeByPackage(packageName: String): Flow<TrackedApplicationEntity?>

    @Query("SELECT * FROM tracked_applications WHERE package_name = :packageName LIMIT 1")
    suspend fun getByPackage(packageName: String): TrackedApplicationEntity?

    @Query("SELECT * FROM tracked_applications ORDER BY is_monitored DESC, app_label COLLATE NOCASE ASC")
    suspend fun getAllSnapshot(): List<TrackedApplicationEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: TrackedApplicationEntity): Long

    @Query(
        "UPDATE tracked_applications SET app_label = :appLabel, category = :category, " +
            "last_notification_at_ms = :lastNotificationAtMs WHERE package_name = :packageName",
    )
    suspend fun updateMetadata(
        packageName: String,
        appLabel: String,
        category: String,
        lastNotificationAtMs: Long,
    )

    @Query("UPDATE tracked_applications SET is_monitored = :monitored WHERE package_name = :packageName")
    suspend fun setMonitored(packageName: String, monitored: Boolean)

    @Query("UPDATE tracked_applications SET is_paused = :paused WHERE package_name = :packageName")
    suspend fun setPaused(packageName: String, paused: Boolean)

    @Query("SELECT COUNT(*) FROM tracked_applications")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM tracked_applications WHERE is_monitored = 1")
    fun observeMonitoredCount(): Flow<Int>

    @Query("DELETE FROM tracked_applications")
    suspend fun deleteAll()
}

@Dao
interface ApplicationRuleDao {
    @Query("SELECT * FROM application_rules")
    fun observeAll(): Flow<List<ApplicationRuleEntity>>

    @Query("SELECT * FROM application_rules WHERE package_name = :packageName LIMIT 1")
    fun observeByPackage(packageName: String): Flow<ApplicationRuleEntity?>

    @Query("SELECT * FROM application_rules WHERE package_name = :packageName LIMIT 1")
    suspend fun getByPackage(packageName: String): ApplicationRuleEntity?

    @Upsert
    suspend fun upsert(entity: ApplicationRuleEntity)

    @Query("DELETE FROM application_rules")
    suspend fun deleteAll()
}

@Dao
interface ActiveReminderDao {
    @Query("SELECT * FROM active_reminders ORDER BY CASE WHEN next_reminder_at_ms IS NULL THEN 1 ELSE 0 END, next_reminder_at_ms ASC, received_at_ms DESC")
    fun observeAll(): Flow<List<ActiveReminderEntity>>

    @Query("SELECT * FROM active_reminders WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ActiveReminderEntity?

    @Query("SELECT * FROM active_reminders")
    suspend fun getAllSnapshot(): List<ActiveReminderEntity>

    @Upsert
    suspend fun upsert(entity: ActiveReminderEntity)

    @Query("DELETE FROM active_reminders WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM active_reminders")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM active_reminders")
    fun observeCount(): Flow<Int>
}

@Dao
interface ReminderHistoryDao {
    @Query("SELECT * FROM reminder_history ORDER BY event_at_ms DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ReminderHistoryEntity>>

    @Query("SELECT * FROM reminder_history ORDER BY event_at_ms DESC, id DESC")
    suspend fun getAllSnapshot(): List<ReminderHistoryEntity>

    @Insert
    suspend fun insert(entity: ReminderHistoryEntity): Long

    @Query("DELETE FROM reminder_history WHERE event_at_ms < :cutoffEpochMs")
    suspend fun deleteOlderThan(cutoffEpochMs: Long): Int

    @Query("SELECT COUNT(*) FROM reminder_history")
    fun observeCount(): Flow<Int>

    @Query("DELETE FROM reminder_history")
    suspend fun deleteAll()
}

@Dao
interface QuietHoursScheduleDao {
    @Query("SELECT * FROM quiet_hours_schedules ORDER BY is_primary DESC, id ASC")
    fun observeAll(): Flow<List<QuietHoursScheduleEntity>>

    @Query("SELECT * FROM quiet_hours_schedules ORDER BY is_primary DESC, id ASC")
    suspend fun getAllSnapshot(): List<QuietHoursScheduleEntity>

    @Upsert
    suspend fun upsert(entity: QuietHoursScheduleEntity): Long

    @Query("DELETE FROM quiet_hours_schedules WHERE id = :id AND is_primary = 0")
    suspend fun deleteNonPrimaryById(id: Long)

    @Query("DELETE FROM quiet_hours_schedules")
    suspend fun deleteAll()
}

@Dao
interface UserPreferencesDao {
    @Query("SELECT * FROM user_preferences WHERE id = 1 LIMIT 1")
    fun observe(): Flow<UserPreferencesEntity?>

    @Query("SELECT * FROM user_preferences WHERE id = 1 LIMIT 1")
    suspend fun get(): UserPreferencesEntity?

    @Upsert
    suspend fun upsert(entity: UserPreferencesEntity)

    @Query("DELETE FROM user_preferences")
    suspend fun deleteAll()
}
