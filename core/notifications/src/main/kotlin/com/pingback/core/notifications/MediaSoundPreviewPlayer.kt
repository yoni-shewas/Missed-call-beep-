package com.pingback.core.notifications

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.pingback.core.model.SoundPreviewPlayer
import com.pingback.core.model.SoundProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@Singleton
class MediaSoundPreviewPlayer @Inject constructor(
    @ApplicationContext private val context: Context,
) : SoundPreviewPlayer {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _playingProfile = MutableStateFlow<SoundProfile?>(null)
    override val playingProfile: StateFlow<SoundProfile?> = _playingProfile.asStateFlow()

    private val _playbackProgress = MutableStateFlow(0.38f)
    override val playbackProgress: StateFlow<Float> = _playbackProgress.asStateFlow()

    override fun preview(profile: SoundProfile, withVibration: Boolean) {
        stop()
        if (profile == SoundProfile.SILENT) {
            _playbackProgress.value = 0f
            return
        }

        val resId = ReminderNotificationConstants.rawResForProfile(profile)
        if (resId == null) {
            // Vibration only
            _playingProfile.value = profile
            _playbackProgress.value = 0f
            if (withVibration) {
                context.getPingBackVibrator()?.triggerPulse()
            }
            progressJob = scope.launch {
                val steps = 20
                for (i in 1..steps) {
                    _playbackProgress.value = i.toFloat() / steps
                    delay(40L)
                }
                _playingProfile.value = null
            }
            return
        }

        val uri = ReminderNotificationConstants.soundUri(context, profile) ?: return
        runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                setDataSource(context, uri)
                setOnCompletionListener {
                    _playbackProgress.value = 1f
                    _playingProfile.value = null
                    releasePlayer()
                }
                setOnErrorListener { _, _, _ ->
                    _playingProfile.value = null
                    releasePlayer()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _playingProfile.value = profile
            _playbackProgress.value = 0f

            if (withVibration && profile.hasVibration) {
                context.getPingBackVibrator()?.triggerPulse()
            }

            progressJob = scope.launch {
                val duration = player.duration.coerceAtLeast(300)
                while (_playingProfile.value == profile && mediaPlayer != null) {
                    val pos = runCatching { mediaPlayer?.currentPosition ?: 0 }.getOrDefault(0)
                    _playbackProgress.value = (pos.toFloat() / duration).coerceIn(0f, 1f)
                    delay(40L)
                }
            }
        }.onFailure {
            _playingProfile.value = null
            releasePlayer()
        }
    }

    override fun stop() {
        progressJob?.cancel()
        progressJob = null
        releasePlayer()
        _playingProfile.value = null
        _playbackProgress.value = 0.38f
    }

    private fun releasePlayer() {
        val p = mediaPlayer
        mediaPlayer = null
        runCatching { p?.stop() }
        runCatching { p?.release() }
    }
}
