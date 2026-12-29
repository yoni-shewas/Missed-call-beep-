package com.pingback.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.pingback.app.overlay.FloatingIconManager
import com.pingback.core.model.ReminderNotifier
import com.pingback.core.model.ReminderScheduler
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class PingBackApplication : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var reminderNotifier: ReminderNotifier
    @Inject lateinit var reminderScheduler: ReminderScheduler
    @Inject lateinit var floatingIconManager: FloatingIconManager

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        reminderNotifier.ensureChannels()
        reminderScheduler.enqueueRetentionCleanup()
        floatingIconManager.startObserving()
    }
}
