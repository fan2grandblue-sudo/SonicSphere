package com.sonicsphere.capturelab

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

/**
 * v0.16 external capture lab UI (standalone experiment, not part of Sonic Sphere).
 * Buttons are plain framework views so the lab can be driven by adb/uiautomator without AndroidX.
 */
class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 48, 32, 48)
        }
        val title = TextView(this).apply {
            text = "CaptureLab v0.16 — capture et remplacement du son externe (expérience isolée, hors Sonic Sphere)"
            textSize = 18f
        }
        root.addView(title)
        status = TextView(this).apply {
            text = "État : prêt. Consentement MediaProjection requis à chaque session."
            textSize = 13f
            setPadding(0, 16, 0, 16)
        }
        addButton(root, "0 · Rafraîchir le rapport") { refreshReport() }
        addButton(root, "1 · Démarrer la source (CaptureLab Source)") { startSource() }
        addButton(root, "2 · Démarrer la capture (consentement MediaProjection)") { ensureMicThenConsent() }
        addButton(root, "3 · Tester le mute STREAM_MUSIC (6 s, restaure automatiquement)") { muteTest() }
        addButton(root, "4 · Arrêter la capture") { stopCapture() }
        addButton(root, "5 · Arrêter la source") { stopSource() }
        root.addView(status)
        setContentView(ScrollView(this).apply { addView(root) })
        // Crash recovery: if a previous session left the media-stream mute journal behind,
        // ask the service to restore the exact initial volume immediately.
        if (File(File(filesDir, "capture_lab"), "mute_journal.txt").exists()) {
            status.text = "Journal de sourdine trouvé : restauration du volume initial…"
            Log.w(TAG, "UI_JOURNAL_RESTORE_REQUESTED")
            startService(Intent(this, CaptureLabService::class.java).setAction(CaptureLabService.ACTION_RESTORE))
        }
    }

    private fun addButton(parent: LinearLayout, label: String, onClick: () -> Unit) {
        parent.addView(Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener { onClick() }
        })
    }

    private fun startSource() {
        try {
            val i = Intent().apply {
                component = ComponentName("com.sonicsphere.capturelab.source", "com.sonicsphere.capturelab.source.PlaybackService")
            }
            startForegroundService(i)
            status.text = "Source de test démarrée (service PlaybackService)."
            Log.i(TAG, "UI_SOURCE_START_REQUESTED")
        } catch (t: Throwable) {
            status.text = "Échec du démarrage de la source : ${t.javaClass.simpleName}: ${t.message}"
            Log.e(TAG, "UI_SOURCE_START_FAILED ${t.message}")
        }
    }

    private fun stopSource() {
        try {
            val i = Intent().apply {
                component = ComponentName("com.sonicsphere.capturelab.source", "com.sonicsphere.capturelab.source.PlaybackService")
                action = "com.sonicsphere.capturelab.source.STOP"
            }
            startService(i)
            status.text = "Source de test arrêtée."
            Log.i(TAG, "UI_SOURCE_STOP_REQUESTED")
        } catch (t: Throwable) {
            status.text = "Échec de l'arrêt de la source : ${t.message}"
        }
    }

    private fun ensureMicThenConsent() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC)
        } else {
            launchConsent()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_MIC && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            launchConsent()
        } else {
            status.text = "Permission RECORD_AUDIO refusée."
        }
    }

    private fun launchConsent() {
        val mpm = getSystemService(MediaProjectionManager::class.java)
        val intent = if (Build.VERSION.SDK_INT >= 34) {
            mpm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        } else {
            mpm.createScreenCaptureIntent()
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, REQ_PROJECTION)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_PROJECTION) return
        if (resultCode != RESULT_OK || data == null) {
            status.text = "Consentement MediaProjection refusé (resultCode=$resultCode)."
            Log.w(TAG, "UI_CONSENT_REFUSED resultCode=$resultCode")
            return
        }
        val svc = Intent(this, CaptureLabService::class.java).apply {
            action = CaptureLabService.ACTION_START
            putExtra(CaptureLabService.EXTRA_RESULT_CODE, resultCode)
            putExtra(CaptureLabService.EXTRA_RESULT_DATA, data)
        }
        startForegroundService(svc)
        status.text = "Consentement accordé — démarrage de la capture…"
        Log.i(TAG, "UI_CONSENT_OK resultCode=$resultCode")
    }

    private fun muteTest() {
        startService(Intent(this, CaptureLabService::class.java).setAction(CaptureLabService.ACTION_MUTE_TEST))
        status.text = "Test mute STREAM_MUSIC lancé (6 s, restauration automatique + journal)."
        Log.i(TAG, "UI_MUTE_TEST_REQUESTED")
    }

    private fun stopCapture() {
        startService(Intent(this, CaptureLabService::class.java).setAction(CaptureLabService.ACTION_STOP))
        status.text = "Arrêt de la capture demandé."
        Log.i(TAG, "UI_STOP_REQUESTED")
    }

    private fun refreshReport() {
        val f = File(File(filesDir, "capture_lab"), "report.json")
        if (!f.exists()) {
            status.text = "Aucun rapport disponible."
            Log.i(TAG, "UI_REPORT_MISSING")
            return
        }
        val text = try { f.readText() } catch (t: Throwable) { "Erreur lecture rapport: ${t.message}" }
        status.text = text
        Log.i(TAG, "UI_REPORT_READ bytes=${text.length}")
    }

    companion object {
        private const val TAG = "CaptureLabUI"
        private const val REQ_MIC = 11
        private const val REQ_PROJECTION = 22
    }
}
