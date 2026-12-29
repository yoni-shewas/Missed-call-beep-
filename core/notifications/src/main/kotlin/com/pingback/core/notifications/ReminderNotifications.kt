package com.pingback.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.pingback.core.model.ActiveReminder
import com.pingback.core.model.AppRule
import com.pingback.core.model.ReminderEngine
import com.pingback.core.model.ReminderNotifier
import com.pingback.core.model.ReminderPriority
import com.pingback.core.model.SoundProfile
import dagger.Binds
import dagger.Module
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object ReminderNotificationConstants {
    const val ACTION_SNOOZE = "com.pingback.action.SNOOZE_REMINDER"
    const val ACTION_DISMISS = "com.pingback.action.DISMISS_REMINDER"
    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    const val EXTRA_OPEN_ACTIVITY_TAB = "extra_open_activity_tab"
    const val GROUP_KEY = "com.pingback.group.REMINDERS"

    fun rawResForProfile(profile: SoundProfile): Int? = when (profile) {
        SoundProfile.CLASSIC_BEEP -> R.raw.classic_beep
        SoundProfile.SOFT_CHIME -> R.raw.soft_chime
        SoundProfile.STRONG_ALERT -> R.raw.strong_alert
        SoundProfile.CRYSTAL_PULSE -> R.raw.crystal_pulse
        SoundProfile.DOUBLE_PING -> R.raw.double_ping
        SoundProfile.WARM_BELL -> R.raw.warm_bell
        SoundProfile.VIBRATION_ONLY, SoundProfile.SILENT -> null
    }

    fun channelId(
        profile: SoundProfile,
        vibrationEnabled: Boolean,
        priority: ReminderPriority = ReminderPriority.NORMAL,
    ): String {
        val vibSuffix = if (vibrationEnabled && profile.hasVibration) "vib" else "novib"
        val prioSuffix = when {
            profile == SoundProfile.SILENT -> ""
            priority == ReminderPriority.LOW -> "_low"
            priority == ReminderPriority.HIGH -> "_high"
            else -> ""
        }
        return "pingback_${profile.id}_${vibSuffix}${prioSuffix}_v1"
    }

    fun notificationId(reminderId: String): Int =
        (reminderId.hashCode() and 0x7FFFFFFF).coerceAtLeast(1000)

    fun soundUri(context: Context, profile: SoundProfile): Uri? {
        val resId = rawResForProfile(profile) ?: return null
        return Uri.parse(
            "${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/$resId",
        )
    }
}

@Singleton
class AndroidReminderNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) : ReminderNotifier {

    override fun ensureChannels() {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        SoundProfile.entries.forEach { profile ->
            val variants = if (profile.hasVibration) listOf(true, false) else listOf(false)
            val priorities = if (profile == SoundProfile.SILENT) {
                listOf(ReminderPriority.LOW)
            } else {
                ReminderPriority.entries
            }
            variants.forEach { vib ->
                priorities.forEach { prio ->
                    val id = ReminderNotificationConstants.channelId(profile, vib, prio)
                    if (nm.getNotificationChannel(id) != null) return@forEach

                    val importance = when {
                        profile == SoundProfile.SILENT -> NotificationManager.IMPORTANCE_LOW
                        prio == ReminderPriority.LOW -> NotificationManager.IMPORTANCE_LOW
                        prio == ReminderPriority.HIGH -> NotificationManager.IMPORTANCE_HIGH
                        profile == SoundProfile.STRONG_ALERT -> NotificationManager.IMPORTANCE_HIGH
                        else -> NotificationManager.IMPORTANCE_DEFAULT
                    }
                    val vibLabel = if (vib) "with vibration" else "without vibration"
                    val prioLabel = when {
                        profile == SoundProfile.SILENT -> ""
                        prio == ReminderPriority.LOW -> ", low priority"
                        prio == ReminderPriority.HIGH -> ", high priority"
                        else -> ""
                    }
                    val channel = NotificationChannel(
                        id,
                        "${profile.displayName} ($vibLabel$prioLabel)",
                        importance,
                    ).apply {
                        description = "PingBack reminder alerts using ${profile.displayName}."
                        enableVibration(vib)
                        if (vib) {
                            vibrationPattern = longArrayOf(0, 180, 110, 180)
                        }
                        val uri = ReminderNotificationConstants.soundUri(context, profile)
                        setSound(uri, if (uri != null) audioAttributes else null)
                        setBypassDnd(false)
                    }
                    nm.createNotificationChannel(channel)
                }
            }
        }
    }

    override fun postReminder(
        reminder: ActiveReminder,
        rule: AppRule,
        soundProfile: SoundProfile,
    ) {
        ensureChannels()
        val channelId = ReminderNotificationConstants.channelId(soundProfile, rule.vibrationEnabled, rule.priority)
        val notifId = ReminderNotificationConstants.notificationId(reminder.id)

        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            data = Uri.parse("pingback://reminder/${Uri.encode(reminder.id)}/open")
            putExtra(ReminderNotificationConstants.EXTRA_OPEN_ACTIVITY_TAB, true)
        }
        val contentIntent = launchIntent?.let {
            PendingIntent.getActivity(
                context,
                notifId,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val snoozeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ReminderNotificationConstants.ACTION_SNOOZE
            data = Uri.parse("pingback://reminder/${Uri.encode(reminder.id)}/snooze")
            putExtra(ReminderNotificationConstants.EXTRA_REMINDER_ID, reminder.id)
        }
        val snoozePending = PendingIntent.getBroadcast(
            context,
            notifId + 1,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val dismissIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ReminderNotificationConstants.ACTION_DISMISS
            data = Uri.parse("pingback://reminder/${Uri.encode(reminder.id)}/dismiss")
            putExtra(ReminderNotificationConstants.EXTRA_REMINDER_ID, reminder.id)
        }
        val dismissPending = PendingIntent.getBroadcast(
            context,
            notifId + 2,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val priority = when (rule.priority) {
            ReminderPriority.LOW -> NotificationCompat.PRIORITY_LOW
            ReminderPriority.NORMAL -> NotificationCompat.PRIORITY_DEFAULT
            ReminderPriority.HIGH -> NotificationCompat.PRIORITY_HIGH
        }

        val body = buildString {
            append("Unattended notification")
            if (reminder.remindersSent > 1) {
                append(" · Reminder ${reminder.remindersSent}")
            }
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_pingback)
            .setContentTitle("${reminder.appLabel} reminder")
            .setContentText(body)
            .setGroup(ReminderNotificationConstants.GROUP_KEY)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPriority(priority)
            .setAutoCancel(false)
            .setOnlyAlertOnce(false)
            .apply {
                if (contentIntent != null) setContentIntent(contentIntent)
                if (!rule.vibrationEnabled || !soundProfile.hasVibration) {
                    setVibrate(null)
                }
            }
            .addAction(0, "Snooze ${rule.snoozeDurationMinutes}m", snoozePending)
            .addAction(0, "Dismiss", dismissPending)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted; caller handles permission state in UI.
        }
    }

    override fun cancelReminderNotification(reminderId: String) {
        NotificationManagerCompat.from(context)
            .cancel(ReminderNotificationConstants.notificationId(reminderId))
    }

    override fun cancelAllReminderNotifications() {
        NotificationManagerCompat.from(context).cancelAll()
    }
}

@AndroidEntryPoint
class NotificationActionReceiver : BroadcastReceiver() {
    @Inject lateinit var reminderEngine: ReminderEngine

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getStringExtra(ReminderNotificationConstants.EXTRA_REMINDER_ID)
            ?: return
        val action = intent.action ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (action) {
                    ReminderNotificationConstants.ACTION_SNOOZE ->
                        reminderEngine.snoozeReminder(reminderId)
                    ReminderNotificationConstants.ACTION_DISMISS ->
                        reminderEngine.dismissReminder(reminderId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

internal fun Context.getPingBackVibrator(): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(Vibrator::class.java)
    }

internal fun Vibrator.triggerPulse() {
    if (!hasVibrator()) return
    runCatching {
        vibrate(
            VibrationEffect.createWaveform(longArrayOf(0, 140, 90, 140), -1),
        )
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class NotificationsModule {
    @Binds
    @Singleton
    abstract fun bindReminderNotifier(impl: AndroidReminderNotifier): ReminderNotifier

    @Binds
    @Singleton
    abstract fun bindSoundPreviewPlayer(impl: MediaSoundPreviewPlayer): com.pingback.core.model.SoundPreviewPlayer
}
