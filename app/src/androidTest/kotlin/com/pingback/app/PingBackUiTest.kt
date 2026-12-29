package com.pingback.app

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.pingback.core.designsystem.theme.PingBackTheme
import com.pingback.core.model.ActiveReminder
import com.pingback.core.model.ActiveReminderStatus
import com.pingback.core.model.NotificationCategory
import com.pingback.core.model.PermissionStatus
import com.pingback.core.model.ThemeMode
import com.pingback.core.model.TrackedApp
import com.pingback.feature.activity.ActivityScreen
import com.pingback.feature.activity.ActivityTab
import com.pingback.feature.activity.ActivityUiState
import com.pingback.feature.appselection.AppFilterTab
import com.pingback.feature.appselection.AppSelectionScreen
import com.pingback.feature.appselection.AppSelectionUiState
import com.pingback.feature.dashboard.DashboardScreen
import com.pingback.feature.dashboard.DashboardUiState
import com.pingback.feature.onboarding.OnboardingScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PingBackUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dashboard_rendersMonitoringAndPauseAction() {
        var pausedToggled = false
        composeRule.setContent {
            PingBackTheme(themeMode = ThemeMode.LIGHT) {
                DashboardScreen(
                    state = DashboardUiState(
                        permissions = PermissionStatus(true, true, false, false, false),
                        isMonitoringPaused = false,
                        monitoredAppsCount = 6,
                        activeRemindersCount = 2,
                        nextReminderTimeText = "10:45",
                    ),
                    onTogglePause = { pausedToggled = true },
                    onOpenApps = {},
                    onOpenActivityActive = {},
                    onOpenActivityHistory = {},
                    onOpenQuietHours = {},
                    onOpenSoundStudio = {},
                    onOpenPrivacy = {},
                    onOpenPermissions = {},
                )
            }
        }
        composeRule.onNodeWithText("Monitoring on").assertIsDisplayed()
        composeRule.onNodeWithText("06").assertIsDisplayed()
        composeRule.onNodeWithText("Pause monitoring").performClick()
        assertTrue(pausedToggled)
    }

    @Test
    fun dashboard_darkThemeAndPermissionNeededState() {
        composeRule.setContent {
            PingBackTheme(themeMode = ThemeMode.DARK) {
                DashboardScreen(
                    state = DashboardUiState(
                        permissions = PermissionStatus(false, false, false, false, false),
                    ),
                    onTogglePause = {},
                    onOpenApps = {},
                    onOpenActivityActive = {},
                    onOpenActivityHistory = {},
                    onOpenQuietHours = {},
                    onOpenSoundStudio = {},
                    onOpenPrivacy = {},
                    onOpenPermissions = {},
                )
            }
        }
        composeRule.onNodeWithText("ACCESS NEEDED").assertIsDisplayed()
        composeRule.onNodeWithText("Enable notification access").assertIsDisplayed()
    }

    @Test
    fun appSelection_displaysMonitoredAndDetectedGroups() {
        var rulesOpenedPkg = ""
        composeRule.setContent {
            PingBackTheme {
                AppSelectionScreen(
                    state = AppSelectionUiState(
                        filterTab = AppFilterTab.ALL,
                        monitoredApps = listOf(
                            TrackedApp("com.whatsapp", "WhatsApp", NotificationCategory.MESSAGE, true, false, 0L, 0L),
                        ),
                        detectedApps = listOf(
                            TrackedApp("com.slack", "Slack", NotificationCategory.MESSAGE, false, false, System.currentTimeMillis(), System.currentTimeMillis()),
                        ),
                        totalMonitoredCount = 1,
                        totalNewCount = 1,
                        notificationAccessGranted = true,
                    ),
                    onSearchChange = {},
                    onTabSelected = {},
                    onToggleMonitored = { _, _ -> },
                    onOpenAppRules = { rulesOpenedPkg = it },
                    onOpenPermissions = {},
                )
            }
        }
        composeRule.onNodeWithText("WhatsApp").assertIsDisplayed()
        composeRule.onNodeWithText("Slack").assertIsDisplayed()
        composeRule.onNodeWithText("WhatsApp").performClick()
        assertEquals("com.whatsapp", rulesOpenedPkg)
    }

    @Test
    fun activity_snoozeAndDismissInvokeCallbacks() {
        var snoozedId = ""
        var dismissedId = ""
        composeRule.setContent {
            PingBackTheme {
                ActivityScreen(
                    state = ActivityUiState(
                        selectedTab = ActivityTab.ACTIVE,
                        activeReminders = listOf(
                            ActiveReminder(
                                id = "rem-1",
                                sourceKeyHash = "rem-1",
                                packageName = "com.whatsapp",
                                appLabel = "WhatsApp",
                                category = NotificationCategory.MESSAGE,
                                receivedAtMs = 1_700_000_000_000L,
                                lastUpdatedAtMs = 1_700_000_000_000L,
                                nextReminderAtMs = 1_700_000_300_000L,
                                snoozedUntilMs = null,
                                remindersSent = 2,
                                maxAttempts = 5,
                                status = ActiveReminderStatus.SCHEDULED,
                            ),
                        ),
                    ),
                    onSelectTab = {},
                    onSnooze = { snoozedId = it },
                    onDismiss = { dismissedId = it },
                    onClearHistory = {},
                    onOpenPro = {},
                )
            }
        }
        composeRule.onNodeWithText("Snooze").performClick()
        composeRule.onNodeWithText("Dismiss").performClick()
        assertEquals("rem-1", snoozedId)
        assertEquals("rem-1", dismissedId)
    }

    @Test
    fun onboarding_disclosureRequiresAffirmativeAction() {
        val ack = mutableStateOf(false)
        var settingsOpened = false
        composeRule.setContent {
            PingBackTheme(themeMode = ThemeMode.LIGHT) {
                OnboardingScreen(
                    step = 1,
                    disclosureAcknowledged = ack.value,
                    permissions = PermissionStatus(false, false, false, false, false),
                    onNextWelcome = {},
                    onToggleDisclosure = { ack.value = it },
                    onContinueDisclosure = { settingsOpened = true },
                    onSkipDisclosure = {},
                    onRequestPostNotifications = {},
                    onFinish = {},
                )
            }
        }
        composeRule.onNodeWithText("Continue to Android settings").assertIsNotEnabled()
        composeRule.onNodeWithText(
            "I understand that PingBack only checks basic alert details on my phone, and I want to open Android Notification Access settings.",
        ).performClick()
        composeRule.onNodeWithText("Continue to Android settings").assertIsEnabled().performClick()
        assertTrue(settingsOpened)
    }

    @Test
    fun onboarding_welcomeAdvancesAndThemeToggleWorks() {
        val dark = mutableStateOf(false)
        var nextClicked = false
        composeRule.setContent {
            PingBackTheme(themeMode = if (dark.value) ThemeMode.DARK else ThemeMode.LIGHT) {
                OnboardingScreen(
                    step = 0,
                    disclosureAcknowledged = false,
                    permissions = PermissionStatus(false, false, false, false, false),
                    onNextWelcome = { nextClicked = true },
                    onToggleDisclosure = {},
                    onContinueDisclosure = {},
                    onSkipDisclosure = {},
                    onRequestPostNotifications = {},
                    onFinish = {},
                )
            }
        }
        composeRule.onNodeWithText("Never miss what matters").assertIsDisplayed()
        composeRule.runOnUiThread { dark.value = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Get started").performClick()
        assertTrue(nextClicked)
    }

    @Test
    fun appSelection_permissionDeniedStateAndToggleCallback() {
        var toggledPkg = ""
        var toggledValue = false
        var permOpened = false
        composeRule.setContent {
            PingBackTheme {
                AppSelectionScreen(
                    state = AppSelectionUiState(
                        notificationAccessGranted = false,
                        monitoredApps = listOf(
                            TrackedApp("com.whatsapp", "WhatsApp", NotificationCategory.MESSAGE, true, false, 0L, 0L),
                        ),
                        totalMonitoredCount = 1,
                    ),
                    onSearchChange = {},
                    onTabSelected = {},
                    onToggleMonitored = { pkg, enabled ->
                        toggledPkg = pkg
                        toggledValue = enabled
                    },
                    onOpenAppRules = {},
                    onOpenPermissions = { permOpened = true },
                )
            }
        }
        composeRule.onNodeWithText("Review & enable access").performClick()
        assertTrue(permOpened)
        composeRule.onNodeWithContentDescription("Monitor WhatsApp").performClick()
        assertEquals("com.whatsapp", toggledPkg)
        assertEquals(false, toggledValue)
    }

    @Test
    fun dashboard_resumeMonitoringCallbackWhenPaused() {
        var toggled = false
        composeRule.setContent {
            PingBackTheme {
                DashboardScreen(
                    state = DashboardUiState(
                        permissions = PermissionStatus(true, true, false, false, false),
                        isMonitoringPaused = true,
                        monitoredAppsCount = 3,
                    ),
                    onTogglePause = { toggled = true },
                    onOpenApps = {},
                    onOpenActivityActive = {},
                    onOpenActivityHistory = {},
                    onOpenQuietHours = {},
                    onOpenSoundStudio = {},
                    onOpenPrivacy = {},
                    onOpenPermissions = {},
                )
            }
        }
        composeRule.onNodeWithText("Monitoring paused").assertIsDisplayed()
        composeRule.onNodeWithText("Resume monitoring").performClick()
        assertTrue(toggled)
    }

    @Test
    fun activity_historyEmptyStateRenders() {
        composeRule.setContent {
            PingBackTheme {
                ActivityScreen(
                    state = ActivityUiState(
                        selectedTab = ActivityTab.HISTORY,
                        history = emptyList(),
                    ),
                    onSelectTab = {},
                    onSnooze = {},
                    onDismiss = {},
                    onClearHistory = {},
                    onOpenPro = {},
                )
            }
        }
        composeRule.onNodeWithText("History is empty").assertIsDisplayed()
    }

    @Test
    fun dashboard_showsQuietHoursActiveStatusInHero() {
        composeRule.setContent {
            PingBackTheme(themeMode = ThemeMode.DARK) {
                DashboardScreen(
                    state = DashboardUiState(
                        permissions = PermissionStatus(true, true, false, false, false),
                        isMonitoringPaused = false,
                        quietHoursActiveUntilText = "07:00",
                        monitoredAppsCount = 4,
                    ),
                    onTogglePause = {},
                    onOpenApps = {},
                    onOpenActivityActive = {},
                    onOpenActivityHistory = {},
                    onOpenQuietHours = {},
                    onOpenSoundStudio = {},
                    onOpenPrivacy = {},
                    onOpenPermissions = {},
                )
            }
        }
        composeRule.onNodeWithText("QUIET HOURS ACTIVE").assertIsDisplayed()
        composeRule.onNodeWithText("Alerts hushed").assertIsDisplayed()
        composeRule.onNodeWithText("Tracking silently until 07:00.").assertIsDisplayed()
    }

    @Test
    fun activity_batchSnoozeAllAndDismissAllConfirm() {
        var snoozedAll = false
        var dismissedAll = false
        val sample = listOf(
            ActiveReminder("r1", "r1", "com.a", "App A", NotificationCategory.MESSAGE, 1_700_000_000_000L, 1_700_000_000_000L, 1_700_000_300_000L, null, 0, 5, ActiveReminderStatus.SCHEDULED),
            ActiveReminder("r2", "r2", "com.b", "App B", NotificationCategory.EMAIL, 1_700_000_000_000L, 1_700_000_000_000L, 1_700_000_300_000L, null, 1, 5, ActiveReminderStatus.SCHEDULED),
        )
        composeRule.setContent {
            PingBackTheme {
                ActivityScreen(
                    state = ActivityUiState(
                        selectedTab = ActivityTab.ACTIVE,
                        activeReminders = sample,
                    ),
                    onSelectTab = {},
                    onSnooze = {},
                    onDismiss = {},
                    onSnoozeAll = { snoozedAll = true },
                    onDismissAll = { dismissedAll = true },
                    onClearHistory = {},
                    onOpenPro = {},
                )
            }
        }
        composeRule.onNodeWithText("Snooze all").performClick()
        assertTrue(snoozedAll)
        composeRule.onNodeWithText("Dismiss all").performClick()
        composeRule.onNodeWithText("Dismiss all active reminders?").assertIsDisplayed()
        composeRule.onNode(hasText("Dismiss all") and hasAnyAncestor(isDialog())).performClick()
        assertTrue(dismissedAll)
    }

    @Test
    fun dashboard_warnsWhenNotificationsAreBlockedEvenWithListenerAccess() {
        var openedPerms = false
        composeRule.setContent {
            PingBackTheme(themeMode = ThemeMode.LIGHT) {
                DashboardScreen(
                    state = DashboardUiState(
                        permissions = PermissionStatus(
                            notificationAccessGranted = true,
                            postNotificationsGranted = false,
                            overlayPermissionGranted = false,
                            ignoringBatteryOptimizations = false,
                            backgroundRestricted = false,
                        ),
                    ),
                    onTogglePause = {},
                    onOpenApps = {},
                    onOpenActivityActive = {},
                    onOpenActivityHistory = {},
                    onOpenQuietHours = {},
                    onOpenSoundStudio = {},
                    onOpenPrivacy = {},
                    onOpenPermissions = { openedPerms = true },
                )
            }
        }
        composeRule.onNodeWithText("ALERTS BLOCKED").assertIsDisplayed()
        composeRule.onNodeWithText("Turn on alerts").assertIsDisplayed()
        composeRule.onNodeWithText("Allow notifications").performClick()
        assertTrue(openedPerms)
    }
}
