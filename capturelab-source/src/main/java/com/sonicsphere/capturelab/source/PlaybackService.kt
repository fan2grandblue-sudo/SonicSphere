package com.sonicsphere.capturelab.source

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.IBinder
import android.util.Log
import kotlin.math.PI
import kotlin.math.sin

/**
 * v0.16 capture lab: reference source app. Plays a deterministic stereo test signal through
 * AudioTrack with USAGE_MEDIA while the manifest sets allowAudioPlaybackCapture="true".
 * Signal: L = 0.25 sin(220 Hz) + 0.15 m(t) sin(880 Hz), R = 0.25 sin(330 Hz) + 0.15 m(t) sin(1320 Hz),
 * m(t) = 0.6 + 0.4 sin(2 pi 0.5 t). It has real side content and alternating accents so the lab can
 * check RMS, stereo differences and continuity.
 */
class PlaybackService : Service() {
    @Volatile private var running = false
    private var worker: Thread? = null
    private var track: AudioTrack? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopPlayback()
            stopSelf()
            return START_NOT_STICKY
        }
        startInForeground()
        if (!running) startPlayback()
        return START_STICKY
    }

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "CaptureLab Source", NotificationManager.IMPORTANCE_LOW))
        }
        val n = Notification.Builder(this, CHANNEL)
            .setContentTitle("CaptureLab Source")
            .setContentText("Signal de test stéréo 48 kHz — USAGE_MEDIA, capture autorisée")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .build()
        startForeground(NOTIF, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
    }

    private fun startPlayback() {
        val sr = SR
        val minBuf = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
        track?.release()
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val fmt = AudioFormat.Builder()
            .setSampleRate(sr)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .build()
        val t = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(fmt)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(minBuf, 4 * CHUNK * 2 * 4))
            .build()
        track = t
        t.play()
        running = true
        worker = Thread({
            val buf = FloatArray(CHUNK * 2)
            var frames = 0L
            var lastLog = 0L
            while (running) {
                val base = frames.toDouble() / sr
                for (i in 0 until CHUNK) {
                    val tSec = base + i.toDouble() / sr
                    val am = 0.6 + 0.4 * sin(2.0 * PI * 0.5 * tSec)
                    buf[2 * i] = (0.25 * sin(2.0 * PI * 220.0 * tSec) + 0.15 * am * sin(2.0 * PI * 880.0 * tSec)).toFloat()
                    buf[2 * i + 1] = (0.25 * sin(2.0 * PI * 330.0 * tSec) + 0.15 * am * sin(2.0 * PI * 1320.0 * tSec)).toFloat()
                }
                val w = t.write(buf, 0, buf.size, AudioTrack.WRITE_BLOCKING)
                if (w < 0) {
                    Log.e(TAG, "WRITE_ERROR code=$w")
                    break
                }
                frames += CHUNK
                val now = System.currentTimeMillis()
                if (now - lastLog >= 4000) {
                    lastLog = now
                    Log.i(TAG, "PLAYING frames=$frames sr=$sr ch=2 usage=USAGE_MEDIA playState=${t.playState} underruns=${t.underrunCount}")
                }
            }
        }, "CaptureLabSourcePlayback")
        worker?.start()
        Log.i(TAG, "SOURCE_STARTED sr=$sr ch=2 encoding=float usage=USAGE_MEDIA allowAudioPlaybackCapture=true bufferFrames=${t.bufferSizeInFrames}")
    }

    private fun stopPlayback() {
        running = false
        try { worker?.join(600) } catch (_: InterruptedException) {}
        try { track?.pause(); track?.flush(); track?.release() } catch (_: Throwable) {}
        track = null
        worker = null
        Log.i(TAG, "SOURCE_STOPPED")
    }

    override fun onDestroy() {
        stopPlayback()
        super.onDestroy()
    }

    companion object {
        const val TAG = "CaptureLabSource"
        const val ACTION_STOP = "com.sonicsphere.capturelab.source.STOP"
        private const val CHANNEL = "capturelab_source"
        private const val NOTIF = 101
        private const val SR = 48000
        private const val CHUNK = 480
    }
}
