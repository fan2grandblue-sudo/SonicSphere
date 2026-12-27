package com.sonicsphere.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import com.sonicsphere.core.audio.ActivePlaybackInfo
import com.sonicsphere.core.audio.PlaybackActivity
import com.sonicsphere.core.audio.PlaybackActivityAnalyzer

/**
 * Reads the active playback configurations reported by the platform.
 *
 * Public API: no permission is required. Android returns an anonymised list that only contains
 * currently active (started, non-muted) players: no UID, no package name, no session id and no
 * player state. It therefore proves that an audio player is active and whether its capture policy
 * allows third-party capture, but it can NEVER identify YouTube or Musicolet. App identity would
 * require Notification Listener or Usage Access, which are not necessary to explain the capture
 * pipeline and are deliberately not requested.
 */
class PlaybackMonitor(context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun snapshot(): PlaybackActivity {
        return try {
            @Suppress("DEPRECATION")
            val configs = audioManager.activePlaybackConfigurations
            PlaybackActivityAnalyzer.analyze(configs.map { cfg ->
                val attrs: AudioAttributes = cfg.audioAttributes
                ActivePlaybackInfo(
                    usage = usageLabel(attrs.usage),
                    state = "lecture",
                    captureAllowed = attrs.allowedCapturePolicy == AudioAttributes.ALLOW_CAPTURE_BY_ALL,
                    started = true,
                )
            })
        } catch (t: Throwable) {
            PlaybackActivity()
        }
    }

    private fun usageLabel(usage: Int): String = when (usage) {
        AudioAttributes.USAGE_MEDIA -> "média"
        AudioAttributes.USAGE_GAME -> "jeu"
        AudioAttributes.USAGE_UNKNOWN -> "inconnu"
        else -> "autre ($usage)"
    }
}
