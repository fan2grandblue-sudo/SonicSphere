package com.sonicsphere.music

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.sonicsphere.R
import com.sonicsphere.core.music.MusicDspHooks
import com.sonicsphere.core.music.PcmDspStage
import com.sonicsphere.service.EngineHub
import com.sonicsphere.ui.MainActivity

/**
 * Shared handle to the DSP stage that lives inside [MusicService]. It lets the controller expose
 * the negotiated input format (sample rate, channels, PCM type) without binding to the player.
 */
@OptIn(UnstableApi::class)
object MusicEngineBridge {
    @Volatile var stage: PcmDspStage? = null
        private set
    @Volatile var processor: DspAudioProcessor? = null
        private set
    @Volatile var formatLabel: String = "—"
        private set

    fun attach(stage: PcmDspStage, processor: DspAudioProcessor) {
        this.stage = stage
        this.processor = processor
        formatLabel = "—"
    }

    fun reportFormat(sampleRate: Int, channels: Int, floatInput: Boolean) {
        formatLabel = "$sampleRate Hz · $channels " + (if (channels > 1) "canaux" else "canal") +
            " · " + (if (floatInput) "PCM flottant" else "PCM 16 bits")
    }

    fun detach() {
        stage = null
        processor = null
        formatLabel = "—"
    }
}

/**
 * Foreground media service that owns the single [ExoPlayer] and the Media3 [MediaSession].
 * Media3 takes care of the media notification (channel "sonic_music", id 4102), the foreground
 * service lifecycle, lock-screen / headset media buttons, audio focus and "becoming noisy"
 * (headphone unplug) handling. All audio goes through [DspAudioProcessor].
 */
@UnstableApi
class MusicService : MediaSessionService() {

    companion object {
        const val CHANNEL_ID = "sonic_music"
        const val NOTIFICATION_ID = 4102
        const val SESSION_ID = "sonicsphere_music"
    }

    private var player: ExoPlayer? = null
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val hub = EngineHub.get()
        val stage = PcmDspStage(hub.engine, hub.smart, object : MusicDspHooks {
            override fun onInputFormat(sampleRate: Int, channels: Int, floatInput: Boolean) {
                MusicEngineBridge.reportFormat(sampleRate, channels, floatInput)
            }
        })
        val processor = DspAudioProcessor(stage)
        MusicEngineBridge.attach(stage, processor)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val p = ExoPlayer.Builder(this, MusicRenderersFactory(this, processor))
            .setAudioAttributes(audioAttributes, /* handleAudioFocus= */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(30_000)
            .build()
        player = p

        val provider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .setChannelName(R.string.notification_channel_music)
            .setNotificationId(NOTIFICATION_ID)
            .build()
        provider.setSmallIcon(R.drawable.ic_stat_sphere)
        setMediaNotificationProvider(provider)

        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, p)
            .setId(SESSION_ID)
            .setSessionActivity(contentIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        MusicEngineBridge.detach()
        try { session?.release() } catch (_: Throwable) {}
        session = null
        try { player?.release() } catch (_: Throwable) {}
        player = null
        super.onDestroy()
    }
}
