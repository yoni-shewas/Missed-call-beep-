package com.pingback.core.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainLogicTest {

    private val utc = ZoneId.of("UTC")

    @Test
    fun notificationKeyHasher_isDeterministicAndHidesRawText() {
        val raw = "0|com.example.chat|42|secret-phone-12345|10123"
        val h1 = NotificationKeyHasher.hashKey(raw)
        val h2 = NotificationKeyHasher.hashKey(raw)
        assertEquals(h1, h2)
        assertEquals(64, h1.length)
        assertFalse(h1.contains("secret-phone-12345"))
        assertNotEquals(h1, NotificationKeyHasher.hashKey("$raw-other"))
    }

    @Test
    fun notificationFilter_rejectsSelfOngoingAndUnmonitored() {
        val base = NotificationSignal(
            keyHash = "abc",
            packageName = "com.whatsapp",
            appLabel = "WhatsApp",
            category = NotificationCategory.MESSAGE,
            postedAtMs = 1_000L,
        )
        val monitored = TrackedApp(
            packageName = "com.whatsapp",
            appLabel = "WhatsApp",
            category = NotificationCategory.MESSAGE,
            isMonitored = true,
            isPaused = false,
            firstDetectedAtMs = 0L,
            lastNotificationAtMs = 1_000L,
        )

        assertEquals(FilterDecision.IgnoreSelf, NotificationFilter.evaluate(base.copy(isSelf = true), monitored, null, false))
        assertEquals(FilterDecision.IgnoreNoise, NotificationFilter.evaluate(base.copy(isOngoing = true), monitored, null, false))
        assertEquals(FilterDecision.IgnoreNoise, NotificationFilter.evaluate(base.copy(isGroupSummary = true), monitored, null, false))
        assertEquals(FilterDecision.IgnoreNoise, NotificationFilter.evaluate(base.copy(isForegroundService = true), monitored, null, false))
        assertEquals(FilterDecision.IgnoreUnmonitored, NotificationFilter.evaluate(base, null, null, false))
        assertEquals(FilterDecision.IgnoreUnmonitored, NotificationFilter.evaluate(base, monitored.copy(isMonitored = false), null, false))
        assertEquals(FilterDecision.Accept, NotificationFilter.evaluate(base, monitored, null, false))
    }

    @Test
    fun notificationFilter_appliesProCategoryFilter() {
        val signal = NotificationSignal(
            keyHash = "abc",
            packageName = "com.google.android.dialer",
            appLabel = "Phone",
            category = NotificationCategory.GENERAL,
            postedAtMs = 1_000L,
        )
        val app = TrackedApp("com.google.android.dialer", "Phone", NotificationCategory.MISSED_CALL, true, false, 0L, 0L)
        val rule = AppRule(
            packageName = app.packageName,
            allowedCategories = setOf(NotificationCategory.MISSED_CALL),
            useCustomRule = true,
        )
        assertEquals(FilterDecision.IgnoreCategoryFiltered, NotificationFilter.evaluate(signal, app, rule, isProUnlocked = true))
        assertEquals(FilterDecision.Accept, NotificationFilter.evaluate(signal, app, rule, isProUnlocked = false))
    }

    @Test
    fun notificationFilter_classifiesStandardCategoriesConservatively() {
        assertEquals(NotificationCategory.MISSED_CALL, NotificationFilter.classifyCategory("missed_call", "com.android.dialer"))
        assertEquals(NotificationCategory.MESSAGE, NotificationFilter.classifyCategory("msg", "com.example.chat"))
        assertEquals(NotificationCategory.EMAIL, NotificationFilter.classifyCategory("email", "com.example.mail"))
        assertEquals(NotificationCategory.GENERAL, NotificationFilter.classifyCategory(null, "com.example.unknown"))
    }

    @Test
    fun quietHours_handlesOvernightWeekdayWindow() {
        val schedule = QuietHoursSchedule(
            enabled = true,
            activeDays = setOf(
                DayOfWeek.MONDAY,
                DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY,
                DayOfWeek.FRIDAY,
            ),
            startMinuteOfDay = 22 * 60,
            endMinuteOfDay = 7 * 60,
        )
        // Tuesday Dec 29, 2026 23:15 UTC -> inside quiet hours until Wed 07:00 UTC
        val tuesdayNight = LocalDateTime.of(2026, 12, 29, 23, 15).atZone(utc).toInstant()
        val end = QuietHoursCalculator.activeWindowEnd(tuesdayNight, listOf(schedule), utc)
        assertNotNull(end)
        assertEquals(LocalDateTime.of(2026, 12, 30, 7, 0).atZone(utc).toInstant(), end)

        // Saturday 02:30 UTC belongs to Friday night's overnight window!
        val satEarly = LocalDateTime.of(2026, 12, 26, 2, 30).atZone(utc).toInstant()
        assertTrue(QuietHoursCalculator.isInQuietHours(satEarly, listOf(schedule), utc))

        // Saturday 23:00 UTC is NOT in weekday quiet hours
        val satNight = LocalDateTime.of(2026, 12, 26, 23, 0).atZone(utc).toInstant()
        assertFalse(QuietHoursCalculator.isInQuietHours(satNight, listOf(schedule), utc))

        // Daytime same-day window 13:00 - 15:00
        val midday = QuietHoursSchedule(
            enabled = true,
            activeDays = setOf(DayOfWeek.MONDAY),
            startMinuteOfDay = 13 * 60,
            endMinuteOfDay = 15 * 60,
        )
        assertTrue(QuietHoursCalculator.isInQuietHours(LocalDateTime.of(2026, 12, 28, 13, 30).atZone(utc).toInstant(), listOf(midday), utc))
        assertFalse(QuietHoursCalculator.isInQuietHours(LocalDateTime.of(2026, 12, 28, 15, 0).atZone(utc).toInstant(), listOf(midday), utc))
    }

    @Test
    fun quietHours_nextQuietPeriodPreview() {
        val schedule = QuietHoursSchedule(
            enabled = true,
            activeDays = setOf(DayOfWeek.TUESDAY),
            startMinuteOfDay = 22 * 60,
            endMinuteOfDay = 7 * 60,
        )
        val now = LocalDateTime.of(2026, 12, 29, 10, 42).atZone(utc).toInstant()
        val window = QuietHoursCalculator.nextQuietPeriod(now, schedule, utc)
        assertNotNull(window)
        assertEquals("Tonight · 22:00–07:00", QuietHoursCalculator.formatWindowHeading(window!!, LocalDate.of(2026, 12, 29)))

        val daytime = QuietHoursSchedule(
            enabled = true,
            activeDays = setOf(DayOfWeek.TUESDAY),
            startMinuteOfDay = 13 * 60,
            endMinuteOfDay = 15 * 60,
        )
        val daytimeWindow = QuietHoursCalculator.nextQuietPeriod(now, daytime, utc)
        assertNotNull(daytimeWindow)
        assertEquals("Today · 13:00–15:00", QuietHoursCalculator.formatWindowHeading(daytimeWindow!!, LocalDate.of(2026, 12, 29)))
    }

    @Test
    fun quietHours_overlappingWindowsUseLatestEnd() {
        val w1 = QuietHoursSchedule(
            id = 1L,
            enabled = true,
            activeDays = setOf(DayOfWeek.TUESDAY),
            startMinuteOfDay = 22 * 60,
            endMinuteOfDay = 6 * 60,
        )
        val w2 = QuietHoursSchedule(
            id = 2L,
            enabled = true,
            activeDays = setOf(DayOfWeek.TUESDAY),
            startMinuteOfDay = 23 * 60,
            endMinuteOfDay = 8 * 60,
            isPrimary = false,
        )
        val late = LocalDateTime.of(2026, 12, 29, 23, 30).atZone(utc).toInstant()
        val end = QuietHoursCalculator.activeWindowEnd(late, listOf(w1, w2), utc)
        assertEquals(LocalDateTime.of(2026, 12, 30, 8, 0).atZone(utc).toInstant(), end)
    }

    @Test
    fun userPreferences_effectiveRuleFallsBackUnlessCustom() {
        val prefs = UserPreferences(
            defaultRepeatIntervalMinutes = 10,
            defaultMaxAttempts = 4,
            defaultSoundProfile = SoundProfile.CLASSIC_BEEP,
            defaultSnoozeDurationMinutes = 20,
        )
        val nonCustom = AppRule("com.whatsapp", repeatIntervalMinutes = 2, useCustomRule = false)
        assertEquals(10, prefs.toEffectiveRule(nonCustom, "com.whatsapp").repeatIntervalMinutes)
        assertEquals(SoundProfile.CLASSIC_BEEP, prefs.toEffectiveRule(nonCustom, "com.whatsapp").soundProfile)

        val custom = AppRule("com.whatsapp", repeatIntervalMinutes = 3, maxAttempts = 2, useCustomRule = true)
        assertEquals(3, prefs.toEffectiveRule(custom, "com.whatsapp").repeatIntervalMinutes)
        assertFalse(ReminderPolicyEvaluator.shouldStopAfterDelivery(5, custom.copy(stopCondition = StopCondition.MANUAL_ONLY)))
    }

    @Test
    fun reminderPolicy_schedulesDefersPausesAndStopsAtMax() {
        val rule = AppRule("com.whatsapp", repeatIntervalMinutes = 5, maxAttempts = 3, useCustomRule = true)
        val t = LocalDateTime.of(2026, 12, 29, 10, 0).atZone(utc).toInstant().toEpochMilli()

        val normal = ReminderPolicyEvaluator.computeNextSchedule(t, 0, rule, false, false, emptyList(), utc)
        assertEquals(ScheduleDecision.ScheduleAt(t + 5 * 60_000L, ActiveReminderStatus.SCHEDULED), normal)

        assertEquals(
            ScheduleDecision.HoldPaused,
            ReminderPolicyEvaluator.computeNextSchedule(t, 0, rule, true, false, emptyList(), utc),
        )
        assertEquals(
            ScheduleDecision.HoldPaused,
            ReminderPolicyEvaluator.computeNextSchedule(t, 0, rule, false, true, emptyList(), utc),
        )
        assertEquals(
            ScheduleDecision.StopMaxAttempts,
            ReminderPolicyEvaluator.computeNextSchedule(t, 3, rule, false, false, emptyList(), utc),
        )

        val quiet = QuietHoursSchedule(
            enabled = true,
            activeDays = DayOfWeek.entries.toSet(),
            startMinuteOfDay = 22 * 60,
            endMinuteOfDay = 7 * 60,
        )
        val lateMs = LocalDateTime.of(2026, 12, 29, 21, 58).atZone(utc).toInstant().toEpochMilli()
        val deferred = ReminderPolicyEvaluator.computeNextSchedule(lateMs, 0, rule, false, false, listOf(quiet), utc)
        assertEquals(
            ScheduleDecision.ScheduleAt(
                LocalDateTime.of(2026, 12, 30, 7, 0).atZone(utc).toInstant().toEpochMilli(),
                ActiveReminderStatus.DEFERRED_QUIET_HOURS,
            ),
            deferred,
        )
    }

    @Test
    fun reminderPolicy_snoozeDefersOutOfQuietHours() {
        val quiet = QuietHoursSchedule(
            enabled = true,
            activeDays = DayOfWeek.entries.toSet(),
            startMinuteOfDay = 22 * 60,
            endMinuteOfDay = 7 * 60,
        )
        val lateMs = LocalDateTime.of(2026, 12, 29, 21, 50).atZone(utc).toInstant().toEpochMilli()
        val target = ReminderPolicyEvaluator.computeSnoozeTarget(lateMs, 15, listOf(quiet), utc)
        assertEquals(LocalDateTime.of(2026, 12, 30, 7, 0).atZone(utc).toInstant().toEpochMilli(), target)
    }

    @Test
    fun historyRetention_cutoffAndInsights() {
        val now = LocalDateTime.of(2026, 12, 29, 12, 0).atZone(utc).toInstant().toEpochMilli()
        assertNull(HistoryRetentionCalculator.cutoffEpochMs(now, -1))
        assertEquals(now - 7 * 86_400_000L, HistoryRetentionCalculator.cutoffEpochMs(now, 7))

        val entries = listOf(
            HistoryEntry(1, "r1", "com.whatsapp", "WhatsApp", NotificationCategory.MESSAGE, HistoryEventType.REMINDER_SENT, 1, now - 20 * 60_000L, now - 15 * 60_000L),
            HistoryEntry(2, "r1", "com.whatsapp", "WhatsApp", NotificationCategory.MESSAGE, HistoryEventType.CLEARED, 1, now - 20 * 60_000L, now - 10 * 60_000L),
            HistoryEntry(3, "r2", "com.google.android.gm", "Gmail", NotificationCategory.EMAIL, HistoryEventType.DISMISSED, 0, now - 30 * 60_000L, now - 10 * 60_000L),
        )
        val insights = HistoryRetentionCalculator.computeInsights(entries, now, utc)
        assertEquals(1, insights.totalRemindersSent)
        assertEquals(1, insights.clearedCount)
        assertEquals(1, insights.dismissedCount)
        assertEquals(15, insights.averageClearMinutes)
        assertEquals("WhatsApp", insights.topAppLabel)
        assertEquals(1, insights.dailySentLast7Days.last())
    }

    @Test
    fun backdropEnums_resolveDefaultsAndKnownIds() {
        assertEquals(BackgroundPatternStyle.HARMONIC, BackgroundPatternStyle.fromId(null))
        assertEquals(BackgroundPatternStyle.HARMONIC, BackgroundPatternStyle.fromId("unknown"))
        assertEquals(BackgroundPatternStyle.FIBONACCI, BackgroundPatternStyle.fromId("fibonacci"))
        assertEquals(BackgroundPatternStyle.LISSAJOUS, BackgroundPatternStyle.fromId("lissajous"))
        assertEquals(BackgroundPatternStyle.MINIMAL, BackgroundPatternStyle.fromId("minimal"))

        assertEquals(PatternIntensity.BALANCED, PatternIntensity.fromId(null))
        assertEquals(PatternIntensity.SUBTLE, PatternIntensity.fromId("subtle"))
        assertEquals(PatternIntensity.ARTISTIC, PatternIntensity.fromId("artistic"))
    }

    @Test
    fun quietHours_emptyDaysNeverActiveAndSummariesFormatCorrectly() {
        val empty = QuietHoursSchedule(enabled = true, activeDays = emptySet())
        val now = LocalDateTime.of(2026, 12, 29, 23, 0).atZone(utc).toInstant()
        assertFalse(QuietHoursCalculator.isInQuietHours(now, listOf(empty), utc))
        assertNull(QuietHoursCalculator.nextQuietPeriod(now, empty, utc))
        assertEquals("No days", QuietHoursCalculator.summarizeDays(emptySet()))
        assertEquals("Off", QuietHoursCalculator.formatSummaryLine(empty))

        val weekdays = setOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
        )
        val weekends = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
        assertEquals("Weekdays", QuietHoursCalculator.summarizeDays(weekdays))
        assertEquals("Weekends", QuietHoursCalculator.summarizeDays(weekends))
        assertEquals("Every day", QuietHoursCalculator.summarizeDays(DayOfWeek.entries.toSet()))
        assertEquals("Weekdays · 22:00–07:00", QuietHoursCalculator.formatSummaryLine(empty.copy(activeDays = weekdays)))
    }

    @Test
    fun reminderPolicy_clampsIntervalsAndSupportsUnlimitedAttempts() {
        val t = LocalDateTime.of(2026, 12, 29, 10, 0).atZone(utc).toInstant().toEpochMilli()
        val zeroInterval = AppRule("com.app", repeatIntervalMinutes = 0, maxAttempts = 0, useCustomRule = true)
        assertEquals(
            ScheduleDecision.ScheduleAt(t + 60_000L, ActiveReminderStatus.SCHEDULED),
            ReminderPolicyEvaluator.computeNextSchedule(t, 99, zeroInterval, false, false, emptyList(), utc),
        )
        val hugeInterval = AppRule("com.app", repeatIntervalMinutes = 9_999, maxAttempts = 0, useCustomRule = true)
        assertEquals(
            ScheduleDecision.ScheduleAt(t + 24 * 60 * 60_000L, ActiveReminderStatus.SCHEDULED),
            ReminderPolicyEvaluator.computeNextSchedule(t, 0, hugeInterval, false, false, emptyList(), utc),
        )
    }

    @Test
    fun historyRetention_insightsExcludeEntriesOlderThan7DaysAndHandleEmpty() {
        val now = LocalDateTime.of(2026, 12, 29, 12, 0).atZone(utc).toInstant().toEpochMilli()
        assertEquals(ReminderInsights(), HistoryRetentionCalculator.computeInsights(emptyList(), now, utc))

        val entries = listOf(
            HistoryEntry(1, "old", "com.a", "App A", NotificationCategory.GENERAL, HistoryEventType.REMINDER_SENT, 1, now - 10 * 86_400_000L, now - 9 * 86_400_000L),
            HistoryEntry(2, "day0", "com.a", "App A", NotificationCategory.GENERAL, HistoryEventType.REMINDER_SENT, 1, now - 60_000L, now - 30_000L),
            HistoryEntry(3, "day6", "com.a", "App A", NotificationCategory.GENERAL, HistoryEventType.REMINDER_SENT, 1, now - 6 * 86_400_000L, now - 6 * 86_400_000L),
        )
        val insights = HistoryRetentionCalculator.computeInsights(entries, now, utc)
        assertEquals(3, insights.totalRemindersSent)
        assertEquals(listOf(1, 0, 0, 0, 0, 0, 1), insights.dailySentLast7Days)
    }

    @Test
    fun quietHours_formats12HourAnd24HourSystemTime() {
        val schedule = QuietHoursSchedule(
            enabled = true,
            activeDays = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY),
            startMinuteOfDay = 22 * 60,
            endMinuteOfDay = 7 * 60,
        )
        assertEquals("22:00", QuietHoursCalculator.formatMinuteOfDay(22 * 60, is24Hour = true))
        assertEquals("10:00 PM", QuietHoursCalculator.formatMinuteOfDay(22 * 60, is24Hour = false))
        assertEquals("7:00 AM", QuietHoursCalculator.formatMinuteOfDay(7 * 60, is24Hour = false))
        assertTrue(QuietHoursCalculator.formatSummaryLine(schedule, is24Hour = false).contains("10:00 PM–7:00 AM"))
    }
}
