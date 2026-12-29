# PingBack release ProGuard / R8 rules

# Room
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Google Play Billing
-keep class com.android.billingclient.api.** { *; }

# Google UMP SDK
-keep class com.google.android.ump.** { *; }

# NotificationListenerService
-keep public class com.pingback.service.notificationlistener.PingBackNotificationListenerService { *; }
-keep public class com.pingback.core.scheduler.ReminderAlarmReceiver { *; }
-keep public class com.pingback.core.scheduler.BootCompletedReceiver { *; }
-keep public class com.pingback.core.notifications.NotificationActionReceiver { *; }
