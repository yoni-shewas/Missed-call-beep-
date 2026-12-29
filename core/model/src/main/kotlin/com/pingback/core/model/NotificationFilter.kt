package com.pingback.core.model

sealed class FilterDecision {
    data object Accept : FilterDecision()
    data object IgnoreSelf : FilterDecision()
    data object IgnoreNoise : FilterDecision()
    data object IgnoreUnmonitored : FilterDecision()
    data object IgnoreCategoryFiltered : FilterDecision()
}

object NotificationFilter {
    /**
     * Always evaluates discovery eligibility first (ignoring PingBack itself and
     * noisy ongoing/group-summary/foreground-service notifications) without
     * retaining any notification text.
     */
    fun shouldDiscover(signal: NotificationSignal): Boolean {
        if (signal.isSelf) return false
        if (signal.isOngoing || signal.isForegroundService || signal.isGroupSummary) return false
        return signal.packageName.isNotBlank() && signal.keyHash.isNotBlank()
    }

    fun evaluate(
        signal: NotificationSignal,
        trackedApp: TrackedApp?,
        effectiveRule: AppRule?,
        isProUnlocked: Boolean,
    ): FilterDecision {
        if (signal.isSelf) return FilterDecision.IgnoreSelf
        if (signal.isOngoing || signal.isForegroundService || signal.isGroupSummary) {
            return FilterDecision.IgnoreNoise
        }
        if (trackedApp == null || !trackedApp.isMonitored) {
            return FilterDecision.IgnoreUnmonitored
        }
        if (isProUnlocked && effectiveRule != null &&
            effectiveRule.allowedCategories.isNotEmpty() &&
            signal.category !in effectiveRule.allowedCategories
        ) {
            return FilterDecision.IgnoreCategoryFiltered
        }
        return FilterDecision.Accept
    }

    /**
     * Best-effort classification strictly from Android's standard notification
     * category string and coarse package hint — never inspecting content or titles.
     */
    fun classifyCategory(androidCategory: String?, packageName: String): NotificationCategory {
        return when (androidCategory) {
            "missed_call" -> NotificationCategory.MISSED_CALL
            "call" -> NotificationCategory.GENERAL
            "msg" -> NotificationCategory.MESSAGE
            "email" -> NotificationCategory.EMAIL
            else -> when {
                packageName.contains("dialer", ignoreCase = true) ||
                    packageName.contains("telecom", ignoreCase = true) ||
                    packageName.contains("phone", ignoreCase = true) -> NotificationCategory.GENERAL
                packageName.contains("mail", ignoreCase = true) ||
                    packageName.contains("outlook", ignoreCase = true) -> NotificationCategory.EMAIL
                packageName.contains("messaging", ignoreCase = true) ||
                    packageName.contains("whatsapp", ignoreCase = true) ||
                    packageName.contains("telegram", ignoreCase = true) ||
                    packageName.contains("signal", ignoreCase = true) ||
                    packageName.contains("mms", ignoreCase = true) -> NotificationCategory.MESSAGE
                else -> NotificationCategory.GENERAL
            }
        }
    }
}
