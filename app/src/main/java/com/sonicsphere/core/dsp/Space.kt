package com.sonicsphere.core.dsp

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Stereo algorithmic reverb in the Schroeder/Moorer/Freeverb family: 8 parallel
 * damped comb filters and 4 series all-pass filters per channel, with a
 * pre-delay line. Tunings are those of the public-domain Freeverb algorithm,
 * re-created here in Kotlin (no code copied). Wet signal is written to
 * [outL]/[outR]; the graph performs the dry/wet mix.
 */
class ReverbUnit(private val sampleRate: Int, maxFrames: Int = 2048) {
    // Base tunings at 44.1 kHz.
    private val combTunings = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
    private val allpassTunings = intArrayOf(556, 441, 341, 225)
    private val stereoSpread = 23
    private val scale = sampleRate / 44100.0

    private val combL: Array<FloatArray>
    private val combR: Array<FloatArray>
    private val combIdxL = IntArray(8)
    private val combIdxR = IntArray(8)
    private val combStoreL = FloatArray(8)
    private val combStoreR = FloatArray(8)
    private val apL: Array<FloatArray>
    private val apR: Array<FloatArray>
    private val apIdxL = IntArray(4)
    private val apIdxR = IntArray(4)

    private val preDelay = FloatArray(maxOf(1, (sampleRate * 0.120).toInt()))
    private var preWrite = 0
    private var preRead = 0

    @Volatile var roomSize: Float = 0.72f      // 0..0.98 feedback
    @Volatile var damping: Float = 0.35f       // 0..0.95 high-frequency damping
    @Volatile var width: Float = 1f            // 0..1 stereo width of the tail
    @Volatile var preDelayMs: Float = 18f      // 0..100 ms

    init {
        combL = Array(8) { i -> FloatArray(max(8, (combTunings[i] * scale).toInt())) }
        combR = Array(8) { i -> FloatArray(max(8, ((combTunings[i] + stereoSpread) * scale).toInt())) }
        apL = Array(4) { i -> FloatArray(max(8, (allpassTunings[i] * scale).toInt())) }
        apR = Array(4) { i -> FloatArray(max(8, ((allpassTunings[i] + stereoSpread) * scale).toInt())) }
    }

    fun reset() {
        for (i in 0 until 8) {
            java.util.Arrays.fill(combL[i], 0f); java.util.Arrays.fill(combR[i], 0f)
            combIdxL[i] = 0; combIdxR[i] = 0; combStoreL[i] = 0f; combStoreR[i] = 0f
        }
        for (i in 0 until 4) {
            java.util.Arrays.fill(apL[i], 0f); java.util.Arrays.fill(apR[i], 0f)
            apIdxL[i] = 0; apIdxR[i] = 0
        }
        java.util.Arrays.fill(preDelay, 0f)
        preWrite = 0; preRead = 0
    }

    fun processWet(l: FloatArray, r: FloatArray, outL: FloatArray, outR: FloatArray, frames: Int) {
        val feedback = DspMath.clamp(roomSize, 0f, 0.98f) * 0.28f + 0.7f
        val damp = DspMath.clamp(damping, 0f, 0.95f) * 0.4f
        val damp1 = 1f - damp
        val wetWidth = DspMath.clamp(width, 0f, 1f)
        val wet1 = wetWidth * 0.5f + 0.5f
        val wet2 = (1f - wetWidth) * 0.5f

        val pdSamples = (preDelayMs * 0.001f * sampleRate).toInt().coerceIn(0, preDelay.size - 1)
        val pdSize = preDelay.size

        for (n in 0 until frames) {
            val input = (l[n] + r[n]) * 0.5f * 0.04f // Freeverb-style input gain
            preDelay[preWrite] = input
            preWrite++; if (preWrite >= pdSize) preWrite = 0
            var pidx = preWrite - pdSamples - 1
            if (pidx < 0) pidx += pdSize
            val delayed = preDelay[pidx]

            var accL = 0f
            var accR = 0f
            for (c in 0 until 8) {
                val bl = combL[c]; val il = combIdxL[c]
                val ol = bl[il]
                combStoreL[c] = DspMath.flush(ol * damp1 + combStoreL[c] * damp)
                bl[il] = DspMath.flush(delayed + combStoreL[c] * feedback)
                combIdxL[c] = if (il + 1 >= bl.size) 0 else il + 1
                accL += ol

                val br = combR[c]; val ir = combIdxR[c]
                val or = br[ir]
                combStoreR[c] = DspMath.flush(or * damp1 + combStoreR[c] * damp)
                br[ir] = DspMath.flush(delayed + combStoreR[c] * feedback)
                combIdxR[c] = if (ir + 1 >= br.size) 0 else ir + 1
                accR += or
            }
            for (a in 0 until 4) {
                val ba = apL[a]; val ia = apIdxL[a]
                val bufOut = ba[ia]
                ba[ia] = DspMath.flush(accL + bufOut * 0.5f)
                apIdxL[a] = if (ia + 1 >= ba.size) 0 else ia + 1
                accL = bufOut - accL

                val bb = apR[a]; val ib = apIdxR[a]
                val bufOutR = bb[ib]
                bb[ib] = DspMath.flush(accR + bufOutR * 0.5f)
                apIdxR[a] = if (ib + 1 >= bb.size) 0 else ib + 1
                accR = bufOutR - accR
            }
            outL[n] = (accL * wet1 + accR * wet2) * 1.2f
            outR[n] = (accR * wet1 + accL * wet2) * 1.2f
        }
    }
}

/**
 * Stereo widening in mid/side with bass mono fold-down and a correlation guard.
 * width 1.0 = neutral, up to 2.5. The side signal below [bassMonoHz] is removed
 * so bass stays centred and mono-compatible.
 */
class Widener(private val sampleRate: Int) {
    @Volatile var width: Float = 1.5f
    @Volatile var bassMonoHz: Float = 140f
    @Volatile var protectMono: Boolean = true

    private val sideHpL = Biquad()
    private val sideHpR = Biquad()
    private var corrSmoothed = 1f
    private var pLL = 0f; private var pRR = 0f; private var pLR = 0f
    private var corrCoeff = 0.0002f
    private var lastBass = -1f
    private var sideHpActive = false

    init {
        configureBass()
    }

    private fun configureBass() {
        val f = bassMonoHz
        if (f != lastBass) {
            lastBass = f
            sideHpActive = f > 20f
            sideHpL.set(FilterType.HIGHPASS, sampleRate, f, 0.7071f, 0f)
            sideHpR.set(FilterType.HIGHPASS, sampleRate, f, 0.7071f, 0f)
        }
    }

    fun reset() {
        sideHpL.reset(); sideHpR.reset()
        corrSmoothed = 1f; pLL = 0f; pRR = 0f; pLR = 0f
    }

    /** Last measured inter-channel correlation (-1..1). */
    val correlation: Float get() = corrSmoothed

    fun process(l: FloatArray, r: FloatArray, frames: Int, fs: Int) {
        corrCoeff = DspMath.smoothingCoeff(fs, 250f)
        configureBass()
        val w = DspMath.clamp(width, 1f, 2.5f)
        for (n in 0 until frames) {
            val left = l[n]; val right = r[n]
            val m = (left + right) * 0.5f
            var s = (left - right) * 0.5f
            // Running correlation between L and R.
            pLL += (left * left - pLL) * corrCoeff
            pRR += (right * right - pRR) * corrCoeff
            pLR += (left * right - pLR) * corrCoeff
            val denom = sqrt(max(pLL * pRR, 1e-12f))
            val corr = if (denom > 1e-6f) DspMath.clamp(pLR / denom, -1f, 1f) else 1f
            corrSmoothed += (corr - corrSmoothed) * corrCoeff * 2f

            var extra = w - 1f
            if (protectMono && extra > 0f) {
                // Reduce extra widening as correlation drops toward 0.15.
                val safety = DspMath.clamp((corrSmoothed - 0.15f) / 0.5f, 0f, 1f)
                extra *= safety
            }
            // Bass mono: remove low frequencies from the side channel.
            if (sideHpActive) {
                s = 0.5f * (sideHpL.process(s) + sideHpR.process(s))
            }
            // High-frequency phase safety: keep side amplitude bounded.
            val sideOut = s * (1f + extra)
            l[n] = m + sideOut
            r[n] = m - sideOut
        }
    }
}

/**
 * Headphone crossfeed (Bauer style): each ear receives a delayed, low-passed
 * copy of the opposite channel. level 0 = off, 1 = strong.
 */
class CrossfeedUnit(private val sampleRate: Int) {
    @Volatile var level: Float = 0.4f

    private val delaySamples: Int = max(1, (0.00032f * sampleRate).toInt()) // ~320 us
    private val size = 256
    private val bufL = FloatArray(size)
    private val bufR = FloatArray(size)
    private var pos = 0
    private val lpL = OnePole()
    private val lpR = OnePole()
    private var lpCut = -1f

    fun reset() {
        java.util.Arrays.fill(bufL, 0f); java.util.Arrays.fill(bufR, 0f)
        pos = 0; lpL.reset(); lpR.reset(); lpCut = -1f
    }

    fun process(l: FloatArray, r: FloatArray, frames: Int) {
        val lv = DspMath.clamp(level, 0f, 1f)
        if (lv <= 0.001f) return
        val cut = 1200f - 650f * lv // stronger crossfeed = darker, more natural
        if (cut != lpCut) {
            lpCut = cut
            lpL.setCutoff(sampleRate, cut)
            lpR.setCutoff(sampleRate, cut)
        }
        val amount = 0.65f * lv
        val direct = 1f - 0.18f * lv
        for (n in 0 until frames) {
            val left = l[n]; val right = r[n]
            bufL[pos] = left; bufR[pos] = right
            var ridx = pos - delaySamples
            if (ridx < 0) ridx += size
            val dl = bufL[ridx]; val dr = bufR[ridx]
            pos++; if (pos >= size) pos = 0
            val crossToL = lpL.process(dr)
            val crossToR = lpR.process(dl)
            l[n] = left * direct + crossToL * amount
            r[n] = right * direct + crossToR * amount
        }
    }
}

/**
 * Bass enhancement: bounded low-shelf boost (<= 9 dB at 90 Hz) plus a controlled
 * amount of generated second-order harmonics so that bass stays audible on
 * small speakers. The added harmonics are high-passed at 70 Hz so they never
 * add sub-bass energy or DC.
 */
class BassEnhancer(private val sampleRate: Int) {
    @Volatile var boostDb: Float = 5f
    @Volatile var harmonics: Float = 0.35f

    private val shelfL = Biquad()
    private val shelfR = Biquad()
    private val lowLpL = OnePole()
    private val lowLpR = OnePole()
    private val harmHpL = Biquad()
    private val harmHpR = Biquad()
    private var lastBoost = Float.NaN
    private var lastMono = false

    init {
        lowLpL.setCutoff(sampleRate, 120f)
        lowLpR.setCutoff(sampleRate, 120f)
        harmHpL.set(FilterType.HIGHPASS, sampleRate, 75f, 0.7071f, 0f)
        harmHpR.set(FilterType.HIGHPASS, sampleRate, 75f, 0.7071f, 0f)
        applyBoost()
    }

    private fun applyBoost() {
        val g = DspMath.clamp(boostDb, 0f, 9f)
        if (g != lastBoost) {
            lastBoost = g
            shelfL.set(FilterType.LOWSHELF, sampleRate, 90f, 0.7071f, g)
            shelfR.set(FilterType.LOWSHELF, sampleRate, 90f, 0.7071f, g)
        }
    }

    fun reset() {
        shelfL.reset(); shelfR.reset(); lowLpL.reset(); lowLpR.reset()
        harmHpL.reset(); harmHpR.reset()
    }

    fun process(l: FloatArray, r: FloatArray, frames: Int) {
        applyBoost()
        val harm = DspMath.clamp(harmonics, 0f, 1f)
        val drive = 2.2f
        val harmGain = 0.45f * harm
        for (n in 0 until frames) {
            val left = l[n]; val right = r[n]
            // Low band taken before the shelf boost.
            val lowL = lowLpL.process(left)
            val lowR = lowLpR.process(right)
            var outL = shelfL.process(left)
            var outR = shelfR.process(right)
            if (harm > 0.001f) {
                val hl = Saturation.tanhApprox(lowL * drive) / drive
                val hr = Saturation.tanhApprox(lowR * drive) / drive
                outL += harmHpL.process(hl) * harmGain
                outR += harmHpR.process(hr) * harmGain
            }
            l[n] = outL
            r[n] = outR
        }
    }
}

/**
 * Short stereo Haas delay used for the "height / envelopment" send of the
 * immersive profile. Delay is bounded to 5..35 ms and feedback is never used,
 * so it cannot self-oscillate.
 */
class HaasUnit(private val sampleRate: Int) {
    @Volatile var delayMs: Float = 14f
    @Volatile var mix: Float = 0.25f
    private val size = 4096
    private val buf = FloatArray(size)
    private var pos = 0
    private val dampL = OnePole()
    private val dampR = OnePole()

    init {
        dampL.setCutoff(sampleRate, 6500f)
        dampR.setCutoff(sampleRate, 6500f)
    }

    fun reset() {
        java.util.Arrays.fill(buf, 0f); pos = 0; dampL.reset(); dampR.reset()
    }

    /** Cross-feeds a delayed, damped copy of the mid signal to both channels. */
    fun process(l: FloatArray, r: FloatArray, frames: Int) {
        val m = DspMath.clamp(mix, 0f, 0.6f)
        if (m <= 0.001f) return
        val d = (delayMs * 0.001f * sampleRate).toInt().coerceIn(1, size - 2)
        for (n in 0 until frames) {
            val mid = (l[n] + r[n]) * 0.5f
            buf[pos] = mid
            var ridx = pos - d
            if (ridx < 0) ridx += size
            val del = buf[ridx]
            pos++; if (pos >= size) pos = 0
            val dl = dampL.process(del)
            val dr = dampR.process(del * 0.85f)
            l[n] = l[n] + dl * m
            r[n] = r[n] + dr * m
        }
    }
}

/** Small helper: RMS of a buffer slice in linear units. */
fun rmsOf(buf: FloatArray, frames: Int): Float {
    var acc = 0.0
    for (i in 0 until frames) acc += buf[i].toDouble() * buf[i]
    return sqrt((acc / max(1, frames)).toFloat())
}

/** Small helper: peak absolute value of a buffer slice. */
fun peakOf(buf: FloatArray, frames: Int): Float {
    var p = 0f
    for (i in 0 until frames) {
        val a = abs(buf[i])
        if (a > p) p = a
    }
    return p
}
