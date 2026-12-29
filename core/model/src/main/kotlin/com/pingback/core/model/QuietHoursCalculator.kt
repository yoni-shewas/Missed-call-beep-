package com.pingback.core.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class QuietPeriodWindow(
    val start: ZonedDateTime,
    val end: ZonedDateTime,
)

object QuietHoursCalculator {

    private val timeFormatter24 = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    private val timeFormatter12 = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    private val dateFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())

    fun timeFormatter(is24Hour: Boolean): DateTimeFormatter =
        if (is24Hour) timeFormatter24 else timeFormatter12

    fun formatInstant(
        instant: Instant,
        zoneId: ZoneId = ZoneId.systemDefault(),
        is24Hour: Boolean = true,
    ): String = instant.atZone(zoneId).format(timeFormatter(is24Hour))

    fun formatEpochMs(
        epochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        is24Hour: Boolean = true,
    ): String = formatInstant(Instant.ofEpochMilli(epochMs), zoneId, is24Hour)

    /**
     * Checks whether [instant] falls inside any enabled schedule in [schedules].
     * For overnight schedules (end <= start), an interval starting on day D
     * runs from D@start until (D+1)@end.
     */
    fun isInQuietHours(
        instant: Instant,
        schedules: List<QuietHoursSchedule>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Boolean = activeWindowEnd(instant, schedules, zoneId) != null

    /**
     * If [instant] is inside one or more enabled quiet hours schedules, returns
     * the latest end instant so reminders defer until all overlapping windows end.
     */
    fun activeWindowEnd(
        instant: Instant,
        schedules: List<QuietHoursSchedule>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Instant? {
        val enabled = schedules.filter { it.enabled && it.activeDays.isNotEmpty() }
        if (enabled.isEmpty()) return null

        val zdt = instant.atZone(zoneId)
        val today = zdt.toLocalDate()
        val yesterday = today.minusDays(1)
        val minuteOfDay = zdt.hour * 60 + zdt.minute

        var latestEnd: Instant? = null
        for (schedule in enabled) {
            val endForMatch: ZonedDateTime? = if (!schedule.spansMidnight) {
                if (today.dayOfWeek in schedule.activeDays &&
                    minuteOfDay >= schedule.startMinuteOfDay &&
                    minuteOfDay < schedule.endMinuteOfDay
                ) {
                    LocalDateTime.of(today, minuteToLocalTime(schedule.endMinuteOfDay)).atZone(zoneId)
                } else {
                    null
                }
            } else {
                when {
                    today.dayOfWeek in schedule.activeDays && minuteOfDay >= schedule.startMinuteOfDay -> {
                        LocalDateTime.of(today.plusDays(1), minuteToLocalTime(schedule.endMinuteOfDay)).atZone(zoneId)
                    }
                    yesterday.dayOfWeek in schedule.activeDays && minuteOfDay < schedule.endMinuteOfDay -> {
                        LocalDateTime.of(today, minuteToLocalTime(schedule.endMinuteOfDay)).atZone(zoneId)
                    }
                    else -> null
                }
            }

            if (endForMatch != null) {
                val endInstant = endForMatch.toInstant()
                if (latestEnd == null || endInstant.isAfter(latestEnd)) {
                    latestEnd = endInstant
                }
            }
        }
        return latestEnd
    }

    /**
     * Computes the current or next upcoming quiet period window for UI preview.
     */
    fun nextQuietPeriod(
        now: Instant,
        schedule: QuietHoursSchedule,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): QuietPeriodWindow? {
        if (schedule.activeDays.isEmpty()) return null
        val zdt = now.atZone(zoneId)
        val today = zdt.toLocalDate()
        val startTime = minuteToLocalTime(schedule.startMinuteOfDay)
        val endTime = minuteToLocalTime(schedule.endMinuteOfDay)

        // Check if currently inside yesterday's overnight window
        if (schedule.spansMidnight) {
            val yesterday = today.minusDays(1)
            if (yesterday.dayOfWeek in schedule.activeDays) {
                val start = LocalDateTime.of(yesterday, startTime).atZone(zoneId)
                val end = LocalDateTime.of(today, endTime).atZone(zoneId)
                if (!now.isBefore(start.toInstant()) && now.isBefore(end.toInstant())) {
                    return QuietPeriodWindow(start, end)
                }
            }
        }

        // Look ahead up to 7 days
        for (offset in 0..7) {
            val date = today.plusDays(offset.toLong())
            if (date.dayOfWeek !in schedule.activeDays) continue
            val start = LocalDateTime.of(date, startTime).atZone(zoneId)
            val endDate = if (schedule.spansMidnight) date.plusDays(1) else date
            val end = LocalDateTime.of(endDate, endTime).atZone(zoneId)
            if (end.toInstant().isAfter(now)) {
                return QuietPeriodWindow(start, end)
            }
        }
        return null
    }

    fun formatMinuteOfDay(minuteOfDay: Int, is24Hour: Boolean = true): String =
        minuteToLocalTime(minuteOfDay).format(timeFormatter(is24Hour))

    fun minuteToLocalTime(minuteOfDay: Int): LocalTime {
        val clamped = ((minuteOfDay % 1440) + 1440) % 1440
        return LocalTime.of(clamped / 60, clamped % 60)
    }

    fun summarizeDays(days: Set<DayOfWeek>): String {
        val weekdays = setOf(
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
        )
        val weekends = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
        return when {
            days.isEmpty() -> "No days"
            days.size == 7 -> "Every day"
            days == weekdays -> "Weekdays"
            days == weekends -> "Weekends"
            else -> orderedDays.filter { it in days }
                .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
        }
    }

    fun formatSummaryLine(schedule: QuietHoursSchedule, is24Hour: Boolean = true): String {
        if (!schedule.enabled || schedule.activeDays.isEmpty()) return "Off"
        val days = summarizeDays(schedule.activeDays)
        val start = formatMinuteOfDay(schedule.startMinuteOfDay, is24Hour)
        val end = formatMinuteOfDay(schedule.endMinuteOfDay, is24Hour)
        return "$days · $start–$end"
    }

    fun formatWindowHeading(
        window: QuietPeriodWindow,
        today: LocalDate,
        is24Hour: Boolean = true,
    ): String {
        val startDate = window.start.toLocalDate()
        val fmt = timeFormatter(is24Hour)
        val startLabel = window.start.format(fmt)
        val endLabel = window.end.format(fmt)
        val dayPrefix = when (startDate) {
            today -> if (window.start.hour >= 17 || window.end.toLocalDate().isAfter(startDate)) {
                "Tonight"
            } else {
                "Today"
            }
            today.plusDays(1) -> "Tomorrow"
            else -> startDate.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
        }
        return "$dayPrefix · $startLabel–$endLabel"
    }

    fun formatWindowRange(window: QuietPeriodWindow): String {
        val startStr = window.start.format(dateFormatter)
        val endStr = window.end.format(dateFormatter)
        return if (startStr == endStr) startStr else "$startStr → $endStr"
    }

    val orderedDays: List<DayOfWeek> = listOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
        DayOfWeek.SATURDAY,
        DayOfWeek.SUNDAY,
    )
}
