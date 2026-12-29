package com.pingback.feature.settings

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.pingback.core.designsystem.components.PingBackBackdropVariant
import com.pingback.core.designsystem.components.PingBackCard
import com.pingback.core.designsystem.components.PingBackDivider
import com.pingback.core.designsystem.components.PingBackFilterChip
import com.pingback.core.designsystem.components.PingBackHighlightCard
import com.pingback.core.designsystem.components.PingBackIconTile
import com.pingback.core.designsystem.components.PingBackListRow
import com.pingback.core.designsystem.components.PingBackMathPatternSwatch
import com.pingback.core.designsystem.components.PingBackRootHeader
import com.pingback.core.designsystem.components.PingBackScreenCanvas
import com.pingback.core.designsystem.components.PingBackSectionHeader
import com.pingback.core.designsystem.components.rememberIs24HourFormat
import com.pingback.core.designsystem.icons.PingBackIcons
import com.pingback.core.designsystem.theme.PingBackTheme
import com.pingback.core.model.AppShellPreferencesRepository
import com.pingback.core.model.BackgroundPatternStyle
import com.pingback.core.model.BillingRepository
import com.pingback.core.model.HistoryRetentionCalculator
import com.pingback.core.model.HistoryRetentionOption
import com.pingback.core.model.MonitoringRepository
import com.pingback.core.model.PatternIntensity
import com.pingback.core.model.PermissionChecker
import com.pingback.core.model.PermissionStatus
import com.pingback.core.model.QuietHoursCalculator
import com.pingback.core.model.QuietHoursSchedule
import com.pingback.core.model.ThemeMode
import com.pingback.core.model.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val permissions: PermissionStatus,
    val prefs: UserPreferences = UserPreferences(),
    val quietHoursSummary: String = "Off",
    val primaryQuietSchedule: QuietHoursSchedule? = null,
    val isProUnlocked: Boolean = false,
    val patternStyle: BackgroundPatternStyle = BackgroundPatternStyle.HARMONIC,
    val patternIntensity: PatternIntensity = PatternIntensity.BALANCED,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: MonitoringRepository,
    private val shellPrefs: AppShellPreferencesRepository,
    private val permissionChecker: PermissionChecker,
    billingRepository: BillingRepository,
) : ViewModel() {

    private val permFlow = MutableStateFlow(permissionChecker.status())

    val uiState: StateFlow<SettingsUiState> = combine(
        permFlow,
        repository.observeUserPreferences(),
        repository.observeQuietHoursSchedules(),
        billingRepository.proState,
        combine(
            shellPrefs.backgroundPatternStyle,
            shellPrefs.patternIntensity,
        ) { style, intensity -> style to intensity },
    ) { perms, prefs, schedules, pro, (style, intensity) ->
        val primary = schedules.firstOrNull { it.isPrimary } ?: schedules.firstOrNull()
        SettingsUiState(
            permissions = perms,
            prefs = prefs,
            quietHoursSummary = primary?.let { QuietHoursCalculator.formatSummaryLine(it) } ?: "Off",
            primaryQuietSchedule = primary,
            isProUnlocked = pro.isProUnlocked,
            patternStyle = style,
            patternIntensity = intensity,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(permissions = permissionChecker.status()),
    )

    fun refreshPermissions() {
        permFlow.value = permissionChecker.status()
    }

    fun setRetentionDays(days: Int) {
        viewModelScope.launch {
            repository.updateUserPreferences { it.copy(historyRetentionDays = days) }
            val cutoff = HistoryRetentionCalculator.cutoffEpochMs(System.currentTimeMillis(), days)
            if (cutoff != null) repository.pruneHistoryOlderThan(cutoff)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.updateUserPreferences { it.copy(themeMode = mode) }
        }
    }

    fun setPatternStyle(style: BackgroundPatternStyle) {
        viewModelScope.launch {
            shellPrefs.setBackgroundPatternStyle(style)
        }
    }

    fun setPatternIntensity(intensity: PatternIntensity) {
        viewModelScope.launch {
            shellPrefs.setPatternIntensity(intensity)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsRoute(
    onOpenPro: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenReminderDefaults: () -> Unit,
    onOpenQuietHours: () -> Unit,
    onOpenSoundStudio: () -> Unit,
    onOpenPrivacy: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    var showRetentionSheet by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var showPatternSheet by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val is24Hour = rememberIs24HourFormat()
    val quietHoursText = state.primaryQuietSchedule?.let {
        QuietHoursCalculator.formatSummaryLine(it, is24Hour)
    } ?: state.quietHoursSummary

    val permsLabel = if (state.permissions.notificationAccessGranted && state.permissions.postNotificationsGranted) {
        "Granted"
    } else {
        "Needed"
    }
    val batteryLabel = if (state.permissions.backgroundRestricted) "Restricted" else "Ready"
    val retentionOption = HistoryRetentionOption.fromDays(state.prefs.historyRetentionDays)

    PingBackScreenCanvas(variant = PingBackBackdropVariant.SUBTLE) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        PingBackRootHeader(
            title = "Settings",
            subtitle = "Manage access, defaults and local data.",
        )

        Spacer(Modifier.height(16.dp))

        // Pro promo card matching Settings · Light/Dark.png
        PingBackHighlightCard(
            shape = RoundedCornerShape(18.dp),
            onClick = onOpenPro,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PingBackIconTile(
                    icon = PingBackIcons.ProCrosshair,
                    size = 40.dp,
                    containerColor = PingBackTheme.colors.highlightIconBackground,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.isProUnlocked) "PingBack Pro active" else "Explore PingBack Pro",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = if (state.isProUnlocked) {
                            "Thank you for supporting PingBack."
                        } else {
                            "More ways to fine-tune your reminders."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        PingBackSectionHeader(title = "Access & reliability")
        Spacer(Modifier.height(8.dp))
        PingBackCard {
            PingBackListRow(
                title = "Permissions",
                subtitle = "Notification access and alerts",
                leadingIcon = Icons.Outlined.Shield,
                useBareLeadingIcon = true,
                trailingText = permsLabel,
                showChevron = true,
                rowVerticalPadding = 10.dp,
                onClick = onOpenPermissions,
            )
            PingBackDivider()
            PingBackListRow(
                title = "Battery reliability",
                subtitle = "Help Android keep monitoring active",
                leadingIcon = PingBackIcons.BatteryOutline,
                useBareLeadingIcon = true,
                trailingText = batteryLabel,
                showChevron = true,
                rowVerticalPadding = 10.dp,
                onClick = onOpenBattery,
            )
        }

        Spacer(Modifier.height(16.dp))
        PingBackSectionHeader(title = "Reminders")
        Spacer(Modifier.height(8.dp))
        PingBackCard {
            PingBackListRow(
                title = "Reminder defaults",
                subtitle = "Interval, snooze and repeat limits",
                leadingIcon = PingBackIcons.Sliders,
                useBareLeadingIcon = true,
                showChevron = true,
                rowVerticalPadding = 10.dp,
                onClick = onOpenReminderDefaults,
            )
            PingBackDivider()
            PingBackListRow(
                title = "Quiet hours",
                subtitle = quietHoursText,
                leadingIcon = Icons.Outlined.DarkMode,
                useBareLeadingIcon = true,
                showChevron = true,
                rowVerticalPadding = 10.dp,
                onClick = onOpenQuietHours,
            )
            PingBackDivider()
            PingBackListRow(
                title = "Sound studio",
                subtitle = state.prefs.defaultSoundProfile.displayName,
                leadingIcon = Icons.AutoMirrored.Outlined.VolumeUp,
                useBareLeadingIcon = true,
                showChevron = true,
                rowVerticalPadding = 10.dp,
                onClick = onOpenSoundStudio,
            )
        }

        Spacer(Modifier.height(16.dp))
        PingBackSectionHeader(title = "Privacy & appearance")
        Spacer(Modifier.height(8.dp))
        PingBackCard {
            PingBackListRow(
                title = "Privacy",
                subtitle = "On-device processing. No message content stored.",
                leadingIcon = Icons.Outlined.Lock,
                useBareLeadingIcon = true,
                showChevron = true,
                rowVerticalPadding = 10.dp,
                onClick = onOpenPrivacy,
            )
            PingBackDivider()
            PingBackListRow(
                title = "History retention",
                subtitle = "Delete entries automatically",
                leadingIcon = Icons.Outlined.History,
                useBareLeadingIcon = true,
                trailingText = retentionOption.label,
                showChevron = true,
                rowVerticalPadding = 10.dp,
                onClick = { showRetentionSheet = true },
            )
            PingBackDivider()
            PingBackListRow(
                title = "Theme",
                subtitle = state.prefs.themeMode.subtitle,
                leadingIcon = PingBackIcons.ThemeSplit,
                useBareLeadingIcon = true,
                trailingText = state.prefs.themeMode.label,
                showChevron = true,
                rowVerticalPadding = 10.dp,
                onClick = { showThemeSheet = true },
            )
            PingBackDivider()
            PingBackListRow(
                title = "Background pattern",
                subtitle = state.patternStyle.mathCaption,
                leadingIcon = Icons.Outlined.AutoAwesome,
                useBareLeadingIcon = true,
                trailingText = state.patternStyle.label.substringBefore(' '),
                showChevron = true,
                rowVerticalPadding = 10.dp,
                onClick = { showPatternSheet = true },
            )
        }

        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "PingBack for Android",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Version ${BuildConfig.APP_VERSION_NAME}",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(20.dp))
    }
    }

    if (showRetentionSheet) {
        ModalBottomSheet(
            onDismissRequest = { showRetentionSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            ) {
                Text(
                    text = "History retention",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(10.dp))
                HistoryRetentionOption.entries.forEach { option ->
                    SettingsSheetOption(
                        label = option.label,
                        selected = state.prefs.historyRetentionDays == option.days,
                        onClick = {
                            viewModel.setRetentionDays(option.days)
                            showRetentionSheet = false
                        },
                    )
                }
            }
        }
    }

    if (showThemeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showThemeSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            ) {
                Text(
                    text = "Appearance",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(10.dp))
                ThemeMode.entries.forEach { mode ->
                    SettingsSheetOption(
                        label = mode.label,
                        subtitle = mode.subtitle,
                        selected = state.prefs.themeMode == mode,
                        onClick = {
                            viewModel.setThemeMode(mode)
                            showThemeSheet = false
                        },
                    )
                }
            }
        }
    }

    if (showPatternSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPatternSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            ) {
                Text(
                    text = "Background pattern",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Pick a subtle artistic texture for your screens.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                val rows = BackgroundPatternStyle.entries.chunked(2)
                rows.forEachIndexed { rIdx, pair ->
                    if (rIdx > 0) Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { style ->
                            val selected = state.patternStyle == style
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.setPatternStyle(style)
                                    },
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) {
                                    PingBackTheme.colors.highlightCardBackground
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        PingBackTheme.colors.border
                                    },
                                ),
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(66.dp)
                                            .clip(RoundedCornerShape(11.dp)),
                                    ) {
                                        PingBackMathPatternSwatch(
                                            style = style,
                                            intensity = state.patternIntensity,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                        if (selected) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(6.dp)
                                                    .size(20.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.primary),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Check,
                                                    contentDescription = "Selected",
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(13.dp),
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = style.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = style.mathCaption,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                PingBackSectionHeader(title = "Pattern intensity")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PatternIntensity.entries.forEach { level ->
                        PingBackFilterChip(
                            label = level.label,
                            selected = state.patternIntensity == level,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setPatternIntensity(level)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsSheetOption(
    label: String,
    selected: Boolean,
    subtitle: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
