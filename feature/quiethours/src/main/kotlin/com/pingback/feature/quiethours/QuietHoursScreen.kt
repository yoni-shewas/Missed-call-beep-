package com.pingback.feature.quiethours

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.pingback.core.designsystem.components.PingBackBackdropVariant
import com.pingback.core.designsystem.components.PingBackCard
import com.pingback.core.designsystem.components.PingBackDetailHeader
import com.pingback.core.designsystem.components.PingBackDivider
import com.pingback.core.designsystem.components.PingBackFilterChip
import com.pingback.core.designsystem.components.PingBackHighlightCard
import com.pingback.core.designsystem.components.PingBackIconTile
import com.pingback.core.designsystem.components.PingBackInfoBanner
import com.pingback.core.designsystem.components.PingBackOutlinedPillButton
import com.pingback.core.designsystem.components.PingBackPrimaryButton
import com.pingback.core.designsystem.components.PingBackScreenCanvas
import com.pingback.core.designsystem.components.PingBackSectionHeader
import com.pingback.core.designsystem.components.PingBackSwitch
import com.pingback.core.designsystem.components.rememberIs24HourFormat
import com.pingback.core.designsystem.theme.PingBackTheme
import com.pingback.core.model.BillingRepository
import com.pingback.core.model.MonitoringRepository
import com.pingback.core.model.QuietHoursCalculator
import com.pingback.core.model.QuietHoursSchedule
import com.pingback.core.model.ReminderEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class QuietHoursUiState(
    val primarySchedule: QuietHoursSchedule = QuietHoursSchedule(),
    val extraSchedules: List<QuietHoursSchedule> = emptyList(),
    val isProUnlocked: Boolean = false,
)

@HiltViewModel
class QuietHoursViewModel @Inject constructor(
    private val repository: MonitoringRepository,
    private val reminderEngine: ReminderEngine,
    private val billingRepository: BillingRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(QuietHoursUiState())
    val uiState: StateFlow<QuietHoursUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val schedules = repository.getQuietHoursSnapshot()
            val primary = schedules.firstOrNull { it.isPrimary } ?: QuietHoursSchedule()
            val extras = schedules.filter { !it.isPrimary }
            _uiState.update {
                it.copy(
                    primarySchedule = primary,
                    extraSchedules = extras,
                )
            }
        }
        viewModelScope.launch {
            billingRepository.proState.collect { pro ->
                _uiState.update { it.copy(isProUnlocked = pro.isProUnlocked) }
            }
        }
    }

    fun updatePrimary(transform: (QuietHoursSchedule) -> QuietHoursSchedule) {
        _uiState.update { it.copy(primarySchedule = transform(it.primarySchedule)) }
    }

    fun toggleDay(day: DayOfWeek) {
        updatePrimary { schedule ->
            val next = if (day in schedule.activeDays) {
                schedule.activeDays - day
            } else {
                schedule.activeDays + day
            }
            schedule.copy(activeDays = next)
        }
    }

    fun addExtraSchedule() {
        viewModelScope.launch {
            val index = _uiState.value.extraSchedules.size + 1
            val newSchedule = QuietHoursSchedule(
                id = 0L,
                name = "Custom window $index",
                enabled = true,
                activeDays = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY),
                startMinuteOfDay = 23 * 60,
                endMinuteOfDay = 9 * 60,
                isPrimary = false,
            )
            val id = repository.saveQuietHoursSchedule(newSchedule)
            _uiState.update {
                it.copy(extraSchedules = it.extraSchedules + newSchedule.copy(id = id))
            }
            reminderEngine.rescheduleAllActive()
        }
    }

    fun updateExtraSchedule(updated: QuietHoursSchedule) {
        viewModelScope.launch {
            val clean = updated.copy(isPrimary = false)
            repository.saveQuietHoursSchedule(clean)
            _uiState.update { state ->
                state.copy(
                    extraSchedules = state.extraSchedules.map {
                        if (it.id == clean.id) clean else it
                    },
                )
            }
            reminderEngine.rescheduleAllActive()
        }
    }

    fun deleteExtraSchedule(id: Long) {
        viewModelScope.launch {
            repository.deleteQuietHoursSchedule(id)
            _uiState.update { state ->
                state.copy(extraSchedules = state.extraSchedules.filterNot { it.id == id })
            }
            reminderEngine.rescheduleAllActive()
        }
    }

    fun saveSchedule(onSaved: () -> Unit) {
        viewModelScope.launch {
            repository.saveQuietHoursSchedule(_uiState.value.primarySchedule.copy(id = 1L, isPrimary = true))
            reminderEngine.rescheduleAllActive()
            onSaved()
        }
    }
}

private enum class EditingTime { START, END }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuietHoursRoute(
    onBack: () -> Unit,
    onOpenPro: () -> Unit,
    viewModel: QuietHoursViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val schedule = state.primarySchedule
    var editingTime by remember { mutableStateOf<EditingTime?>(null) }
    var editingExtra by remember { mutableStateOf<QuietHoursSchedule?>(null) }
    var editingExtraTime by remember { mutableStateOf<EditingTime?>(null) }

    val now = Instant.now()
    val nextWindow = remember(schedule) {
        QuietHoursCalculator.nextQuietPeriod(now, schedule)
    }
    val is24Hour = rememberIs24HourFormat()
    val haptics = LocalHapticFeedback.current

    PingBackScreenCanvas(variant = PingBackBackdropVariant.ORBIT) {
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
                parentLabel = "Settings",
                title = "Quiet hours",
                subtitle = "Pause reminder alerts on a weekly schedule.",
                onBack = onBack,
            )

            Spacer(Modifier.height(16.dp))

            // Highlighted toggle header matching Quiet Hours · Light/Dark.png
            PingBackHighlightCard(shape = RoundedCornerShape(18.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PingBackIconTile(
                        icon = Icons.Outlined.DarkMode,
                        size = 40.dp,
                        containerColor = PingBackTheme.colors.highlightIconBackground,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (schedule.enabled) "Quiet hours on" else "Quiet hours off",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Monitoring continues while alerts are paused.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    PingBackSwitch(
                        checked = schedule.enabled,
                        onCheckedChange = { enabled ->
                            viewModel.updatePrimary { it.copy(enabled = enabled) }
                        },
                        contentDesc = "Toggle quiet hours",
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Weekly Schedule
            PingBackSectionHeader(
                title = "Weekly schedule",
                trailingText = QuietHoursCalculator.summarizeDays(schedule.activeDays),
            )
            Spacer(Modifier.height(10.dp))
            PingBackCard(shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        QuietHoursCalculator.orderedDays.forEach { day ->
                            val selected = day in schedule.activeDays
                            DayChip(
                                day = day,
                                selected = selected,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.toggleDay(day)
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    val weekdays = setOf(
                        DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                        DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
                    )
                    val weekends = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
                    val everyDay = DayOfWeek.entries.toSet()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PingBackFilterChip(
                            label = "Weekdays",
                            selected = schedule.activeDays == weekdays,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.updatePrimary { it.copy(activeDays = weekdays) }
                            },
                        )
                        PingBackFilterChip(
                            label = "Weekends",
                            selected = schedule.activeDays == weekends,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.updatePrimary { it.copy(activeDays = weekends) }
                            },
                        )
                        PingBackFilterChip(
                            label = "Every day",
                            selected = schedule.activeDays == everyDay,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.updatePrimary { it.copy(activeDays = everyDay) }
                            },
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (schedule.spansMidnight) {
                            "Starts on each selected day and ends the next morning."
                        } else {
                            "Starts and ends on each selected day."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Quiet Window time cards
            PingBackSectionHeader(
                title = "Quiet window",
                trailingText = "Local time",
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TimeWindowCard(
                    label = "Starts",
                    timeText = QuietHoursCalculator.formatMinuteOfDay(schedule.startMinuteOfDay, is24Hour),
                    caption = "Selected day",
                    onClick = { editingTime = EditingTime.START },
                    modifier = Modifier.weight(1f),
                )
                TimeWindowCard(
                    label = "Ends",
                    timeText = QuietHoursCalculator.formatMinuteOfDay(schedule.endMinuteOfDay, is24Hour),
                    caption = if (schedule.spansMidnight) "Next morning" else "Same day",
                    onClick = { editingTime = EditingTime.END },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(16.dp))

            // Next Quiet Period card
            PingBackHighlightCard(shape = RoundedCornerShape(18.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = "NEXT QUIET PERIOD",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        val durMinutes = if (schedule.spansMidnight) {
                            (1440 - schedule.startMinuteOfDay) + schedule.endMinuteOfDay
                        } else {
                            (schedule.endMinuteOfDay - schedule.startMinuteOfDay).coerceAtLeast(0)
                        }
                        Text(
                            text = "${durMinutes / 60}h ${(durMinutes % 60).toString().padStart(2, '0')}m",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    if (nextWindow != null) {
                        Text(
                            text = QuietHoursCalculator.formatWindowHeading(nextWindow, LocalDate.now(), is24Hour),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = QuietHoursCalculator.formatWindowRange(nextWindow),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = "No days selected",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Pick at least one day above to activate a quiet window.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    QuietHoursTimelineBar(
                        startMinute = schedule.startMinuteOfDay,
                        endMinute = schedule.endMinuteOfDay,
                        is24Hour = is24Hour,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            PingBackInfoBanner(
                text = "Pending reminders pick back up after quiet hours if the alert is still waiting for you.",
                icon = Icons.Outlined.NotificationsNone,
            )

            // Extra Custom Schedules (Pro) — cleanly below the fold to preserve Figma view!
            Spacer(Modifier.height(18.dp))
            PingBackSectionHeader(
                title = "Additional schedules",
                trailingText = if (state.isProUnlocked) "Pro active" else "Pro",
                onTrailingClick = if (!state.isProUnlocked) onOpenPro else null,
            )
            Spacer(Modifier.height(10.dp))
            if (state.extraSchedules.isNotEmpty()) {
                PingBackCard {
                    state.extraSchedules.forEachIndexed { idx, extra ->
                        if (idx > 0) PingBackDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editingExtra = extra }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(extra.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    QuietHoursCalculator.formatSummaryLine(extra, is24Hour),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            PingBackSwitch(
                                checked = extra.enabled,
                                onCheckedChange = { enabled ->
                                    viewModel.updateExtraSchedule(extra.copy(enabled = enabled))
                                },
                                contentDesc = "Toggle ${extra.name}",
                            )
                            IconButton(onClick = { viewModel.deleteExtraSchedule(extra.id) }) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete schedule",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            PingBackOutlinedPillButton(
                text = if (state.isProUnlocked) "Add quiet window" else "Unlock multiple windows · Pro",
                leadingIcon = Icons.Outlined.Add,
                onClick = { if (state.isProUnlocked) viewModel.addExtraSchedule() else onOpenPro() },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(18.dp))
        }

        PingBackDivider()
        Spacer(Modifier.height(12.dp))
        PingBackPrimaryButton(
            text = "Save schedule",
            leadingIcon = Icons.Outlined.Check,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.saveSchedule(onBack)
            },
        )
        Spacer(Modifier.height(14.dp))
    }
    }

    editingTime?.let { target ->
        val initialMinutes = if (target == EditingTime.START) {
            schedule.startMinuteOfDay
        } else {
            schedule.endMinuteOfDay
        }
        val pickerState = rememberTimePickerState(
            initialHour = initialMinutes / 60,
            initialMinute = initialMinutes % 60,
            is24Hour = is24Hour,
        )
        AlertDialog(
            onDismissRequest = { editingTime = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(if (target == EditingTime.START) "Start time" else "End time") },
            text = {
                TimePicker(state = pickerState)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val minutes = pickerState.hour * 60 + pickerState.minute
                        viewModel.updatePrimary {
                            if (target == EditingTime.START) it.copy(startMinuteOfDay = minutes)
                            else it.copy(endMinuteOfDay = minutes)
                        }
                        editingTime = null
                    },
                ) {
                    Text("Set")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingTime = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    editingExtra?.let { extraDraft ->
        ModalBottomSheet(
            onDismissRequest = { editingExtra = null },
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
                    text = extraDraft.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    QuietHoursCalculator.orderedDays.forEach { day ->
                        val selected = day in extraDraft.activeDays
                        DayChip(
                            day = day,
                            selected = selected,
                            onClick = {
                                val nextDays = if (selected) extraDraft.activeDays - day
                                else extraDraft.activeDays + day
                                editingExtra = extraDraft.copy(activeDays = nextDays)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TimeWindowCard(
                        label = "Starts",
                        timeText = QuietHoursCalculator.formatMinuteOfDay(extraDraft.startMinuteOfDay, is24Hour),
                        caption = "Selected day",
                        onClick = { editingExtraTime = EditingTime.START },
                        modifier = Modifier.weight(1f),
                    )
                    TimeWindowCard(
                        label = "Ends",
                        timeText = QuietHoursCalculator.formatMinuteOfDay(extraDraft.endMinuteOfDay, is24Hour),
                        caption = if (extraDraft.spansMidnight) "Next morning" else "Same day",
                        onClick = { editingExtraTime = EditingTime.END },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(16.dp))
                PingBackPrimaryButton(
                    text = "Save window",
                    leadingIcon = Icons.Outlined.Check,
                    onClick = {
                        viewModel.updateExtraSchedule(extraDraft)
                        editingExtra = null
                    },
                )
            }
        }
    }

    val currentExtraForTime = editingExtra
    val extraTimeTarget = editingExtraTime
    if (currentExtraForTime != null && extraTimeTarget != null) {
        val initialMinutes = if (extraTimeTarget == EditingTime.START) {
            currentExtraForTime.startMinuteOfDay
        } else {
            currentExtraForTime.endMinuteOfDay
        }
        val pickerState = rememberTimePickerState(
            initialHour = initialMinutes / 60,
            initialMinute = initialMinutes % 60,
            is24Hour = is24Hour,
        )
        AlertDialog(
            onDismissRequest = { editingExtraTime = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(if (extraTimeTarget == EditingTime.START) "Start time" else "End time") },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val minutes = pickerState.hour * 60 + pickerState.minute
                        editingExtra = if (extraTimeTarget == EditingTime.START) {
                            currentExtraForTime.copy(startMinuteOfDay = minutes)
                        } else {
                            currentExtraForTime.copy(endMinuteOfDay = minutes)
                        }
                        editingExtraTime = null
                    },
                ) {
                    Text("Set")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingExtraTime = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun DayChip(
    day: DayOfWeek,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) PingBackTheme.colors.highlightCardBackground else PingBackTheme.colors.surfaceSubtle
    val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = modifier
            .height(58.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = bg,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = day.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 11.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            Icon(
                imageVector = if (selected) Icons.Outlined.Check else Icons.Outlined.Schedule,
                contentDescription = if (selected) "Selected" else "Off",
                tint = fg,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun QuietHoursTimelineBar(
    startMinute: Int,
    endMinute: Int,
    is24Hour: Boolean,
) {
    val trackColor = PingBackTheme.colors.highlightIconBackground.copy(alpha = 0.65f)
    val activeColor = MaterialTheme.colorScheme.primary
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val s = (startMinute.coerceIn(0, 1440) / 1440f)
    val e = (endMinute.coerceIn(0, 1440) / 1440f)

    Column(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp),
        ) {
            val h = size.height
            val r = CornerRadius(h / 2f, h / 2f)
            drawRoundRect(color = trackColor, size = size, cornerRadius = r)
            if (e > s) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(size.width * s, 0f),
                    size = Size(size.width * (e - s), h),
                    cornerRadius = r,
                )
            } else {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(size.width * s, 0f),
                    size = Size(size.width * (1f - s), h),
                    cornerRadius = r,
                )
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(0f, 0f),
                    size = Size(size.width * e, h),
                    cornerRadius = r,
                )
            }
            for (q in 1..3) {
                val x = size.width * (q / 4f)
                drawLine(
                    color = tickColor,
                    start = Offset(x, 0f),
                    end = Offset(x, h),
                    strokeWidth = 1.dp.toPx(),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val labels = if (is24Hour) {
                listOf("00:00", "06:00", "12:00", "18:00", "24:00")
            } else {
                listOf("12 AM", "6 AM", "12 PM", "6 PM", "12 AM")
            }
            labels.forEach { lbl ->
                Text(
                    text = lbl,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        letterSpacing = 0.2.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TimeWindowCard(
    label: String,
    timeText: String,
    caption: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PingBackCard(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Icon(
                    imageVector = Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = timeText,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 28.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
