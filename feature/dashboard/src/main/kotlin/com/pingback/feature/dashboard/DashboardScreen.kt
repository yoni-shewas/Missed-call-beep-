package com.pingback.feature.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.pingback.core.ads.PingBackAdaptiveBanner
import com.pingback.core.designsystem.components.AppIconTile
import com.pingback.core.designsystem.components.PingBackBackdropVariant
import com.pingback.core.designsystem.components.PingBackBrandMark
import com.pingback.core.designsystem.components.PingBackCard
import com.pingback.core.designsystem.components.PingBackDivider
import com.pingback.core.designsystem.components.PingBackInfoBanner
import com.pingback.core.designsystem.components.PingBackPrimaryButton
import com.pingback.core.designsystem.components.PingBackPulseRing
import com.pingback.core.designsystem.components.PingBackScreenCanvas
import com.pingback.core.designsystem.components.PingBackSectionHeader
import com.pingback.core.designsystem.components.rememberIs24HourFormat
import com.pingback.core.designsystem.theme.PingBackTheme
import com.pingback.core.model.AdState
import com.pingback.core.model.AdsRepository
import com.pingback.core.model.BillingRepository
import com.pingback.core.model.HistoryEntry
import com.pingback.core.model.HistoryEventType
import com.pingback.core.model.MonitoringRepository
import com.pingback.core.model.PermissionChecker
import com.pingback.core.model.PermissionStatus
import com.pingback.core.model.QuietHoursCalculator
import com.pingback.core.model.ReminderEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardUiState(
    val permissions: PermissionStatus,
    val isMonitoringPaused: Boolean = false,
    val quietHoursActiveUntilText: String? = null,
    val quietHoursActiveUntilMs: Long? = null,
    val monitoredAppsCount: Int = 0,
    val activeRemindersCount: Int = 0,
    val nextReminderTimeText: String = "--:--",
    val nextReminderAtMs: Long? = null,
    val recentActivity: List<HistoryEntry> = emptyList(),
    val adState: AdState = AdState(),
    val bannerAdUnitId: String = "",
    val isProUnlocked: Boolean = false,
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    repository: MonitoringRepository,
    private val reminderEngine: ReminderEngine,
    private val permissionChecker: PermissionChecker,
    adsRepository: AdsRepository,
    billingRepository: BillingRepository,
) : ViewModel() {

    private val permissionFlow = MutableStateFlow(permissionChecker.status())
    val bannerAdUnitId: String = adsRepository.bannerAdUnitId

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())

    val uiState: StateFlow<DashboardUiState> = combine(
        permissionFlow,
        repository.observeTrackedApps(),
        repository.observeActiveReminders(),
        repository.observeRecentHistory(limit = 3),
        combine(
            repository.observeUserPreferences(),
            repository.observeQuietHoursSchedules(),
            adsRepository.adState,
            billingRepository.proState,
        ) { prefs, quietSchedules, ad, pro -> listOf(prefs, quietSchedules, ad, pro) },
    ) { perms, apps, active, recent, extra ->
        val prefs = extra[0] as com.pingback.core.model.UserPreferences
        @Suppress("UNCHECKED_CAST")
        val quietSchedules = extra[1] as List<com.pingback.core.model.QuietHoursSchedule>
        val ad = extra[2] as AdState
        val pro = extra[3] as com.pingback.core.model.ProState

        val nextMs = active.mapNotNull { it.nextReminderAtMs }.minOrNull()
        val nextFormatted = nextMs?.let {
            Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(timeFormatter)
        } ?: "--:--"

        val quietEnd = QuietHoursCalculator.activeWindowEnd(
            instant = Instant.now(),
            schedules = quietSchedules,
            zoneId = ZoneId.systemDefault(),
        )
        val quietUntilText = quietEnd?.let {
            it.atZone(ZoneId.systemDefault()).format(timeFormatter)
        }

        DashboardUiState(
            permissions = perms,
            isMonitoringPaused = prefs.globalMonitoringPaused,
            quietHoursActiveUntilText = quietUntilText,
            quietHoursActiveUntilMs = quietEnd?.toEpochMilli(),
            monitoredAppsCount = apps.count { it.isMonitored },
            activeRemindersCount = active.size,
            nextReminderTimeText = nextFormatted,
            nextReminderAtMs = nextMs,
            recentActivity = recent,
            adState = ad,
            bannerAdUnitId = bannerAdUnitId,
            isProUnlocked = pro.isProUnlocked,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState(permissions = permissionChecker.status()),
    )

    fun refreshPermissions() {
        permissionFlow.value = permissionChecker.status()
    }

    fun toggleGlobalPause() {
        viewModelScope.launch {
            reminderEngine.setGlobalPaused(!uiState.value.isMonitoringPaused)
        }
    }
}

@Composable
fun DashboardRoute(
    onOpenApps: () -> Unit,
    onOpenActivityActive: () -> Unit,
    onOpenActivityHistory: () -> Unit,
    onOpenQuietHours: () -> Unit,
    onOpenSoundStudio: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenPermissions: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    DashboardScreen(
        state = state,
        onTogglePause = viewModel::toggleGlobalPause,
        onOpenApps = onOpenApps,
        onOpenActivityActive = onOpenActivityActive,
        onOpenActivityHistory = onOpenActivityHistory,
        onOpenQuietHours = onOpenQuietHours,
        onOpenSoundStudio = onOpenSoundStudio,
        onOpenPrivacy = onOpenPrivacy,
        onOpenPermissions = onOpenPermissions,
    )
}

@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onTogglePause: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenActivityActive: () -> Unit,
    onOpenActivityHistory: () -> Unit,
    onOpenQuietHours: () -> Unit,
    onOpenSoundStudio: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenPermissions: () -> Unit,
) {
    val is24Hour = rememberIs24HourFormat()
    val timeFormatter = QuietHoursCalculator.timeFormatter(is24Hour)
    val haptics = LocalHapticFeedback.current
    val hasAccess = state.permissions.notificationAccessGranted
    val canPostAlerts = state.permissions.postNotificationsGranted
    val isLive = hasAccess && canPostAlerts && !state.isMonitoringPaused
    val quietUntilLabel = state.quietHoursActiveUntilMs?.let {
        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(timeFormatter)
    } ?: state.quietHoursActiveUntilText
    val inQuietHours = isLive && quietUntilLabel != null
    val nextReminderLabel = state.nextReminderAtMs?.let {
        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(timeFormatter)
    } ?: state.nextReminderTimeText

    PingBackScreenCanvas(variant = PingBackBackdropVariant.HERO) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(14.dp))

        // Brand Top Bar matching Home · Light/Dark.png
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PingBackBrandMark(size = 36.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "PingBack",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            Surface(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onOpenPrivacy),
                shape = CircleShape,
                color = PingBackTheme.colors.surfaceSubtle,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "ON DEVICE",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            letterSpacing = 0.8.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Hero Monitoring Card
        PingBackCard(shape = RoundedCornerShape(22.dp)) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val statusTag = when {
                            !hasAccess -> "ACCESS NEEDED"
                            !canPostAlerts -> "ALERTS BLOCKED"
                            state.isMonitoringPaused -> "MONITORING PAUSED"
                            inQuietHours -> "QUIET HOURS ACTIVE"
                            else -> "LIVE MONITORING"
                        }
                        val heroTitle = when {
                            !hasAccess -> "Monitoring off"
                            !canPostAlerts -> "Turn on alerts"
                            state.isMonitoringPaused -> "Monitoring paused"
                            inQuietHours -> "Alerts hushed"
                            else -> "Monitoring on"
                        }
                        val appCountWord = if (state.monitoredAppsCount == 1) "app" else "apps"
                        val heroSubtitle = when {
                            !hasAccess -> "Grant notification access to begin."
                            !canPostAlerts -> "Allow notifications so PingBack can alert you."
                            state.isMonitoringPaused -> "Alerts paused until you resume."
                            inQuietHours -> "Tracking silently until $quietUntilLabel."
                            else -> "Watching ${state.monitoredAppsCount} $appCountWord on this device."
                        }
                        AnimatedContent(
                            targetState = Triple(statusTag, heroTitle, heroSubtitle),
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "heroStatus",
                        ) { (tag, title, sub) ->
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isLive && !inQuietHours) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                    )
                                    Spacer(Modifier.width(7.dp))
                                    Text(
                                        text = tag,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isLive && !inQuietHours) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    PingBackPulseRing(isActive = isLive && !inQuietHours, size = 86.dp)
                }

                Spacer(Modifier.height(16.dp))

                when {
                    !hasAccess -> {
                        PingBackPrimaryButton(
                            text = "Enable notification access",
                            leadingIcon = Icons.Outlined.Shield,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenPermissions()
                            },
                        )
                    }
                    !canPostAlerts -> {
                        PingBackPrimaryButton(
                            text = "Allow notifications",
                            leadingIcon = Icons.Outlined.NotificationsNone,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenPermissions()
                            },
                        )
                    }
                    state.isMonitoringPaused -> {
                        PingBackPrimaryButton(
                            text = "Resume monitoring",
                            leadingIcon = Icons.Outlined.PlayArrow,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTogglePause()
                            },
                        )
                    }
                    else -> {
                        PingBackPrimaryButton(
                            text = "Pause monitoring",
                            leadingIcon = Icons.Outlined.Pause,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTogglePause()
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // 3 Stat Tiles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StatTile(
                value = state.monitoredAppsCount.toString().padStart(2, '0'),
                label = "Apps monitored",
                modifier = Modifier.weight(1f),
                onClick = onOpenApps,
            )
            StatTile(
                value = state.activeRemindersCount.toString().padStart(2, '0'),
                label = "Active reminders",
                modifier = Modifier.weight(1f),
                onClick = onOpenActivityActive,
            )
            StatTile(
                value = nextReminderLabel,
                label = "Next reminder",
                modifier = Modifier.weight(1f),
                onClick = onOpenActivityActive,
            )
        }

        Spacer(Modifier.height(20.dp))

        // Recent Activity
        PingBackSectionHeader(
            title = "Recent activity",
            trailingText = "View all",
            onTrailingClick = onOpenActivityHistory,
        )
        Spacer(Modifier.height(10.dp))

        PingBackCard(shape = RoundedCornerShape(20.dp)) {
            if (state.recentActivity.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(PingBackTheme.colors.iconTileBackground),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsNone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "No recent activity",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Reminders from monitored apps appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                state.recentActivity.forEachIndexed { idx, entry ->
                    if (idx > 0) PingBackDivider()
                    val statusText = when (entry.eventType) {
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
                    val eventTime = Instant.ofEpochMilli(entry.eventAtMs)
                        .atZone(ZoneId.systemDefault())
                        .format(timeFormatter)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenActivityHistory)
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
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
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
            }
        }

        Spacer(Modifier.height(20.dp))

        // Quick Config
        PingBackSectionHeader(title = "Quick config")
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            QuickConfigTile(
                title = "Quiet hours",
                icon = Icons.Outlined.DarkMode,
                modifier = Modifier.weight(1f),
                onClick = onOpenQuietHours,
            )
            QuickConfigTile(
                title = "Sound studio",
                icon = Icons.AutoMirrored.Outlined.VolumeUp,
                modifier = Modifier.weight(1f),
                onClick = onOpenSoundStudio,
            )
        }

        Spacer(Modifier.height(14.dp))

        // Privacy banner
        PingBackInfoBanner(
            text = "Notification content stays private.",
            icon = Icons.Outlined.Lock,
            onClick = onOpenPrivacy,
        )

        // Discreet consent-aware banner (collapses to 0dp when Pro/offline/no-consent/failed)
        PingBackAdaptiveBanner(
            adState = state.adState,
            bannerAdUnitId = state.bannerAdUnitId,
            isProUnlocked = state.isProUnlocked,
        )

        Spacer(Modifier.height(18.dp))
    }
    }
}

@Composable
private fun StatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = "$value $label" },
        shape = RoundedCornerShape(16.dp),
        color = PingBackTheme.colors.surfaceSubtle,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun QuickConfigTile(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    PingBackCard(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
