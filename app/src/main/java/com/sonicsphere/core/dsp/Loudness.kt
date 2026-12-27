package com.sonicsphere.core.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import org.json.JSONObject

/** Loudness normalisation mode exposed to the user. */
enum class LoudnessMode(val key: String, val label: String) {
    OFF("OFF", "Désactivée"),
    TRACK("TRACK", "Par morceau"),
    SMART("SMART", "Adaptative");

    companion object {
        fun fromKey(key: String?): LoudnessMode = entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: OFF
    }
}

/**
 * User settings of the loudness normaliser. All values are validated by [sanitized].
 *
 * No ALBUM mode is offered: the library only has per-file tags and Storage Access Framework
 * URIs, so a reliable album loudness would require decoding every track of the album first.
 * That is not possible without a long pre-scan and without changing the playback flow.
 */
data class LoudnessSettings(
    val mode: LoudnessMode = LoudnessMode.OFF,
    val targetLufs: Float = DEFAULT_TARGET_LUFS,
    val intensity: Float = 1f,
    val transitionMs: Int = DEFAULT_TRANSITION_MS,
    val peakProtection: Boolean = true,
    val maxBoostDb: Float = DEFAULT_MAX_BOOST_DB,
    val maxCutDb: Float = DEFAULT_MAX_CUT_DB,
) {
    fun sanitized(): LoudnessSettings = copy(
        targetLufs = if (targetLufs.isFinite()) targetLufs.coerceIn(MIN_TARGET_LUFS, MAX_TARGET_LUFS) else DEFAULT_TARGET_LUFS,
        intensity = if (intensity.isFinite()) intensity.coerceIn(0f, 1f) else 1f,
        transitionMs = transitionMs.coerceIn(MIN_TRANSITION_MS, MAX_TRANSITION_MS),
        maxBoostDb = if (maxBoostDb.isFinite()) maxBoostDb.coerceIn(0f, MAX_BOOST_LIMIT_DB) else DEFAULT_MAX_BOOST_DB,
        maxCutDb = if (maxCutDb.isFinite()) maxCutDb.coerceIn(0f, MAX_CUT_LIMIT_DB) else DEFAULT_MAX_CUT_DB,
    )

    companion object {
        const val DEFAULT_TARGET_LUFS = -16f
        const val MIN_TARGET_LUFS = -24f
        const val MAX_TARGET_LUFS = -12f
        const val DEFAULT_TRANSITION_MS = 1000
        const val MIN_TRANSITION_MS = 100
        const val MAX_TRANSITION_MS = 5000
        const val DEFAULT_MAX_BOOST_DB = 12f
        const val MAX_BOOST_LIMIT_DB = 18f
        const val DEFAULT_MAX_CUT_DB = 18f
        const val MAX_CUT_LIMIT_DB = 24f
        /** Safe peak ceiling used when the normaliser limits its own boost. */
        const val PEAK_CEILING = 0.97f
    }
}

/** Software volume and loudness settings persisted as one versioned payload. */
data class OutputSettings(
    val volumePercent: Int = 100,
    val muted: Boolean = false,
    val loudness: LoudnessSettings = LoudnessSettings(),
) {
    fun sanitized(): OutputSettings = copy(
        volumePercent = volumePercent.coerceIn(0, MAX_VOLUME_PERCENT),
        loudness = loudness.sanitized(),
    )

    /** Linear amplitude gain of the software volume (0 when muted or at 0 %). */
    fun volumeGainLinear(): Float = if (muted) 0f else volumePercent.coerceIn(0, MAX_VOLUME_PERCENT) / 100f

    fun volumeGainDb(): Float {
        val g = volumeGainLinear()
        return if (g <= 1e-6f) -120f else DspMath.gainToDb(g)
    }

    companion object {
        const val MAX_VOLUME_PERCENT = 150
        const val VOLUME_STEP = 5
    }
}

/** Versioned JSON codec for [OutputSettings]. Corrupt or newer payloads return null. */
object OutputSettingsCodec {
    const val FORMAT = "sonicsphere.output-state"
    const val VERSION = 1
    const val MAX_PAYLOAD_CHARS = 16_000

    fun encode(s: OutputSettings): String {
        val v = s.sanitized()
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("formatVersion", VERSION)
        root.put("volumePercent", v.volumePercent)
        root.put("muted", v.muted)
        val n = JSONObject()
        n.put("mode", v.loudness.mode.key)
        n.put("targetLufs", v.loudness.targetLufs.toDouble())
        n.put("intensity", v.loudness.intensity.toDouble())
        n.put("transitionMs", v.loudness.transitionMs)
        n.put("peakProtection", v.loudness.peakProtection)
        n.put("maxBoostDb", v.loudness.maxBoostDb.toDouble())
        n.put("maxCutDb", v.loudness.maxCutDb.toDouble())
        root.put("normalization", n)
        return root.toString()
    }

    fun decode(text: String?): OutputSettings? {
        if (text.isNullOrBlank() || text.length > MAX_PAYLOAD_CHARS) return null
        val root = try { JSONObject(text) } catch (_: Exception) { return null }
        if (root.optString("format") != FORMAT) return null
        if (root.optInt("formatVersion", 0) !in 1..VERSION) return null
        val n = root.optJSONObject("normalization")
        fun float(o: JSONObject?, key: String, def: Float): Float {
            val d = o?.optDouble(key, def.toDouble()) ?: def.toDouble()
            return if (d.isNaN() || d.isInfinite()) def else d.toFloat()
        }
        val defaults = LoudnessSettings()
        val loudness = if (n == null) defaults else LoudnessSettings(
            mode = LoudnessMode.fromKey(n.optString("mode", "OFF")),
            targetLufs = float(n, "targetLufs", defaults.targetLufs),
            intensity = float(n, "intensity", defaults.intensity),
            transitionMs = n.optInt("transitionMs", defaults.transitionMs),
            peakProtection = n.optBoolean("peakProtection", defaults.peakProtection),
            maxBoostDb = float(n, "maxBoostDb", defaults.maxBoostDb),
            maxCutDb = float(n, "maxCutDb", defaults.maxCutDb),
        )
        return OutputSettings(
            volumePercent = root.optInt("volumePercent", 100),
            muted = root.optBoolean("muted", false),
            loudness = loudness,
        ).sanitized()
    }
}

/**
 * ITU-R BS.1770 / EBU R128 loudness measurement + gain target, streaming and allocation-free.
 *
 * Processing:
 *  - K-weighting (high-shelf + RLB high-pass) for L and R;
 *  - 100 ms sub-blocks, 400 ms gated blocks (absolute gate -70 LUFS, relative gate -10 LU);
 *  - 3 s sliding short-term loudness for SMART;
 *  - 4x oversampled true-peak estimate (12-tap windowed-sinc polyphase FIR);
 *  - mode OFF / TRACK / SMART, configurable target, intensity, transition time and peak guard.
 *
 * Called on the audio thread: no allocation, no lock, no I/O. Settings and seeds are plain
 * method arguments written at block boundaries by [com.sonicsphere.core.engine.EngineCore].
 */
class LoudnessNormalizer(val sampleRate: Int) {
    companion object {
        const val MIN_BLOCKS_MEASURED = 5       // 2.0 s of gated blocks before trusting integrated LUFS
        const val MIN_SUBBLOCKS_SHORT_TERM = 10 // 1.0 s before SMART adapts
        private const val BLOCK_CAP = 4096      // ~6.8 min of gated blocks
        private const val SUB_RING = 64
        private const val TP_TAPS = 12
        private const val TP_HALF = 5
        private const val LUFS_OFFSET = -0.691f
        private const val ABS_GATE_LUFS = -70f
        private const val REL_GATE_LU = -10f
        private const val SMART_DEADBAND_DB = 0.15f

        private fun sinc(x: Double): Double = if (abs(x) < 1e-9) 1.0 else sin(PI * x) / (PI * x)

        /** True-peak polyphase coefficients: 3 interpolated phases, 12 taps each. */
        private val TP_COEFF: Array<FloatArray> = Array(3) { p ->
            val d = (p + 1) / 4.0
            val raw = DoubleArray(TP_TAPS) { k ->
                // k = 0..11 maps to relative positions -5..+6 around the centre tap (k = 5).
                val x = (k - TP_HALF) - d
                sinc(x) * sinc(x / 6.0)
            }
            val sum = raw.sum()
            FloatArray(TP_TAPS) { k -> (raw[k] / sum).toFloat() }
        }
    }

    // --- K-weighting coefficients (BS.1770) ---
    private var s1b0 = 1.53512485958697f; private var s1b1 = -2.69169618940638f; private var s1b2 = 1.19839281085285f
    private var s1a1 = -1.69065929318241f; private var s1a2 = 0.73248077421585f
    private var hb0 = 1f; private var hb1 = -2f; private var hb2 = 1f
    private var ha1 = -1.99004745483398f; private var ha2 = 0.99007225036621f

    // Filter states: L shelf z1/z2, R shelf z1/z2, L HP z1/z2, R HP z1/z2
    private var sl1 = 0f; private var sl2 = 0f; private var sr1 = 0f; private var sr2 = 0f
    private var hl1 = 0f; private var hl2 = 0f; private var hr1 = 0f; private var hr2 = 0f

    // --- Sub-block / block measurement ---
    private val subFrames = max(1, sampleRate / 10)
    private var subCountSamples = 0
    private var subSumL = 0.0
    private var subSumR = 0.0
    private val subEnergy = FloatArray(SUB_RING)
    private var subPos = 0
    private var subTotal = 0L
    private val blockEnergy = FloatArray(BLOCK_CAP)
    private var blockPos = 0
    private var blockTotal = 0L

    // --- Peaks ---
    private val tpHistL = FloatArray(TP_TAPS)
    private val tpHistR = FloatArray(TP_TAPS)
    private var tpPos = 0
    private var samplePeak = 0f
    private var truePeak = 0f

    // --- Settings / seeds / result ---
    var mode: LoudnessMode = LoudnessMode.OFF
        private set
    var targetLufs: Float = LoudnessSettings.DEFAULT_TARGET_LUFS
        private set
    var intensity: Float = 1f
        private set
    private var peakProtection: Boolean = true
    private var maxBoostDb: Float = LoudnessSettings.DEFAULT_MAX_BOOST_DB
    private var maxCutDb: Float = LoudnessSettings.DEFAULT_MAX_CUT_DB

    private var seedLufs: Float = Float.NaN
    private var seedPeak: Float = 0f
    private var seedLabel: String = ""

    /** Current gain target in dB computed from the latest measurement (or seed). */
    var targetGainDb: Float = 0f
        private set
    /** Latest gated integrated loudness in LUFS, NaN when not yet measurable. */
    var integratedLufs: Float = Float.NaN
        private set
    /** Latest 3 s (or available) short-term loudness in LUFS, NaN when not yet measurable. */
    var shortTermLufs: Float = Float.NaN
        private set

    val gainLinear: Float get() = if (mode == LoudnessMode.OFF) 1f else DspMath.dbToGain(targetGainDb)
    val measuredBlocks: Long get() = blockTotal
    val measuredSubBlocks: Long get() = subTotal
    val samplePeakLinear: Float get() = samplePeak
    val truePeakLinear: Float get() = if (peakProtection) truePeak else samplePeak
    /** "measured" once enough blocks exist, otherwise the seed origin ("metadata", "cache") or "". */
    val sourceLabel: String
        get() = when {
            mode == LoudnessMode.OFF -> ""
            mode == LoudnessMode.TRACK && blockTotal >= MIN_BLOCKS_MEASURED -> "measured"
            mode == LoudnessMode.SMART && subTotal >= MIN_SUBBLOCKS_SHORT_TERM -> "measured"
            else -> seedLabel
        }

    init {
        computeKWeighting(sampleRate)
        configure(LoudnessSettings())
    }

    private fun computeKWeighting(fs: Int) {
        if (fs == 48000) return // standard BS.1770 coefficients already loaded
        // High-shelf stage (f0, gain, Q) and RLB high-pass, bilinear transform (De Man / pyloudnorm).
        val f0 = 1681.974450955533
        val gainDb = 3.999843853973347
        val q = 0.7071752369554196
        val k = kotlin.math.tan(PI * f0 / fs)
        val vh = 10.0.pow(gainDb / 20.0)
        val vb = vh.pow(0.4996667741545416)
        val a0 = 1.0 + k / q + k * k
        s1b0 = ((vh + vb * k / q + k * k) / a0).toFloat()
        s1b1 = (2.0 * (k * k - vh) / a0).toFloat()
        s1b2 = ((vh - vb * k / q + k * k) / a0).toFloat()
        s1a1 = (2.0 * (k * k - 1.0) / a0).toFloat()
        s1a2 = ((1.0 - k / q + k * k) / a0).toFloat()
        val hf = 38.13547087602444
        val hq = 0.5003270373238773
        val kh = kotlin.math.tan(PI * hf / fs)
        val ha0 = 1.0 + kh / hq + kh * kh
        hb0 = (1.0 / ha0).toFloat()
        hb1 = (-2.0 / ha0).toFloat()
        hb2 = (1.0 / ha0).toFloat()
        ha1 = (2.0 * (kh * kh - 1.0) / ha0).toFloat()
        ha2 = ((1.0 - kh / hq + kh * kh) / ha0).toFloat()
    }

    /** Applies new settings. A mode change restarts the measurement but keeps the seed. */
    fun configure(settings: LoudnessSettings) {
        val s = settings.sanitized()
        val modeChanged = s.mode != mode
        val changed = modeChanged || s.targetLufs != targetLufs || s.intensity != intensity ||
            s.peakProtection != peakProtection || s.maxBoostDb != maxBoostDb || s.maxCutDb != maxCutDb
        mode = s.mode
        targetLufs = s.targetLufs
        intensity = s.intensity
        peakProtection = s.peakProtection
        maxBoostDb = s.maxBoostDb
        maxCutDb = s.maxCutDb
        if (modeChanged) {
            clearMeasurement()
            if (mode == LoudnessMode.OFF) targetGainDb = 0f else recomputeTarget(force = true)
        } else if (changed && mode != LoudnessMode.OFF) {
            recomputeTarget(force = true)
        }
    }

    /**
     * Restarts the measurement for a new track (or after a seek) and applies a seed measured
     * elsewhere: ReplayGain/R128 tags ("metadata") or a cached measurement ("cache").
     */
    fun reset(seedLufs: Float = Float.NaN, seedPeakLinear: Float = 0f, seedLabel: String = "") {
        clearMeasurement()
        val lufsOk = seedLufs.isFinite() && seedLufs in -80f..10f
        this.seedLufs = if (lufsOk) seedLufs else Float.NaN
        this.seedPeak = if (seedPeakLinear.isFinite() && seedPeakLinear > 0f) seedPeakLinear.coerceAtMost(4f) else 0f
        this.seedLabel = if (lufsOk) seedLabel else ""
        targetGainDb = if (mode == LoudnessMode.OFF) 0f else 0f
        recomputeTarget(force = true)
    }

    /** Keeps the seed but forgets the measurement (mode switch OFF -> TRACK for example). */
    private fun clearMeasurement() {
        sl1 = 0f; sl2 = 0f; sr1 = 0f; sr2 = 0f
        hl1 = 0f; hl2 = 0f; hr1 = 0f; hr2 = 0f
        subCountSamples = 0
        subSumL = 0.0; subSumR = 0.0
        subPos = 0; subTotal = 0L
        blockPos = 0; blockTotal = 0L
        java.util.Arrays.fill(subEnergy, 0f)
        java.util.Arrays.fill(blockEnergy, 0f)
        tpPos = 0
        java.util.Arrays.fill(tpHistL, 0f); java.util.Arrays.fill(tpHistR, 0f)
        samplePeak = 0f; truePeak = 0f
        integratedLufs = Float.NaN
        shortTermLufs = Float.NaN
    }

    /**
     * Analyses [frames] samples of the pre-DSP input and refreshes [targetGainDb].
     * Real-time safe: no allocation. Does nothing when the mode is OFF.
     */
    fun process(l: FloatArray, r: FloatArray, frames: Int) {
        if (mode == LoudnessMode.OFF) return
        val n = min(frames, l.size).coerceAtMost(r.size)
        var i = 0
        while (i < n) {
            val xl = l[i]
            val xr = r[i]

            // True-peak estimate (4x oversampling) + sample peak.
            val al = abs(xl); val ar = abs(xr)
            if (al > samplePeak) samplePeak = al
            if (ar > samplePeak) samplePeak = ar
            if (peakProtection) {
                tpHistL[tpPos] = xl
                tpHistR[tpPos] = xr
                // Interpolated samples around the centre tap (5 samples back, 6 samples of future).
                var start = tpPos - (TP_TAPS - 1)
                if (start < 0) start += TP_TAPS
                for (p in 0 until 3) {
                    val c = TP_COEFF[p]
                    var yl = 0f; var yr = 0f
                    var idx = start
                    for (k in 0 until TP_TAPS) {
                        val cl = c[k]
                        yl += tpHistL[idx] * cl
                        yr += tpHistR[idx] * cl
                        idx++
                        if (idx >= TP_TAPS) idx = 0
                    }
                    val ayl = abs(yl); val ayr = abs(yr)
                    if (ayl > truePeak) truePeak = ayl
                    if (ayr > truePeak) truePeak = ayr
                }
                tpPos++
                if (tpPos >= TP_TAPS) tpPos = 0
            }

            // K-weighting: shelf then RLB high-pass, per channel (direct form II transposed).
            val y1l = s1b0 * xl + sl1
            sl1 = s1b1 * xl - s1a1 * y1l + sl2
            sl2 = s1b2 * xl - s1a2 * y1l
            val y1r = s1b0 * xr + sr1
            sr1 = s1b1 * xr - s1a1 * y1r + sr2
            sr2 = s1b2 * xr - s1a2 * y1r
            val y2l = hb0 * y1l + hl1
            hl1 = hb1 * y1l - ha1 * y2l + hl2
            hl2 = hb2 * y1l - ha2 * y2l
            val y2r = hb0 * y1r + hr1
            hr1 = hb1 * y1r - ha1 * y2r + hr2
            hr2 = hb2 * y1r - ha2 * y2r

            subSumL += y2l.toDouble() * y2l
            subSumR += y2r.toDouble() * y2r
            subCountSamples++
            if (subCountSamples >= subFrames) {
                closeSubBlock()
                subCountSamples = 0
                subSumL = 0.0
                subSumR = 0.0
            }
            i++
        }
        // Remove denormals from filter states (ARM performance).
        sl1 = DspMath.flush(sl1); sl2 = DspMath.flush(sl2); sr1 = DspMath.flush(sr1); sr2 = DspMath.flush(sr2)
        hl1 = DspMath.flush(hl1); hl2 = DspMath.flush(hl2); hr1 = DspMath.flush(hr1); hr2 = DspMath.flush(hr2)
    }

    private fun closeSubBlock() {
        val e = ((subSumL + subSumR) / subFrames).toFloat()
        subEnergy[subPos] = e
        subPos = (subPos + 1) % SUB_RING
        subTotal++
        if (subTotal >= 4) {
            // 400 ms block = mean of the last four 100 ms sub-block energies.
            var sum = 0f
            var idx = subPos - 1
            if (idx < 0) idx += SUB_RING
            for (k in 0 until 4) {
                sum += subEnergy[idx]
                idx--
                if (idx < 0) idx += SUB_RING
            }
            blockEnergy[blockPos] = sum * 0.25f
            blockPos = (blockPos + 1) % BLOCK_CAP
            blockTotal++
        }
        if (subTotal >= MIN_SUBBLOCKS_SHORT_TERM) {
            val count = min(subTotal, 30L).toInt()
            var sum = 0f
            var idx = subPos - 1
            if (idx < 0) idx += SUB_RING
            for (k in 0 until count) {
                sum += subEnergy[idx]
                idx--
                if (idx < 0) idx += SUB_RING
            }
            val e = sum / count
            shortTermLufs = if (e > 1e-12f) LUFS_OFFSET + 10f * log10(e) else Float.NaN
        }
        if (blockTotal >= MIN_BLOCKS_MEASURED) integratedLufs = computeIntegrated()
        recomputeTarget(force = false)
    }

    private fun computeIntegrated(): Float {
        val absGate = 10f.pow((ABS_GATE_LUFS - LUFS_OFFSET) / 10f)
        val count = min(blockTotal, BLOCK_CAP.toLong()).toInt()
        var absSum = 0.0
        var absCount = 0
        var idx = blockPos - 1
        if (idx < 0) idx += BLOCK_CAP
        for (k in 0 until count) {
            val e = blockEnergy[idx]
            if (e > absGate) { absSum += e; absCount++ }
            idx--
            if (idx < 0) idx += BLOCK_CAP
        }
        if (absCount == 0) return Float.NaN
        val relGate = (absSum / absCount) * 10f.pow(REL_GATE_LU / 10f)
        var sum = 0.0
        var cnt = 0
        idx = blockPos - 1
        if (idx < 0) idx += BLOCK_CAP
        for (k in 0 until count) {
            val e = blockEnergy[idx]
            if (e > absGate && e > relGate) { sum += e; cnt++ }
            idx--
            if (idx < 0) idx += BLOCK_CAP
        }
        if (cnt == 0) return Float.NaN
        val mean = (sum / cnt).toFloat()
        return if (mean > 1e-12f) LUFS_OFFSET + 10f * log10(mean) else Float.NaN
    }

    private fun recomputeTarget(force: Boolean) {
        if (mode == LoudnessMode.OFF) { targetGainDb = 0f; return }
        val measured = when (mode) {
            LoudnessMode.TRACK -> if (blockTotal >= MIN_BLOCKS_MEASURED) integratedLufs else Float.NaN
            LoudnessMode.SMART -> if (subTotal >= MIN_SUBBLOCKS_SHORT_TERM) shortTermLufs else Float.NaN
            LoudnessMode.OFF -> Float.NaN
        }
        val reference = if (measured.isFinite()) measured else seedLufs
        if (!reference.isFinite()) {
            if (force) targetGainDb = 0f
            return
        }
        var desired = (targetLufs - reference) * intensity
        if (!desired.isFinite()) desired = 0f
        desired = desired.coerceIn(-maxCutDb, maxBoostDb)
        if (desired > 0f) {
            var peak = max(samplePeak, seedPeak)
            if (peakProtection) peak = max(peak, truePeak)
            if (peak > 1e-6f) {
                val maxAllowed = 20f * log10(LoudnessSettings.PEAK_CEILING / peak)
                if (desired > maxAllowed) desired = maxAllowed
            }
        }
        desired = desired.coerceIn(-maxCutDb, maxBoostDb)
        // Small deadband on SMART avoids gain chatter from tiny loudness fluctuations.
        if (!force && mode == LoudnessMode.SMART && abs(desired - targetGainDb) < SMART_DEADBAND_DB) return
        targetGainDb = kotlin.math.round(desired * 100f) / 100f
    }

    /** Forgets the current measurement while keeping settings and seed. */
    fun resetMeasurement() {
        clearMeasurement()
        targetGainDb = 0f
        recomputeTarget(force = true)
    }
}
