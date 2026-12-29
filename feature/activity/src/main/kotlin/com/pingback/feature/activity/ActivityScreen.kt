package com.pingback.feature.activity

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.pingback.core.designsystem.components.AppIconTile
import com.pingback.core.designsystem.components.PingBackBackdropVariant
import com.pingback.core.designsystem.components.PingBackCard
import com.pingback.core.designsystem.components.PingBackDivider
import com.pingback.core.designsystem.components.PingBackHighlightCard
import com.pingback.core.designsystem.components.PingBackInfoBanner
import com.pingback.core.designsystem.components.PingBackOutlinedPillButton
import com.pingback.core.designsystem.components.PingBackRootHeader
import com.pingback.core.designsystem.components.PingBackScreenCanvas
import com.pingback.core.designsystem.components.PingBackSectionHeader
import com.pingback.core.designsystem.components.PingBackTonalPillButton
import com.pingback.core.designsystem.components.rememberIs24HourFormat
import com.pingback.core.designsystem.theme.PingBackTheme
import com.pingback.core.model.ActiveReminder
import com.pingback.core.model.ActiveReminderStatus
import com.pingback.core.model.BillingRepository
import com.pingback.core.model.HistoryEntry
import com.pingback.core.model.HistoryEventType
import com.pingback.core.model.HistoryRetentionCalculator
import com.pingback.core.model.MonitoringRepository
import com.pingback.core.model.QuietHoursCalculator
import com.pingback.core.model.ReminderEngine
import com.pingback.core.model.ReminderInsights
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ActivityTab { ACTIVE, HISTORY }

data class ActivityUiState(
    val selectedTab: ActivityTab = ActivityTab.ACTIVE,
    val activeReminders: List<ActiveReminder> = emptyList(),
    val earlierToday: List<HistoryEntry> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val insights: ReminderInsights = ReminderInsights(),
    val isProUnlocked: Boolean = false,
)

@HiltViewModel
class ActivityViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val repository: MonitoringRepository,
    private val reminderEngine: ReminderEngine,
    billingRepository: BillingRepository,
) : ViewModel() {

    private val initialFromNav = savedStateHandle.get<String>("tab")
        ?.let { name -> runCatching { ActivityTab.valueOf(name) }.getOrNull() }
        ?: ActivityTab.ACTIVE

    private val tab = MutableStateFlow(
        savedStateHandle.get<String>("selected_activity_tab")
            ?.let { name -> runCatching { ActivityTab.valueOf(name) }.getOrNull() }
            ?: initialFromNav,
    )
    private var lastAppliedNavTab: ActivityTab? = initialFromNav

    val uiState: StateFlow<ActivityUiState> = combine(
        tab,
        repository.observeActiveReminders(),
        repository.observeHistory(limit = 200),
        billingRepository.proState,
    ) { selectedTab, active, history, pro ->
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val earlierToday = history.filter { entry ->
            (entry.eventType == HistoryEventType.CLEARED || entry.eventType == HistoryEventType.DISMISSED) &&
                Instant.ofEpochMilli(entry.eventAtMs).atZone(zone).toLocalDate() == today
        }.take(4)

        ActivityUiState(
            selectedTab = selectedTab,
            activeReminders = active,
            earlierToday = earlierToday,
            history = history,
            insights = HistoryRetentionCalculator.computeInsights(
                entries = history,
                nowMs = System.currentTimeMillis(),
                zoneId = zone,
            ),
            isProUnlocked = pro.isProUnlocked,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ActivityUiState(),
    )

    fun selectTab(newTab: ActivityTab) {
        tab.value = newTab
        savedStateHandle["selected_activity_tab"] = newTab.name
    }

    fun applyInitialTabIfNew(navTab: ActivityTab) {
        if (lastAppliedNavTab != navTab) {
            lastAppliedNavTab = navTab
            selectTab(navTab)
        }
    }

    fun snooze(reminderId: String) {
        viewModelScope.launch {
            reminderEngine.snoozeReminder(reminderId)
        }
    }

    fun dismiss(reminderId: String) {
        viewModelScope.launch {
            reminderEngine.dismissReminder(reminderId)
        }
    }

    fun snoozeAll() {
        val ids = uiState.value.activeReminders.map { it.id }
        viewModelScope.launch {
            ids.forEach { reminderEngine.snoozeReminder(it) }
        }
    }

    fun dismissAll() {
        val ids = uiState.value.activeReminders.map { it.id }
        viewModelScope.launch {
            ids.forEach { reminderEngine.dismissReminder(it) }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }
}

@Composable
fun ActivityRoute(
    initialTab: ActivityTab = ActivityTab.ACTIVE,
    onOpenPro: () -> Unit,
    viewModel: ActivityViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    androidx.compose.runtime.LaunchedEffect(initialTab) {
        viewModel.applyInitialTabIfNew(initialTab)
    }

    ActivityScreen(
        state = state,
        onSelectTab = viewModel::selectTab,
        onSnooze = viewModel::snooze,
        onDismiss = viewModel::dismiss,
        onSnoozeAll = viewModel::snoozeAll,
        onDismissAll = viewModel::dismissAll,
        onClearHistory = viewModel::clearHistory,
        onOpenPro = onOpenPro,
    )
}

@Composable
fun ActivityScreen(
    state: ActivityUiState,
    onSelectTab: (ActivityTab) -> Unit,
    onSnooze: (String) -> Unit,
    onDismiss: (String) -> Unit,
    onClearHistory: () -> Unit,
    onOpenPro: () -> Unit,
    onSnoozeAll: () -> Unit = {},
    onDismissAll: () -> Unit = {},
) {
    var confirmClear by remember { mutableStateOf(false) }
    var confirmDismissAll by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    PingBackScreenCanvas(variant = PingBackBackdropVariant.TIMELINE) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        PingBackRootHeader(
            title = "Activity",
            subtitle = "See what's pending and what's been cleared.",
        )

        Spacer(Modifier.height(16.dp))

        // Segmented Pill Bar matching Activity · Light/Dark.png
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            shape = CircleShape,
            color = PingBackTheme.colors.surfaceSubtle,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp),
            ) {
                SegmentedItem(
                    label = "Active · ${state.activeReminders.size}",
                    selected = state.selectedTab == ActivityTab.ACTIVE,
                    onClick = { onSelectTab(ActivityTab.ACTIVE) },
                    modifier = Modifier.weight(1f),
                )
                SegmentedItem(
                    label = "History",
                    selected = state.selectedTab == ActivityTab.HISTORY,
                    onClick = { onSelectTab(ActivityTab.HISTORY) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        AnimatedContent(
            targetState = state.selectedTab,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "activityTab",
        ) { currentTab ->
            Column {
                if (currentTab == ActivityTab.ACTIVE) {
                    ActiveTabContent(
                        activeReminders = state.activeReminders,
                        earlierToday = state.earlierToday,
                        onSnooze = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSnooze(it)
                        },
                        onDismiss = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDismiss(it)
                        },
                        onSnoozeAll = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSnoozeAll()
                        },
                        onRequestDismissAll = { confirmDismissAll = true },
                    )
                } else {
                    HistoryTabContent(
                        history = state.history,
                        insights = state.insights,
                        isProUnlocked = state.isProUnlocked,
                        onRequestClear = { confirmClear = true },
                        onOpenPro = onOpenPro,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        PingBackInfoBanner(
            text = "Only app names, times and reminder status are shown here.",
            icon = Icons.Outlined.Lock,
        )
        Spacer(Modifier.height(20.dp))
    }
    }

    if (confirmDismissAll) {
        AlertDialog(
            onDismissRequest = { confirmDismissAll = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Dismiss all active reminders?") },
            text = { Text("All ${state.activeReminders.size} pending reminders will be stopped and logged as dismissed.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDismissAll = false
                        onDismissAll()
                    },
                ) {
                    Text("Dismiss all", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDismissAll = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Clear reminder history?") },
            text = { Text("This deletes all past reminder log entries stored on this device. Active reminders are not affected.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        onClearHistory()
                    },
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun SegmentedItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxSize()
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (selected) PingBackTheme.colors.highlightCardBackground else PingBackTheme.colors.surfaceSubtle,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ActiveTabContent(
    activeReminders: List<ActiveReminder>,
    earlierToday: List<HistoryEntry>,
    onSnooze: (String) -> Unit,
    onDismiss: (String) -> Unit,
    onSnoozeAll: () -> Unit,
    onRequestDismissAll: () -> Unit,
) {
    val timeFormatter = QuietHoursCalculator.timeFormatter(rememberIs24HourFormat())

    PingBackSectionHeader(
        title = "Needs attention",
        trailingText = "${activeReminders.size} active",
    )
    if (activeReminders.size >= 2) {
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PingBackTonalPillButton(
                text = "Snooze all",
                leadingIcon = Icons.Outlined.Schedule,
                onClick = onSnoozeAll,
                height = 38.dp,
                modifier = Modifier.weight(1f),
            )
            PingBackOutlinedPillButton(
                text = "Dismiss all",
                leadingIcon = Icons.Outlined.Close,
                onClick = onRequestDismissAll,
                height = 38.dp,
                modifier = Modifier.weight(1f),
            )
        }
    }
    Spacer(Modifier.height(10.dp))

    if (activeReminders.isEmpty()) {
        PingBackCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Outlined.NotificationsNone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "All caught up",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Pending reminders for monitored apps will appear here with Snooze and Dismiss actions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            activeReminders.forEach { reminder ->
                val receivedText = Instant.ofEpochMilli(reminder.receivedAtMs)
                    .atZone(ZoneId.systemDefault())
                    .format(timeFormatter)
                val statusLabel = when (reminder.status) {
                    ActiveReminderStatus.SNOOZED -> {
                        val until = reminder.snoozedUntilMs?.let {
                            Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(timeFormatter)
                        }
                        if (until != null) "Snoozed until $until" else "Snoozed"
                    }
                    ActiveReminderStatus.DEFERRED_QUIET_HOURS -> {
                        val next = reminder.nextReminderAtMs?.let {
                            Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(timeFormatter)
                        }
                        if (next != null) "After quiet hours ($next)" else "Quiet hours active"
                    }
                    ActiveReminderStatus.PAUSED -> "Paused"
                    ActiveReminderStatus.MAX_REACHED -> "Limit reached"
                    ActiveReminderStatus.SCHEDULED -> {
                        val next = reminder.nextReminderAtMs?.let {
                            Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(timeFormatter)
                        }
                        if (next != null) "Next at $next" else "Scheduled"
                    }
                }
                val sentWord = if (reminder.remindersSent == 1) "reminder" else "reminders"

                PingBackCard(shape = RoundedCornerShape(20.dp)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppIconTile(
                                packageName = reminder.packageName,
                                category = reminder.category,
                                size = 38.dp,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = reminder.appLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Received at $receivedText",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "${reminder.remindersSent} $sentWord sent",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Spacer(Modifier.height(12.dp))
                        PingBackDivider()
                        Spacer(Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            PingBackTonalPillButton(
                                text = "Snooze",
                                leadingIcon = Icons.Outlined.Schedule,
                                onClick = { onSnooze(reminder.id) },
                                modifier = Modifier.weight(1f),
                            )
                            PingBackOutlinedPillButton(
                                text = "Dismiss",
                                leadingIcon = Icons.Outlined.Close,
                                onClick = { onDismiss(reminder.id) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }

    if (earlierToday.isNotEmpty()) {
        Spacer(Modifier.height(22.dp))
        PingBackSectionHeader(title = "Earlier today")
        Spacer(Modifier.height(10.dp))
        PingBackCard(shape = RoundedCornerShape(20.dp)) {
            earlierToday.forEachIndexed { idx, entry ->
                if (idx > 0) PingBackDivider()
                HistoryRow(entry = entry, timeFormatter = timeFormatter)
            }
        }
    }
}

@Composable
private fun HistoryTabContent(
    history: List<HistoryEntry>,
    insights: ReminderInsights,
    isProUnlocked: Boolean,
    onRequestClear: () -> Unit,
    onOpenPro: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val timeFormatter = QuietHoursCalculator.timeFormatter(rememberIs24HourFormat())

    // Local Reminder Insights Card (Pro)
    if (history.isNotEmpty()) {
        if (isProUnlocked) {
            PingBackHighlightCard(shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Insights,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "ON-DEVICE INSIGHTS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        InsightStat("${insights.totalRemindersSent}", "Sent")
                        InsightStat("${insights.clearedCount}", "Cleared")
                        InsightStat(insights.averageClearMinutes?.let { "${it}m" } ?: "--", "Avg clear")
                        InsightStat(insights.topAppLabel?.take(9) ?: "--", "Top app")
                    }
                    Spacer(Modifier.height(12.dp))
                    MiniBarChart(counts = insights.dailySentLast7Days)
                }
            }
        } else {
            PingBackHighlightCard(
                shape = RoundedCornerShape(18.dp),
                onClick = onOpenPro,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Insights,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Reminder insights · Pro",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "See 7-day trends computed privately on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
    }

    if (history.isEmpty()) {
        PingBackCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "History is empty",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Reminder deliveries, snoozes, and cleared alerts appear here locally.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    } else {
        val grouped = history.groupBy { entry ->
            Instant.ofEpochMilli(entry.eventAtMs).atZone(zone).toLocalDate()
        }
        grouped.entries.forEachIndexed { groupIdx, (date, entries) ->
            val heading = when (ChronoUnit.DAYS.between(date, today)) {
                0L -> "Today"
                1L -> "Yesterday"
                else -> date.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault()))
            }
            PingBackSectionHeader(
                title = heading,
                trailingText = if (groupIdx == 0) "Clear" else null,
                onTrailingClick = if (groupIdx == 0) onRequestClear else null,
            )
            Spacer(Modifier.height(10.dp))
            PingBackCard(shape = RoundedCornerShape(20.dp)) {
                entries.forEachIndexed { idx, entry ->
                    if (idx > 0) PingBackDivider()
                    HistoryRow(entry = entry, timeFormatter = timeFormatter)
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun HistoryRow(
    entry: HistoryEntry,
    timeFormatter: DateTimeFormatter,
) {
    val eventTime = Instant.ofEpochMilli(entry.eventAtMs)
        .atZone(ZoneId.systemDefault())
        .format(timeFormatter)
    val sentWord = if (entry.remindersSent == 1) "reminder" else "reminders"
    val eventLabel = when (entry.eventType) {
        HistoryEventType.REMINDER_SENT -> "Reminder sent"
        HistoryEventType.SNOOZED -> {
            val until = entry.snoozedUntilMs?.let {
                Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(timeFormatter)
            }
            if (until != null) "Snoozed until $until" else "Snoozed"
        }
        HistoryEventType.CLEARED -> "Cleared"
        HistoryEventType.DISMISSED -> "Dismissed"
        HistoryEventType.MAX_REACHED -> "Limit reached"
    }
    val subtitle = if (entry.remindersSent > 0 && entry.eventType != HistoryEventType.REMINDER_SENT) {
        "$eventLabel · ${entry.remindersSent} $sentWord sent"
    } else {
        eventLabel
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIconTile(
            packageName = entry.packageName,
            category = entry.category,
            size = 38.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.appLabel,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = eventTime,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFeatureSettings = "tnum",
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun InsightStat(value: String, label: String) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MiniBarChart(counts: List<Int>) {
    val maxVal = (counts.maxOrNull() ?: 1).coerceAtLeast(1)
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp),
    ) {
        val step = size.width / counts.size
        val barWidth = step * 0.45f
        counts.forEachIndexed { i, count ->
            val x = i * step + (step - barWidth) / 2f
            drawRoundRect(
                color = track,
                topLeft = Offset(x, 0f),
                size = Size(barWidth, size.height),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            )
            if (count > 0) {
                val h = (count.toFloat() / maxVal) * size.height
                drawRoundRect(
                    color = primary,
                    topLeft = Offset(x, size.height - h),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )
            }
        }
    }
}
