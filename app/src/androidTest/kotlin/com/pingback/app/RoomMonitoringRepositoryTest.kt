package com.pingback.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pingback.core.database.PingBackDatabase
import com.pingback.core.database.RoomMonitoringRepository
import com.pingback.core.model.ActiveReminder
import com.pingback.core.model.ActiveReminderStatus
import com.pingback.core.model.AppRule
import com.pingback.core.model.HistoryEntry
import com.pingback.core.model.HistoryEventType
import com.pingback.core.model.NotificationCategory
import com.pingback.core.model.QuietHoursSchedule
import com.pingback.core.model.SoundProfile
import com.pingback.core.model.ThemeMode
import java.time.DayOfWeek
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomMonitoringRepositoryTest {

    private lateinit var db: PingBackDatabase
    private lateinit var repo: RoomMonitoringRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, PingBackDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = RoomMonitoringRepository(
            trackedAppDao = db.trackedApplicationDao(),
            ruleDao = db.applicationRuleDao(),
            activeReminderDao = db.activeReminderDao(),
            historyDao = db.reminderHistoryDao(),
            quietHoursDao = db.quietHoursScheduleDao(),
            userPrefsDao = db.userPreferencesDao(),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun upsertDiscoveredApp_preservesMonitoredSelection() = runTest {
        repo.upsertDiscoveredApp("com.example.chat", "Chat", NotificationCategory.MESSAGE, 1_000L)
        val first = repo.getTrackedApp("com.example.chat")
        assertNotNull(first)
        assertFalse(first!!.isMonitored)

        repo.setAppMonitored("com.example.chat", true)
        repo.upsertDiscoveredApp("com.example.chat", "Chat Pro", NotificationCategory.MESSAGE, 2_000L)
        val updated = repo.getTrackedApp("com.example.chat")
        assertTrue(updated!!.isMonitored)
        assertEquals("Chat Pro", updated.appLabel)
        assertEquals(2_000L, updated.lastNotificationAtMs)
    }

    @Test
    fun saveAppRule_persistsAndResetAllDataClearsEverything() = runTest {
        repo.upsertDiscoveredApp("com.example.mail", "Mail", NotificationCategory.EMAIL, 100L)
        repo.saveAppRule(
            AppRule(
                packageName = "com.example.mail",
                repeatIntervalMinutes = 12,
                maxAttempts = 4,
                soundProfile = SoundProfile.CLASSIC_BEEP,
                useCustomRule = true,
            ),
        )
        assertEquals(12, repo.getAppRule("com.example.mail")?.repeatIntervalMinutes)
        assertEquals(SoundProfile.CLASSIC_BEEP, repo.getAppRule("com.example.mail")?.soundProfile)

        repo.resetAllData()
        assertNull(repo.getTrackedApp("com.example.mail"))
        assertNull(repo.getAppRule("com.example.mail"))
        assertEquals(1, repo.getQuietHoursSnapshot().size)
    }

    @Test
    fun activeReminder_upsertIsIdempotent() = runTest {
        val base = ActiveReminder(
            id = "hash-1",
            sourceKeyHash = "hash-1",
            packageName = "com.example.chat",
            appLabel = "Chat",
            category = NotificationCategory.MESSAGE,
            receivedAtMs = 1_000L,
            lastUpdatedAtMs = 1_000L,
            nextReminderAtMs = 301_000L,
            snoozedUntilMs = null,
            remindersSent = 0,
            maxAttempts = 5,
            status = ActiveReminderStatus.SCHEDULED,
        )
        repo.upsertActiveReminder(base)
        repo.upsertActiveReminder(base.copy(remindersSent = 2, lastUpdatedAtMs = 600_000L))

        val all = repo.getActiveRemindersSnapshot()
        assertEquals(1, all.size)
        assertEquals(2, all.first().remindersSent)
    }

    @Test
    fun pruneHistoryOlderThan_deletesOnlyExpiredEntries() = runTest {
        repo.appendHistory(HistoryEntry(0L, "r1", "com.a", "A", NotificationCategory.GENERAL, HistoryEventType.CLEARED, 1, 100L, 1_000L))
        repo.appendHistory(HistoryEntry(0L, "r2", "com.a", "A", NotificationCategory.GENERAL, HistoryEventType.CLEARED, 1, 100L, 5_000L))

        val deleted = repo.pruneHistoryOlderThan(3_000L)
        assertEquals(1, deleted)
        val remaining = repo.getAllHistorySnapshot()
        assertEquals(1, remaining.size)
        assertEquals("r2", remaining.first().reminderId)
    }

    @Test
    fun quietHours_protectsPrimaryAndDeletesCustomWindows() = runTest {
        repo.saveQuietHoursSchedule(QuietHoursSchedule(id = 1L, isPrimary = true, enabled = true))
        val customId = repo.saveQuietHoursSchedule(
            QuietHoursSchedule(
                id = 0L,
                name = "Weekend",
                enabled = true,
                activeDays = setOf(DayOfWeek.SATURDAY),
                isPrimary = false,
            ),
        )
        assertEquals(2, repo.getQuietHoursSnapshot().size)

        repo.deleteQuietHoursSchedule(1L)
        assertEquals(2, repo.getQuietHoursSnapshot().size)

        repo.deleteQuietHoursSchedule(customId)
        assertEquals(1, repo.getQuietHoursSnapshot().size)
        assertTrue(repo.getQuietHoursSnapshot().first().isPrimary)
    }

    @Test
    fun userPreferences_andPrivacySchemaHaveNoMessageContentColumns() = runTest {
        repo.updateUserPreferences {
            it.copy(
                themeMode = ThemeMode.DARK,
                defaultRepeatIntervalMinutes = 7,
                floatingIconEnabled = true,
            )
        }
        val prefs = repo.getUserPreferencesSnapshot()
        assertEquals(ThemeMode.DARK, prefs.themeMode)
        assertEquals(7, prefs.defaultRepeatIntervalMinutes)
        assertTrue(prefs.floatingIconEnabled)

        val forbidden = setOf("title", "body", "text", "message", "content", "phone", "number", "contact", "sender")
        listOf("active_reminders", "reminder_history").forEach { table ->
            db.openHelper.readableDatabase.query("PRAGMA table_info($table)").use { cursor ->
                while (cursor.moveToNext()) {
                    val col = cursor.getString(cursor.getColumnIndexOrThrow("name")).lowercase()
                    assertFalse("Unexpected sensitive column '$col' in $table", forbidden.any { col.contains(it) })
                }
            }
        }
    }
}
