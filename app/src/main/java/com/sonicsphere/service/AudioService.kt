package com.sonicsphere.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.sonicsphere.R
import com.sonicsphere.ui.MainActivity

/**
 * Foreground service that keeps the Sonic Sphere engine alive while playing
 * (type mediaPlayback) or while capturing another app's audio (type
 * mediaProjection, added only after the user gave consent).
 *
 * The service owns no DSP state: everything lives in [EngineHub]. It exists to
 * satisfy Android's background execution and foreground service rules.
 */
class AudioService : Service() {

    companion object {
        private const val TAG = "SonicService"
        const val CHANNEL_ID = "sonic_engine"
        const val NOTIFICATION_ID = 4101

        const val ACTION_START = "com.sonicsphere.action.START"
        const val ACTION_START_CAPTURE = "com.sonicsphere.action.START_CAPTURE"
        const val ACTION_STOP = "com.sonicsphere.action.STOP"
        const val ACTION_TOGGLE_PLAY = "com.sonicsphere.action.TOGGLE_PLAY"
        const val ACTION_TOGGLE_BYPASS = "com.sonicsphere.action.TOGGLE_BYPASS"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"

        @Volatile private var runningInstance: AudioService? = null

        /** Updates the foreground notification when the service is running (no-op otherwise). */
        fun updateNotificationIfRunning(context: Context, modeName: String, bypass: Boolean, playing: Boolean) {
            val svc = runningInstance ?: return
            try {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NOTIFICATION_ID, svc.buildNotification(modeName, bypass, playing))
            } catch (t: Throwable) {
                Log.w(TAG, "notification update failed", t)
            }
        }
    }

    private var hub: EngineHub? = null

    override fun onCreate() {
        super.onCreate()
        runningInstance = this
        try {
            hub = EngineHub.get()
            hub?.onServiceCreated()
        } catch (t: Throwable) {
            Log.e(TAG, "hub unavailable", t)
        }
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START
        val hub = this.hub ?: runCatching { EngineHub.get() }.getOrNull()
        if (hub == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        when (action) {
            ACTION_START -> {
                startAsForeground(listOf(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK))
            }
            ACTION_TOGGLE_PLAY -> {
                ensureForeground(hub)
                hub.togglePlay()
            }
            ACTION_TOGGLE_BYPASS -> {
                ensureForeground(hub)
                hub.toggleBypass()
            }
            ACTION_START_CAPTURE -> {
                val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
                val data: Intent? = if (Build.VERSION.SDK_INT >= 33) {
                    intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent?.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                if (data == null) {
                    hub.stopExternalCapture()
                    return START_NOT_STICKY
                }
                try {
                    // On Android 14+ the mediaProjection FGS must be running BEFORE getMediaProjection().
                    startAsForeground(
                        listOf(
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
                        )
                    )
                    hub.onCaptureServiceReady(resultCode, data)
                } catch (t: Throwable) {
                    Log.e(TAG, "capture FGS start failed", t)
                    hub.stopExternalCapture()
                }
            }
            ACTION_STOP -> {
                hub.pausePlayback()
                hub.stopExternalCapture()
                stopForegroundCompat()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun ensureForeground(hub: EngineHub) {
        if (runningInstance != null && foregroundStarted) return
        startAsForeground(listOf(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK))
    }

    private var foregroundStarted = false

    private fun startAsForeground(types: List<Int>) {
        val state = hub?.state?.value
        val playing = state?.playing ?: false
        val notif = buildNotification(state?.activeModeName ?: "Sonic Sphere", state?.bypass ?: false, playing)
        var mask = 0
        for (t in types) mask = mask or t
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notif, mask)
            foregroundStarted = true
        } catch (t: Throwable) {
            Log.e(TAG, "startForeground failed", t)
            // Fall back to a plain foreground notification without type mask.
            try {
                startForeground(NOTIFICATION_ID, notif)
                foregroundStarted = true
            } catch (_: Throwable) {}
        }
    }

    private fun stopForegroundCompat() {
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Throwable) {}
        foregroundStarted = false
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(CHANNEL_ID, getString(R.string.notification_channel_engine), NotificationManager.IMPORTANCE_LOW)
                ch.description = "Moteur audio Sonic Sphere en cours d'exécution"
                ch.setShowBadge(false)
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun buildNotification(modeName: String, bypass: Boolean, playing: Boolean): Notification {
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val togglePlay = PendingIntent.getService(
            this, 2, Intent(this, AudioService::class.java).setAction(ACTION_TOGGLE_PLAY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val toggleBypass = PendingIntent.getService(
            this, 3, Intent(this, AudioService::class.java).setAction(ACTION_TOGGLE_BYPASS),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 4, Intent(this, AudioService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = if (bypass) "Bypass actif — son original" else "Mode : $modeName"
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_sphere)
            .setContentTitle("Sonic Sphere")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, if (playing) "Pause" else "Lecture", togglePlay)
            .addAction(0, if (bypass) "Activer" else "Bypass", toggleBypass)
            .addAction(0, "Arrêter", stop)
        return builder.build()
    }

    override fun onDestroy() {
        runningInstance = null
        if (foregroundStarted) stopForegroundCompat()
        hub?.onServiceDestroyed()
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep playing if the user only swiped the activity away while audio is running.
        super.onTaskRemoved(rootIntent)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
