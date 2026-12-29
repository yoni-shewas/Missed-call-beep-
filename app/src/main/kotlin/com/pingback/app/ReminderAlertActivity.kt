package com.pingback.app

import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.pingback.core.designsystem.components.PingBackBackdropVariant
import com.pingback.core.designsystem.components.PingBackBrandMark
import com.pingback.core.designsystem.components.PingBackCard
import com.pingback.core.designsystem.components.PingBackOutlinedPillButton
import com.pingback.core.designsystem.components.PingBackPrimaryButton
import com.pingback.core.designsystem.components.PingBackScreenCanvas
import com.pingback.core.designsystem.components.rememberIs24HourFormat
import com.pingback.core.designsystem.theme.PingBackTheme
import com.pingback.core.model.AppShellPreferencesRepository
import com.pingback.core.model.BackgroundPatternStyle
import com.pingback.core.model.MonitoringRepository
import com.pingback.core.model.PatternIntensity
import com.pingback.core.model.QuietHoursCalculator
import com.pingback.core.model.ReminderEngine
import com.pingback.core.model.SoundProfile
import com.pingback.core.model.ThemeMode
import com.pingback.core.notifications.ReminderNotificationConstants
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Optional full-screen alarm-style alert screen shown over the lock screen or when
 * the user taps an alarm-style reminder notification. Plays a gentle looping tone
 * and vibration pulse that stop immediately on Snooze, Dismiss, or after 60s.
 */
@AndroidEntryPoint
class ReminderAlertActivity : ComponentActivity() {

    @Inject lateinit var reminderEngine: ReminderEngine
    @Inject lateinit var repository: MonitoringRepository
    @Inject lateinit var shellPrefs: AppShellPreferencesRepository

    private var mediaPlayer: MediaPlayer? = null
    private var vibrationJob: Job? = null
    private var autoSilenceJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenWindow()

        val reminderId = intent.getStringExtra(ReminderNotificationConstants.EXTRA_REMINDER_ID).orEmpty()
        val appLabel = intent.getStringExtra(ReminderNotificationConstants.EXTRA_APP_LABEL).orEmpty().ifBlank { "PingBack" }
        val remindersSent = intent.getIntExtra(ReminderNotificationConstants.EXTRA_REMINDERS_SENT, 1)
        val receivedAtMs = intent.getLongExtra(ReminderNotificationConstants.EXTRA_RECEIVED_AT_MS, System.currentTimeMillis())
        val soundProfile = SoundProfile.fromId(intent.getStringExtra(ReminderNotificationConstants.EXTRA_SOUND_PROFILE_ID))
        val vibrationEnabled = intent.getBooleanExtra(ReminderNotificationConstants.EXTRA_VIBRATION_ENABLED, true)
        val snoozeMinutes = intent.getIntExtra(ReminderNotificationConstants.EXTRA_SNOOZE_MINUTES, 15)
        val isTest = intent.getBooleanExtra(ReminderNotificationConstants.EXTRA_IS_TEST_ALERT, false)

        startGentleAlarmFeedback(soundProfile, vibrationEnabled)

        setContent {
            val prefs by repository.observeUserPreferences().collectAsStateWithLifecycle(initialValue = null)
            val patternStyle by shellPrefs.backgroundPatternStyle.collectAsStateWithLifecycle(initialValue = BackgroundPatternStyle.HARMONIC)
            val patternIntensity by shellPrefs.patternIntensity.collectAsStateWithLifecycle(initialValue = PatternIntensity.BALANCED)
            val is24Hour = rememberIs24HourFormat()

            PingBackTheme(
                themeMode = prefs?.themeMode ?: ThemeMode.SYSTEM,
                patternStyle = patternStyle,
                patternIntensity = patternIntensity,
            ) {
                FullScreenAlertContent(
                    appLabel = appLabel,
                    receivedTimeText = QuietHoursCalculator.formatEpochMs(receivedAtMs, is24Hour = is24Hour),
                    currentTimeText = QuietHoursCalculator.formatEpochMs(System.currentTimeMillis(), is24Hour = is24Hour),
                    remindersSent = remindersSent,
                    snoozeMinutes = snoozeMinutes,
                    isTest = isTest,
                    onSnooze = {
                        stopFeedback()
                        if (isTest) {
                            NotificationManagerCompat.from(this)
                                .cancel(ReminderNotificationConstants.notificationId(reminderId))
                            finish()
                        } else {
                            lifecycleScope.launch(Dispatchers.IO) {
                                reminderEngine.snoozeReminder(reminderId, snoozeMinutes)
                            }
                            finish()
                        }
                    },
                    onDismiss = {
                        stopFeedback()
                        if (isTest) {
                            NotificationManagerCompat.from(this)
                                .cancel(ReminderNotificationConstants.notificationId(reminderId))
                            finish()
                        } else {
                            lifecycleScope.launch(Dispatchers.IO) {
                                reminderEngine.dismissReminder(reminderId)
                            }
                            finish()
                        }
                    },
                    onOpenApp = {
                        stopFeedback()
                        val open = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra(ReminderNotificationConstants.EXTRA_OPEN_ACTIVITY_TAB, true)
                        }
                        startActivity(open)
                        finish()
                    },
                )
            }
        }
    }

    private fun configureLockScreenWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun startGentleAlarmFeedback(profile: SoundProfile, vibrationEnabled: Boolean) {
        if (profile.hasAudio) {
            val uri = ReminderNotificationConstants.soundUri(this, profile)
            if (uri != null) {
                runCatching {
                    val player = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ALARM)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build(),
                        )
                        setDataSource(this@ReminderAlertActivity, uri)
                        isLooping = true
                        prepare()
                        start()
                    }
                    mediaPlayer = player
                }
            }
        }

        if (vibrationEnabled && profile.hasVibration) {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Vibrator::class.java)
            }
            if (vibrator?.hasVibrator() == true) {
                vibrationJob = lifecycleScope.launch {
                    while (true) {
                        runCatching {
                            vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 260, 180, 260), -1))
                        }
                        delay(2_200L)
                    }
                }
            }
        }

        // Auto-silence after 60 seconds so an unattended phone never rings endlessly.
        autoSilenceJob = lifecycleScope.launch {
            delay(60_000L)
            stopFeedback()
        }
    }

    private fun stopFeedback() {
        autoSilenceJob?.cancel()
        autoSilenceJob = null
        vibrationJob?.cancel()
        vibrationJob = null
        val p = mediaPlayer
        mediaPlayer = null
        runCatching { p?.stop() }
        runCatching { p?.release() }
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onDestroy() {
        stopFeedback()
        super.onDestroy()
    }
}

@Composable
private fun FullScreenAlertContent(
    appLabel: String,
    receivedTimeText: String,
    currentTimeText: String,
    remindersSent: Int,
    snoozeMinutes: Int,
    isTest: Boolean,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
    onOpenApp: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "alarmPulse")
    val pulse by transition.animateFloat(
        initialValue = 0.0f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulseScale",
    )
    val primary = MaterialTheme.colorScheme.primary

    PingBackScreenCanvas(variant = PingBackBackdropVariant.HERO) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = if (isTest) "TEST REMINDER" else "PINGBACK REMINDER",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = currentTimeText,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 36.sp,
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onBackground,
            )

            Spacer(Modifier.weight(1f))

            // Pulsing resonance rings behind the PingBack mark
            Box(
                modifier = Modifier.size(188.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val baseR = size.minDimension * 0.24f
                    val maxR = size.minDimension * 0.49f
                    for (i in 0..1) {
                        val phase = (pulse + i * 0.5f) % 1f
                        val r = baseR + (maxR - baseR) * phase
                        val alpha = (1f - phase) * 0.35f
                        drawCircle(
                            color = primary.copy(alpha = alpha),
                            radius = r,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                }
                PingBackBrandMark(size = 80.dp)
            }

            Spacer(Modifier.height(22.dp))

            PingBackCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = appLabel,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    val reminderLine = when {
                        isTest -> "Full-screen alarm-style alerts are ready."
                        remindersSent > 1 -> "Still waiting for you · Reminder $remindersSent"
                        else -> "Still waiting for you since $receivedTimeText"
                    }
                    Text(
                        text = reminderLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PingBackPrimaryButton(
                    text = if (isTest) "Got it" else "Dismiss reminder",
                    leadingIcon = Icons.Outlined.Close,
                    onClick = onDismiss,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PingBackOutlinedPillButton(
                        text = "Snooze ${snoozeMinutes}m",
                        leadingIcon = Icons.Outlined.Schedule,
                        onClick = onSnooze,
                        height = 50.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (!isTest) {
                    TextButton(
                        onClick = onOpenApp,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text(
                            text = "Open PingBack",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}
