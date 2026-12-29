package com.pingback.core.database

import android.content.Context
import androidx.room.Room
import com.pingback.core.model.MonitoringRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): PingBackDatabase =
        Room.databaseBuilder(
            context,
            PingBackDatabase::class.java,
            "pingback.db",
        ).build()

    @Provides fun provideTrackedAppDao(db: PingBackDatabase) = db.trackedApplicationDao()
    @Provides fun provideApplicationRuleDao(db: PingBackDatabase) = db.applicationRuleDao()
    @Provides fun provideActiveReminderDao(db: PingBackDatabase) = db.activeReminderDao()
    @Provides fun provideReminderHistoryDao(db: PingBackDatabase) = db.reminderHistoryDao()
    @Provides fun provideQuietHoursDao(db: PingBackDatabase) = db.quietHoursScheduleDao()
    @Provides fun provideUserPrefsDao(db: PingBackDatabase) = db.userPreferencesDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DatabaseBindingsModule {
    @Binds
    @Singleton
    abstract fun bindMonitoringRepository(impl: RoomMonitoringRepository): MonitoringRepository
}
