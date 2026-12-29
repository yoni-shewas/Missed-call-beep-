package com.pingback.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.pingback.core.designsystem.components.PingBackBackdropVariant
import com.pingback.core.designsystem.components.PingBackCard
import com.pingback.core.designsystem.components.PingBackDetailHeader
import com.pingback.core.designsystem.components.PingBackDivider
import com.pingback.core.designsystem.components.PingBackHighlightCard
import com.pingback.core.designsystem.components.PingBackIconTile
import com.pingback.core.designsystem.components.PingBackInfoBanner
import com.pingback.core.designsystem.components.PingBackPrimaryButton
import com.pingback.core.designsystem.components.PingBackScreenCanvas
import com.pingback.core.designsystem.components.PingBackSectionHeader
import com.pingback.core.designsystem.components.WaveformVisualizer
import com.pingback.core.designsystem.icons.PingBackIcons
import com.pingback.core.designsystem.theme.PingBackTheme
import com.pingback.core.model.BillingRepository
import com.pingback.core.model.MonitoringRepository
import com.pingback.core.model.ReminderNotifier
import com.pingback.core.model.SoundPreviewPlayer
import com.pingback.core.model.SoundProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import java.util.Locale
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SoundStudioUiState(
    val savedProfile: SoundProfile = SoundProfile.SOFT_CHIME,
    val playingProfile: SoundProfile? = null,
    val progress: Float = 0.38f,
    val isProUnlocked: Boolean = false,
)

@HiltViewModel
class SoundStudioViewModel @Inject constructor(
    private val repository: MonitoringRepository,
    private val previewPlayer: SoundPreviewPlayer,
    private val notifier: ReminderNotifier,
    billingRepository: BillingRepository,
) : ViewModel() {

    val uiState: StateFlow<SoundStudioUiState> = combine(
        repository.observeUserPreferences(),
        previewPlayer.playingProfile,
        previewPlayer.playbackProgress,
        billingRepository.proState,
    ) { prefs, playing, progress, pro ->
        SoundStudioUiState(
            savedProfile = prefs.defaultSoundProfile,
            playingProfile = playing,
            progress = progress,
            isProUnlocked = pro.isProUnlocked,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SoundStudioUiState(),
    )

    fun togglePreview(profile: SoundProfile) {
        if (uiState.value.playingProfile == profile) {
            previewPlayer.stop()
        } else {
            previewPlayer.preview(profile, withVibration = true)
        }
    }

    fun stopPreview() {
        previewPlayer.stop()
    }

    fun saveDefaultProfile(profile: SoundProfile, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.updateUserPreferences { it.copy(defaultSoundProfile = profile) }
            notifier.ensureChannels()
            onDone()
        }
    }
}

@Composable
fun SoundStudioRoute(
    pickerMode: Boolean = false,
    initialProfileId: String? = null,
    onBack: () -> Unit,
    onProfilePicked: (String) -> Unit,
    onOpenPro: () -> Unit,
    viewModel: SoundStudioViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedProfile by remember {
        mutableStateOf(initialProfileId?.let { SoundProfile.fromId(it) } ?: state.savedProfile)
    }

    LaunchedEffect(state.savedProfile, initialProfileId) {
        if (initialProfileId == null) {
            selectedProfile = state.savedProfile
        }
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.stopPreview() }
    }

    val isSelectedPlaying = state.playingProfile == selectedProfile
    val durationLabel = if (selectedProfile.durationSec > 0f) {
        String.format(Locale.getDefault(), "%.1f sec", selectedProfile.durationSec)
    } else {
        "No sound"
    }

    val haptics = LocalHapticFeedback.current
    PingBackScreenCanvas(variant = PingBackBackdropVariant.WAVE) {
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
                parentLabel = if (pickerMode) "App rules" else "Settings",
                title = "Sound studio",
                subtitle = "Choose how reminders get your attention.",
                onBack = onBack,
            )

            Spacer(Modifier.height(16.dp))

            // Highlighted Waveform Preview Card matching Sound Studio · Light/Dark.png
            PingBackHighlightCard(shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PingBackIconTile(
                            icon = PingBackIcons.soundProfileIcon(selectedProfile),
                            size = 40.dp,
                            containerColor = PingBackTheme.colors.highlightIconBackground,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedProfile.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "Selected profile · $durationLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.togglePreview(selectedProfile)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isSelectedPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                                contentDescription = if (isSelectedPlaying) "Stop preview" else "Preview ${selectedProfile.displayName}",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    WaveformVisualizer(
                        progress = if (isSelectedPlaying) state.progress else 0.36f,
                        height = 42.dp,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Exact 5 Core Profiles matching Sound Studio · Light/Dark.png
            PingBackSectionHeader(
                title = "Alert profiles",
                trailingText = "${SoundProfile.coreProfiles.size} profiles",
            )
            Spacer(Modifier.height(10.dp))
            PingBackCard(shape = RoundedCornerShape(20.dp)) {
                SoundProfile.coreProfiles.forEachIndexed { idx, profile ->
                    if (idx > 0) PingBackDivider()
                    SoundProfileRow(
                        profile = profile,
                        selected = selectedProfile == profile,
                        playing = state.playingProfile == profile,
                        locked = false,
                        onSelect = { selectedProfile = profile },
                        onPreview = {
                            selectedProfile = profile
                            viewModel.togglePreview(profile)
                        },
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            PingBackInfoBanner(
                text = "Previews and reminders follow Android volume, vibration and Do Not Disturb settings.",
                icon = Icons.Outlined.Shield,
            )

            // Extra Pro tones cleanly below the fold
            Spacer(Modifier.height(18.dp))
            PingBackSectionHeader(
                title = "Additional tones",
                trailingText = if (state.isProUnlocked) "Unlocked" else "Pro",
                onTrailingClick = if (!state.isProUnlocked) onOpenPro else null,
            )
            Spacer(Modifier.height(10.dp))
            PingBackCard(shape = RoundedCornerShape(20.dp)) {
                SoundProfile.proProfiles.forEachIndexed { idx, profile ->
                    if (idx > 0) PingBackDivider()
                    val locked = !state.isProUnlocked
                    SoundProfileRow(
                        profile = profile,
                        selected = selectedProfile == profile,
                        playing = state.playingProfile == profile,
                        locked = locked,
                        onSelect = {
                            if (locked) onOpenPro() else selectedProfile = profile
                        },
                        onPreview = {
                            viewModel.togglePreview(profile)
                        },
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        PingBackDivider()
        Spacer(Modifier.height(12.dp))
        PingBackPrimaryButton(
            text = "Use this profile",
            leadingIcon = Icons.Outlined.Check,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                if (selectedProfile.isPro && !state.isProUnlocked) {
                    onOpenPro()
                } else if (pickerMode) {
                    onProfilePicked(selectedProfile.id)
                } else {
                    viewModel.saveDefaultProfile(selectedProfile, onBack)
                }
            },
        )
        Spacer(Modifier.height(14.dp))
    }
    }
}

@Composable
private fun SoundProfileRow(
    profile: SoundProfile,
    selected: Boolean,
    playing: Boolean,
    locked: Boolean,
    onSelect: () -> Unit,
    onPreview: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PingBackIconTile(
            icon = PingBackIcons.soundProfileIcon(profile),
            size = 38.dp,
            containerColor = if (selected) {
                PingBackTheme.colors.highlightCardBackground
            } else {
                PingBackTheme.colors.iconTileBackground
            },
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (locked) "${profile.displayName} · Pro" else profile.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = profile.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(end = 4.dp)
                    .size(18.dp),
            )
        }
        if (profile == SoundProfile.SILENT) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .size(18.dp),
            )
        } else {
            IconButton(
                onClick = onPreview,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = if (playing) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                    contentDescription = if (playing) "Stop preview" else "Play ${profile.displayName}",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
