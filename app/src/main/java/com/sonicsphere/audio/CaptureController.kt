package com.sonicsphere.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log

/** Status of the external (other-app playback) capture. */
enum class CaptureStatus(val label: String) {
    NOT_STARTED("Non démarrée"),
    READY("Prête"),
    NEEDS_PERMISSION("Permission requise"),
    STARTING("Démarrage…"),
    ACTIVE("Active (bêta)"),
    STOPPED("Arrêtée"),
    ERROR("Erreur"),
    UNSUPPORTED("Non prise en charge"),
}

private const val TAG = "SonicCapture"

/** Snapshot of the external capture pipeline (telemetry only, never audio data). */
data class CaptureTelemetry(
    val active: Boolean = false,
    val sampleRate: Int = 48000,
    val channels: Int = 2,
    val encoding: String = "PCM 16 bits",
    val estimatedLatencyMs: Int = 0,
    val capturedFrames: Long = 0L,
    val underrunFrames: Long = 0L,
    val overrunFrames: Long = 0L,
    val framesConsumed: Long = 0L,
    val bufferOccupancyFrames: Int = 0,
    val bufferCapacityFrames: Int = 0,
    val rmsDb: Float = -120f,
    val peak: Float = 0f,
    val lastFrameAtMs: Long = 0L,
    val lastConsumedAtMs: Long = 0L,
    val sourceAppIdentified: Boolean = false,
)

/**
 * Short French note describing the conditions and limits of playback capture.
 * [context] is used to report whether RECORD_AUDIO is currently granted.
 */
fun describeAvailability(context: Context): String = buildAvailabilityNote(context)

private fun buildAvailabilityNote(context: Context): String {
    val granted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    return buildString {
        append("Capture audio d'autres applications (AudioPlaybackCapture) : ")
        append("permission micro RECORD_AUDIO ")
        append(if (granted) "accordée" else "NON accordée")
        append(", consentement utilisateur obligatoire à chaque session. ")
        append("Les applications sources peuvent refuser la capture (policy ou allowAudioPlaybackCapture=false) ; ")
        append("les sons protégés, notifications, alarmes et appels ne sont pas capturés. ")
        append("Le son original continue d'être joué par l'application source : la copie traitée s'ajoute avec une latence variable (risque d'écho).")
    }
}

/**
 * Captures the audio playback of other apps through Android's
 * AudioPlaybackCapture API (Android 10+, user consent through MediaProjection,
 * RECORD_AUDIO granted).
 *
 * The capture is a COPY: the source application keeps playing its own audio.
 * Samples are read on a private thread, converted to float stereo and pushed
 * into a lock-protected ring buffer (capacity ~2 s at 48 kHz). [read] is
 * called from the playback thread and zero-fills whatever is not available.
 */
class ExternalCapture(private val context: Context) {

    companion object {
        /** Ring capacity in frames (~2 s at 48 kHz). */
        private const val CAPACITY = 2 * 48000
    }

    private val ringL = FloatArray(CAPACITY)
    private val ringR = FloatArray(CAPACITY)
    private val lock = Any()

    private var readPos: Int = 0
    private var writePos: Int = 0
    private var count: Int = 0

    @Volatile
    private var active: Boolean = false

    @Volatile
    private var stopRequested: Boolean = false

    @Volatile
    private var record: AudioRecord? = null

    @Volatile
    private var readerThread: Thread? = null

    @Volatile
    private var projection: MediaProjection? = null

    @Volatile
    private var projectionCallback: MediaProjection.Callback? = null

    @Volatile
    private var statusCallback: ((CaptureStatus, String) -> Unit)? = null

    @Volatile
    private var captureSampleRate: Int = 48000

    @Volatile
    private var bufferFrames: Int = 0

    @Volatile
    private var capturedFrames: Long = 0L

    @Volatile
    private var underrunFrames: Long = 0L

    @Volatile
    private var overrunFrames: Long = 0L

    @Volatile
    private var framesConsumed: Long = 0L

    @Volatile
    private var lastFrameAtMs: Long = 0L

    @Volatile
    private var lastConsumedAtMs: Long = 0L

    @Volatile
    private var recentRmsDb: Float = -120f

    @Volatile
    private var recentPeak: Float = 0f

    @Volatile
    private var occupancyFrames: Int = 0

    val telemetry: CaptureTelemetry
        get() = CaptureTelemetry(
            active = active,
            sampleRate = captureSampleRate,
            channels = 2,
            estimatedLatencyMs = if (captureSampleRate > 0) (bufferFrames * 1000 / captureSampleRate) + 30 else 0,
            capturedFrames = capturedFrames,
            underrunFrames = underrunFrames,
            overrunFrames = overrunFrames,
            framesConsumed = framesConsumed,
            bufferOccupancyFrames = occupancyFrames,
            bufferCapacityFrames = CAPACITY,
            rmsDb = recentRmsDb,
            peak = recentPeak,
            lastFrameAtMs = lastFrameAtMs,
            lastConsumedAtMs = lastConsumedAtMs,
            sourceAppIdentified = false,
        )

    private val mainHandler = Handler(Looper.getMainLooper())

    val isActive: Boolean get() = active

    val sampleRate: Int get() = captureSampleRate

    /**
     * Starts the capture. Returns true when the AudioRecord is recording and the
     * reader thread is running. On failure the status callback receives ERROR or
     * UNSUPPORTED with a clear French message and false is returned.
     */
    fun start(
        projection: MediaProjection,
        sampleRate: Int,
        onStatus: (CaptureStatus, String) -> Unit,
    ): Boolean {
        // Clean any previous session without notifying.
        stop()

        statusCallback = onStatus
        stopRequested = false
        this.projection = projection
        captureSampleRate = sampleRate.coerceIn(8000, 192000)
        capturedFrames = 0L
        underrunFrames = 0L
        overrunFrames = 0L
        framesConsumed = 0L
        lastFrameAtMs = 0L
        lastConsumedAtMs = 0L
        recentRmsDb = -120f
        recentPeak = 0f
        occupancyFrames = 0
        synchronized(lock) {
            readPos = 0
            writePos = 0
            count = 0
        }

        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            notifyStatus(CaptureStatus.NEEDS_PERMISSION, "Permission micro (RECORD_AUDIO) requise pour la capture externe.")
            return false
        }

        try {
            val config = AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .excludeUid(Process.myUid())
                .build()

            val sr = captureSampleRate
            val minBuffer = AudioRecord.getMinBufferSize(
                sr, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuffer <= 0) {
                notifyStatus(CaptureStatus.UNSUPPORTED, "AudioRecord ne prend pas en charge ce format sur cet appareil.")
                return false
            }
            val bufferBytes = maxOf(minBuffer * 2, 8192)
            // Stereo PCM16 = 4 bytes per frame; the AudioRecord buffer adds capture latency.
            bufferFrames = bufferBytes / 4

            val built: AudioRecord = AudioRecord.Builder()
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sr)
                        .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(bufferBytes)
                .setAudioPlaybackCaptureConfig(config)
                .build()

            if (built.state != AudioRecord.STATE_INITIALIZED) {
                releaseQuietly(built)
                notifyStatus(CaptureStatus.ERROR, "AudioRecord n'a pas pu être initialisé (capture indisponible sur cet appareil).")
                return false
            }

            val cb = object : MediaProjection.Callback() {
                override fun onStop() {
                    onProjectionStopped()
                }
            }
            projection.registerCallback(cb, mainHandler)
            projectionCallback = cb

            record = built
            try {
                built.startRecording()
            } catch (t: Throwable) {
                releaseQuietly(built)
                record = null
                unregisterProjectionCallback()
                notifyStatus(CaptureStatus.ERROR, "Démarrage de l'enregistrement impossible : ${t.message?.take(80) ?: t.javaClass.simpleName}")
                return false
            }
            if (built.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                releaseQuietly(built)
                record = null
                unregisterProjectionCallback()
                notifyStatus(CaptureStatus.ERROR, "Le système a refusé de démarrer la capture audio.")
                return false
            }

            active = true
            val t = Thread({ readLoop(built) }, "sonic-capture")
            t.isDaemon = true
            readerThread = t
            t.start()

            notifyStatus(
                CaptureStatus.ACTIVE,
                "Capture active (bêta) : le son des applications compatibles est traité, le son original continue d'être joué par la source."
            )
            return true
        } catch (e: SecurityException) {
            cleanupAfterFailedStart()
            notifyStatus(CaptureStatus.ERROR, "Permission refusée pour la capture audio (RECORD_AUDIO ou consentement).")
            return false
        } catch (e: UnsupportedOperationException) {
            cleanupAfterFailedStart()
            notifyStatus(CaptureStatus.UNSUPPORTED, "La capture de lecture n'est pas prise en charge sur cet appareil.")
            return false
        } catch (e: IllegalArgumentException) {
            cleanupAfterFailedStart()
            notifyStatus(CaptureStatus.ERROR, "Configuration de capture invalide : ${e.message?.take(80) ?: ""}")
            return false
        } catch (t: Throwable) {
            cleanupAfterFailedStart()
            notifyStatus(CaptureStatus.ERROR, "Capture impossible : ${t.javaClass.simpleName}")
            return false
        }
    }

    /**
     * Stops the capture (idempotent, silent: does not invoke the status callback).
     * Unregisters the projection callback, unblocks and joins the reader thread.
     */
    fun stop() {
        stopRequested = true
        active = false
        unregisterProjectionCallback()
        val rec = record
        val t = readerThread
        if (rec != null) {
            try {
                rec.stop()
            } catch (_: Throwable) {
            }
        }
        if (t != null && t !== Thread.currentThread()) {
            try {
                t.join(600)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
        // The reader thread owns release on normal exit; release here as well for
        // the case where the thread never started or is still winding down
        // (AudioRecord.release() is idempotent).
        if (rec != null) releaseQuietly(rec)
        record = null
        readerThread = null
        this.projection = null
        statusCallback = null
        synchronized(lock) {
            readPos = 0
            writePos = 0
            count = 0
        }
    }

    /**
     * Audio-thread read: copies up to [frames] stereo frames from the ring into
     * [l]/[r], zero-fills the remainder and returns the number of frames copied.
     * The critical section is a short in-memory copy (no I/O, no join).
     */
    fun read(l: FloatArray, r: FloatArray, frames: Int): Int {
        val n = if (frames < l.size && frames < r.size) frames else minOf(l.size, r.size, frames)
        if (n <= 0) return 0
        var copied = 0
        synchronized(lock) {
            copied = if (count < n) count else n
            var rp = readPos
            for (i in 0 until copied) {
                l[i] = ringL[rp]
                r[i] = ringR[rp]
                rp++
                if (rp >= CAPACITY) rp = 0
            }
            readPos = rp
            count -= copied
            occupancyFrames = count
            if (copied > 0) {
                framesConsumed += copied.toLong()
                lastConsumedAtMs = SystemClock.elapsedRealtime()
            }
        }
        if (copied < n) underrunFrames += (n - copied).toLong()
        for (i in copied until n) {
            l[i] = 0f
            r[i] = 0f
        }
        for (i in n until frames) {
            l[i] = 0f
            r[i] = 0f
        }
        return copied
    }

    // ------------------------------------------------------------------ internals

    private fun readLoop(rec: AudioRecord) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val chunkShorts = 1024 // 512 stereo frames per read
        val shorts = ShortArray(chunkShorts)
        val fl = FloatArray(chunkShorts / 2)
        val fr = FloatArray(chunkShorts / 2)
        try {
            // `record === rec` ends this loop as soon as a newer session replaces it.
            while (!stopRequested && active && record === rec) {
                val n = try {
                    rec.read(shorts, 0, chunkShorts)
                } catch (t: Throwable) {
                    if (!stopRequested) {
                        Log.w(TAG, "AudioRecord.read threw", t)
                        failFromReader("Capture interrompue : ${t.message?.take(60) ?: t.javaClass.simpleName}")
                    }
                    break
                }
                if (n < 0) {
                    if (!stopRequested) failFromReader("Erreur de lecture audio (code $n)")
                    break
                }
                if (n == 0) {
                    try {
                        Thread.sleep(5)
                    } catch (_: InterruptedException) {
                        break
                    }
                    continue
                }
                val frames = n / 2
                var sumSq = 0f
                var pk = 0f
                for (i in 0 until frames) {
                    val lv = shorts[i * 2] / 32768f
                    val rv = shorts[i * 2 + 1] / 32768f
                    fl[i] = lv
                    fr[i] = rv
                    sumSq += lv * lv + rv * rv
                    val a = maxOf(kotlin.math.abs(lv), kotlin.math.abs(rv))
                    if (a > pk) pk = a
                }
                capturedFrames += frames.toLong()
                lastFrameAtMs = SystemClock.elapsedRealtime()
                recentPeak = pk
                recentRmsDb = if (frames > 0 && sumSq > 0f) 10f * kotlin.math.log10((sumSq / (frames * 2)).toDouble()).toFloat() else -120f
                push(fl, fr, frames)
            }
        } catch (t: Throwable) {
            if (!stopRequested) failFromReader("Capture interrompue : ${t.message?.take(60) ?: t.javaClass.simpleName}")
        } finally {
            // Only touch shared state when this thread still owns the current session.
            if (record === rec) {
                active = false
                record = null
            }
            releaseQuietly(rec)
        }
    }

    /** Called from the reader thread when the AudioRecord fails. */
    private fun failFromReader(message: String) {
        stopRequested = true
        active = false
        unregisterProjectionCallback()
        val rec = record
        if (rec != null) {
            try {
                rec.stop()
            } catch (_: Throwable) {
            }
        }
        notifyStatus(CaptureStatus.STOPPED, message)
    }

    /** Called on the main thread when Android revokes the MediaProjection (Android 15+ status chip, screen lock...). */
    private fun onProjectionStopped() {
        stopRequested = true
        active = false
        val rec = record
        if (rec != null) {
            try {
                rec.stop()
            } catch (_: Throwable) {
            }
        }
        unregisterProjectionCallback()
        notifyStatus(CaptureStatus.STOPPED, "Partage arrêté (capture audio terminée).")
    }

    private fun cleanupAfterFailedStart() {
        active = false
        stopRequested = true
        unregisterProjectionCallback()
        val rec = record
        record = null
        if (rec != null) releaseQuietly(rec)
    }

    private fun push(l: FloatArray, r: FloatArray, frames: Int) {
        var dropped = 0L
        synchronized(lock) {
            var wp = writePos
            var rp = readPos
            var c = count
            for (i in 0 until frames) {
                var lv = l[i]
                var rv = r[i]
                if (!lv.isFinite()) lv = 0f
                if (!rv.isFinite()) rv = 0f
                ringL[wp] = lv
                ringR[wp] = rv
                wp++
                if (wp >= CAPACITY) wp = 0
                if (c < CAPACITY) {
                    c++
                } else {
                    // Overflow: drop the oldest frame (keeps latency bounded).
                    dropped++
                    rp++
                    if (rp >= CAPACITY) rp = 0
                }
            }
            writePos = wp
            readPos = rp
            count = c
            occupancyFrames = c
        }
        if (dropped > 0L) overrunFrames += dropped
    }

    private fun unregisterProjectionCallback() {
        val cb = projectionCallback
        projectionCallback = null
        val p = projection
        if (cb != null && p != null) {
            try {
                p.unregisterCallback(cb)
            } catch (_: Throwable) {
            }
        }
    }

    private fun releaseQuietly(rec: AudioRecord) {
        try {
            rec.release()
        } catch (_: Throwable) {
        }
    }

    private fun notifyStatus(status: CaptureStatus, message: String) {
        val cb = statusCallback
        if (cb != null) {
            try {
                cb(status, message)
            } catch (t: Throwable) {
                Log.w(TAG, "status callback failed", t)
            }
        }
    }
}
