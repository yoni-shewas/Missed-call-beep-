package com.pingback.feature.appselection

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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.pingback.core.designsystem.components.AppIconTile
import com.pingback.core.designsystem.components.PingBackBackdropVariant
import com.pingback.core.designsystem.components.PingBackCard
import com.pingback.core.designsystem.components.PingBackDivider
import com.pingback.core.designsystem.components.PingBackFilterChip
import com.pingback.core.designsystem.components.PingBackInfoBanner
import com.pingback.core.designsystem.components.PingBackPrimaryButton
import com.pingback.core.designsystem.components.PingBackRootHeader
import com.pingback.core.designsystem.components.PingBackScreenCanvas
import com.pingback.core.designsystem.components.PingBackSectionHeader
import com.pingback.core.designsystem.components.PingBackSwitch
import com.pingback.core.designsystem.icons.PingBackIcons
import com.pingback.core.designsystem.theme.PingBackTheme
import com.pingback.core.model.MonitoringRepository
import com.pingback.core.model.PermissionChecker
import com.pingback.core.model.ReminderEngine
import com.pingback.core.model.TrackedApp
import com.pingback.core.model.UserPreferences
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

enum class AppFilterTab { ALL, MONITORING, NEW }

data class AppSelectionUiState(
    val searchQuery: String = "",
    val filterTab: AppFilterTab = AppFilterTab.ALL,
    val monitoredApps: List<TrackedApp> = emptyList(),
    val detectedApps: List<TrackedApp> = emptyList(),
    val totalMonitoredCount: Int = 0,
    val totalNewCount: Int = 0,
    val userPrefs: UserPreferences = UserPreferences(),
    val notificationAccessGranted: Boolean = true,
)

@HiltViewModel
class AppSelectionViewModel @Inject constructor(
    private val repository: MonitoringRepository,
    private val reminderEngine: ReminderEngine,
    private val permissionChecker: PermissionChecker,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val tab = MutableStateFlow(AppFilterTab.ALL)
    private val accessGranted = MutableStateFlow(permissionChecker.isNotificationAccessGranted())

    val uiState: StateFlow<AppSelectionUiState> = combine(
        repository.observeTrackedApps(),
        repository.observeUserPreferences(),
        query,
        tab,
        accessGranted,
    ) { apps, prefs, q, selectedTab, granted ->
        val filtered = if (q.isBlank()) {
            apps
        } else {
            apps.filter {
                it.appLabel.contains(q, ignoreCase = true) ||
                    it.packageName.contains(q, ignoreCase = true)
            }
        }
        val monitored = filtered.filter { it.isMonitored }
        val detected = filtered.filter { !it.isMonitored }
        AppSelectionUiState(
            searchQuery = q,
            filterTab = selectedTab,
            monitoredApps = monitored,
            detectedApps = detected,
            totalMonitoredCount = apps.count { it.isMonitored },
            totalNewCount = apps.count { !it.isMonitored },
            userPrefs = prefs,
            notificationAccessGranted = granted,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSelectionUiState(
            notificationAccessGranted = permissionChecker.isNotificationAccessGranted(),
        ),
    )

    fun refreshPermission() {
        accessGranted.value = permissionChecker.isNotificationAccessGranted()
    }

    fun onSearchChange(newQuery: String) {
        query.value = newQuery
    }

    fun onTabSelected(newTab: AppFilterTab) {
        tab.value = newTab
    }

    fun onToggleMonitored(packageName: String, monitored: Boolean) {
        viewModelScope.launch {
            repository.setAppMonitored(packageName, monitored)
            if (!monitored) {
                reminderEngine.rescheduleAllActive()
            }
        }
    }
}

@Composable
fun AppSelectionRoute(
    onOpenAppRules: (String) -> Unit,
    onOpenPermissions: () -> Unit,
    viewModel: AppSelectionViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermission()
    }

    AppSelectionScreen(
        state = state,
        onSearchChange = viewModel::onSearchChange,
        onTabSelected = viewModel::onTabSelected,
        onToggleMonitored = viewModel::onToggleMonitored,
        onOpenAppRules = onOpenAppRules,
        onOpenPermissions = onOpenPermissions,
    )
}

@Composable
fun AppSelectionScreen(
    state: AppSelectionUiState,
    onSearchChange: (String) -> Unit,
    onTabSelected: (AppFilterTab) -> Unit,
    onToggleMonitored: (String, Boolean) -> Unit,
    onOpenAppRules: (String) -> Unit,
    onOpenPermissions: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    PingBackScreenCanvas(variant = PingBackBackdropVariant.CATALOG) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        PingBackRootHeader(
            title = "Monitored apps",
            subtitle = "Choose which apps PingBack reminds you about.",
        )

        Spacer(Modifier.height(16.dp))

        // Pill Search Bar
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = CircleShape,
            color = PingBackTheme.colors.surfaceSubtle,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (state.searchQuery.isEmpty()) {
                        Text(
                            text = "Search apps",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    BasicTextField(
                        value = state.searchQuery,
                        onValueChange = onSearchChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onBackground,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchChange("") },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Clear search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Filter Chips
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PingBackFilterChip(
                label = "All apps",
                selected = state.filterTab == AppFilterTab.ALL,
                onClick = { onTabSelected(AppFilterTab.ALL) },
            )
            PingBackFilterChip(
                label = "Monitoring · ${state.totalMonitoredCount}",
                selected = state.filterTab == AppFilterTab.MONITORING,
                onClick = { onTabSelected(AppFilterTab.MONITORING) },
            )
            PingBackFilterChip(
                label = "New · ${state.totalNewCount}",
                selected = state.filterTab == AppFilterTab.NEW,
                onClick = { onTabSelected(AppFilterTab.NEW) },
            )
        }

        Spacer(Modifier.height(18.dp))

        if (!state.notificationAccessGranted) {
            PingBackCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Notification access required",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "PingBack discovers apps only from notifications posted after you enable access — it never requests the full installed-apps list.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    PingBackPrimaryButton(
                        text = "Review & enable access",
                        onClick = onOpenPermissions,
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        val showMonitoring = state.filterTab != AppFilterTab.NEW
        val showDetected = state.filterTab != AppFilterTab.MONITORING

        if (showMonitoring && state.monitoredApps.isNotEmpty()) {
            val countWord = if (state.monitoredApps.size == 1) "app" else "apps"
            PingBackSectionHeader(
                title = "Monitoring",
                trailingText = "${state.monitoredApps.size} $countWord",
            )
            Spacer(Modifier.height(10.dp))
            PingBackCard(shape = RoundedCornerShape(20.dp)) {
                state.monitoredApps.forEachIndexed { idx, app ->
                    if (idx > 0) PingBackDivider()
                    val rule = state.userPrefs.toEffectiveRule(app.rule, app.packageName)
                    val subtitle = if (app.isPaused) {
                        "Paused · Every ${rule.repeatIntervalMinutes} min"
                    } else {
                        "Every ${rule.repeatIntervalMinutes} min"
                    }
                    AppRow(
                        app = app,
                        subtitle = subtitle,
                        showRulesButton = true,
                        onOpenRules = { onOpenAppRules(app.packageName) },
                        onToggle = { onToggleMonitored(app.packageName, it) },
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        if (showDetected && state.detectedApps.isNotEmpty()) {
            PingBackSectionHeader(
                title = "Recently detected",
                trailingText = "${state.detectedApps.size} new",
            )
            Spacer(Modifier.height(10.dp))
            PingBackCard(shape = RoundedCornerShape(20.dp)) {
                state.detectedApps.forEachIndexed { idx, app ->
                    if (idx > 0) PingBackDivider()
                    AppRow(
                        app = app,
                        subtitle = "${app.category.label} · ${formatDetectedSubtitle(app.firstDetectedAtMs)}",
                        showRulesButton = false,
                        onOpenRules = { onOpenAppRules(app.packageName) },
                        onToggle = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleMonitored(app.packageName, it)
                        },
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        val noResults = (showMonitoring && state.monitoredApps.isEmpty() && (!showDetected || state.detectedApps.isEmpty())) ||
            (showDetected && state.detectedApps.isEmpty() && (!showMonitoring || state.monitoredApps.isEmpty()))

        if (noResults && state.notificationAccessGranted) {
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
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (state.searchQuery.isNotBlank()) "No matching apps" else "Waiting for notifications",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (state.searchQuery.isNotBlank()) {
                            "Try a different search term or filter."
                        } else {
                            "Apps appear here automatically as they post notifications on this device. Toggle any app on to start reminders."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            PingBackInfoBanner(
                text = "PingBack never asks for your full app list, call history, texts, or contacts.",
            )
        }

        Spacer(Modifier.height(18.dp))
    }
    }
}

@Composable
private fun AppRow(
    app: TrackedApp,
    subtitle: String,
    showRulesButton: Boolean,
    onOpenRules: () -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenRules)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIconTile(
            packageName = app.packageName,
            category = app.category,
            size = 38.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.appLabel,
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
            )
        }
        if (showRulesButton) {
            IconButton(
                onClick = onOpenRules,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = PingBackIcons.Sliders,
                    contentDescription = "Configure ${app.appLabel} rules",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.width(6.dp))
        }
        PingBackSwitch(
            checked = app.isMonitored,
            onCheckedChange = onToggle,
            contentDesc = "Monitor ${app.appLabel}",
        )
    }
}

private fun formatDetectedSubtitle(timestampMs: Long): String {
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(timestampMs).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when (ChronoUnit.DAYS.between(date, today)) {
        0L -> "Detected today"
        1L -> "Detected yesterday"
        else -> "Detected ${date.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))}"
    }
}
