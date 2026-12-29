package com.pingback.core.model

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

sealed class ScheduleDecision {
    data class ScheduleAt(
        val triggerAtMs: Long,
        val status: ActiveReminderStatus,
    ) : ScheduleDecision()

    data object StopMaxAttempts : ScheduleDecision()
    data object HoldPaused : ScheduleDecision()
}

object ReminderPolicyEvaluator {
    private const val MIN_INTERVAL_MINUTES = 1
    private const val MAX_INTERVAL_MINUTES = 24 * 60
    private const val MIN_SNOOZE_MINUTES = 1

    /**
     * Computes the next reminder timestamp for a new or subsequent reminder event.
     * Respects global pause, per-app pause, maximum attempt limits, and quiet hours deferral.
     */
    fun computeNextSchedule(
        nowMs: Long,
        remindersSentSoFar: Int,
        rule: AppRule,
        globalPaused: Boolean,
        appPaused: Boolean,
        quietSchedules: List<QuietHoursSchedule>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): ScheduleDecision {
        if (globalPaused || appPaused) {
            return ScheduleDecision.HoldPaused
        }
        if (rule.maxAttempts > 0 && remindersSentSoFar >= rule.maxAttempts) {
            return ScheduleDecision.StopMaxAttempts
        }

        val intervalMs = rule.repeatIntervalMinutes
            .coerceIn(MIN_INTERVAL_MINUTES, MAX_INTERVAL_MINUTES) * 60_000L
        val candidateMs = nowMs + intervalMs

        val quietEnd = QuietHoursCalculator.activeWindowEnd(
            instant = Instant.ofEpochMilli(candidateMs),
            schedules = quietSchedules,
            zoneId = zoneId,
        )
        return if (quietEnd != null) {
            ScheduleDecision.ScheduleAt(
                triggerAtMs = quietEnd.toEpochMilli(),
                status = ActiveReminderStatus.DEFERRED_QUIET_HOURS,
            )
        } else {
            ScheduleDecision.ScheduleAt(
                triggerAtMs = candidateMs,
                status = ActiveReminderStatus.SCHEDULED,
            )
        }
    }

    /**
     * Computes snooze target timestamp. Explicit user snooze takes precedence over
     * the normal interval; if the snooze lands inside quiet hours, it defers past
     * quiet hours so user alerts remain respectful.
     */
    fun computeSnoozeTarget(
        nowMs: Long,
        snoozeMinutes: Int,
        quietSchedules: List<QuietHoursSchedule>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val clamped = snoozeMinutes.coerceIn(MIN_SNOOZE_MINUTES, MAX_INTERVAL_MINUTES)
        val candidateMs = nowMs + clamped * 60_000L
        val quietEnd = QuietHoursCalculator.activeWindowEnd(
            instant = Instant.ofEpochMilli(candidateMs),
            schedules = quietSchedules,
            zoneId = zoneId,
        )
        return quietEnd?.toEpochMilli() ?: candidateMs
    }

    fun shouldStopAfterDelivery(
        remindersSentAfterDelivery: Int,
        rule: AppRule,
    ): Boolean {
        if (rule.stopCondition == StopCondition.MANUAL_ONLY) return false
        return rule.maxAttempts > 0 && remindersSentAfterDelivery >= rule.maxAttempts
    }
}

object HistoryRetentionCalculator {
    /**
     * Returns the cutoff timestamp in epoch ms older than which history entries
     * should be deleted, or null if retention is KEEP_FOREVER.
     */
    fun cutoffEpochMs(nowMs: Long, retentionDays: Int): Long? {
        if (retentionDays <= 0) return null
        return nowMs - retentionDays * 86_400_000L
    }

    fun computeInsights(
        entries: List<HistoryEntry>,
        nowMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): ReminderInsights {
        if (entries.isEmpty()) return ReminderInsights()

        val sent = entries.count { it.eventType == HistoryEventType.REMINDER_SENT }
        val cleared = entries.count { it.eventType == HistoryEventType.CLEARED }
        val dismissed = entries.count { it.eventType == HistoryEventType.DISMISSED }
        val snoozed = entries.count { it.eventType == HistoryEventType.SNOOZED }

        val resolvedDurations = entries
            .filter { it.eventType == HistoryEventType.CLEARED || it.eventType == HistoryEventType.DISMISSED }
            .mapNotNull { entry ->
                val diff = entry.eventAtMs - entry.receivedAtMs
                if (diff >= 0L) diff / 60_000L else null
            }
        val avgClear = if (resolvedDurations.isNotEmpty()) {
            resolvedDurations.average().toInt()
        } else {
            null
        }

        val topApp = entries
            .groupingBy { it.appLabel }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key

        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        val dailyCounts = MutableList(7) { 0 }
        for (entry in entries) {
            if (entry.eventType != HistoryEventType.REMINDER_SENT) continue
            val day = Instant.ofEpochMilli(entry.eventAtMs).atZone(zoneId).toLocalDate()
            val daysAgo = ChronoUnit.DAYS.between(day, today).toInt()
            if (daysAgo in 0..6) {
                dailyCounts[6 - daysAgo] += 1
            }
        }

        return ReminderInsights(
            totalRemindersSent = sent,
            clearedCount = cleared,
            dismissedCount = dismissed,
            snoozedCount = snoozed,
            averageClearMinutes = avgClear,
            topAppLabel = topApp,
            dailySentLast7Days = dailyCounts,
        )
    }
}
