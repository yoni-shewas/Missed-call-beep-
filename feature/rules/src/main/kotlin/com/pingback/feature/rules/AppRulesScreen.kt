package com.pingback.feature.rules

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.pingback.core.designsystem.components.AppIconTile
import com.pingback.core.designsystem.components.PingBackBackdropVariant
import com.pingback.core.designsystem.components.PingBackCard
import com.pingback.core.designsystem.components.PingBackDetailHeader
import com.pingback.core.designsystem.components.PingBackDivider
import com.pingback.core.designsystem.components.PingBackFilterChip
import com.pingback.core.designsystem.components.PingBackHighlightCard
import com.pingback.core.designsystem.components.PingBackInfoBanner
import com.pingback.core.designsystem.components.PingBackListRow
import com.pingback.core.designsystem.components.PingBackPrimaryButton
import com.pingback.core.designsystem.components.PingBackScreenCanvas
import com.pingback.core.designsystem.components.PingBackSectionHeader
import com.pingback.core.designsystem.components.PingBackSwitch
import com.pingback.core.designsystem.theme.PingBackTheme
import com.pingback.core.model.AppRule
import com.pingback.core.model.AppShellPreferencesRepository
import com.pingback.core.model.BillingRepository
import com.pingback.core.model.MonitoringRepository
import com.pingback.core.model.NotificationCategory
import com.pingback.core.model.ReminderEngine
import com.pingback.core.model.ReminderPriority
import com.pingback.core.model.SoundProfile
import com.pingback.core.model.StopCondition
import com.pingback.core.model.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AppRulesUiState(
    val packageName: String = "",
    val appLabel: String = "",
    val category: NotificationCategory = NotificationCategory.GENERAL,
    val isMonitored: Boolean = false,
    val isPaused: Boolean = false,
    val alarmStyleForApp: Boolean = false,
    val draftRule: AppRule = AppRule(packageName = ""),
    val isProUnlocked: Boolean = false,
    val loaded: Boolean = false,
    val saved: Boolean = false,
)

private enum class RulePreset(
    val label: String,
    val intervalMin: Int,
    val maxAttempts: Int,
    val sound: SoundProfile,
    val snoozeMin: Int,
    val priority: ReminderPriority,
) {
    URGENT("Urgent", 2, 10, SoundProfile.STRONG_ALERT, 10, ReminderPriority.NORMAL),
    BALANCED("Balanced", 5, 5, SoundProfile.SOFT_CHIME, 15, ReminderPriority.NORMAL),
    GENTLE("Gentle", 15, 3, SoundProfile.SOFT_CHIME, 30, ReminderPriority.LOW),
    SINGLE("Single nudge", 10, 1, SoundProfile.VIBRATION_ONLY, 15, ReminderPriority.LOW),
}

@HiltViewModel
class AppRulesViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: MonitoringRepository,
    private val shellPrefs: AppShellPreferencesRepository,
    private val reminderEngine: ReminderEngine,
    private val billingRepository: BillingRepository,
) : ViewModel() {

    private val packageName: String = checkNotNull(savedStateHandle["packageName"])

    private val _uiState = MutableStateFlow(AppRulesUiState(packageName = packageName))
    val uiState: StateFlow<AppRulesUiState> = _uiState.asStateFlow()

    private var defaultPrefs: UserPreferences = UserPreferences()

    init {
        viewModelScope.launch {
            val app = repository.getTrackedApp(packageName)
            val prefs = repository.getUserPreferencesSnapshot()
            defaultPrefs = prefs
            val effective = prefs.toEffectiveRule(app?.rule, packageName)
            _uiState.update {
                it.copy(
                    packageName = packageName,
                    appLabel = app?.appLabel ?: packageName.substringAfterLast('.'),
                    category = app?.category ?: NotificationCategory.GENERAL,
                    isMonitored = app?.isMonitored ?: false,
                    isPaused = app?.isPaused ?: false,
                    draftRule = effective,
                    loaded = true,
                )
            }
        }
        viewModelScope.launch {
            billingRepository.proState.collect { pro ->
                _uiState.update { it.copy(isProUnlocked = pro.isProUnlocked) }
            }
        }
        viewModelScope.launch {
            shellPrefs.alarmStylePackages.collect { pkgs ->
                _uiState.update { it.copy(alarmStyleForApp = packageName in pkgs) }
            }
        }
    }

    fun setAlarmStyleForApp(enabled: Boolean) {
        _uiState.update { it.copy(alarmStyleForApp = enabled) }
    }

    fun setMonitored(monitored: Boolean) {
        _uiState.update { it.copy(isMonitored = monitored) }
    }

    fun setAppPaused(paused: Boolean) {
        _uiState.update { it.copy(isPaused = paused) }
    }

    fun updateDraft(transform: (AppRule) -> AppRule) {
        _uiState.update { it.copy(draftRule = transform(it.draftRule).copy(useCustomRule = true)) }
    }

    fun resetToDefaults() {
        _uiState.update {
            it.copy(draftRule = defaultPrefs.toEffectiveRule(appRule = null, packageName = packageName))
        }
    }

    fun applySelectedSoundProfile(profileId: String) {
        val profile = SoundProfile.fromId(profileId)
        updateDraft { it.copy(soundProfile = profile) }
    }

    fun saveRules(onSaved: () -> Unit) {
        val state = _uiState.value
        viewModelScope.launch {
            repository.setAppMonitored(state.packageName, state.isMonitored)
            repository.setAppPaused(state.packageName, state.isPaused)
            shellPrefs.setAppAlarmStyle(state.packageName, state.alarmStyleForApp)
            repository.saveAppRule(
                state.draftRule.copy(
                    packageName = state.packageName,
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
            reminderEngine.rescheduleAllActive()
            _uiState.update { it.copy(saved = true) }
            onSaved()
        }
    }
}

private enum class RulePicker {
    INTERVAL,
    MAX_ATTEMPTS,
    PRIORITY,
    STOP_CONDITION,
    SNOOZE,
    CATEGORIES,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRulesRoute(
    selectedSoundProfileResult: String?,
    onConsumeSoundResult: () -> Unit,
    onBack: () -> Unit,
    onOpenSoundPicker: (String) -> Unit,
    onOpenPro: () -> Unit,
    viewModel: AppRulesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(selectedSoundProfileResult) {
        if (!selectedSoundProfileResult.isNullOrBlank()) {
            viewModel.applySelectedSoundProfile(selectedSoundProfileResult)
            onConsumeSoundResult()
        }
    }

    var activePicker by remember { mutableStateOf<RulePicker?>(null) }
    val haptics = LocalHapticFeedback.current

    PingBackScreenCanvas(variant = PingBackBackdropVariant.SUBTLE) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(10.dp))
            PingBackDetailHeader(
                parentLabel = "Monitored apps",
                title = "App rules",
                onBack = onBack,
            )
            Spacer(Modifier.height(16.dp))

            // Highlighted App Header Card matching App Rules · Light/Dark.png
            PingBackHighlightCard(shape = RoundedCornerShape(18.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIconTile(
                        packageName = state.packageName,
                        category = state.category,
                        size = 40.dp,
                        containerColor = PingBackTheme.colors.highlightIconBackground,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.appLabel.ifBlank { "Loading…" },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        val modeLabel = if (state.draftRule.useCustomRule) "Custom rules" else "Default rules"
                        val monLabel = if (state.isMonitored) "Monitoring on" else "Monitoring off"
                        Text(
                            text = "$modeLabel · $monLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    PingBackSwitch(
                        checked = state.isMonitored,
                        onCheckedChange = viewModel::setMonitored,
                        contentDesc = "Toggle monitoring for ${state.appLabel}",
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            // One-tap smart presets for quick customization
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RulePreset.entries.forEach { preset ->
                    val matches = state.draftRule.repeatIntervalMinutes == preset.intervalMin &&
                        state.draftRule.maxAttempts == preset.maxAttempts &&
                        state.draftRule.soundProfile == preset.sound
                    PingBackFilterChip(
                        label = preset.label,
                        selected = matches,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.updateDraft {
                                it.copy(
                                    repeatIntervalMinutes = preset.intervalMin,
                                    maxAttempts = preset.maxAttempts,
                                    soundProfile = preset.sound,
                                    vibrationEnabled = preset.sound.hasVibration,
                                    snoozeDurationMinutes = preset.snoozeMin,
                                    priority = preset.priority,
                                )
                            }
                        },
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            PingBackSectionHeader(title = "Repeat")
            Spacer(Modifier.height(10.dp))
            PingBackCard {
                PingBackListRow(
                    title = "Repeat interval",
                    subtitle = "Until you check it",
                    leadingIcon = Icons.Outlined.Schedule,
                    useBareLeadingIcon = true,
                    trailingText = "Every ${state.draftRule.repeatIntervalMinutes} min",
                    showChevron = true,
                    onClick = { activePicker = RulePicker.INTERVAL },
                )
                PingBackDivider()
                val attemptsText = if (state.draftRule.maxAttempts == 0) {
                    "Unlimited"
                } else {
                    "${state.draftRule.maxAttempts} ${if (state.draftRule.maxAttempts == 1) "reminder" else "reminders"}"
                }
                PingBackListRow(
                    title = "Maximum attempts",
                    subtitle = "Per notification",
                    showChevron = true,
                    trailingText = attemptsText,
                    onClick = { activePicker = RulePicker.MAX_ATTEMPTS },
                )
            }

            Spacer(Modifier.height(20.dp))
            PingBackSectionHeader(title = "Alert")
            Spacer(Modifier.height(10.dp))
            PingBackCard {
                PingBackListRow(
                    title = "Sound profile",
                    leadingIcon = Icons.AutoMirrored.Outlined.VolumeUp,
                    useBareLeadingIcon = true,
                    trailingText = state.draftRule.soundProfile.displayName,
                    showChevron = true,
                    onClick = { onOpenSoundPicker(state.draftRule.soundProfile.id) },
                )
                PingBackDivider()
                PingBackListRow(
                    title = "Vibration",
                    subtitle = "When allowed by Android",
                    trailingContent = {
                        PingBackSwitch(
                            checked = state.draftRule.vibrationEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.updateDraft { it.copy(vibrationEnabled = enabled) }
                            },
                            contentDesc = "Vibration for ${state.appLabel}",
                        )
                    },
                )
                PingBackDivider()
                PingBackListRow(
                    title = "Priority",
                    leadingIcon = Icons.Outlined.NotificationsNone,
                    useBareLeadingIcon = true,
                    trailingText = state.draftRule.priority.label,
                    showChevron = true,
                    onClick = { activePicker = RulePicker.PRIORITY },
                )
                PingBackDivider()
                PingBackListRow(
                    title = "Alarm-style alert",
                    subtitle = "Rings & pops up full-screen like an alarm",
                    trailingContent = {
                        PingBackSwitch(
                            checked = state.alarmStyleForApp,
                            onCheckedChange = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setAlarmStyleForApp(it)
                            },
                            contentDesc = "Alarm-style alert for ${state.appLabel}",
                        )
                    },
                )
            }

            Spacer(Modifier.height(20.dp))
            PingBackSectionHeader(title = "Stop & snooze")
            Spacer(Modifier.height(10.dp))
            PingBackCard {
                PingBackListRow(
                    title = "Pause just this app",
                    subtitle = "Keep rule saved without posting alerts",
                    leadingIcon = Icons.Outlined.PauseCircleOutline,
                    useBareLeadingIcon = true,
                    trailingContent = {
                        PingBackSwitch(
                            checked = state.isPaused,
                            onCheckedChange = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setAppPaused(it)
                            },
                            contentDesc = "Pause ${state.appLabel}",
                        )
                    },
                )
                PingBackDivider()
                PingBackListRow(
                    title = "Stop reminding",
                    subtitle = state.draftRule.stopCondition.label,
                    showChevron = true,
                    onClick = { activePicker = RulePicker.STOP_CONDITION },
                )
                PingBackDivider()
                PingBackListRow(
                    title = "Snooze duration",
                    subtitle = "From a reminder action",
                    trailingText = "${state.draftRule.snoozeDurationMinutes} min",
                    showChevron = true,
                    onClick = { activePicker = RulePicker.SNOOZE },
                )
                PingBackDivider()
                val filterLabel = when {
                    !state.isProUnlocked -> "All types · Pro"
                    state.draftRule.allowedCategories.size == NotificationCategory.entries.size -> "All types"
                    else -> "${state.draftRule.allowedCategories.size} selected"
                }
                PingBackListRow(
                    title = "Notification filters",
                    subtitle = "Choose which notification categories count",
                    leadingIcon = Icons.Outlined.FilterList,
                    useBareLeadingIcon = true,
                    trailingText = filterLabel,
                    showChevron = true,
                    onClick = {
                        if (state.isProUnlocked) activePicker = RulePicker.CATEGORIES else onOpenPro()
                    },
                )
            }

            Spacer(Modifier.height(14.dp))
            val rule = state.draftRule
            val limitSummary = if (rule.maxAttempts == 0) "unlimited times" else "up to ${rule.maxAttempts} ${if (rule.maxAttempts == 1) "time" else "times"}"
            val summaryText = when {
                !state.isMonitored -> "Monitoring is off for ${state.appLabel.ifBlank { "this app" }}. Turn it on above to receive reminders."
                state.isPaused -> "Paused for ${state.appLabel.ifBlank { "this app" }}. Rule stays saved until resumed."
                else -> "Reminds ${state.appLabel.ifBlank { "this app" }} every ${rule.repeatIntervalMinutes} min, $limitSummary, using ${rule.soundProfile.displayName} · snoozes ${rule.snoozeDurationMinutes} min. Do Not Disturb still applies."
            }
            PingBackInfoBanner(
                text = summaryText,
                icon = Icons.Outlined.Lock,
            )
            if (state.draftRule.useCustomRule) {
                Spacer(Modifier.height(4.dp))
                TextButton(
                    onClick = viewModel::resetToDefaults,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text(
                        text = "Reset to global defaults",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        PingBackDivider()
        Spacer(Modifier.height(12.dp))
        PingBackPrimaryButton(
            text = "Save rules",
            leadingIcon = Icons.Outlined.Check,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.saveRules(onBack)
            },
        )
        Spacer(Modifier.height(14.dp))
    }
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
                    RulePicker.INTERVAL -> {
                        SheetTitle("Repeat interval")
                        listOf(1, 2, 5, 10, 15, 30, 60).forEach { min ->
                            SheetChoiceRow(
                                label = "Every $min min",
                                selected = state.draftRule.repeatIntervalMinutes == min,
                                onClick = {
                                    viewModel.updateDraft { it.copy(repeatIntervalMinutes = min) }
                                    activePicker = null
                                },
                            )
                        }
                        PingBackDivider(modifier = Modifier.padding(vertical = 8.dp))
                        CustomMinutesSlider(
                            label = "Custom interval",
                            initialMinutes = state.draftRule.repeatIntervalMinutes,
                            range = 1f..120f,
                            onApply = { min ->
                                viewModel.updateDraft { it.copy(repeatIntervalMinutes = min) }
                                activePicker = null
                            },
                        )
                    }
                    RulePicker.MAX_ATTEMPTS -> {
                        SheetTitle("Maximum attempts")
                        listOf(1, 3, 5, 10, 15, 0).forEach { count ->
                            val isProChoice = (count == 15 || count == 0) && !state.isProUnlocked
                            val label = when {
                                count == 0 -> "Unlimited"
                                count == 1 -> "1 reminder"
                                else -> "$count reminders"
                            } + if (isProChoice) " · Pro" else ""
                            SheetChoiceRow(
                                label = label,
                                selected = state.draftRule.maxAttempts == count,
                                onClick = {
                                    if (isProChoice) {
                                        activePicker = null
                                        onOpenPro()
                                    } else {
                                        viewModel.updateDraft { it.copy(maxAttempts = count) }
                                        activePicker = null
                                    }
                                },
                            )
                        }
                    }
                    RulePicker.PRIORITY -> {
                        SheetTitle("Alert priority")
                        ReminderPriority.entries.forEach { priority ->
                            val isProChoice = priority == ReminderPriority.HIGH && !state.isProUnlocked
                            SheetChoiceRow(
                                label = priority.label + if (isProChoice) " · Pro" else "",
                                subtitle = priority.description,
                                selected = state.draftRule.priority == priority,
                                onClick = {
                                    if (isProChoice) {
                                        activePicker = null
                                        onOpenPro()
                                    } else {
                                        viewModel.updateDraft { it.copy(priority = priority) }
                                        activePicker = null
                                    }
                                },
                            )
                        }
                    }
                    RulePicker.STOP_CONDITION -> {
                        SheetTitle("Stop reminding")
                        StopCondition.entries.forEach { condition ->
                            SheetChoiceRow(
                                label = condition.label,
                                subtitle = condition.subtitle,
                                selected = state.draftRule.stopCondition == condition,
                                onClick = {
                                    viewModel.updateDraft { it.copy(stopCondition = condition) }
                                    activePicker = null
                                },
                            )
                        }
                    }
                    RulePicker.SNOOZE -> {
                        SheetTitle("Snooze duration")
                        listOf(1, 5, 10, 15, 30, 60).forEach { min ->
                            SheetChoiceRow(
                                label = "$min min",
                                selected = state.draftRule.snoozeDurationMinutes == min,
                                onClick = {
                                    viewModel.updateDraft { it.copy(snoozeDurationMinutes = min) }
                                    activePicker = null
                                },
                            )
                        }
                        PingBackDivider(modifier = Modifier.padding(vertical = 8.dp))
                        CustomMinutesSlider(
                            label = "Custom snooze",
                            initialMinutes = state.draftRule.snoozeDurationMinutes,
                            range = 1f..120f,
                            onApply = { min ->
                                viewModel.updateDraft { it.copy(snoozeDurationMinutes = min) }
                                activePicker = null
                            },
                        )
                    }
                    RulePicker.CATEGORIES -> {
                        SheetTitle("Notification filters")
                        NotificationCategory.entries.forEach { cat ->
                            val checked = cat in state.draftRule.allowedCategories
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.updateDraft { rule ->
                                            val next = if (checked && rule.allowedCategories.size > 1) {
                                                rule.allowedCategories - cat
                                            } else {
                                                rule.allowedCategories + cat
                                            }
                                            rule.copy(allowedCategories = next)
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = null,
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = MaterialTheme.colorScheme.primary,
                                        checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = cat.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        PingBackPrimaryButton(
                            text = "Done",
                            onClick = { activePicker = null },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(bottom = 12.dp),
    )
}

@Composable
private fun CustomMinutesSlider(
    label: String,
    initialMinutes: Int,
    range: ClosedFloatingPointRange<Float>,
    onApply: (Int) -> Unit,
) {
    var value by remember(initialMinutes) {
        mutableFloatStateOf(initialMinutes.toFloat().coerceIn(range.start, range.endInclusive))
    }
    val rounded = value.roundToInt()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "$rounded min",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value,
            onValueChange = { value = it },
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = PingBackTheme.colors.surfaceSubtle,
            ),
        )
        Spacer(Modifier.height(4.dp))
        PingBackPrimaryButton(
            text = "Apply $rounded min",
            onClick = { onApply(rounded) },
        )
    }
}

@Composable
private fun SheetChoiceRow(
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
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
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
