package com.pingback.core.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        TrackedApplicationEntity::class,
        ApplicationRuleEntity::class,
        ActiveReminderEntity::class,
        ReminderHistoryEntity::class,
        QuietHoursScheduleEntity::class,
        UserPreferencesEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class PingBackDatabase : RoomDatabase() {
    abstract fun trackedApplicationDao(): TrackedApplicationDao
    abstract fun applicationRuleDao(): ApplicationRuleDao
    abstract fun activeReminderDao(): ActiveReminderDao
    abstract fun reminderHistoryDao(): ReminderHistoryDao
    abstract fun quietHoursScheduleDao(): QuietHoursScheduleDao
    abstract fun userPreferencesDao(): UserPreferencesDao
}
