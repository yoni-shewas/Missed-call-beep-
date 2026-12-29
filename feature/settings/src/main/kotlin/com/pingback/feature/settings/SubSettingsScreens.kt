package com.pingback.feature.settings

import android.Manifest
import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.pingback.core.designsystem.components.PingBackBackdropVariant
import com.pingback.core.designsystem.components.PingBackCard
import com.pingback.core.designsystem.components.PingBackDetailHeader
import com.pingback.core.designsystem.components.PingBackDivider
import com.pingback.core.designsystem.components.PingBackInfoBanner
import com.pingback.core.designsystem.components.PingBackListRow
import com.pingback.core.designsystem.components.PingBackOutlinedPillButton
import com.pingback.core.designsystem.components.PingBackPrimaryButton
import com.pingback.core.designsystem.components.PingBackScreenCanvas
import com.pingback.core.designsystem.components.PingBackSectionHeader
import com.pingback.core.designsystem.components.PingBackSwitch
import com.pingback.core.model.AdState
import com.pingback.core.model.AdsRepository
import com.pingback.core.model.AppShellPreferencesRepository
import com.pingback.core.model.HistoryRetentionCalculator
import com.pingback.core.model.HistoryRetentionOption
import com.pingback.core.model.MonitoringRepository
import com.pingback.core.model.PermissionChecker
import com.pingback.core.model.PermissionStatus
import com.pingback.core.model.ReminderEngine
import com.pingback.core.model.ReminderNotifier
import com.pingback.core.model.StopCondition
import com.pingback.core.model.StorageStats
import com.pingback.core.model.UserPreferences
import com.pingback.core.permissions.PermissionIntents
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SubSettingsViewModel @Inject constructor(
    private val repository: MonitoringRepository,
    private val shellPrefs: AppShellPreferencesRepository,
    private val reminderEngine: ReminderEngine,
    private val reminderNotifier: ReminderNotifier,
    private val permissionChecker: PermissionChecker,
    private val adsRepository: AdsRepository,
) : ViewModel() {

    private val permFlow = MutableStateFlow(permissionChecker.status())
    val permissions: StateFlow<PermissionStatus> = permFlow
    val adState: StateFlow<AdState> = adsRepository.adState
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AdState())

    val prefs: StateFlow<UserPreferences> = repository.observeUserPreferences()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    val alarmStyleEnabled: StateFlow<Boolean> = shellPrefs.alarmStyleEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val storageStats: StateFlow<StorageStats> = repository.observeStorageStats()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StorageStats())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    fun refreshPermissions() {
        permFlow.value = permissionChecker.status()
    }

    fun setAlarmStyleEnabled(enabled: Boolean) {
        viewModelScope.launch {
            shellPrefs.setAlarmStyleEnabled(enabled)
        }
    }

    fun sendTestAlert() {
        val p = prefs.value
        val alarm = alarmStyleEnabled.value
        if (!permissionChecker.isPostNotificationsGranted()) {
            _message.value = "Turn on Notifications permission first so PingBack can show alerts."
            return
        }
        reminderNotifier.postTestAlert(
            soundProfile = p.defaultSoundProfile,
            vibrationEnabled = p.defaultVibrationEnabled,
            alarmStyle = alarm,
        )
        _message.value = if (alarm) {
            "Test alarm-style alert sent! Check your screen or notification shade."
        } else {
            "Test reminder sent! Check your notification shade."
        }
    }

    fun updatePrefs(transform: (UserPreferences) -> UserPreferences) {
        viewModelScope.launch {
            repository.updateUserPreferences(transform)
            reminderEngine.rescheduleAllActive()
        }
    }

    fun setGlobalPaused(paused: Boolean) {
        viewModelScope.launch { reminderEngine.setGlobalPaused(paused) }
    }

    fun setFloatingIconEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateUserPreferences { it.copy(floatingIconEnabled = enabled) }
        }
    }

    fun setRetentionDays(days: Int) {
        viewModelScope.launch {
            repository.updateUserPreferences { it.copy(historyRetentionDays = days) }
            val cutoff = HistoryRetentionCalculator.cutoffEpochMs(System.currentTimeMillis(), days)
            if (cutoff != null) repository.pruneHistoryOlderThan(cutoff)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            _message.value = "Reminder history deleted from this device."
        }
    }

    fun resetAllData() {
        viewModelScope.launch {
            repository.resetAllData()
            shellPrefs.clearAllShellPrefs()
            _message.value = "All local PingBack records were cleared."
        }
    }

    fun showAdPrivacyOptions(activity: Activity) {
        adsRepository.showPrivacyOptionsForm(activity) { err ->
            if (err != null) _message.value = err
        }
    }
}

@Composable
fun PermissionsRoute(
    onBack: () -> Unit,
    onOpenDisclosure: () -> Unit,
    viewModel: SubSettingsViewModel = hiltViewModel(),
) {
    val perms by viewModel.permissions.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshPermissions()
    }

    PingBackScreenCanvas(variant = PingBackBackdropVariant.SUBTLE) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(10.dp))
        PingBackDetailHeader(
            parentLabel = "Settings",
            title = "Permissions",
            subtitle = "Review and manage Android access granted to PingBack.",
            onBack = onBack,
        )
        Spacer(Modifier.height(18.dp))

        PingBackCard {
            PingBackListRow(
                title = "Notification access",
                subtitle = if (perms.notificationAccessGranted) {
                    "Active. Tap to manage or revoke in Android settings."
                } else {
                    "Required to observe notifications from apps you select."
                },
                leadingIcon = Icons.Outlined.Shield,
                trailingText = if (perms.notificationAccessGranted) "Granted" else "Enable",
                showChevron = true,
                onClick = {
                    if (perms.notificationAccessGranted) {
                        PermissionIntents.safeStart(context, PermissionIntents.notificationListenerSettings())
                    } else {
                        onOpenDisclosure()
                    }
                },
            )
            PingBackDivider()
            PingBackListRow(
                title = "Post notifications",
                subtitle = if (perms.postNotificationsGranted) {
                    "PingBack can display local reminder alerts."
                } else {
                    "Required on Android 13+ so reminder alerts appear."
                },
                leadingIcon = Icons.Outlined.NotificationsActive,
                trailingText = if (perms.postNotificationsGranted) "Granted" else "Allow",
                showChevron = true,
                onClick = {
                    if (!perms.postNotificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        PermissionIntents.safeStart(context, PermissionIntents.appNotificationSettings(context))
                    }
                },
            )
            PingBackDivider()
            PingBackListRow(
                title = "Display over other apps",
                subtitle = "Optional · Used only if you turn on the floating quick-resolve icon.",
                leadingIcon = Icons.Outlined.Layers,
                trailingText = if (perms.overlayPermissionGranted) "Allowed" else "Optional",
                showChevron = true,
                onClick = {
                    PermissionIntents.safeStart(context, PermissionIntents.overlaySettings(context))
                },
            )
            PingBackDivider()
            PingBackListRow(
                title = "Full-screen reminders",
                subtitle = if (perms.fullScreenIntentAllowed) {
                    "Allowed · Optional alarm-style alerts can wake your screen."
                } else {
                    "Optional · Enable so alarm-style reminders appear full-screen when locked."
                },
                leadingIcon = Icons.Outlined.NotificationsNone,
                trailingText = if (perms.fullScreenIntentAllowed) "Allowed" else "Optional",
                showChevron = true,
                onClick = {
                    PermissionIntents.safeStart(context, PermissionIntents.fullScreenIntentSettings(context))
                },
            )
        }

        Spacer(Modifier.height(14.dp))
        PingBackInfoBanner(
            text = "PingBack never asks for call history, texts, contacts, your full app list, or accessibility access.",
            icon = Icons.Outlined.Lock,
        )
        Spacer(Modifier.height(20.dp))
    }
    }
}

@Composable
fun BatteryReliabilityRoute(
    onBack: () -> Unit,
    viewModel: SubSettingsViewModel = hiltViewModel(),
) {
    val perms by viewModel.permissions.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    PingBackScreenCanvas(variant = PingBackBackdropVariant.SUBTLE) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(10.dp))
        PingBackDetailHeader(
            parentLabel = "Settings",
            title = "Battery reliability",
            subtitle = "Understand how Android schedules background reminders.",
            onBack = onBack,
        )
        Spacer(Modifier.height(18.dp))

        PingBackCard {
            PingBackListRow(
                title = "Background status",
                subtitle = if (perms.backgroundRestricted) {
                    "Your phone is limiting PingBack in the background, so reminders may be delayed."
                } else {
                    "Reminders can run normally in the background."
                },
                leadingIcon = Icons.Outlined.BatteryStd,
                trailingText = if (perms.backgroundRestricted) "Restricted" else "Ready",
            )
            PingBackDivider()
            PingBackListRow(
                title = "Battery optimization",
                subtitle = if (perms.ignoringBatteryOptimizations) {
                    "Unrestricted battery mode selected by you."
                } else {
                    "Battery saver may delay reminders by a minute or two to save power."
                },
                leadingIcon = Icons.Outlined.Schedule,
                trailingText = if (perms.ignoringBatteryOptimizations) "Unrestricted" else "Optimized",
            )
        }

        Spacer(Modifier.height(14.dp))
        PingBackInfoBanner(
            text = "PingBack keeps battery use low instead of running nonstop in the background. You can adjust battery settings anytime in Android.",
            icon = Icons.Outlined.Lock,
        )

        Spacer(Modifier.height(18.dp))
        PingBackOutlinedPillButton(
            text = "Open Android app battery settings",
            onClick = {
                PermissionIntents.safeStart(
                    context,
                    PermissionIntents.appDetailsSettings(context),
                    PermissionIntents.batteryOptimizationSettings(),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
    }
    }
}

private enum class DefaultPicker { INTERVAL, MAX_ATTEMPTS, SNOOZE, STOP }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderDefaultsRoute(
    onBack: () -> Unit,
    onOpenSoundStudio: () -> Unit,
    viewModel: SubSettingsViewModel = hiltViewModel(),
) {
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val perms by viewModel.permissions.collectAsStateWithLifecycle()
    val alarmStyleEnabled by viewModel.alarmStyleEnabled.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    var activePicker by remember { mutableStateOf<DefaultPicker?>(null) }
    var showOverlayDisclosure by remember { mutableStateOf(false) }

    PingBackScreenCanvas(variant = PingBackBackdropVariant.SUBTLE) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(10.dp))
        PingBackDetailHeader(
            parentLabel = "Settings",
            title = "Reminder defaults",
            subtitle = "Baseline settings for apps without custom rules.",
            onBack = onBack,
        )
        Spacer(Modifier.height(18.dp))

        PingBackSectionHeader(title = "Global monitoring")
        Spacer(Modifier.height(10.dp))
        PingBackCard {
            PingBackListRow(
                title = "Pause all reminders",
                subtitle = "Keep tracking silently without posting alerts",
                leadingIcon = Icons.Outlined.PauseCircleOutline,
                trailingContent = {
                    PingBackSwitch(
                        checked = prefs.globalMonitoringPaused,
                        onCheckedChange = viewModel::setGlobalPaused,
                        contentDesc = "Pause all reminders",
                    )
                },
            )
        }

        Spacer(Modifier.height(20.dp))
        PingBackSectionHeader(title = "Timing & alerts")
        Spacer(Modifier.height(10.dp))
        PingBackCard {
            PingBackListRow(
                title = "Default repeat interval",
                subtitle = "Until you check the alert",
                leadingIcon = Icons.Outlined.Schedule,
                trailingText = "Every ${prefs.defaultRepeatIntervalMinutes} min",
                showChevron = true,
                onClick = { activePicker = DefaultPicker.INTERVAL },
            )
            PingBackDivider()
            PingBackListRow(
                title = "Default maximum attempts",
                subtitle = "Per notification",
                trailingText = if (prefs.defaultMaxAttempts == 0) "Unlimited" else "${prefs.defaultMaxAttempts} reminders",
                showChevron = true,
                onClick = { activePicker = DefaultPicker.MAX_ATTEMPTS },
            )
            PingBackDivider()
            PingBackListRow(
                title = "Default snooze duration",
                trailingText = "${prefs.defaultSnoozeDurationMinutes} min",
                showChevron = true,
                onClick = { activePicker = DefaultPicker.SNOOZE },
            )
            PingBackDivider()
            PingBackListRow(
                title = "Stop condition",
                subtitle = prefs.defaultStopCondition.label,
                showChevron = true,
                onClick = { activePicker = DefaultPicker.STOP },
            )
            PingBackDivider()
            PingBackListRow(
                title = "Default sound profile",
                trailingText = prefs.defaultSoundProfile.displayName,
                showChevron = true,
                onClick = onOpenSoundStudio,
            )
            PingBackDivider()
            PingBackListRow(
                title = "Vibration",
                subtitle = "Follows your phone's sound and Do Not Disturb",
                trailingContent = {
                    PingBackSwitch(
                        checked = prefs.defaultVibrationEnabled,
                        onCheckedChange = { v -> viewModel.updatePrefs { it.copy(defaultVibrationEnabled = v) } },
                        contentDesc = "Default vibration",
                    )
                },
            )
        }

        Spacer(Modifier.height(20.dp))
        PingBackSectionHeader(title = "Alert style & testing")
        Spacer(Modifier.height(10.dp))
        PingBackCard {
            PingBackListRow(
                title = "Alarm-style full-screen alert",
                subtitle = if (alarmStyleEnabled && !perms.fullScreenIntentAllowed) {
                    "On · Allow \"Full-screen reminders\" in Permissions for lock-screen pop-up."
                } else {
                    "Wake screen and ring gently with big Snooze & Dismiss buttons."
                },
                leadingIcon = Icons.Outlined.NotificationsActive,
                trailingContent = {
                    PingBackSwitch(
                        checked = alarmStyleEnabled,
                        onCheckedChange = viewModel::setAlarmStyleEnabled,
                        contentDesc = "Toggle alarm-style full-screen alerts",
                    )
                },
            )
        }
        Spacer(Modifier.height(12.dp))
        PingBackOutlinedPillButton(
            text = if (alarmStyleEnabled) "Test alarm-style alert now" else "Send test reminder now",
            onClick = {
                viewModel.sendTestAlert()
                if (alarmStyleEnabled && perms.postNotificationsGranted) {
                    val previewIntent = android.content.Intent("com.pingback.action.SHOW_FULLSCREEN_ALERT").apply {
                        setPackage(context.packageName)
                        putExtra("extra_reminder_id", "pingback_test_preview")
                        putExtra("extra_app_label", "PingBack test alert")
                        putExtra("extra_reminders_sent", 1)
                        putExtra("extra_received_at_ms", System.currentTimeMillis())
                        putExtra("extra_sound_profile_id", prefs.defaultSoundProfile.id)
                        putExtra("extra_vibration_enabled", prefs.defaultVibrationEnabled)
                        putExtra("extra_snooze_minutes", prefs.defaultSnoozeDurationMinutes)
                        putExtra("extra_is_test_alert", true)
                    }
                    runCatching { context.startActivity(previewIntent) }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        if (!message.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            PingBackInfoBanner(text = message!!, icon = Icons.Outlined.NotificationsNone)
        }

        Spacer(Modifier.height(20.dp))
        PingBackSectionHeader(title = "Optional quick resolve")
        Spacer(Modifier.height(10.dp))
        PingBackCard {
            val floatingSub = when {
                !prefs.floatingIconEnabled -> "Off by default. Shows a movable bubble only when active reminders exist."
                !perms.overlayPermissionGranted -> "Tap to grant Display over other apps permission."
                else -> "Ready. Tap the bubble to Snooze or Dismiss without opening PingBack."
            }
            PingBackListRow(
                title = "Floating quick-resolve icon",
                subtitle = floatingSub,
                leadingIcon = Icons.Outlined.Layers,
                trailingContent = {
                    PingBackSwitch(
                        checked = prefs.floatingIconEnabled && perms.overlayPermissionGranted,
                        onCheckedChange = { enable ->
                            if (!enable) {
                                viewModel.setFloatingIconEnabled(false)
                            } else if (perms.overlayPermissionGranted) {
                                viewModel.setFloatingIconEnabled(true)
                            } else {
                                showOverlayDisclosure = true
                            }
                        },
                        contentDesc = "Toggle floating quick-resolve icon",
                    )
                },
            )
        }
        Spacer(Modifier.height(12.dp))
        PingBackInfoBanner(
            text = "The floating icon stays hidden when you have no active reminders and can be dragged down to dismiss anytime.",
            icon = Icons.Outlined.NotificationsNone,
        )
        Spacer(Modifier.height(22.dp))
    }
    }

    if (showOverlayDisclosure) {
        AlertDialog(
            onDismissRequest = { showOverlayDisclosure = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Optional floating icon") },
            text = {
                Text(
                    "To show a small movable PingBack badge above other apps when reminders are active, Android requires the \"Display over other apps\" permission. " +
                        "PingBack never shows ads in the overlay and hides it automatically once all reminders are cleared.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showOverlayDisclosure = false
                        viewModel.setFloatingIconEnabled(true)
                        PermissionIntents.safeStart(context, PermissionIntents.overlaySettings(context))
                    },
                ) {
                    Text("Open settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOverlayDisclosure = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    activePicker?.let { picker ->
        ModalBottomSheet(
            onDismissRequest = { activePicker = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            ) {
                when (picker) {
                    DefaultPicker.INTERVAL -> {
                        Text("Default repeat interval", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(10.dp))
                        listOf(1, 2, 5, 10, 15, 30, 60).forEach { min ->
                            SettingsSheetOption(
                                label = "Every $min min",
                                selected = prefs.defaultRepeatIntervalMinutes == min,
                                onClick = {
                                    viewModel.updatePrefs { it.copy(defaultRepeatIntervalMinutes = min) }
                                    activePicker = null
                                },
                            )
                        }
                    }
                    DefaultPicker.MAX_ATTEMPTS -> {
                        Text("Default maximum attempts", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(10.dp))
                        listOf(1, 3, 5, 10).forEach { count ->
                            SettingsSheetOption(
                                label = if (count == 1) "1 reminder" else "$count reminders",
                                selected = prefs.defaultMaxAttempts == count,
                                onClick = {
                                    viewModel.updatePrefs { it.copy(defaultMaxAttempts = count) }
                                    activePicker = null
                                },
                            )
                        }
                    }
                    DefaultPicker.SNOOZE -> {
                        Text("Default snooze duration", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(10.dp))
                        listOf(1, 5, 10, 15, 30, 60).forEach { min ->
                            SettingsSheetOption(
                                label = "$min min",
                                selected = prefs.defaultSnoozeDurationMinutes == min,
                                onClick = {
                                    viewModel.updatePrefs { it.copy(defaultSnoozeDurationMinutes = min) }
                                    activePicker = null
                                },
                            )
                        }
                    }
                    DefaultPicker.STOP -> {
                        Text("Stop reminding", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(10.dp))
                        StopCondition.entries.forEach { cond ->
                            SettingsSheetOption(
                                label = cond.label,
                                subtitle = cond.subtitle,
                                selected = prefs.defaultStopCondition == cond,
                                onClick = {
                                    viewModel.updatePrefs { it.copy(defaultStopCondition = cond) }
                                    activePicker = null
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyRoute(
    onBack: () -> Unit,
    viewModel: SubSettingsViewModel = hiltViewModel(),
) {
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val stats by viewModel.storageStats.collectAsStateWithLifecycle()
    val adState by viewModel.adState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showRetentionSheet by remember { mutableStateOf(false) }
    var confirmClearHistory by remember { mutableStateOf(false) }
    var confirmResetAll by remember { mutableStateOf(false) }
    var showPolicyDraft by remember { mutableStateOf(false) }

    PingBackScreenCanvas(variant = PingBackBackdropVariant.SUBTLE) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(10.dp))
        PingBackDetailHeader(
            parentLabel = "Settings",
            title = "Privacy",
            subtitle = "On-device processing and full local data control.",
            onBack = onBack,
        )
        Spacer(Modifier.height(18.dp))

        PingBackSectionHeader(title = "What PingBack stores locally")
        Spacer(Modifier.height(10.dp))
        PingBackCard {
            PingBackListRow(
                title = "Only basic details",
                subtitle = "App names, alert type (like a call or message), times, reminder counts, and a private scrambled tag to track each alert.",
                leadingIcon = Icons.Outlined.Shield,
                subtitleMaxLines = Int.MAX_VALUE,
            )
            PingBackDivider()
            PingBackListRow(
                title = "Never saved or read",
                subtitle = "Message text, sender names, chat contents, phone numbers, contacts, call history, or texts.",
                leadingIcon = Icons.Outlined.Lock,
                subtitleMaxLines = Int.MAX_VALUE,
            )
        }

        Spacer(Modifier.height(20.dp))
        PingBackSectionHeader(title = "Saved on your phone")
        Spacer(Modifier.height(10.dp))
        PingBackCard {
            PingBackListRow(
                title = "Tracked apps",
                trailingText = "${stats.trackedAppsCount}",
            )
            PingBackDivider()
            PingBackListRow(
                title = "Active reminders",
                trailingText = "${stats.activeRemindersCount}",
            )
            PingBackDivider()
            PingBackListRow(
                title = "History entries",
                trailingText = "${stats.historyCount}",
            )
            PingBackDivider()
            PingBackListRow(
                title = "History retention",
                leadingIcon = Icons.Outlined.History,
                useBareLeadingIcon = true,
                trailingText = HistoryRetentionOption.fromDays(prefs.historyRetentionDays).label,
                showChevron = true,
                onClick = { showRetentionSheet = true },
            )
        }

        Spacer(Modifier.height(20.dp))
        PingBackSectionHeader(title = "Controls & policy")
        Spacer(Modifier.height(10.dp))
        PingBackCard {
            if (adState.privacyOptionsRequired) {
                PingBackListRow(
                    title = "Ad privacy choices",
                    subtitle = "Update advertising consent preferences",
                    leadingIcon = Icons.Outlined.PrivacyTip,
                    useBareLeadingIcon = true,
                    showChevron = true,
                    onClick = {
                        context.findActivity()?.let { viewModel.showAdPrivacyOptions(it) }
                    },
                )
                PingBackDivider()
            }
            PingBackListRow(
                title = "Privacy policy summary",
                subtitle = "View local processing & AdMob disclosure draft",
                leadingIcon = Icons.Outlined.Description,
                useBareLeadingIcon = true,
                showChevron = true,
                onClick = { showPolicyDraft = true },
            )
            PingBackDivider()
            PingBackListRow(
                title = "Clear reminder history",
                subtitle = "Remove all past events from this device",
                leadingIcon = Icons.Outlined.DeleteOutline,
                useBareLeadingIcon = true,
                showChevron = true,
                onClick = { confirmClearHistory = true },
            )
        }

        if (!message.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            PingBackInfoBanner(text = message!!, icon = Icons.Outlined.Shield)
        }

        Spacer(Modifier.height(18.dp))
        PingBackOutlinedPillButton(
            text = "Reset all local PingBack data",
            onClick = { confirmResetAll = true },
            modifier = Modifier.fillMaxWidth(),
        )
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
                Text("History retention", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(10.dp))
                HistoryRetentionOption.entries.forEach { option ->
                    SettingsSheetOption(
                        label = option.label,
                        selected = prefs.historyRetentionDays == option.days,
                        onClick = {
                            viewModel.setRetentionDays(option.days)
                            showRetentionSheet = false
                        },
                    )
                }
            }
        }
    }

    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Clear reminder history?") },
            text = { Text("All past reminder log records will be permanently removed from this device.") },
            confirmButton = {
                TextButton(onClick = { confirmClearHistory = false; viewModel.clearHistory() }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearHistory = false }) { Text("Cancel") }
            },
        )
    }

    if (confirmResetAll) {
        AlertDialog(
            onDismissRequest = { confirmResetAll = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Reset all local data?") },
            text = { Text("This removes discovered apps, custom rules, quiet hours schedules, active reminders, and history stored locally on this device.") },
            confirmButton = {
                TextButton(onClick = { confirmResetAll = false; viewModel.resetAllData() }) {
                    Text("Reset", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetAll = false }) { Text("Cancel") }
            },
        )
    }

    if (showPolicyDraft) {
        AlertDialog(
            onDismissRequest = { showPolicyDraft = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Privacy Policy (Draft)") },
            text = {
                Text(
                    "PingBack only checks basic alert details on your phone to send repeat reminders for apps you choose. " +
                        "It never saves, uploads, or sells message text, sender names, phone numbers, or contacts. " +
                        "You can turn off Notification Access anytime in Android Settings or clear everything from this screen.\n\n" +
                        "Ads & privacy choices: The free version may show a small Google AdMob banner after asking for your consent where required. " +
                        "Upgrading to PingBack Pro removes ads. The full draft policy is included in docs/PRIVACY_POLICY_DRAFT.md.",
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                TextButton(onClick = { showPolicyDraft = false }) { Text("Close") }
            },
        )
    }
}
