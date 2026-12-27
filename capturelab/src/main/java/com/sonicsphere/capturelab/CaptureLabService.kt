package com.sonicsphere.capturelab

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max

/**
 * v0.16 external capture/remplacement lab (standalone, NOT part of Sonic Sphere).
 *
 * Pipeline: MediaProjection (explicit user consent) -> AudioPlaybackCaptureConfiguration
 * (USAGE_MEDIA / USAGE_GAME / USAGE_UNKNOWN, own UID excluded) -> AudioRecord 48 kHz stereo float
 * -> CaptureLabDsp -> AudioTrack on USAGE_ALARM (STREAM_ALARM).
 *
 * Experiment 1 (baseline): capture continuity, RMS, channels, sample rate, DSP + restitution.
 * Experiment 2 (mute test): muting STREAM_MUSIC with public AudioManager APIs (journaled, restored
 * exactly, 12 s watchdog + startup journal) while measuring the RMS of the captured PCM. This
 * tells whether the capture tap sits before or after the source's stream mute. Processed audio is
 * rendered on USAGE_ALARM so it is neither muted by STREAM_MUSIC nor matched by the capture config.
 */
class CaptureLabService : Service() {

    private class PhaseStats {
        var frames = 0L
        var silentFrames = 0L
        var sumSq = 0.0
        var sumL = 0.0
        var sumR = 0.0
        var peak = 0f

        fun add(frames: Int, sum: Double, sumL: Double, sumR: Double, peakBlock: Float, silent: Int) {
            this.frames += frames
            this.sumSq += sum
            this.sumL += sumL
            this.sumR += sumR
            if (peakBlock > peak) peak = peakBlock
            this.silentFrames += silent
        }

        /** Mean power over both channels (sumL + sumR) / (2 * frames). */
        fun rms(sum: Double): Double = if (frames == 0L) -120.0 else 10.0 * log10(sum / (2.0 * frames) + 1e-12)

        /** Power of one channel: sum_of_squares / frames. */
        fun rmsCh(sum: Double): Double = if (frames == 0L) -120.0 else 10.0 * log10(sum / frames + 1e-12)

        fun toJson(): JSONObject = JSONObject().apply {
            put("frames", frames)
            put("seconds", round(frames.toDouble() / SR))
            put("rmsDb", round(rms(sumSq)))
            put("rmsLDb", round(rmsCh(sumL)))
            put("rmsRDb", round(rmsCh(sumR)))
            put("peak", round(peak.toDouble()))
            put("silentPct", if (frames == 0L) 0.0 else round(100.0 * silentFrames / frames))
        }
    }

    private class Snap(val frames: Long, val rmsDb: Double, val peak: Float, val json: JSONObject)

    @Volatile private var capturing = false
    @Volatile private var phase = "idle"
    private var record: AudioRecord? = null
    private var track: AudioTrack? = null
    private var projection: MediaProjection? = null
    private var reader: Thread? = null
    private var dsp: CaptureLabDsp? = null
    private var capOut: BufferedOutputStream? = null
    private var captureBytesWritten = 0L
    private val mainHandler = Handler(Looper.getMainLooper())
    private val statsLock = Any()
    private val stats = HashMap<String, PhaseStats>()

    @Volatile private var totalFrames = 0L
    @Volatile private var renderedFrames = 0L
    @Volatile private var zeroReads = 0L
    @Volatile private var shortReads = 0L
    @Volatile private var readErrors = 0L
    @Volatile private var trackErrors = 0L
    @Volatile private var trackShortWrites = 0L
    @Volatile private var recordingStarted = false
    @Volatile private var projectionStopped = false
    @Volatile private var srActual = 0
    @Volatile private var bufferFramesActual = 0
    @Volatile private var trackUnderrunsAtStop = -1
    private var sessionStartMs = 0L
    private var initialIndex = -1
    private var initialMuted = false
    private var mutePhaseResult: JSONObject? = null
    private var restoreResult: JSONObject? = null
    private var muteTestRunning = false
    private var winFrames = 0L
    private var winSum = 0.0
    private var winSilent = 0L
    private var winPeak = 0f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        // Crash recovery: if a previous session died between mute and restore, restore now.
        if (readJournal() != null) {
            Log.w(TAG, "JOURNAL_FOUND_AT_START")
            restoreVolume("startup_journal")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startCapture(intent)
            ACTION_STOP -> {
                writeReport()
                stopSelf()
            }
            ACTION_RESTORE -> {
                if (readJournal() != null) restoreVolume("service_start") else Log.i(TAG, "RESTORE_SKIPPED reason=service_start noJournal")
            }
            ACTION_MUTE_TEST -> {
                if (!capturing) {
                    Log.w(TAG, "MUTE_SKIPPED capture not active")
                } else if (!muteTestRunning) {
                    runMuteTest()
                } else {
                    Log.w(TAG, "MUTE_SKIPPED already running")
                }
            }
            else -> Log.w(TAG, "UNKNOWN_ACTION ${intent?.action}")
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        cleanup()
        writeReport()
        Log.i(TAG, "SERVICE_DESTROYED report=${File(File(filesDir, DIR), "report.json").absolutePath}")
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    // ---------------------------------------------------------------- capture

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "CaptureLab", NotificationManager.IMPORTANCE_LOW))
        }
        val n = Notification.Builder(this, CHANNEL)
            .setContentTitle("CaptureLab — capture externe")
            .setContentText("Prototype expérimental v0.16 (hors Sonic Sphere)")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()
        startForeground(NOTIF, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
    }

    private fun startCapture(intent: Intent) {
        if (capturing) {
            Log.i(TAG, "CAPTURE_ALREADY_RUNNING")
            return
        }
        val rc = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        @Suppress("DEPRECATION")
        val data: Intent? = intent.getParcelableExtra(EXTRA_RESULT_DATA)
        if (rc != Activity.RESULT_OK || data == null) {
            Log.e(TAG, "CAPTURE_START_REFUSED resultCode=$rc data=$data")
            stopSelf()
            return
        }
        startInForeground()
        try {
            val mpm = getSystemService(MediaProjectionManager::class.java)
            val mp = mpm.getMediaProjection(rc, data) ?: throw IllegalStateException("getMediaProjection returned null")
            projection = mp
            projectionStopped = false
            mp.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    projectionStopped = true
                    capturing = false
                    try { record?.stop() } catch (_: Throwable) {}
                    Log.i(TAG, "PROJECTION_STOPPED")
                }
            }, mainHandler)

            val cfg = AudioPlaybackCaptureConfiguration.Builder(mp)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .excludeUid(Process.myUid())
                .build()
            val minBuf = AudioRecord.getMinBufferSize(SR, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
            val bufBytes = max(8 * CHUNK * 2 * 4, if (minBuf > 0) minBuf * 2 else 0)
            val fmt = AudioFormat.Builder()
                .setSampleRate(SR)
                .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .build()
            val rec = AudioRecord.Builder()
                .setAudioFormat(fmt)
                .setBufferSizeInBytes(bufBytes)
                .setAudioPlaybackCaptureConfig(cfg)
                .build()
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                throw IllegalStateException("AudioRecord not initialized (state=${rec.state})")
            }
            record = rec
            srActual = rec.sampleRate
            bufferFramesActual = rec.bufferSizeInFrames

            // Restitution on USAGE_ALARM: distinct stream (STREAM_ALARM), independent from the
            // media stream mute, and not matched by the capture configuration above.
            val trackMin = AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
            val tr = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SR)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(max(trackMin, 8 * CHUNK * 2 * 4))
                .build()
            if (tr.state != AudioTrack.STATE_INITIALIZED) {
                rec.release()
                record = null
                throw IllegalStateException("AudioTrack not initialized (state=${tr.state})")
            }
            track = tr
            tr.play()
            dsp = CaptureLabDsp(srActual)
            val dir = File(filesDir, DIR).apply { mkdirs() }
            capOut = BufferedOutputStream(FileOutputStream(File(dir, "captured.pcm")), 65536)
            sessionStartMs = System.currentTimeMillis()
            totalFrames = 0L; renderedFrames = 0L; zeroReads = 0L; shortReads = 0L
            readErrors = 0L; trackErrors = 0L; trackShortWrites = 0L
            captureBytesWritten = 0L; recordingStarted = false
            mutePhaseResult = null; restoreResult = null; muteTestRunning = false
            synchronized(statsLock) { stats.clear() }
            phase = "baseline"
            capturing = true
            reader = Thread({ readLoop(rec, tr) }, "CaptureLabRead").also { it.start() }
            Log.i(
                TAG,
                "CAPTURE_STARTED sr=$srActual ch=${rec.channelCount} encoding=float configUsages=[MEDIA,GAME,UNKNOWN] " +
                    "excludeOwnUid=true bufferFrames=$bufferFramesActual outputUsage=USAGE_ALARM(stream=ALARM) " +
                    "sdk=${Build.VERSION.SDK_INT} device=${Build.MANUFACTURER} ${Build.MODEL} sessionStartMs=$sessionStartMs"
            )
            writeReport()
        } catch (t: Throwable) {
            Log.e(TAG, "CAPTURE_START_FAILED ${t.javaClass.simpleName}: ${t.message}")
            capturing = false
            cleanup()
            stopSelf()
        }
    }

    private fun readLoop(rec: AudioRecord, tr: AudioTrack) {
        val buf = FloatArray(CHUNK * 2)
        val out = FloatArray(CHUNK * 2)
        val byteBuf = ByteBuffer.allocate(CHUNK * 2 * 2).order(ByteOrder.LITTLE_ENDIAN)
        var lastLogFrames = 0L
        val localDsp = dsp ?: CaptureLabDsp(SR)
        try {
            rec.startRecording()
            recordingStarted = rec.recordingState == AudioRecord.RECORDSTATE_RECORDING
            Log.i(TAG, "RECORDING_START recordingState=${rec.recordingState} recording=$recordingStarted")
            while (capturing) {
                val n = rec.read(buf, 0, buf.size, AudioRecord.READ_BLOCKING)
                if (n < 0) {
                    readErrors++
                    Log.e(TAG, "READ_ERROR code=$n")
                    if (n == AudioRecord.ERROR_INVALID_OPERATION || n == AudioRecord.ERROR_DEAD_OBJECT) break
                    continue
                }
                if (n == 0) {
                    zeroReads++
                    continue
                }
                if (n < buf.size) shortReads++
                val frames = n / 2

                var sum = 0.0
                var sumL = 0.0
                var sumR = 0.0
                var peakBlock = 0f
                var silent = 0
                for (i in 0 until frames) {
                    val l = buf[2 * i]
                    val r = buf[2 * i + 1]
                    val ll = l * l
                    val rr = r * r
                    sum += ll + rr
                    sumL += ll
                    sumR += rr
                    val m = max(abs(l), abs(r))
                    if (m > peakBlock) peakBlock = m
                    if (m < SILENT_LEVEL) silent++
                }
                val ph = phase
                synchronized(statsLock) {
                    stats.getOrPut(ph) { PhaseStats() }.add(frames, sum, sumL, sumR, peakBlock, silent)
                }
                totalFrames += frames
                winFrames += frames
                winSum += sum
                winSilent += silent
                if (peakBlock > winPeak) winPeak = peakBlock
                if (totalFrames - lastLogFrames >= 96000L) {
                    lastLogFrames = totalFrames
                    logStat(ph)
                }
                // Captured PCM archive (16-bit little-endian, capped).
                val cap = capOut
                if (cap != null && captureBytesWritten < MAX_CAPTURE_BYTES) {
                    byteBuf.clear()
                    for (i in 0 until n) {
                        val s = (buf[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                        byteBuf.putShort(s)
                    }
                    cap.write(byteBuf.array(), 0, n * 2)
                    captureBytesWritten += n * 2
                }
                // DSP + restitution.
                localDsp.process(buf, frames, out)
                val w = tr.write(out, 0, n, AudioTrack.WRITE_BLOCKING)
                if (w < 0) {
                    trackErrors++
                    Log.e(TAG, "TRACK_WRITE_ERROR code=$w")
                } else {
                    renderedFrames += w / 2
                    if (w != n) trackShortWrites++
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "READ_LOOP_CRASH ${t.javaClass.simpleName}: ${t.message}")
        } finally {
            try { rec.stop() } catch (_: Throwable) {}
            Log.i(
                TAG,
                "RECORDING_STOP totalFrames=$totalFrames renderedFrames=$renderedFrames zeroReads=$zeroReads " +
                    "shortReads=$shortReads readErrors=$readErrors trackErrors=$trackErrors shortWrites=$trackShortWrites"
            )
        }
    }

    private fun logStat(ph: String) {
        val snap = snapshot(ph)
        val tr = track
        // Instantaneous window (the ~2 s since the previous STAT line) + cumulative phase values.
        val wFrames = winFrames
        val wRms = if (wFrames == 0L) -120.0 else 10.0 * log10(winSum / (2.0 * wFrames) + 1e-12)
        val wSilent = if (wFrames == 0L) 0.0 else 100.0 * winSilent / wFrames
        val wPeak = winPeak
        winFrames = 0L; winSum = 0.0; winSilent = 0L; winPeak = 0f
        Log.i(
            TAG,
            "STAT phase=$ph capturedSec=${fmt(totalFrames.toDouble() / SR)} renderedSec=${fmt(renderedFrames.toDouble() / SR)} " +
                "winSec=${fmt(wFrames.toDouble() / SR)} winRmsDb=${fmt(wRms)} winPeak=${fmt(wPeak.toDouble())} winSilentPct=${fmt(wSilent)} " +
                "phaseRmsDb=${fmt(snap.rmsDb)} phasePeak=${fmt(snap.peak.toDouble())} phaseFrames=${snap.frames} " +
                "zeroReads=$zeroReads shortReads=$shortReads readErrors=$readErrors " +
                "trackUnderruns=${tr?.underrunCount ?: trackUnderrunsAtStop} trackErrors=$trackErrors shortWrites=$trackShortWrites"
        )
    }

    private fun snapshot(ph: String): Snap {
        synchronized(statsLock) {
            val st = stats[ph] ?: return Snap(0L, -120.0, 0f, PhaseStats().toJson())
            return Snap(st.frames, st.rms(st.sumSq), st.peak, st.toJson())
        }
    }

    private fun resetPhase(name: String) {
        synchronized(statsLock) { stats[name] = PhaseStats() }
        phase = name
    }

    // ---------------------------------------------------------------- mute test + restore

    private fun runMuteTest() {
        val am = getSystemService(AudioManager::class.java)
        muteTestRunning = true
        val idx = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val wasMuted = am.isStreamMute(AudioManager.STREAM_MUSIC)
        initialIndex = idx
        initialMuted = wasMuted
        writeJournal(idx, wasMuted) // written BEFORE any change
        resetPhase("muted")
        var error = ""
        try {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
        } catch (t: Throwable) {
            error = "${t.javaClass.simpleName}: ${t.message}"
            Log.e(TAG, "MUTE_FAILED $error")
        }
        val muteApplied = am.isStreamMute(AudioManager.STREAM_MUSIC)
        Log.i(
            TAG,
            "MUTE_BEGIN stream=STREAM_MUSIC initialIndex=$idx wasMuted=$wasMuted muteApplied=$muteApplied " +
                "phase=muted durationMs=$MUTE_TEST_MS outputStream=STREAM_ALARM error=$error"
        )
        writeReport()
        // 12 s watchdog independent from the normal end of the test.
        mainHandler.postDelayed({
            if (readJournal() != null) {
                Log.w(TAG, "MUTE_WATCHDOG_FIRED")
                restoreVolume("watchdog")
            }
        }, (MUTE_TEST_MS + 6000L))
        mainHandler.postDelayed({
            val snap = snapshot("muted")
            restoreVolume("mute_test_end")
            phase = "restored"
            mutePhaseResult = JSONObject().apply {
                put("seconds", MUTE_TEST_MS / 1000.0)
                put("muteApplied", muteApplied)
                put("muteError", error)
                put("initialIndex", idx)
                put("initialMuted", wasMuted)
                put("captured", snap.json)
            }
            Log.i(TAG, "MUTE_RESULT muteApplied=$muteApplied capturedDuringMute=${snap.json} muteError=$error")
            muteTestRunning = false
            writeReport()
        }, MUTE_TEST_MS)
    }

    private fun restoreVolume(reason: String) {
        val am = getSystemService(AudioManager::class.java)
        val journal = readJournal()
        if (journal == null) {
            Log.i(TAG, "RESTORE_SKIPPED reason=$reason noJournal")
            return
        }
        val idx = journal.first
        val wasMuted = journal.second
        val before = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        var error = ""
        try {
            if (wasMuted) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
            } else {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
            }
            am.setStreamVolume(AudioManager.STREAM_MUSIC, idx, 0)
        } catch (t: Throwable) {
            error = "${t.javaClass.simpleName}: ${t.message}"
            Log.e(TAG, "RESTORE_ERROR $error")
        }
        val nowIdx = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val nowMuted = am.isStreamMute(AudioManager.STREAM_MUSIC)
        val ok = nowIdx == idx && nowMuted == wasMuted
        initialIndex = idx
        initialMuted = wasMuted
        restoreResult = JSONObject().apply {
            put("reason", reason)
            put("beforeRestoreIndex", before)
            put("initialIndex", idx)
            put("initialMuted", wasMuted)
            put("restoredIndex", nowIdx)
            put("restoredMuted", nowMuted)
            put("exactRestore", ok)
            put("error", error)
        }
        if (ok) {
            deleteJournal()
        } else {
            Log.e(TAG, "RESTORE_MISMATCH journal kept (will retry on next start) $restoreResult")
        }
        Log.i(TAG, "VOLUME_RESTORED $restoreResult")
        writeReport()
    }

    // ---------------------------------------------------------------- journal + report

    private fun journalFile() = File(File(filesDir, DIR).apply { mkdirs() }, "mute_journal.txt")

    private fun writeJournal(index: Int, wasMuted: Boolean) {
        journalFile().writeText("$index\n$wasMuted\n${System.currentTimeMillis()}\n")
    }

    private fun readJournal(): Pair<Int, Boolean>? {
        val f = journalFile()
        if (!f.exists()) return null
        return try {
            val lines = f.readLines()
            Pair(lines[0].trim().toInt(), lines[1].trim().toBoolean())
        } catch (t: Throwable) {
            Log.e(TAG, "JOURNAL_READ_ERROR ${t.message}")
            null
        }
    }

    private fun deleteJournal() {
        try { journalFile().delete() } catch (_: Throwable) {}
    }

    private fun writeReport() {
        try {
            val dir = File(filesDir, DIR).apply { mkdirs() }
            val o = JSONObject()
            o.put("version", "v0.16.0-capturelab")
            o.put("timestampMs", System.currentTimeMillis())
            o.put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
            o.put("sdkInt", Build.VERSION.SDK_INT)
            o.put("sessionDurationMs", if (sessionStartMs > 0) System.currentTimeMillis() - sessionStartMs else 0L)
            o.put("capture", JSONObject().apply {
                put("active", capturing)
                put("sampleRate", if (srActual > 0) srActual else SR)
                put("channels", 2)
                put("encoding", "PCM_FLOAT")
                put("bufferFrames", bufferFramesActual)
                put("configUsages", JSONArray(listOf("USAGE_MEDIA", "USAGE_GAME", "USAGE_UNKNOWN")))
                put("excludeOwnUid", true)
                put("ownUid", Process.myUid())
                put("recordingStarted", recordingStarted)
                put("projectionStopped", projectionStopped)
                put("totalFrames", totalFrames)
                put("capturedSeconds", round(totalFrames.toDouble() / SR))
                put("capturedPcmBytes", captureBytesWritten)
                put("zeroReads", zeroReads)
                put("shortReads", shortReads)
                put("readErrors", readErrors)
                put("phases", JSONObject().apply {
                    synchronized(statsLock) {
                        for ((k, v) in stats) put(k, v.toJson())
                    }
                })
            })
            o.put("processing", JSONObject().apply {
                put("dsp", "M/S widening x${CaptureLabDsp.WIDTH} + low shelf 160 Hz +0.8 + gain 0.85 + soft limiter 0.95")
                put("processedFramesWritten", renderedFrames)
                put("processedSeconds", round(renderedFrames.toDouble() / SR))
                put("trackUsage", "USAGE_ALARM")
                put("trackEncode", "PCM_FLOAT")
                put("trackUnderruns", if (track != null) track!!.underrunCount else trackUnderrunsAtStop)
                put("trackErrors", trackErrors)
                put("trackShortWrites", trackShortWrites)
            })
            o.put("volumeMuteTest", JSONObject().apply {
                put("initialIndex", initialIndex)
                put("initialMuted", initialMuted)
                put("journalPending", readJournal() != null)
                if (mutePhaseResult != null) put("mutedPhase", mutePhaseResult)
                if (restoreResult != null) put("restore", restoreResult)
            })
            File(dir, "report.json").writeText(o.toString(2))
        } catch (t: Throwable) {
            Log.e(TAG, "REPORT_WRITE_ERROR ${t.message}")
        }
    }

    // ---------------------------------------------------------------- cleanup

    private fun cleanup() {
        capturing = false
        try { record?.stop() } catch (_: Throwable) {}
        try { reader?.join(900) } catch (_: InterruptedException) {}
        try { capOut?.flush(); capOut?.close() } catch (_: Throwable) {}
        capOut = null
        try { record?.release() } catch (_: Throwable) {}
        record = null
        val tr = track
        if (tr != null) {
            trackUnderrunsAtStop = try { tr.underrunCount } catch (_: Throwable) { -1 }
            try { tr.pause(); tr.flush(); tr.release() } catch (_: Throwable) {}
        }
        track = null
        reader = null
        dsp = null
        try { projection?.stop() } catch (_: Throwable) {}
        projection = null
        phase = "idle"
        Log.i(TAG, "CLEANUP totalFrames=$totalFrames renderedFrames=$renderedFrames trackUnderrunsAtStop=$trackUnderrunsAtStop")
    }

    companion object {
        const val TAG = "CaptureLab"
        const val ACTION_START = "com.sonicsphere.capturelab.START"
        const val ACTION_STOP = "com.sonicsphere.capturelab.STOP"
        const val ACTION_MUTE_TEST = "com.sonicsphere.capturelab.MUTE_TEST"
        const val ACTION_RESTORE = "com.sonicsphere.capturelab.RESTORE"
        const val EXTRA_RESULT_CODE = "resultCode"
        const val EXTRA_RESULT_DATA = "resultData"
        private const val SR = 48000
        private const val CHUNK = 480
        private const val DIR = "capture_lab"
        private const val CHANNEL = "capturelab"
        private const val NOTIF = 202
        private const val MUTE_TEST_MS = 6000L
        private const val MAX_CAPTURE_BYTES = 64L * 1024 * 1024
        private const val SILENT_LEVEL = 0.000316f // -70 dBFS

        private fun round(v: Double): Double = Math.round(v * 100.0) / 100.0
        private fun fmt(v: Double): String = String.format(java.util.Locale.US, "%.2f", v)
    }
}
