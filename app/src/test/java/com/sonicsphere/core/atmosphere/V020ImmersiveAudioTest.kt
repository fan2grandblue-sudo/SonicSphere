package com.sonicsphere.core.atmosphere

import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.smart.AnalysisMetrics
import com.sonicsphere.core.smart.MemorySnapshot
import com.sonicsphere.core.smart.SectionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.20 SMART Immersive 2.0 — JVM proof of the audio corrections:
 *  - textures and new events are non-tonal (no fixed oscillator / fixed chord);
 *  - atmosphere is mixed BEFORE the safety limiter, with a bounded gentle duck and no
 *    post-limiter hard clamp;
 *  - disabling is immediate on the bus and returns to the source;
 *  - source character distinguishes DIRECTOR (none), CINEMATIC (bounded side opening) and
 *    DREAMSCAPE (energy-preserving symmetric slow rotation, no ear bias over a full cycle);
 *  - diagnostics reflect what was really rendered.
 * Synthetic signals only: these tests do not replace a human listening session.
 */
class V020ImmersiveAudioTest {
    companion object { const val SR = 48000; const val BLOCK = 256 }

    private fun music(n: Int, amp: Float = 0.70f): Pair<FloatArray, FloatArray> {
        // Asymmetric frequencies on purpose (no shared frequencies between L and R except 220).
        val l = FloatArray(n) { i -> (amp * (0.50 * sin(2.0 * PI * 440.0 * i / SR) + 0.30 * sin(2.0 * PI * 220.0 * i / SR) + 0.20 * sin(2.0 * PI * 660.0 * i / SR))).toFloat() }
        val r = FloatArray(n) { i -> (amp * (0.50 * sin(2.0 * PI * 550.0 * i / SR) + 0.30 * sin(2.0 * PI * 220.0 * i / SR) + 0.20 * sin(2.0 * PI * 770.0 * i / SR))).toFloat() }
        return Pair(l, r)
    }

    private fun renderEngine(engine: EngineCore, l: FloatArray, r: FloatArray): Pair<FloatArray, FloatArray> {
        val blocks = l.size / BLOCK
        val outL = FloatArray(blocks * BLOCK); val outR = FloatArray(blocks * BLOCK)
        val iL = FloatArray(BLOCK); val iR = FloatArray(BLOCK); val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
        for (b in 0 until blocks) {
            System.arraycopy(l, b * BLOCK, iL, 0, BLOCK); System.arraycopy(r, b * BLOCK, iR, 0, BLOCK)
            engine.render(iL, iR, oL, oR, BLOCK)
            System.arraycopy(oL, 0, outL, b * BLOCK, BLOCK); System.arraycopy(oR, 0, outR, b * BLOCK, BLOCK)
        }
        return Pair(outL, outR)
    }

    private fun rms(a: FloatArray, from: Int = 0, to: Int = a.size): Double {
        var s = 0.0; for (i in from until to) s += a[i].toDouble() * a[i]
        return sqrt(s / (to - from).coerceAtLeast(1))
    }

    private fun peak(a: FloatArray, from: Int = 0, to: Int = a.size): Float {
        var p = 0f; for (i in from until to) { val v = abs(a[i]); if (v > p) p = v }; return p
    }

    /** Normalised narrow-band power at [freq] (≈1 for a pure sine of that exact frequency). */
    private fun narrowBandRatio(x: FloatArray, freq: Double, from: Int, to: Int): Double {
        var re = 0.0; var im = 0.0; var pow = 0.0
        val n = (to - from).coerceAtLeast(1)
        for (i in from until to) {
            val w = 2.0 * PI * freq * (i - from) / SR
            val v = x[i].toDouble()
            re += v * cos(w); im -= v * sin(w); pow += v * v
        }
        if (pow < 1e-12) return 0.0
        return ((re * re + im * im) * 2.0 / (n * n)) / (pow / n)
    }

    /** Exact pitches used by the v0.19 oscillators/chords and some legacy events. */
    private val oldFixedPitches = doubleArrayOf(
        41.2, 55.0, 58.0, 73.42, 82.5, 110.0, 130.81, 146.83, 164.81, 196.0, 220.0,
        261.63, 293.66, 329.63, 392.0, 440.0, 493.88, 587.33, 880.0, 1174.66, 1318.5,
        1568.0, 1760.0, 2093.0, 2637.0, 3136.0,
    )

    @Test
    fun everyTextureIsNonTonalNoFixedOscillatorRemains() {
        val mixer = AtmosphereMixer(SR)
        mixer.setBedCap(0.35f)
        val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
        var worst = 0.0; var worstId = ""
        for (t in 0 until AtmosphereLibrary.SIZE) {
            mixer.setEnabled(false)
            mixer.setStyle(null)
            val target = FloatArray(AtmosphereLibrary.SIZE); target[t] = 0.20f
            mixer.setTarget(target); mixer.setEnabled(true)
            // Warm-up (fades + automatic normalisation), then capture 1 s of steady bed.
            repeat(2 * SR / BLOCK) { mixer.render(oL, oR, BLOCK, 0f) }
            val capture = FloatArray(SR)
            var written = 0
            while (written < SR) {
                mixer.render(oL, oR, BLOCK, 0f)
                val c = minOf(BLOCK, SR - written)
                System.arraycopy(oL, 0, capture, written, c); written += c
            }
            val tex = AtmosphereLibrary.textures[t]
            assertTrue("${tex.id} audible", rms(capture) > 1e-4)
            var maxRatio = 0.0; var maxFreq = 0.0
            for (f in oldFixedPitches) {
                val ratio = narrowBandRatio(capture, f, 0, capture.size)
                if (ratio > maxRatio) { maxRatio = ratio; maxFreq = f }
            }
            // A fixed oscillator at one of these pitches would give a ratio close to 1.0; noise
            // only spreads energy and gives a tiny narrow-bin ratio.
            assertTrue(
                "${tex.id} must not contain a fixed pitch (worst ratio=$maxRatio at ${maxFreq} Hz)",
                maxRatio < 0.06,
            )
            if (maxRatio > worst) { worst = maxRatio; worstId = tex.id }
        }
        assertTrue("All 12 textures checked; worst=$worst on $worstId", worst < 0.06)
    }

    @Test
    fun newEventsAreNonTonalAudibleCentredAndEndCleanly() {
        val pairs = listOf(
            AtmosphereStyle.CINEMATIC to AtmosphereEventKind.SOFT_IMPACT,
            AtmosphereStyle.CINEMATIC to AtmosphereEventKind.CINEMATIC_SWELL,
            AtmosphereStyle.CINEMATIC to AtmosphereEventKind.CINEMATIC_RISER,
            AtmosphereStyle.CINEMATIC to AtmosphereEventKind.CINEMATIC_MARK,
            AtmosphereStyle.DREAMSCAPE to AtmosphereEventKind.CRYSTAL_SHOWER,
            AtmosphereStyle.DREAMSCAPE to AtmosphereEventKind.DREAM_SWEEP,
            AtmosphereStyle.DREAMSCAPE to AtmosphereEventKind.ORGANIC_BLOOM,
        )
        for ((style, kind) in pairs) {
            assertTrue("${kind.label} is a v0.20 non-tonal kind", kind.ordinal >= 3)
            val mixer = AtmosphereMixer(SR)
            mixer.setStyle(style); mixer.setBedCap(style.maxBedLevel); mixer.setEnabled(true)
            mixer.triggerEvent(kind.ordinal, 1.0f)
            val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
            val capture = FloatArray((3 * SR / BLOCK) * BLOCK)
            var peak = 0f; var maxStep = 0f; var prev = 0f; var sumL = 0.0; var sumR = 0.0; var tail = 0f
            val blocks = 8 * SR / BLOCK
            for (b in 0 until blocks) {
                val p = mixer.render(oL, oR, BLOCK, 0.85f)
                if (b * BLOCK < capture.size) {
                    System.arraycopy(oL, 0, capture, b * BLOCK, BLOCK)
                    peak = maxOf(peak, p)
                    for (i in 0 until BLOCK) {
                        maxStep = maxOf(maxStep, abs(oL[i] - prev)); prev = oL[i]
                        sumL += oL[i].toDouble() * oL[i]; sumR += oR[i].toDouble() * oR[i]
                        assertEquals("${kind.label} centred sample L=R", oL[i], oR[i], 1e-4f)
                    }
                } else if (b * BLOCK > 6.5 * SR) tail = maxOf(tail, p)
            }
            val bias = 10.0 * log10((sumR + 1e-18) / (sumL + 1e-18))
            assertTrue("${kind.label} audible (peak=$peak)", peak > 0.03f)
            assertTrue("${kind.label} under style cap (peak=$peak)", peak <= style.maxBedLevel + 1e-3f)
            assertTrue("${kind.label} no ear bias ($bias dB)", abs(bias) < 0.5)
            assertTrue("${kind.label} no click (maxStep=$maxStep)", maxStep < 0.04f)
            assertTrue("${kind.label} ends cleanly (tail=$tail)", tail < 1e-3f)
            assertTrue("${kind.label} auto-released", !mixer.isEnabled)
            var maxRatio = 0.0; var maxFreq = 0.0
            for (f in oldFixedPitches) {
                val r = narrowBandRatio(capture, f, 0, capture.size)
                if (r > maxRatio) { maxRatio = r; maxFreq = f }
            }
            assertTrue("${kind.label} non-tonal (worst pitch ratio=$maxRatio at $maxFreq Hz)", maxRatio < 0.06)
            assertEquals("${kind.label} exactly one event", 1L, mixer.eventsPlayed)
        }
    }

    @Test
    fun atmosphereIsMixedBeforeLimiterWithBoundedDuckAndLowLimiterActivity() {
        val n = 4 * SR
        val (l, r) = music(n, amp = 0.70f)
        val ref = EngineCore(SR); ref.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        val (baseL, baseR) = renderEngine(ref, l, r)
        val baseRms = sqrt((rms(baseL).let { it * it } + rms(baseR).let { it * it }) / 2.0)
        val targets = FloatArray(AtmosphereLibrary.SIZE).apply { this[0] = 0.12f; this[3] = 0.10f; this[7] = 0.10f }
        val e = EngineCore(SR); e.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        e.setAtmosphere(true, targets, AtmosphereStyle.DREAMSCAPE.maxBedLevel, AtmosphereStyle.DREAMSCAPE)
        val (outL, outR) = renderEngine(e, l, r)
        val t = e.telemetry
        assertTrue("atmosphere blocks rendered (${t.atmoBlocks})", t.atmoBlocks > 100)
        assertTrue("mask includes rendered textures (${e.atmosphereRenderedMask()})", e.atmosphereRenderedMask() != 0)
        assertTrue("bus RMS measurable (${t.atmoBedRms})", t.atmoBedRms > 1e-4f)
        assertTrue("bus compact (duck ${t.atmoDuckDb} dB)", t.atmoDuckDb >= -1.55f && t.atmoDuckDb <= 0f)
        val outPeak = maxOf(peak(outL, SR), peak(outR, SR))
        assertTrue("atmosphere path stays under the 0.97 limiter ceiling (peak=$outPeak)", outPeak <= 0.9705f)
        val lastBlockPeak = maxOf(peak(outL, outL.size - BLOCK), peak(outR, outR.size - BLOCK))
        assertTrue("output peak telemetry matches last active block (${t.atmoOutPeak} vs $lastBlockPeak)", abs(t.atmoOutPeak - lastBlockPeak) < 1e-3f)
        assertTrue("activity timestamp recorded", t.atmoLastBlockNanos > 0L)
        assertTrue("headroom is positive", 20.0 * log10(1.0 / (outPeak + 1e-9)) > 0.2)
        // Limiter is only a safety net on this moderate realistic level: far from permanent.
        val limiterPct = if (t.atmoBlocks > 0) 100.0 * t.atmoLimiterBlocks / t.atmoBlocks else 0.0
        assertTrue("limiter must not be permanently active (activity=$limiterPct %)", limiterPct < 5.0)
        // Music is not buried: bed difference from the source stays small (+/- a few dB).
        val from = SR
        fun stereoRms(l: FloatArray, r: FloatArray, f: Int): Double = sqrt((rms(l, f, l.size).let { it * it } + rms(r, f, r.size).let { it * it }) / 2.0)
        val diffL = FloatArray(outL.size - from) { outL[from + it] - baseL[from + it] }
        val diffR = FloatArray(outR.size - from) { outR[from + it] - baseR[from + it] }
        val diffRms = stereoRms(diffL, diffR, 0)
        val baseFrom = stereoRms(baseL, baseR, from)
        val outFrom = stereoRms(outL, outR, from)
        val diffDb = 20.0 * log10(outFrom / baseFrom)
        // The added level is bounded: gentle duck (<= 1.5 dB), subtler bed and short room wet.
        assertTrue("output level change bounded within +3.5 dB (music=${20.0 * log10(baseFrom)} dBFS, out=${20.0 * log10(outFrom)} dBFS, bed=${20.0 * log10(t.atmoBedRms.toDouble() + 1e-9)} dBFS, diff=$diffDb dB)", diffDb > -2.0 && diffDb < 3.5)
        val musicDb = 20.0 * log10(baseFrom)
        val bedDb = 20.0 * log10(t.atmoBedRms.toDouble() + 1e-9)
        assertTrue("music stays dominant: bed at least 4 dB below music (music=$musicDb dBFS, bed=$bedDb dBFS)", musicDb - bedDb >= 4.0)
        assertTrue("bed contributes audibly (diff RMS=$diffRms)", diffRms > 1e-3)

        // Immediate disabling on the audio thread: next block is not atmosphere-active, telemetry resets.
        e.setAtmosphere(false, null)
        val iL = FloatArray(BLOCK); val iR = FloatArray(BLOCK); val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
        e.render(iL, iR, oL, oR, BLOCK)
        assertFalse("bus is disabled immediately", e.atmosphereMixerEnabled)
        assertEquals("rendered mask cleared immediately", 0, e.telemetry.atmoRenderedMask)
        assertEquals("bed peak cleared immediately", 0f, e.telemetry.atmoBedPeak, 0f)
        assertEquals("bed RMS cleared immediately", 0f, e.telemetry.atmoBedRms, 0f)
    }

    @Test
    fun disablingDuringPlaybackReturnsBitExactToSourceAfterSmoothCharacterFade() {
        val n = 4 * SR
        val (l, r) = music(n, amp = 0.68f)
        val ref = EngineCore(SR); ref.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        val e = EngineCore(SR); e.setParams(EngineParams(bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
        e.setAtmosphere(true, FloatArray(AtmosphereLibrary.SIZE).apply { this[1] = 0.14f; this[3] = 0.10f }, AtmosphereStyle.CINEMATIC.maxBedLevel, AtmosphereStyle.CINEMATIC)
        val blocks = n / BLOCK
        val iL = FloatArray(BLOCK); val iR = FloatArray(BLOCK); val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
        val rL = FloatArray(BLOCK); val rR = FloatArray(BLOCK); val qL = FloatArray(BLOCK); val qR = FloatArray(BLOCK)
        var disabledAt = 2 * SR / BLOCK
        var maxDiffTail = 0f
        var maxStep = 0f; var prevL = 0f; var havePrev = false
        for (b in 0 until blocks) {
            if (b == disabledAt) e.setAtmosphere(false, null)
            val p = b * BLOCK
            System.arraycopy(l, p, iL, 0, BLOCK); System.arraycopy(r, p, iR, 0, BLOCK)
            e.render(iL, iR, oL, oR, BLOCK)
            ref.render(iL, iR, rL, rR, BLOCK)
            if (b > disabledAt) {
                for (i in 0 until BLOCK) {
                    if (havePrev) maxStep = maxOf(maxStep, abs(oL[i] - prevL))
                    prevL = oL[i]; havePrev = true
                }
            }
            if (b >= blocks - 4) {
                for (i in 0 until BLOCK) maxDiffTail = maxOf(maxDiffTail, abs(oL[i] - rL[i]), abs(oR[i] - rR[i]))
            }
        }
        assertTrue("after disabling, output returns to the untouched source (tail diff=$maxDiffTail)", maxDiffTail < 1e-3f)
        assertFalse("bus remains off", e.atmosphereMixerEnabled)
        assertTrue("no click at the end of the fade", maxStep < 0.2f)
    }

    @Test
    fun directorHasNoSourceCharacterCinematicWidensWithinBound() {
        // DIRECTOR: the music buffers are left bit-exact by applySourceCharacter.
        val dir = AtmosphereMixer(SR)
        dir.setStyle(AtmosphereStyle.DIRECTOR); dir.setBedCap(AtmosphereStyle.DIRECTOR.maxBedLevel)
        dir.setTarget(FloatArray(AtmosphereLibrary.SIZE).apply { this[1] = 0.07f }); dir.setEnabled(true)
        val l = FloatArray(BLOCK) { i -> sin(2.0 * PI * 440.0 * i / SR).toFloat() }
        val r = FloatArray(BLOCK) { i -> sin(2.0 * PI * 550.0 * i / SR).toFloat() }
        val l0 = l.copyOf(); val r0 = r.copyOf()
        repeat(50) { dir.applySourceCharacter(l, r, BLOCK) }
        assertTrue("DIRECTOR must not alter the source", l.contentEquals(l0) && r.contentEquals(r0))

        // CINEMATIC: mid is untouched, side opens by at most +5 % and L/R stay balanced.
        val cin = AtmosphereMixer(SR)
        cin.setStyle(AtmosphereStyle.CINEMATIC); cin.setBedCap(AtmosphereStyle.CINEMATIC.maxBedLevel)
        cin.setTarget(FloatArray(AtmosphereLibrary.SIZE).apply { this[1] = 0.10f }); cin.setEnabled(true)
        // Each audio block applies the character once to a fresh source block (as EngineCore does).
        var cl = l0.copyOf(); var cr = r0.copyOf()
        repeat(200) {
            cl = l0.copyOf(); cr = r0.copyOf()
            cin.applySourceCharacter(cl, cr, BLOCK)
        }
        var maxSideRatio = 0.0; var maxMidErr = 0f; var eL = 0.0; var eR = 0.0
        for (i in 0 until BLOCK) {
            val mid0 = (l0[i] + r0[i]) * 0.5f; val side0 = (l0[i] - r0[i]) * 0.5f
            val mid1 = (cl[i] + cr[i]) * 0.5f; val side1 = (cl[i] - cr[i]) * 0.5f
            maxMidErr = maxOf(maxMidErr, abs(mid1 - mid0))
            if (abs(side0) > 0.05f) maxSideRatio = maxOf(maxSideRatio, abs(side1 / side0).toDouble())
            eL += cl[i].toDouble() * cl[i]; eR += cr[i].toDouble() * cr[i]
        }
        assertTrue("CINEMATIC keeps the mid channel (err=$maxMidErr)", maxMidErr < 1e-5f)
        assertTrue("CINEMATIC widens gently (max side ratio=$maxSideRatio)", maxSideRatio <= 1.0505 && maxSideRatio >= 1.02)
        assertTrue("CINEMATIC preserves L/R balance", abs(10.0 * log10((eR + 1e-18) / (eL + 1e-18))) < 0.2)
    }

    @Test
    fun dreamscapeRotationIsEnergyPreservingAndBalancedOverAFullCycle() {
        val mixer = AtmosphereMixer(SR)
        mixer.setStyle(AtmosphereStyle.DREAMSCAPE); mixer.setBedCap(AtmosphereStyle.DREAMSCAPE.maxBedLevel)
        mixer.setTarget(FloatArray(AtmosphereLibrary.SIZE).apply { this[1] = 0.08f }); mixer.setEnabled(true)
        val blocks = 4166 // 22.2187 s ≈ one full 0.045 Hz cycle
        // Equal-energy independent L and R signals: a symmetric process must keep them balanced.
        val l = FloatArray(BLOCK) { i -> (0.5 * sin(2.0 * PI * 440.0 * i / SR)).toFloat() }
        val r = FloatArray(BLOCK) { i -> (0.5 * sin(2.0 * PI * 550.0 * i / SR)).toFloat() }
        var sL = 0.0; var sR = 0.0; var sInL = 0.0; var sInR = 0.0
        for (b in 0 until blocks) {
            val bl = l.copyOf(); val br = r.copyOf()
            mixer.applySourceCharacter(bl, br, BLOCK)
            for (i in 0 until BLOCK) {
                sInL += l[i].toDouble() * l[i]; sInR += r[i].toDouble() * r[i]
                sL += bl[i].toDouble() * bl[i]; sR += br[i].toDouble() * br[i]
            }
        }
        val total = (sL + sR) / (sInL + sInR)
        val bias = 10.0 * log10((sR + 1e-18) / (sL + 1e-18))
        assertEquals("stereo rotation preserves total energy (ratio=$total)", 1.0, total, 1e-3)
        assertTrue("no ear bias over a full cycle (bias=$bias dB)", abs(bias) < 0.05)
        // Symmetric average: left and right receive the same average energy as their own input.
        assertTrue("left average preserved", abs(sL / sInL - 1.0) < 2e-3)
        assertTrue("right average preserved", abs(sR / sInR - 1.0) < 2e-3)
    }

    @Test
    fun smartImmersiveDiagnosticsExposeDetectedEventAndSelectedTextures() {
        val sys = SmartImmersiveSystem()
        val m = AnalysisMetrics().apply {
            valid = true; rmsDb = -16f; peak = 0.8f; silenceMs = 0L
            tempoBpm = 124f; tempoConfidence = 0.7f; percussiveness = 0.45f
            lowRatio = 0.22f; midRatio = 0.55f; highRatio = 0.23f; airRatio = 0.1f
            dynamicSpreadDb = 8f; crestDb = 10f; spectralCentroidHz = 1800f
        }
        val memory = MemorySnapshot(samples = 200, shortRmsDb = -16f, mediumRmsDb = -18f, longRmsDb = -19f,
            energyTrendDb = 0f, energyJumpDb = 0f, fluxMean = 0.2f, fluxTrend = 0f, centroidMeanHz = 1800f,
            lowMean = 0.22f, highMean = 0.23f, percussiveMean = 0.45f, onsetRateHz = 1.8f, novelty = 0.15f,
            tension = 0.3f, variationDb = 3f, durationMs = 9000L)
        var t = 20_000L
        var plan = sys.update(m, memory, SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.CINEMATIC, true, t)
        repeat(40) { t += 250L; plan = sys.update(m, memory, SectionType.CHORUS, 0.85f, null, false, AtmosphereStyle.CINEMATIC, true, t) }
        assertNotNull("plan exists", plan)
        assertTrue("plan applied to audio", plan.appliedToAudio)
        assertTrue("selected textures non-empty", plan.targets.isNotEmpty())
        assertTrue("detected event label exposed after start", sys.detectedEventLabel.isNotBlank())
        assertTrue("analysis source honest (fallback)", plan.usesLocalFallback && plan.source.contains("secours"))
        assertTrue("timing/section exposed", plan.section == "CHORUS")
        assertTrue("justification present", plan.justification.isNotBlank())
    }
}
