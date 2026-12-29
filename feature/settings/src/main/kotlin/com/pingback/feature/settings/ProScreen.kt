package com.pingback.feature.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pingback.core.designsystem.components.PingBackBackdropVariant
import com.pingback.core.designsystem.components.PingBackCard
import com.pingback.core.designsystem.components.PingBackDetailHeader
import com.pingback.core.designsystem.components.PingBackDivider
import com.pingback.core.designsystem.components.PingBackHighlightCard
import com.pingback.core.designsystem.components.PingBackIconTile
import com.pingback.core.designsystem.components.PingBackInfoBanner
import com.pingback.core.designsystem.components.PingBackListRow
import com.pingback.core.designsystem.components.PingBackPrimaryButton
import com.pingback.core.designsystem.components.PingBackScreenCanvas
import com.pingback.core.designsystem.components.PingBackSectionHeader
import com.pingback.core.designsystem.icons.PingBackIcons
import com.pingback.core.designsystem.theme.PingBackTheme
import com.pingback.core.model.BillingRepository
import com.pingback.core.model.ProState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class ProViewModel @Inject constructor(
    private val billingRepository: BillingRepository,
) : ViewModel() {
    val proState: StateFlow<ProState> = billingRepository.proState
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProState())

    fun refresh() = billingRepository.startConnectionAndRefresh()
    fun purchase(activity: Activity) = billingRepository.launchPurchaseFlow(activity)
    fun restore() = billingRepository.restorePurchases()
}

@Composable
fun ProRoute(
    onBack: () -> Unit,
    viewModel: ProViewModel = hiltViewModel(),
) {
    val state by viewModel.proState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.refresh()
    }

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
                parentLabel = "Settings",
                onBack = onBack,
            )

            Spacer(Modifier.height(10.dp))

            // Hero Card matching Pro · Light/Dark.png
            PingBackHighlightCard(shape = RoundedCornerShape(22.dp)) {
                Column(modifier = Modifier.padding(18.dp)) {
                    androidx.compose.foundation.layout.Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PingBackIconTile(
                            icon = PingBackIcons.ProCrosshair,
                            size = 36.dp,
                            containerColor = PingBackTheme.colors.highlightIconBackground,
                        )
                        Spacer(Modifier.padding(start = 10.dp))
                        Text(
                            text = "PINGBACK PRO",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = if (state.isProUnlocked) {
                            "PingBack Pro is active"
                        } else {
                            "More control over your reminders"
                        },
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (state.isProUnlocked) {
                            "All Pro tools, tones, schedules, and ad-free monitoring are unlocked on this device."
                        } else {
                            "Fine-tune what repeats, when it repeats and how it sounds."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            PingBackSectionHeader(title = "What you unlock")
            Spacer(Modifier.height(8.dp))

            PingBackCard(shape = RoundedCornerShape(20.dp)) {
                PingBackListRow(
                    title = "Advanced per-app rules",
                    subtitle = "Fine-tune priority and repeat limits.",
                    leadingIcon = PingBackIcons.Sliders,
                    rowVerticalPadding = 8.dp,
                    minHeight = 50.dp,
                )
                PingBackDivider()
                PingBackListRow(
                    title = "Custom schedules",
                    subtitle = "Create multiple quiet windows.",
                    leadingIcon = Icons.Outlined.CalendarMonth,
                    rowVerticalPadding = 8.dp,
                    minHeight = 50.dp,
                )
                PingBackDivider()
                PingBackListRow(
                    title = "Additional sounds",
                    subtitle = "Choose from more alert tones.",
                    leadingIcon = Icons.AutoMirrored.Outlined.VolumeUp,
                    rowVerticalPadding = 8.dp,
                    minHeight = 50.dp,
                )
                PingBackDivider()
                PingBackListRow(
                    title = "Notification filters",
                    subtitle = "Choose which notification types count.",
                    leadingIcon = Icons.Outlined.FilterList,
                    rowVerticalPadding = 8.dp,
                    minHeight = 50.dp,
                )
                PingBackDivider()
                PingBackListRow(
                    title = "Reminder insights",
                    subtitle = "See trends in your on-device activity.",
                    leadingIcon = Icons.Outlined.BarChart,
                    rowVerticalPadding = 8.dp,
                    minHeight = 50.dp,
                )
                PingBackDivider()
                PingBackListRow(
                    title = "Ad-free experience",
                    subtitle = "Use PingBack without ads.",
                    leadingIcon = Icons.Outlined.Block,
                    rowVerticalPadding = 8.dp,
                    minHeight = 50.dp,
                )
            }

            Spacer(Modifier.height(12.dp))
            PingBackInfoBanner(
                text = "Core reminders and on-device privacy stay free.",
                icon = Icons.Outlined.Lock,
            )

            if (!state.statusMessage.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = state.statusMessage!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.isError) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            Spacer(Modifier.height(12.dp))
        }

        val ctaLabel = when {
            state.isProUnlocked -> "Pro unlocked"
            state.formattedPrice != null -> "Unlock lifetime · ${state.formattedPrice}"
            else -> "View purchase options"
        }
        Spacer(Modifier.height(10.dp))
        PingBackPrimaryButton(
            text = ctaLabel,
            leadingIcon = if (state.isProUnlocked) Icons.Outlined.Check else Icons.AutoMirrored.Outlined.ArrowForward,
            enabled = !state.isProUnlocked && !state.isLoading,
            onClick = {
                context.findActivity()?.let { viewModel.purchase(it) }
            },
        )
        Spacer(Modifier.height(4.dp))
        TextButton(
            onClick = viewModel::restore,
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally),
        ) {
            Text(
                text = "Restore purchase",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
