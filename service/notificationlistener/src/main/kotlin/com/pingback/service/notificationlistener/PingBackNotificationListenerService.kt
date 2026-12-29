package com.pingback.service.notificationlistener

import android.app.Notification
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.content.ContextCompat
import com.pingback.core.model.NotificationFilter
import com.pingback.core.model.NotificationKeyHasher
import com.pingback.core.model.NotificationSignal
import com.pingback.core.model.ReminderEngine
import dagger.Binds
import dagger.Module
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Listens to Android notifications locally without reading or persisting message bodies,
 * notification titles, conversation content, or phone numbers.
 */
@AndroidEntryPoint
class PingBackNotificationListenerService : NotificationListenerService() {

    @Inject lateinit var reminderEngine: ReminderEngine

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var unlockReceiverRegistered = false

    private val screenUnlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_USER_PRESENT || intent.action == Intent.ACTION_SCREEN_ON) {
                serviceScope.launch {
                    runCatching { reminderEngine.checkOverdueReminders() }
                }
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        registerUnlockReceiver()
        Log.i(TAG, "Notification listener connected; syncing active metadata.")
        serviceScope.launch {
            runCatching {
                val signals = activeNotifications
                    ?.mapNotNull { it.toMinimalSignal(this@PingBackNotificationListenerService) }
                    .orEmpty()
                reminderEngine.syncActiveNotifications(signals)
                reminderEngine.checkOverdueReminders()
            }.onFailure {
                Log.w(TAG, "Active notification sync skipped: ${it.javaClass.simpleName}")
            }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        unregisterUnlockReceiver()
        Log.i(TAG, "Notification listener disconnected; requesting rebind.")
        runCatching {
            requestRebind(ComponentName(this, PingBackNotificationListenerService::class.java))
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val statusBarNotification = sbn ?: return
        val signal = statusBarNotification.toMinimalSignal(this) ?: return
        serviceScope.launch {
            runCatching {
                reminderEngine.onNotificationPosted(signal)
                reminderEngine.checkOverdueReminders()
            }.onFailure {
                Log.w(TAG, "Failed handling posted event: ${it.javaClass.simpleName}")
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val statusBarNotification = sbn ?: return
        if (statusBarNotification.packageName == packageName) return
        val keyHash = NotificationKeyHasher.hashKey(statusBarNotification.key)
        serviceScope.launch {
            runCatching { reminderEngine.onNotificationRemoved(keyHash) }
                .onFailure {
                    Log.w(TAG, "Failed handling removed event: ${it.javaClass.simpleName}")
                }
        }
    }

    override fun onDestroy() {
        unregisterUnlockReceiver()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun registerUnlockReceiver() {
        if (unlockReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                screenUnlockReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            unlockReceiverRegistered = true
        }
    }

    private fun unregisterUnlockReceiver() {
        if (!unlockReceiverRegistered) return
        unlockReceiverRegistered = false
        runCatching { unregisterReceiver(screenUnlockReceiver) }
    }

    private companion object {
        const val TAG = "PingBackNLS"
    }
}

internal fun StatusBarNotification.toMinimalSignal(context: Context): NotificationSignal? {
    val pkg = packageName ?: return null
    val notification = notification ?: return null
    val flags = notification.flags
    val isOngoing = (flags and Notification.FLAG_ONGOING_EVENT) != 0
    val isForeground = (flags and Notification.FLAG_FOREGROUND_SERVICE) != 0
    val isGroupSummary = (flags and Notification.FLAG_GROUP_SUMMARY) != 0
    val isSelf = pkg == context.packageName

    return NotificationSignal(
        keyHash = NotificationKeyHasher.hashKey(key),
        packageName = pkg,
        appLabel = resolveAppLabel(context, pkg),
        category = NotificationFilter.classifyCategory(notification.category, pkg),
        postedAtMs = postTime.takeIf { it > 0L } ?: System.currentTimeMillis(),
        isOngoing = isOngoing,
        isGroupSummary = isGroupSummary,
        isForegroundService = isForeground,
        isSelf = isSelf,
    )
}

internal fun resolveAppLabel(context: Context, packageName: String): String {
    return try {
        val pm = context.packageManager
        val info = pm.getApplicationInfo(packageName, 0)
        pm.getApplicationLabel(info).toString().takeIf { it.isNotBlank() }
            ?: fallbackLabel(packageName)
    } catch (_: PackageManager.NameNotFoundException) {
        fallbackLabel(packageName)
    } catch (_: Throwable) {
        fallbackLabel(packageName)
    }
}

private fun fallbackLabel(packageName: String): String =
    packageName.substringAfterLast('.')
        .replace('_', ' ')
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        .ifBlank { packageName }

@Module
@InstallIn(SingletonComponent::class)
abstract class NotificationListenerModule {
    @Binds
    @Singleton
    abstract fun bindReminderEngine(impl: ReminderEngineImpl): ReminderEngine
}
