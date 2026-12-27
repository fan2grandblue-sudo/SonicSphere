package com.sonicsphere.capturelab.source

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

/** Visible test source: starting the activity starts the playback service. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tv = TextView(this).apply {
            text = "CaptureLab Source\n\nSignal de test stéréo 48 kHz (USAGE_MEDIA).\nallowAudioPlaybackCapture = true\n\nCette application n'est pas Sonic Sphere."
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }
        setContentView(tv)
        startForegroundService(Intent(this, PlaybackService::class.java))
    }
}
