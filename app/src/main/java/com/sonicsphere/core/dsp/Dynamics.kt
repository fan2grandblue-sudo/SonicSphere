package com.sonicsphere.core.dsp

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Feed-forward stereo-linked compressor with soft knee, attack/release
 * ballistics and makeup gain. Parameters are plain volatile floats so the
 * graph can update them at control rate without locking.
 */
class Compressor {
    @Volatile var thresholdDb: Float = -18f
    @Volatile var ratio: Float = 3f
    @Volatile var attackMs: Float = 15f
    @Volatile var releaseMs: Float = 180f
    @Volatile var kneeDb: Float = 6f
    @Volatile var makeupDb: Float = 0f

    private var attackCoeff = 0.01f
    private var releaseCoeff = 0.001f
    private var currentGrDb = 0f
    private var lastFs = -1
    private var lastAttackMs = Float.NaN
    private var lastReleaseMs = Float.NaN

    /** Maximum gain reduction (positive dB) seen since the last [resetMeter]. */
    var meterMaxGrDb: Float = 0f
        private set

    fun reset() {
        currentGrDb = 0f
        meterMaxGrDb = 0f
        lastFs = -1
        lastAttackMs = Float.NaN
        lastReleaseMs = Float.NaN
    }

    fun resetMeter() {
        meterMaxGrDb = 0f
    }

    private fun updateCoeffs(fs: Int) {
        val a = attackMs
        val r = releaseMs
        if (lastFs != fs || lastAttackMs != a || lastReleaseMs != r) {
            lastFs = fs
            lastAttackMs = a
            lastReleaseMs = r
            attackCoeff = DspMath.smoothingCoeff(fs, a)
            releaseCoeff = DspMath.smoothingCoeff(fs, r)
        }
    }

    /** Processes stereo buffers in place. */
    fun process(l: FloatArray, r: FloatArray, frames: Int, fs: Int) {
        updateCoeffs(fs)
        val thr = thresholdDb
        val rat = max(ratio, 1f)
        val knee = max(kneeDb, 0.01f)
        val makeup = DspMath.dbToGain(makeupDb)
        var grDb = currentGrDb
        var maxGr = meterMaxGrDb
        for (n in 0 until frames) {
            val xl = l[n]; val xr = r[n]
            val peak = max(abs(xl), abs(xr))
            val levelDb = 20f * log10(max(peak, 1e-7f))
            val over = levelDb - thr
            val targetGrDb: Float = when {
                over <= -knee / 2f -> 0f
                over >= knee / 2f -> over * (1f - 1f / rat)
                else -> {
                    val t = over + knee / 2f
                    (1f - 1f / rat) * t * t / (2f * knee)
                }
            }
            val coeff = if (targetGrDb > grDb) attackCoeff else releaseCoeff
            grDb += (targetGrDb - grDb) * coeff
            if (grDb > maxGr) maxGr = grDb
            val g = DspMath.dbToGain(-grDb) * makeup
            l[n] = xl * g
            r[n] = xr * g
        }
        currentGrDb = DspMath.flush(grDb)
        meterMaxGrDb = maxGr
    }
}

/**
 * Look-ahead peak limiter. The signal is delayed by [lookahead] samples, the
 * peak detector watches the incoming samples and the gain ramps toward the
 * required reduction over the look-ahead window. A final clamp guarantees the
 * ceiling is never exceeded.
 *
 * [maxFrames] is the largest block passed to [process].
 */
class Limiter(lookahead: Int = 64, maxFrames: Int = 2048) {
    val lookahead: Int = lookahead
    private val bufferSize: Int = lookahead + maxFrames + 1
    @Volatile var ceiling: Float = 0.97f
    @Volatile var releaseMs: Float = 140f
    /**
     * v0.30 predictive attack: target slightly below ceiling, hold while the input needs
     * reduction. Disabled by default so legacy v0.25–v0.29 paths keep their exact historical
     * limiter behaviour; EngineCore enables it only while MusicSpatialStageV030 is active.
     */
    @Volatile var predictiveAttack: Boolean = false

    private val delayL = FloatArray(bufferSize)
    private val delayR = FloatArray(bufferSize)
    private var writePos = 0
    private var gain = 1f
    private var hold = 0
    private var attackCoeff = 0.05f
    private var releaseCoeff = 0.0003f
    private var lastFs = -1
    private var lastReleaseMs = Float.NaN
    private var lastPredictive = false

    /** Max gain reduction (positive dB) since last [resetMeter]. */
    var meterMaxGrDb: Float = 0f
        private set
    /** Samples that needed the ±ceiling safety clamp since last [reset]. Should stay 0. */
    var clampedSamples: Long = 0L
        private set

    fun reset() {
        java.util.Arrays.fill(delayL, 0f)
        java.util.Arrays.fill(delayR, 0f)
        writePos = 0
        gain = 1f
        hold = 0
        meterMaxGrDb = 0f
        clampedSamples = 0L
        lastFs = -1
    }

    fun resetMeter() {
        meterMaxGrDb = 0f
    }

    fun process(l: FloatArray, r: FloatArray, frames: Int, fs: Int) {
        if (lastFs != fs || lastReleaseMs != releaseMs || lastPredictive != predictiveAttack) {
            lastFs = fs
            lastReleaseMs = releaseMs
            lastPredictive = predictiveAttack
            // v0.30 predictive mode reaches ~99.9 % of the required reduction within the
            // look-ahead window; legacy mode keeps the original exp(-3/L) attack.
            attackCoeff = if (predictiveAttack) 1f - exp(-14f / max(1, lookahead))
            else 1f - exp(-3f / max(1, lookahead))
            releaseCoeff = DspMath.smoothingCoeff(fs, releaseMs)
        }
        val ceil = max(ceiling, 0.05f)
        val size = bufferSize
        var g = gain
        var holdLeft = hold
        var maxGr = meterMaxGrDb
        for (n in 0 until frames) {
            val inL = l[n]; val inR = r[n]
            val peak = max(abs(inL), abs(inR))
            val needed = if (peak > ceil) ceil / peak else 1f

            var ridx = writePos - lookahead
            if (ridx < 0) ridx += size
            val outL = delayL[ridx]
            val outR = delayR[ridx]
            delayL[writePos] = inL
            delayR[writePos] = inR
            writePos++
            if (writePos >= size) writePos = 0

            if (predictiveAttack) {
                if (peak > ceil) {
                    // Hold as long as the input itself needs reduction, even when g has already
                    // reached the target (the old "needed < g" test let the gain release during a
                    // sustained loud tone, then the safety clamp clipped the next peak).
                    val target = (ceil / peak) * 0.9998f
                    if (target < g) {
                        g += (target - g) * attackCoeff
                        if (g > target) g = target
                    }
                    holdLeft = lookahead
                } else if (holdLeft > 0) {
                    holdLeft--
                } else {
                    g += (1f - g) * releaseCoeff
                }
            } else {
                // Historical behaviour (v0.25–v0.29 paths): bit-for-bit compatible.
                if (needed < g) {
                    g += (needed - g) * attackCoeff
                    if (g > needed) g = needed
                    holdLeft = lookahead
                } else if (holdLeft > 0) {
                    holdLeft--
                } else {
                    g += (1f - g) * releaseCoeff
                }
            }
            if (g > 1f) g = 1f
            if (g < 0f) g = 0f

            val grDb = -20f * log10(max(g, 1e-6f))
            if (grDb > maxGr) maxGr = grDb

            var yl = outL * g
            var yr = outR * g
            // Safety clamp: the output can never exceed the ceiling. Counted so benches can prove
            // that the look-ahead attack anticipates peaks on its own (clampedSamples stays 0).
            if (yl > ceil) { yl = ceil; clampedSamples++ } else if (yl < -ceil) { yl = -ceil; clampedSamples++ }
            if (yr > ceil) { yr = ceil; clampedSamples++ } else if (yr < -ceil) { yr = -ceil; clampedSamples++ }
            l[n] = yl
            r[n] = yr
        }
        gain = g
        hold = holdLeft
        meterMaxGrDb = maxGr
    }
}

/**
 * Loudness balance: a slow, bounded automatic gain that evens out perceived
 * level without ever boosting more than [maxBoostDb] and without touching the
 * device volume.
 */
class LoudnessBalance {
    @Volatile var targetRmsDb: Float = -20f
    @Volatile var maxBoostDb: Float = 6f
    @Volatile var maxCutDb: Float = 12f
    @Volatile var speedMs: Float = 900f

    private var rms = 0.0001f
    private var gainDb = 0f
    private var rmsCoeff = 0.0005f
    private var gainCoeff = 0.0005f
    private var lastFields = -1
    private var lastSpeedMs = Float.NaN

    fun reset() {
        rms = 0.0001f; gainDb = 0f; lastFields = -1; lastSpeedMs = Float.NaN
    }

    fun process(l: FloatArray, r: FloatArray, frames: Int, fs: Int) {
        if (lastFields != fs || lastSpeedMs != speedMs) {
            lastFields = fs
            lastSpeedMs = speedMs
            rmsCoeff = DspMath.smoothingCoeff(fs, 300f)
            gainCoeff = DspMath.smoothingCoeff(fs, speedMs)
        }
        val target = DspMath.dbToGain(targetRmsDb)
        for (n in 0 until frames) {
            val m = 0.5f * (l[n] + r[n])
            val p = m * m
            rms += (p - rms) * rmsCoeff
            rms = DspMath.flush(rms)
            val level = sqrt(max(rms, 1e-10f))
            // Only adapt when there is a meaningful signal (gate below ~-55 dBFS RMS).
            val desiredDb = if (level > 0.0018f) {
                DspMath.clamp(DspMath.gainToDb(target / level), -maxCutDb, maxBoostDb)
            } else {
                gainDb
            }
            gainDb += (desiredDb - gainDb) * gainCoeff
            gainDb = DspMath.flush(gainDb)
            val g = DspMath.dbToGain(gainDb)
            l[n] = l[n] * g
            r[n] = r[n] * g
        }
    }
}

/**
 * Adaptive dynamics: a gentle envelope follower that opens quiet passages and
 * backs off when the signal is dense. Used by ADAPTIVE AUDIO. It never boosts
 * more than [maxBoostDb].
 */
class AdaptiveDynamics {
    @Volatile var amount: Float = 0.5f
    @Volatile var maxBoostDb: Float = 5f

    private var env = 0.001f
    private var envCoeff = 0.001f
    private var lastFs = -1

    fun reset() { env = 0.001f; lastFs = -1 }

    fun process(l: FloatArray, r: FloatArray, frames: Int, fs: Int) {
        if (lastFs != fs) {
            lastFs = fs
            envCoeff = DspMath.smoothingCoeff(fs, 25f)
        }
        val amt = DspMath.clamp(amount, 0f, 1f)
        if (amt <= 0.001f) return
        for (n in 0 until frames) {
            val peak = max(abs(l[n]), abs(r[n]))
            env += (peak - env) * envCoeff
            env = DspMath.flush(env)
            val norm = DspMath.clamp(env / 0.35f, 0f, 1f)
            val boostDb = (1f - norm) * (1f - norm) * maxBoostDb * amt
            val g = if (env > 0.0015f) DspMath.dbToGain(boostDb) else 1f
            l[n] = l[n] * g
            r[n] = r[n] * g
        }
    }
}

/**
 * Adaptive bass: a low-shelf whose boost follows the measured share of low
 * frequency energy in the program (below ~120 Hz compared with the full-band
 * level). When the signal carries little bass the shelf opens progressively
 * (up to [maxBoostDb]); when bass is already dominant the boost fades back to
 * 0 dB. Slow ballistics (hundreds of milliseconds) keep the gain steady from
 * one beat to the next. Real-time safe: no allocation, no locking.
 */
class AdaptiveBass {
    @Volatile var maxBoostDb: Float = 6f
    @Volatile var targetShare: Float = 0.35f
    @Volatile var attackMs: Float = 400f
    @Volatile var releaseMs: Float = 800f

    /** Applied shelf gain in dB (positive value = boost). Readable by tests. */
    var currentBoostDb: Float = 0f
        private set

    private var lowPow = 0f
    private var fullPow = 0f
    private var boostDb = 0f
    private val lowL = OnePole()
    private val lowR = OnePole()
    private val shelfL = Biquad()
    private val shelfR = Biquad()
    private var envCoeff = 0.0005f
    private var attackCoeff = 0.00005f
    private var releaseCoeff = 0.00003f
    private var lastFs = -1
    private var lastAttackMs = Float.NaN
    private var lastReleaseMs = Float.NaN
    private var lastBoostSet = Float.NaN

    fun reset() {
        lowPow = 0f; fullPow = 0f; boostDb = 0f
        currentBoostDb = 0f
        lowL.reset(); lowR.reset(); shelfL.reset(); shelfR.reset()
        lastFs = -1; lastAttackMs = Float.NaN; lastReleaseMs = Float.NaN; lastBoostSet = Float.NaN
    }

    /** Processes stereo buffers in place. */
    fun process(l: FloatArray, r: FloatArray, frames: Int, fs: Int) {
        val atk = attackMs
        val rel = releaseMs
        if (lastFs != fs || lastAttackMs != atk || lastReleaseMs != rel) {
            lastFs = fs
            lastAttackMs = atk
            lastReleaseMs = rel
            lowL.setCutoff(fs, 120f)
            lowR.setCutoff(fs, 120f)
            envCoeff = DspMath.smoothingCoeff(fs, 40f)
            attackCoeff = DspMath.smoothingCoeff(fs, atk)
            releaseCoeff = DspMath.smoothingCoeff(fs, rel)
        }
        val maxBoost = DspMath.clamp(maxBoostDb, 0f, 9f)
        val target = DspMath.clamp(targetShare, 0.05f, 0.9f)
        var lp = lowPow
        var fp = fullPow
        var boost = boostDb
        for (n in 0 until frames) {
            val mono = 0.5f * (l[n] + r[n])
            val low = 0.5f * (lowL.process(l[n]) + lowR.process(r[n]))
            lp += (low * low - lp) * envCoeff
            fp += (mono * mono - fp) * envCoeff
            lp = DspMath.flush(lp)
            fp = DspMath.flush(fp)
            // Gate: below ~-60 dBFS RMS the envelopes are noise, keep the gain steady.
            val desired = if (fp > 1e-6f) {
                val share = lp / max(fp, 1e-12f)
                maxBoost * ((target - share) / target).coerceIn(0f, 1f)
            } else boost
            val coeff = if (desired > boost) attackCoeff else releaseCoeff
            boost += (desired - boost) * coeff
            boost = DspMath.flush(boost)
        }
        lowPow = lp
        fullPow = fp
        boostDb = DspMath.clamp(boost, 0f, 9f)
        currentBoostDb = boostDb
        if (boostDb < 0.01f) {
            if (lastBoostSet != 0f) {
                shelfL.setIdentity(); shelfR.setIdentity()
                lastBoostSet = 0f
            }
            return
        }
        if (lastBoostSet.isNaN() || abs(boostDb - lastBoostSet) >= 0.05f) {
            shelfL.set(FilterType.LOWSHELF, fs, 90f, 0.7071f, boostDb)
            shelfR.set(FilterType.LOWSHELF, fs, 90f, 0.7071f, boostDb)
            lastBoostSet = boostDb
        }
        val sl = shelfL
        val sr = shelfR
        for (n in 0 until frames) {
            l[n] = sl.process(l[n])
            r[n] = sr.process(r[n])
        }
    }
}

/** Soft saturation helpers used for harmonic bass generation. */
object Saturation {
    fun tanhApprox(x: Float): Float {
        val c = DspMath.clamp(x, -3f, 3f)
        val e = exp(2f * c)
        return (e - 1f) / (e + 1f)
    }
}
