package com.pingback.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.pingback.app.overlay.FloatingIconManager
import com.pingback.core.designsystem.components.PingBackBottomBar
import com.pingback.core.designsystem.components.PingBackNavTab
import com.pingback.core.designsystem.theme.PingBackTheme
import com.pingback.core.model.AdsRepository
import com.pingback.core.model.AppShellPreferencesRepository
import com.pingback.core.model.BackgroundPatternStyle
import com.pingback.core.model.BillingRepository
import com.pingback.core.model.MonitoringRepository
import com.pingback.core.model.PatternIntensity
import com.pingback.core.model.ReminderEngine
import com.pingback.core.model.ThemeMode
import com.pingback.core.notifications.ReminderNotificationConstants
import com.pingback.feature.activity.ActivityRoute
import com.pingback.feature.activity.ActivityTab
import com.pingback.feature.appselection.AppSelectionRoute
import com.pingback.feature.dashboard.DashboardRoute
import com.pingback.feature.onboarding.OnboardingRoute
import com.pingback.feature.quiethours.QuietHoursRoute
import com.pingback.feature.rules.AppRulesRoute
import com.pingback.feature.settings.BatteryReliabilityRoute
import com.pingback.feature.settings.PermissionsRoute
import com.pingback.feature.settings.PrivacyRoute
import com.pingback.feature.settings.ProRoute
import com.pingback.feature.settings.ReminderDefaultsRoute
import com.pingback.feature.settings.SettingsRoute
import com.pingback.feature.settings.SoundStudioRoute
import dagger.hilt.android.AndroidEntryPoint
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var repository: MonitoringRepository
    @Inject lateinit var shellPrefs: AppShellPreferencesRepository
    @Inject lateinit var adsRepository: AdsRepository
    @Inject lateinit var billingRepository: BillingRepository
    @Inject lateinit var floatingIconManager: FloatingIconManager
    @Inject lateinit var reminderEngine: ReminderEngine

    private var openActivityTabRequested by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openActivityTabRequested = intent?.getBooleanExtra(
            ReminderNotificationConstants.EXTRA_OPEN_ACTIVITY_TAB,
            false,
        ) == true

        // Refresh consent (UMP) without blocking offline startup, and connect Play Billing.
        adsRepository.refreshConsentAndInitialize(this)
        billingRepository.startConnectionAndRefresh()

        setContent {
            val prefs by repository.observeUserPreferences()
                .collectAsStateWithLifecycle(initialValue = null)
            val onboardingDone by shellPrefs.onboardingCompleted
                .collectAsStateWithLifecycle(initialValue = null)
            val patternStyle by shellPrefs.backgroundPatternStyle
                .collectAsStateWithLifecycle(initialValue = BackgroundPatternStyle.HARMONIC)
            val patternIntensity by shellPrefs.patternIntensity
                .collectAsStateWithLifecycle(initialValue = PatternIntensity.BALANCED)

            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                floatingIconManager.refreshNow()
                lifecycleScope.launch(Dispatchers.IO) {
                    runCatching { reminderEngine.checkOverdueReminders() }
                }
            }

            PingBackTheme(
                themeMode = prefs?.themeMode ?: ThemeMode.SYSTEM,
                patternStyle = patternStyle,
                patternIntensity = patternIntensity,
            ) {
                val done = onboardingDone
                if (done == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                    )
                } else {
                    PingBackAppHost(
                        onboardingCompleted = done,
                        openActivityTabRequested = openActivityTabRequested,
                        onConsumeOpenActivityTab = { openActivityTabRequested = false },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(ReminderNotificationConstants.EXTRA_OPEN_ACTIVITY_TAB, false)) {
            openActivityTabRequested = true
        }
    }
}

private object Routes {
    const val ONBOARDING = "onboarding?disclosure={disclosure}"
    const val HOME = "home"
    const val APPS = "apps"
    const val ACTIVITY = "activity?tab={tab}"
    const val SETTINGS = "settings"
    const val APP_RULES = "app_rules/{packageName}"
    const val QUIET_HOURS = "quiet_hours"
    const val SOUND_STUDIO = "sound_studio?picker={picker}&profileId={profileId}"
    const val PRO = "pro"
    const val PERMISSIONS = "permissions"
    const val BATTERY = "battery"
    const val REMINDER_DEFAULTS = "reminder_defaults"
    const val PRIVACY = "privacy"

    fun onboarding(disclosure: Boolean = false) = "onboarding?disclosure=$disclosure"
    fun activity(tab: ActivityTab = ActivityTab.ACTIVE) = "activity?tab=${tab.name}"
    fun appRules(packageName: String): String =
        "app_rules/${URLEncoder.encode(packageName, StandardCharsets.UTF_8.name())}"
    fun soundStudio(picker: Boolean = false, profileId: String? = null): String =
        "sound_studio?picker=$picker&profileId=${profileId.orEmpty()}"
}

@Composable
private fun PingBackAppHost(
    onboardingCompleted: Boolean,
    openActivityTabRequested: Boolean,
    onConsumeOpenActivityTab: () -> Unit,
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route.orEmpty()

    val rootTabRoute = when {
        currentRoute == Routes.HOME -> PingBackNavTab.HOME.route
        currentRoute == Routes.APPS -> PingBackNavTab.APPS.route
        currentRoute.startsWith("activity") -> PingBackNavTab.ACTIVITY.route
        currentRoute == Routes.SETTINGS -> PingBackNavTab.SETTINGS.route
        else -> null
    }

    LaunchedEffect(openActivityTabRequested, onboardingCompleted) {
        if (openActivityTabRequested && onboardingCompleted) {
            navController.navigate(Routes.activity(ActivityTab.ACTIVE)) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = false
            }
            onConsumeOpenActivityTab()
        }
    }

    val navigateToTab: (PingBackNavTab) -> Unit = { tab ->
        val dest = when (tab) {
            PingBackNavTab.HOME -> Routes.HOME
            PingBackNavTab.APPS -> Routes.APPS
            PingBackNavTab.ACTIVITY -> Routes.activity(ActivityTab.ACTIVE)
            PingBackNavTab.SETTINGS -> Routes.SETTINGS
        }
        navController.navigate(dest) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (rootTabRoute != null) {
                PingBackBottomBar(
                    currentRoute = rootTabRoute,
                    onTabSelected = navigateToTab,
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = if (onboardingCompleted) Routes.HOME else Routes.onboarding(false),
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
        ) {
            composable(
                route = Routes.ONBOARDING,
                arguments = listOf(
                    navArgument("disclosure") {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                ),
            ) { entry ->
                val startAtDisclosure = entry.arguments?.getBoolean("disclosure") ?: false
                OnboardingRoute(
                    startAtDisclosure = startAtDisclosure,
                    onFinished = {
                        if (startAtDisclosure) {
                            navController.popBackStack()
                        } else {
                            navController.navigate(Routes.HOME) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    },
                )
            }

            composable(Routes.HOME) {
                DashboardRoute(
                    onOpenApps = { navigateToTab(PingBackNavTab.APPS) },
                    onOpenActivityActive = {
                        navController.navigate(Routes.activity(ActivityTab.ACTIVE)) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    },
                    onOpenActivityHistory = {
                        navController.navigate(Routes.activity(ActivityTab.HISTORY)) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    },
                    onOpenQuietHours = { navController.navigate(Routes.QUIET_HOURS) },
                    onOpenSoundStudio = { navController.navigate(Routes.soundStudio()) },
                    onOpenPrivacy = { navController.navigate(Routes.PRIVACY) },
                    onOpenPermissions = { navController.navigate(Routes.onboarding(disclosure = true)) },
                )
            }

            composable(Routes.APPS) {
                AppSelectionRoute(
                    onOpenAppRules = { pkg -> navController.navigate(Routes.appRules(pkg)) },
                    onOpenPermissions = { navController.navigate(Routes.onboarding(disclosure = true)) },
                )
            }

            composable(
                route = Routes.ACTIVITY,
                arguments = listOf(
                    navArgument("tab") {
                        type = NavType.StringType
                        defaultValue = ActivityTab.ACTIVE.name
                    },
                ),
            ) { entry ->
                val tabName = entry.arguments?.getString("tab")
                val initial = runCatching { ActivityTab.valueOf(tabName.orEmpty()) }
                    .getOrDefault(ActivityTab.ACTIVE)
                ActivityRoute(
                    initialTab = initial,
                    onOpenPro = { navController.navigate(Routes.PRO) },
                )
            }

            composable(Routes.SETTINGS) {
                SettingsRoute(
                    onOpenPro = { navController.navigate(Routes.PRO) },
                    onOpenPermissions = { navController.navigate(Routes.PERMISSIONS) },
                    onOpenBattery = { navController.navigate(Routes.BATTERY) },
                    onOpenReminderDefaults = { navController.navigate(Routes.REMINDER_DEFAULTS) },
                    onOpenQuietHours = { navController.navigate(Routes.QUIET_HOURS) },
                    onOpenSoundStudio = { navController.navigate(Routes.soundStudio()) },
                    onOpenPrivacy = { navController.navigate(Routes.PRIVACY) },
                )
            }

            composable(
                route = Routes.APP_RULES,
                arguments = listOf(
                    navArgument("packageName") { type = NavType.StringType },
                ),
            ) { entry ->
                val pickedSound by entry.savedStateHandle
                    .getStateFlow<String?>("picked_sound_profile", null)
                    .collectAsStateWithLifecycle()

                AppRulesRoute(
                    selectedSoundProfileResult = pickedSound,
                    onConsumeSoundResult = {
                        entry.savedStateHandle["picked_sound_profile"] = null
                    },
                    onBack = { navController.popBackStack() },
                    onOpenSoundPicker = { currentProfileId ->
                        navController.navigate(Routes.soundStudio(picker = true, profileId = currentProfileId))
                    },
                    onOpenPro = { navController.navigate(Routes.PRO) },
                )
            }

            composable(Routes.QUIET_HOURS) {
                QuietHoursRoute(
                    onBack = { navController.popBackStack() },
                    onOpenPro = { navController.navigate(Routes.PRO) },
                )
            }

            composable(
                route = Routes.SOUND_STUDIO,
                arguments = listOf(
                    navArgument("picker") {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                    navArgument("profileId") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                val pickerMode = entry.arguments?.getBoolean("picker") ?: false
                val profileId = entry.arguments?.getString("profileId")?.takeIf { it.isNotBlank() }
                SoundStudioRoute(
                    pickerMode = pickerMode,
                    initialProfileId = profileId,
                    onBack = { navController.popBackStack() },
                    onProfilePicked = { chosenId ->
                        navController.previousBackStackEntry?.savedStateHandle?.set(
                            "picked_sound_profile",
                            chosenId,
                        )
                        navController.popBackStack()
                    },
                    onOpenPro = { navController.navigate(Routes.PRO) },
                )
            }

            composable(Routes.PRO) {
                ProRoute(onBack = { navController.popBackStack() })
            }

            composable(Routes.PERMISSIONS) {
                PermissionsRoute(
                    onBack = { navController.popBackStack() },
                    onOpenDisclosure = { navController.navigate(Routes.onboarding(disclosure = true)) },
                )
            }

            composable(Routes.BATTERY) {
                BatteryReliabilityRoute(onBack = { navController.popBackStack() })
            }

            composable(Routes.REMINDER_DEFAULTS) {
                ReminderDefaultsRoute(
                    onBack = { navController.popBackStack() },
                    onOpenSoundStudio = { navController.navigate(Routes.soundStudio()) },
                )
            }

            composable(Routes.PRIVACY) {
                PrivacyRoute(onBack = { navController.popBackStack() })
            }
        }
    }
}
