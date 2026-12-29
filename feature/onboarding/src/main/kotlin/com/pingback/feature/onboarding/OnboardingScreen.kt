package com.pingback.feature.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.pingback.core.designsystem.components.PingBackBackdropVariant
import com.pingback.core.designsystem.components.PingBackBrandMark
import com.pingback.core.designsystem.components.PingBackCard
import com.pingback.core.designsystem.components.PingBackDivider
import com.pingback.core.designsystem.components.PingBackHighlightCard
import com.pingback.core.designsystem.components.PingBackInfoBanner
import com.pingback.core.designsystem.components.PingBackListRow
import com.pingback.core.designsystem.components.PingBackPrimaryButton
import com.pingback.core.designsystem.components.PingBackPulseRing
import com.pingback.core.designsystem.components.PingBackScreenCanvas
import com.pingback.core.designsystem.components.PingBackSectionHeader
import com.pingback.core.designsystem.theme.PingBackTheme
import com.pingback.core.model.AppShellPreferencesRepository
import com.pingback.core.model.PermissionChecker
import com.pingback.core.model.PermissionStatus
import com.pingback.core.permissions.PermissionIntents
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val permissionChecker: PermissionChecker,
    private val shellPrefs: AppShellPreferencesRepository,
) : ViewModel() {

    private val _permissions = MutableStateFlow(permissionChecker.status())
    val permissions: StateFlow<PermissionStatus> = _permissions.asStateFlow()

    fun refreshPermissions() {
        _permissions.value = permissionChecker.status()
    }

    fun recordDisclosureAccepted() {
        viewModelScope.launch {
            shellPrefs.setDisclosureAccepted(true)
        }
    }

    fun finishOnboarding(onDone: () -> Unit) {
        viewModelScope.launch {
            shellPrefs.setOnboardingCompleted(true)
            onDone()
        }
    }
}

@Composable
fun OnboardingRoute(
    startAtDisclosure: Boolean = false,
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    var step by remember { mutableIntStateOf(if (startAtDisclosure) 1 else 0) }
    var disclosureAcknowledged by remember { mutableStateOf(false) }

    val postNotifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshPermissions()
    }

    OnboardingScreen(
        step = step,
        disclosureAcknowledged = disclosureAcknowledged,
        permissions = permissions,
        startAtDisclosure = startAtDisclosure,
        onNextWelcome = { step = 1 },
        onToggleDisclosure = { disclosureAcknowledged = it },
        onContinueDisclosure = {
            viewModel.recordDisclosureAccepted()
            if (permissions.notificationAccessGranted) {
                if (startAtDisclosure) {
                    viewModel.finishOnboarding(onFinished)
                } else {
                    step = 2
                }
            } else {
                PermissionIntents.safeStart(
                    context,
                    PermissionIntents.notificationListenerSettings(),
                )
            }
        },
        onSkipDisclosure = {
            if (startAtDisclosure) onFinished() else step = 2
        },
        onRequestPostNotifications = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                postNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        onFinish = { viewModel.finishOnboarding(onFinished) },
    )
}

@Composable
fun OnboardingScreen(
    step: Int,
    disclosureAcknowledged: Boolean,
    permissions: PermissionStatus,
    startAtDisclosure: Boolean = false,
    onNextWelcome: () -> Unit,
    onToggleDisclosure: (Boolean) -> Unit,
    onContinueDisclosure: () -> Unit,
    onSkipDisclosure: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onFinish: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    PingBackScreenCanvas(variant = PingBackBackdropVariant.HERO) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(16.dp))

        // Progress dots
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PingBackBrandMark(size = 32.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "PingBack",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { idx ->
                    Box(
                        modifier = Modifier
                            .width(if (idx == step) 20.dp else 6.dp)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (idx <= step) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    PingBackTheme.colors.border
                                },
                            ),
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(24.dp))

            when (step) {
                0 -> WelcomeStep()
                1 -> DisclosureStep(
                    acknowledged = disclosureAcknowledged,
                    notificationAccessGranted = permissions.notificationAccessGranted,
                    onToggleAcknowledge = onToggleDisclosure,
                )
                else -> AlertsPermissionStep(
                    postNotificationsGranted = permissions.postNotificationsGranted,
                    notificationAccessGranted = permissions.notificationAccessGranted,
                )
            }

            Spacer(Modifier.height(24.dp))
        }

        when (step) {
            0 -> {
                PingBackPrimaryButton(
                    text = "Get started",
                    leadingIcon = Icons.AutoMirrored.Outlined.ArrowForward,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onNextWelcome()
                    },
                )
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = onFinish,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Explore app first",
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            1 -> {
                val actionLabel = if (permissions.notificationAccessGranted) {
                    "Continue"
                } else {
                    "Continue to Android settings"
                }
                PingBackPrimaryButton(
                    text = actionLabel,
                    leadingIcon = if (permissions.notificationAccessGranted) Icons.Outlined.Check else Icons.Outlined.Shield,
                    enabled = permissions.notificationAccessGranted || disclosureAcknowledged,
                    onClick = onContinueDisclosure,
                )
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = onSkipDisclosure,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Not now",
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            else -> {
                if (!permissions.postNotificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    PingBackPrimaryButton(
                        text = "Allow reminder notifications",
                        leadingIcon = Icons.Outlined.NotificationsActive,
                        onClick = onRequestPostNotifications,
                    )
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        onClick = onFinish,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Finish setup",
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                } else {
                    PingBackPrimaryButton(
                        text = "Open PingBack",
                        leadingIcon = Icons.Outlined.Check,
                        onClick = onFinish,
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
    }
}

@Composable
private fun WelcomeStep() {
    PingBackHighlightCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ON-DEVICE UTILITY",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Never miss what matters",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Gentle repeat reminders for missed calls, messages, and important apps until you clear them.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            PingBackPulseRing(isActive = true, size = 78.dp)
        }
    }

    Spacer(Modifier.height(22.dp))
    PingBackSectionHeader(title = "Built for calm reliability")
    Spacer(Modifier.height(10.dp))

    PingBackCard {
        PingBackListRow(
            title = "You choose every app",
            subtitle = "Apps are discovered only as notifications arrive — no full app-list permission.",
            leadingIcon = Icons.Outlined.NotificationsNone,
        )
        PingBackDivider()
        PingBackListRow(
            title = "100% offline core",
            subtitle = "Rules, scheduling, and history stay locally on your phone with no account.",
            leadingIcon = Icons.Outlined.WifiOff,
        )
        PingBackDivider()
        PingBackListRow(
            title = "Respects Android controls",
            subtitle = "Follows Do Not Disturb, volume, quiet hours, and clears automatically when handled.",
            leadingIcon = Icons.Outlined.DoNotDisturbOn,
        )
    }

    Spacer(Modifier.height(14.dp))
    PingBackInfoBanner(
        text = "Never asks for call history, texts, contacts, or accessibility access.",
        icon = Icons.Outlined.Lock,
    )
}

@Composable
private fun DisclosureStep(
    acknowledged: Boolean,
    notificationAccessGranted: Boolean,
    onToggleAcknowledge: (Boolean) -> Unit,
) {
    Text(
        text = "Notification access disclosure",
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = "Please review what PingBack accesses before enabling Android Notification Access.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(Modifier.height(18.dp))
    PingBackCard {
        PingBackListRow(
            title = "What PingBack observes",
            subtitle = "Notifications posted and removed on this device so PingBack can detect alerts from apps you explicitly select.",
            leadingIcon = Icons.Outlined.NotificationsActive,
            subtitleMaxLines = Int.MAX_VALUE,
        )
        PingBackDivider()
        PingBackListRow(
            title = "Only basic alert details",
            subtitle = "Which app sent it, the alert type (like a missed call or message), the time it arrived, and a private scrambled code to prevent repeats.",
            leadingIcon = Icons.Outlined.Shield,
            subtitleMaxLines = Int.MAX_VALUE,
        )
        PingBackDivider()
        PingBackListRow(
            title = "Local-only processing",
            subtitle = "Message text, bodies, titles, conversation content, and phone numbers are never stored, uploaded, or sold.",
            leadingIcon = Icons.Outlined.Lock,
            subtitleMaxLines = Int.MAX_VALUE,
        )
    }

    Spacer(Modifier.height(12.dp))
    PingBackInfoBanner(
        text = "Why it is needed: Without Notification Access, PingBack cannot know when an app alert arrives or is cleared. You can revoke access anytime in Android Settings.",
        icon = Icons.Outlined.Shield,
    )

    Spacer(Modifier.height(14.dp))
    if (notificationAccessGranted) {
        PingBackHighlightCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Notification access is enabled on this device.",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
    } else {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable { onToggleAcknowledge(!acknowledged) },
            shape = RoundedCornerShape(16.dp),
            color = PingBackTheme.colors.highlightCardBackground,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = acknowledged,
                    onCheckedChange = onToggleAcknowledge,
                    colors = CheckboxDefaults.colors(
                        checkedColor = MaterialTheme.colorScheme.primary,
                        checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "I understand that PingBack only checks basic alert details on my phone, and I want to open Android Notification Access settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
    }
}

@Composable
private fun AlertsPermissionStep(
    postNotificationsGranted: Boolean,
    notificationAccessGranted: Boolean,
) {
    Text(
        text = "Enable reminder alerts",
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = "Allow PingBack to post local reminder notifications with Snooze and Dismiss actions.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(20.dp))

    PingBackCard {
        PingBackListRow(
            title = "Notification access",
            subtitle = if (notificationAccessGranted) "Connected on this device" else "Skipped — enable later in Settings",
            leadingIcon = Icons.Outlined.Shield,
            trailingText = if (notificationAccessGranted) "Granted" else "Off",
        )
        PingBackDivider()
        PingBackListRow(
            title = "Post notifications",
            subtitle = if (postNotificationsGranted) "Reminder alerts allowed" else "Needed so Android displays reminders",
            leadingIcon = Icons.Outlined.NotificationsActive,
            trailingText = if (postNotificationsGranted) "Granted" else "Needed",
        )
    }

    Spacer(Modifier.height(14.dp))
    PingBackInfoBanner(
        text = "PingBack saves battery by letting Android group reminders instead of running nonstop in the background. You can customize sounds, quiet hours, or an optional floating bubble anytime.",
        icon = Icons.Outlined.Lock,
    )
}
