package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.smart.SmartEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.28 — unit / integration tests of the Audible Spatialization stage (JVM, 48 kHz).
 *
 * They exercise [MusicSpatialStageV028] directly (reused engines: SpatialUnit ×2, ImmersiveUnit,
 * ReverbUnit), the [AudioQualityGuardianV028] rules, and the real chain
 * SmartEngine(enableSpatialV028 = true) → [SpatialDirectiveV028] → EngineCore.setMusicSpatialV028.
 * These are signal-level checks, NOT a perceptual proof (human listening is reported separately).
 */
class V028StageTest {
    private val sr = 48000
    private val block = 256

    // ------------------------------------------------------------------ measures

    private fun db(v: Double): Double = 20.0 * log10(v + 1e-12)

    private fun rms(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var s = 0.0
        for (i in from until to) s += l[i].toDouble() * l[i] + r[i].toDouble() * r[i]
        return sqrt(s / (2.0 * (to - from).coerceAtLeast(1)))
    }

    private fun balanceDb(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var sl = 0.0; var sr2 = 0.0
        for (i in from until to) { sl += l[i].toDouble() * l[i]; sr2 += r[i].toDouble() * r[i] }
        return 10.0 * log10((sl + 1e-20) / (sr2 + 1e-20))
    }

    private fun sidePct(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var side = 0.0; var tot = 0.0
        for (i in from until to) {
            val a = l[i].toDouble(); val b = r[i].toDouble(); val d = (a - b) * 0.5
            side += d * d; tot += a * a + b * b
        }
        return if (tot > 1e-20) 100.0 * side / tot else 0.0
    }

    private fun peak(l: FloatArray, r: FloatArray): Float {
        var p = 0f
        for (i in l.indices) { p = max(p, abs(l[i])); p = max(p, abs(r[i])) }
        return p
    }

    private class BQ(private var b0: Double, private var b1: Double, private var b2: Double, private var a1: Double, private var a2: Double) {
        private var z1 = 0.0; private var z2 = 0.0
        fun process(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }
    }

    private fun lp(freq: Double, q: Double = 0.70710678): BQ {
        val w0 = 2 * PI * freq / sr; val c = kotlin.math.cos(w0); val alpha = sin(w0) / (2 * q); val a0 = 1 + alpha
        return BQ((1 - c) / 2 / a0, (1 - c) / a0, (1 - c) / 2 / a0, -2 * c / a0, (1 - alpha) / a0)
    }

    private fun hp(freq: Double, q: Double = 0.70710678): BQ {
        val w0 = 2 * PI * freq / sr; val c = kotlin.math.cos(w0); val alpha = sin(w0) / (2 * q); val a0 = 1 + alpha
        return BQ((1 + c) / 2 / a0, -(1 + c) / a0, (1 + c) / 2 / a0, -2 * c / a0, (1 - alpha) / a0)
    }

    private fun band(x: FloatArray, lo: Double, hi: Double): FloatArray {
        val h = hp(lo); val l = lp(hi)
        return FloatArray(x.size) { i -> l.process(h.process(x[i].toDouble()).toFloat().toDouble()).toFloat() }
    }

    /** Steeper read-out band (HP2 + 2 x LP2): a 196 Hz voice tone must not leak into a 20-100 Hz reading. */
    private fun bandSteep(x: FloatArray, lo: Double, hi: Double): FloatArray {
        val h = hp(lo); val l1 = lp(hi); val l2 = lp(hi)
        return FloatArray(x.size) { i -> l2.process(l1.process(h.process(x[i].toDouble()))).toFloat() }
    }

    private fun bandRmsSteep(l: FloatArray, r: FloatArray, lo: Double, hi: Double, from: Int, to: Int): Double =
        rms(bandSteep(l, lo, hi), bandSteep(r, lo, hi), from, to)

    private fun bandRms(l: FloatArray, r: FloatArray, lo: Double, hi: Double, from: Int, to: Int): Double =
        rms(band(l, lo, hi), band(r, lo, hi), from, to)

    /**
     * Centred music-like stereo mix: bass + kick (centre), voice-like lead phrases (centre),
     * near-centred pad with a small stereo difference and hi-hat bursts (real HF content).
     */
    private fun centredMix(durSec: Double, seedBase: Long = 1L): Pair<FloatArray, FloatArray> {
        val n = (durSec * sr).toInt()
        val l = FloatArray(n); val r = FloatArray(n)
        val beat = 0.5
        for (i in 0 until n) {
            val t = i.toDouble() / sr
            var mono = 0.16 * sin(2 * PI * 73.42 * t) + 0.05 * sin(2 * PI * 146.83 * t)
            val tb = t % beat
            mono += 0.24 * exp(-tb / 0.07) * sin(2 * PI * 55.0 * tb)
            // pad: 90 % common, 10 % side (correlation ~0.99) so the source is clearly narrow
            val padM = 0.07 * (sin(2 * PI * 261.63 * t) + 0.4 * sin(2 * PI * 523.25 * t + 0.3) + 0.5 * sin(2 * PI * 329.63 * t + 0.9))
            val padS = 0.012 * sin(2 * PI * 329.63 * 1.004 * t + 1.1)
            // voice-like lead, syllables (0.9 s on, 0.3 s off), centre
            var v = 0.0
            val cyc = t % 1.2
            if (cyc < 0.9) {
                val env = min(1.0, cyc / 0.04) * min(1.0, (0.9 - cyc) / 0.10)
                val f0 = 220.0 * (1.0 + 0.007 * sin(2 * PI * 5.4 * t))
                var s = 0.0
                for (k in 1..8) s += sin(2 * PI * f0 * k * t) / k.toDouble().pow(1.15)
                v = 0.085 * env * s
            }
            var noiseL = 0.0; var noiseR = 0.0
            if (tb < 0.05) {
                var sl = (seedBase * 31 + i.toLong()) * 6364136223846793005L + 1442695040888963407L
                sl = sl * 6364136223846793005L + 1442695040888963407L
                var s2 = sl * 6364136223846793005L + 1442695040888963407L
                val nl = (((sl ushr 40) and 0xFFFFFF).toInt() / 8388608.0 - 1.0)
                val nr = (((s2 ushr 40) and 0xFFFFFF).toInt() / 8388608.0 - 1.0)
                val env = 0.065 * exp(-tb / 0.012)
                noiseL = (nl * 0.85 + nr * 0.25) * env
                noiseR = (nl * 0.65 + nr * 0.45) * env
            }
            l[i] = (mono + padM + padS + v + noiseL).toFloat()
            r[i] = (mono + padM - padS + v + noiseR).toFloat()
        }
        return Pair(l, r)
    }

    private fun runStage(
        stage: MusicSpatialStageV028, l: FloatArray, r: FloatArray,
        d: (Int, Double) -> SpatialDirectiveV028, block: Int = this.block,
    ): Pair<FloatArray, FloatArray> {
        val outL = l.copyOf(); val outR = r.copyOf()
        var pos = 0
        val bl = FloatArray(block); val br = FloatArray(block)
        while (pos + block <= l.size) {
            System.arraycopy(outL, pos, bl, 0, block); System.arraycopy(outR, pos, br, 0, block)
            stage.process(bl, br, block, d(pos, pos.toDouble() / sr))
            System.arraycopy(bl, 0, outL, pos, block); System.arraycopy(br, 0, outR, pos, block)
            pos += block
        }
        return Pair(outL, outR)
    }

    // ------------------------------------------------------------------ tests

    @Test
    fun inactiveAndNeutralAreExactPassthrough() {
        val (l, r) = centredMix(1.5)
        val cases = listOf(
            "null" to { _: Int -> null },
            "inactive" to { _: Int -> SpatialDirectiveV028(style = AtmosphereStyle.DIRECTOR, active = false) },
            "neutral" to { _: Int ->
                SpatialDirectiveV028(style = AtmosphereStyle.CINEMATIC, active = true, neutral = true,
                    orbitMix = 0.9f, wideMix = 0.9f, azimuth = 0.7f, reverbDb = -8f, bassTrimDb = -1.2f, sideBoostDb = 5f)
            },
            "no components" to { _: Int ->
                SpatialDirectiveV028(style = AtmosphereStyle.DREAMSCAPE, active = true, components = 0,
                    orbitMix = 0.9f, wideMix = 0.9f, azimuth = 0.7f, reverbDb = -8f, sideBoostDb = 5f)
            },
        )
        for ((name, dir) in cases) {
            val stage = MusicSpatialStageV028(sr)
            val outL = l.copyOf(); val outR = r.copyOf()
            var pos = 0
            while (pos + block <= l.size) {
                val bl = l.copyOfRange(pos, pos + block); val br = r.copyOfRange(pos, pos + block)
                stage.process(bl, br, block, dir(pos))
                System.arraycopy(bl, 0, outL, pos, block); System.arraycopy(br, 0, outR, pos, block)
                pos += block
            }
            var maxDiff = 0f
            for (i in l.indices) {
                maxDiff = max(maxDiff, abs(outL[i] - l[i])); maxDiff = max(maxDiff, abs(outR[i] - r[i]))
            }
            assertEquals("$name must be a bit-exact passthrough", 0f, maxDiff, 0f)
            if (name == "inactive" || name == "null") assertFalse("stage inactive ($name)", stage.isActive)
        }
    }

    @Test
    fun directorLikeOpensTheSceneWithGentleMobilityAndKeepsCore() {
        val (l, r) = centredMix(10.0)
        val stage = MusicSpatialStageV028(sr)
        val fOrbit = 0.060
        val azMax = 0.20f
        val dFunc = { _: Int, t: Double ->
            SpatialDirectiveV028(style = AtmosphereStyle.DIRECTOR, active = true,
                orbitMix = 0.55f, wideMix = 0.42f, azimuth = (azMax * sin(2 * PI * fOrbit * t)).toFloat(),
                azimuthHigh = (0.42f * sin(2 * PI * fOrbit * t + 0.5)).toFloat(), distance = 0.30f,
                elevation = 0.04f, width = 0.85f, air = 0.50f, reflections = 0.55f, reverbDb = -12f, sideBoostDb = 2.8f)
        }
        val (ol, or) = runStage(stage, l, r, d = dFunc)
        val a = 2 * sr; val b = l.size - sr / 5
        val tel = stage.telemetry()
        val sideIn = sidePct(l, r, a, b); val sideOut = sidePct(ol, or, a, b)
        val dLow = db(bandRms(ol, or, 20.0, 100.0, a, b) / bandRms(l, r, 20.0, 100.0, a, b))
        val dBody = db(bandRms(ol, or, 180.0, 1400.0, a, b) / bandRms(l, r, 180.0, 1400.0, a, b))
        val dRms = db(rms(ol, or, a, b) / rms(l, r, a, b))
        println("V028_STAGE director side %.2f->%.2f%% dLow %+.2f dBody %+.2f dRms %+.2f peak %.3f".format(
            sideIn, sideOut, dLow, dBody, dRms, peak(ol, or)))
        // Natural but real: on this almost-mono synthetic mix (0.16 % side) the spatial layer opens the side
        // image by 0.6 pt (x4.7); on the 20 bench materials DIRECTOR gains +0.25..+6.7 pt (mean +2.83 pt).
        assertTrue("DIRECTOR-like opens the side image (>= +0.5 pt, measured ${"%.2f".format(sideOut - sideIn)})", sideOut >= sideIn + 0.5)
        assertTrue("DIRECTOR-like side share at least x3 the source (${"%.2f".format(sideIn)} -> ${"%.2f".format(sideOut)} %)", sideOut >= 3.0 * sideIn)
        assertTrue("DIRECTOR-like side stays natural (<= +7 pt)", sideOut <= sideIn + 7.0)
        // Core preserved: sub-bass (20-100 Hz), body band and RMS.
        assertTrue("bass delta within ±0.35 dB ($dLow)", abs(dLow) <= 0.35)
        assertTrue("body/voice delta within ±1.5 dB ($dBody)", abs(dBody) <= 1.5)
        assertTrue("RMS delta within ±0.8 dB ($dRms)", abs(dRms) <= 0.8)
        assertTrue("output peak below hard ceiling (${peak(ol, or)})", peak(ol, or) < 0.999f)
        // Applied telemetry matches the directive (requested → applied chain).
        assertTrue("applied orbit ~0.55 (${tel.appliedOrbitMix})", abs(tel.appliedOrbitMix - 0.55f) <= 0.06f)
        assertTrue("applied wide ~0.42 (${tel.appliedWideMix})", abs(tel.appliedWideMix - 0.42f) <= 0.06f)
        assertTrue("applied side boost ~2.8 dB (${tel.appliedSideBoostDb})", abs(tel.appliedSideBoostDb - 2.8f) <= 0.15f)
        // v0.28 power mix: dry gain = sqrt(1 - orbit² - wide²) at the applied weights.
        val expectedDry = sqrt(max(0f, 1f - tel.appliedOrbitMix * tel.appliedOrbitMix - tel.appliedWideMix * tel.appliedWideMix))
        assertTrue("dry gain = sqrt(1 - o² - w²) (${tel.appliedDryGain} vs $expectedDry)", abs(tel.appliedDryGain - expectedDry) <= 0.02f)
        // Applied distance includes the pan-distance coupling (PAN_DIST · max|az|).
        assertTrue("applied distance >= requested 0.30 (${tel.appliedDistance})", tel.appliedDistance >= 0.295f)
        assertTrue("applied distance <= 0.30 + 0.35·0.42 + 0.02 (${tel.appliedDistance})", tel.appliedDistance <= 0.30f + 0.35f * 0.42f + 0.02f)
        assertEquals("ITD telemetry = az · 0.45 ms (µs)", tel.appliedAzimuth * MusicSpatialStageV028.ITD_MAX_MS * 1000f, tel.itdUs, 0.02f)
        assertEquals("no guardian peak excess reduction in nominal operation", 0L, tel.guardianReductions)
        assertTrue("stage active", tel.active && tel.blocks > 0)
    }

    @Test
    fun sideBoostStageWidensOnlyTheBassFreeScene() {
        val (l, r) = centredMix(6.0)
        val a = 2 * sr; val b = l.size - sr / 5
        fun render(sideDb: Float): Pair<FloatArray, FloatArray> {
            val st = MusicSpatialStageV028(sr)
            val d0 = SpatialDirectiveV028(style = AtmosphereStyle.DIRECTOR, active = true, orbitMix = 0.55f, wideMix = 0.42f,
                azimuth = 0f, azimuthHigh = 0f, distance = 0.30f, width = 0.85f, air = 0.50f, reflections = 0.55f, reverbDb = -12f, sideBoostDb = sideDb)
            return runStage(st, l, r, d = { _, _ -> d0 })
        }
        val (l0, r0) = render(0f); val (l5, r5) = render(5f)
        val side0 = sidePct(l0, r0, a, b); val side5 = sidePct(l5, r5, a, b)
        val low0 = bandRms(l0, r0, 20.0, 100.0, a, b); val low5 = bandRms(l5, r5, 20.0, 100.0, a, b)
        val balLow0 = balanceDb(l0, r0, a, b) - balanceDb(band(l0, 20.0, 100.0), band(r0, 20.0, 100.0), a, b)
        val dMid = db(rms(FloatArray(b - a) { (l5[a + it] + r5[a + it]) * 0.5f }, FloatArray(b - a) { (l5[a + it] + r5[a + it]) * 0.5f }, 0, b - a) /
            rms(FloatArray(b - a) { (l0[a + it] + r0[a + it]) * 0.5f }, FloatArray(b - a) { (l0[a + it] + r0[a + it]) * 0.5f }, 0, b - a))
        println("V028_STAGE side boost 0->5 dB: side %.2f->%.2f%% | lowΔ %+.2f dB | midΔ %+.2f dB | lowBal %.2f".format(
            side0, side5, db(low5 / low0), dMid, balLow0))
        // side 0.33 % -> 0.94 %: +0.61 pt and x2.85 in side energy for a +5 dB side boost (source 0.16 % side).
        assertTrue("side boost widens: +0.5 pt minimum and x2 (${"%.2f".format(side0)} -> ${"%.2f".format(side5)} %)", side5 >= side0 + 0.5 && side5 >= 2.0 * side0)
        assertTrue("bass band (20-100 Hz) untouched by the width stage (${"%.2f".format(db(low5 / low0))} dB)", abs(db(low5 / low0)) <= 0.3)
        assertTrue("mid (mono sum) not boosted by the width stage ($dMid dB)", abs(dMid) <= 0.6)
        assertTrue("no low-band imbalance (balLow0 $balLow0)", abs(balLow0) <= 0.3)
    }

    @Test
    fun dreamscapeOrbitSwingsTheSceneButNotTheBass() {
        val (l, r) = centredMix(12.0)
        val stage = MusicSpatialStageV028(sr)
        val azMax = 0.85f
        val fOrbit = 0.085
        val dFunc = { _: Int, t: Double ->
            val az = azMax * sin(2 * PI * fOrbit * t)
            SpatialDirectiveV028(style = AtmosphereStyle.DREAMSCAPE, active = true,
                orbitMix = 0.68f, wideMix = 0.44f, azimuth = az.toFloat(), azimuthHigh = (0.85f * sin(2 * PI * fOrbit * t - 0.4)).toFloat(),
                distance = 0.45f, elevation = 0.10f, width = 0.80f, air = 0.62f, reflections = 0.66f, reverbDb = -10f, sideBoostDb = 4.6f)
        }
        val (ol, or) = runStage(stage, l, r, d = dFunc)
        val w = sr / 10
        val bodyOl = band(ol, 180.0, 1400.0); val bodyOr = band(or, 180.0, 1400.0)
        val balances = ArrayList<Double>(); val whole = ArrayList<Double>()
        var t = 3 * sr
        while (t + w <= 11 * sr) {
            balances.add(balanceDb(bodyOl, bodyOr, t, t + w)); whole.add(balanceDb(ol, or, t, t + w)); t += w
        }
        val swing = balances.max() - balances.min(); val swingWhole = whole.max() - whole.min()
        val lowOutL = band(ol, 20.0, 100.0); val lowOutR = band(or, 20.0, 100.0)
        val lowInL = band(l, 20.0, 100.0); val lowInR = band(r, 20.0, 100.0)
        val a = 2 * sr; val b = l.size - sr / 5
        val dLow = db(rms(lowOutL, lowOutR, a, b) / rms(lowInL, lowInR, a, b))
        var lowBalSwing = 0.0
        run {
            var mx = -1e9; var mn = 1e9; var k = 3 * sr
            while (k + w <= 11 * sr) { val bb = balanceDb(lowOutL, lowOutR, k, k + w); mx = max(mx, bb); mn = min(mn, bb); k += w }
            lowBalSwing = mx - mn
        }
        val dRms = db(rms(ol, or, a, b) / rms(l, r, a, b))
        // ITD telemetry at the crest of the sine (t = 1/(4·0.085) = 2.94 s, settled after 3 s: use 2.94 + 1/0.085 = 14.7 s > run;
        // the telemetry is instantaneous so just check the identity az(t)·0.45 ms on a second short pass).
        val st2 = MusicSpatialStageV028(sr)
        runStage(st2, l, r, d = dFunc)
        val tel = st2.telemetry()
        println("V028_STAGE dreamscape whole swing %.1f dB | body swing %.1f dB | lowΔ %+.3f lowBalSwing %.2f | dRms %+.2f peak %.3f | last az %.2f itd %.0f".format(
            swingWhole, swing, dLow, lowBalSwing, dRms, peak(ol, or), tel.appliedAzimuth, tel.itdUs))
        assertTrue("DREAMSCAPE body band really swings (>= 8 dB p2p, measured ${"%.1f".format(swing)})", swing >= 8.0)
        assertTrue("DREAMSCAPE whole-band swing is audible too (>= 4 dB p2p, ${"%.1f".format(swingWhole)})", swingWhole >= 4.0)
        assertTrue("bass band (20-100 Hz) delta within ±0.35 dB ($dLow)", abs(dLow) <= 0.35)
        assertTrue("bass balance stays still (swing ${"%.2f".format(lowBalSwing)} dB)", lowBalSwing <= 2.0)
        assertTrue("RMS delta within ±0.8 dB ($dRms)", abs(dRms) <= 0.8)
        assertTrue("output peak below hard ceiling (${peak(ol, or)})", peak(ol, or) < 0.999f)
        assertEquals("ITD telemetry = az · 0.45 ms", tel.appliedAzimuth * MusicSpatialStageV028.ITD_MAX_MS * 1000f, tel.itdUs, 0.02f)
        assertEquals("high ITD telemetry = high az · 0.45 ms", tel.appliedAzimuthHigh * MusicSpatialStageV028.ITD_MAX_MS * 1000f, tel.itdHighUs, 0.02f)
    }

    @Test
    fun crossoverKeepsVoiceFundamentalsBalancedAndBassTrimCutsOnly() {
        // 196 Hz + harmonics voice-like tone (fundamental at the LR4 180 Hz crossover, the v0.27 weak point).
        val n = 6 * sr
        val l = FloatArray(n); val r = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / sr
            val s = 0.30 * sin(2 * PI * 196.0 * t) + 0.12 * sin(2 * PI * 392.0 * t) + 0.06 * sin(2 * PI * 588.0 * t) +
                0.10 * sin(2 * PI * 60.0 * t)
            l[i] = s.toFloat(); r[i] = s.toFloat()
        }
        val a = 2 * sr; val b = n - sr / 5
        fun render(d0: SpatialDirectiveV028): Pair<FloatArray, FloatArray> {
            val st = MusicSpatialStageV028(sr)
            return runStage(st, l, r, d = { _, _ -> d0 })
        }
        val base = SpatialDirectiveV028(style = AtmosphereStyle.DIRECTOR, active = true, orbitMix = 0.55f, wideMix = 0.42f,
            distance = 0.30f, width = 0.85f, air = 0.50f, reflections = 0.55f, reverbDb = -12f, sideBoostDb = 2.8f)
        val (ol, or) = render(base)
        val dLow = db(bandRms(ol, or, 20.0, 100.0, a, b) / bandRms(l, r, 20.0, 100.0, a, b))
        val dBody = db(bandRms(ol, or, 180.0, 1400.0, a, b) / bandRms(l, r, 180.0, 1400.0, a, b))
        val dRms = db(rms(ol, or, a, b) / rms(l, r, a, b))
        println("V028_STAGE crossover 196 Hz tone: dLow %+.2f dBody %+.2f dRms %+.2f peak %.3f".format(dLow, dBody, dRms, peak(ol, or)))
        assertTrue("voice fundamental (196 Hz) stays balanced: body ±1.5 dB ($dBody)", abs(dBody) <= 1.5)
        assertTrue("RMS stays within ±0.8 dB ($dRms)", abs(dRms) <= 0.8)
        assertTrue("low band (20-100 Hz) within ±0.6 dB ($dLow)", abs(dLow) <= 0.6)
        assertTrue("output peak below hard ceiling (${peak(ol, or)})", peak(ol, or) < 0.999f)
        // Bass Intelligence: cut applied, positive request clamped, bass independent from a heavy scene.
        val stCut = MusicSpatialStageV028(sr); val (cl, cr) = runStage(stCut, l, r, d = { _, _ -> base.copy(bassTrimDb = -1.2f) })
        // Steep 20-100 Hz read-out: with a single LP2 the 196 Hz fundamental leaks 0.07 amplitude (-23 dB) into
        // the band and dilutes the cut to -0.66 dB; the stage really applies -1.2 dB to the LP2 100 Hz bass band.
        val cut = db(bandRmsSteep(cl, cr, 20.0, 100.0, a, b) / bandRmsSteep(l, r, 20.0, 100.0, a, b))
        val stUp = MusicSpatialStageV028(sr); val (ul, ur) = runStage(stUp, l, r, d = { _, _ -> base.copy(bassTrimDb = 3.0f) })
        val up = db(bandRmsSteep(ul, ur, 20.0, 100.0, a, b) / bandRmsSteep(l, r, 20.0, 100.0, a, b))
        assertEquals("positive bass request clamped to 0 dB", 0f, stUp.telemetry().appliedBassDb, 0.001f)
        val stHeavy = MusicSpatialStageV028(sr)
        val (hl, hr) = runStage(stHeavy, l, r, d = { _, _ -> base.copy(orbitMix = 0.9f, wideMix = 0.5f, azimuth = 0.9f, azimuthHigh = 0.9f, distance = 0.6f, sideBoostDb = 6f, reverbDb = -8f) })
        val heavy = db(bandRmsSteep(hl, hr, 20.0, 100.0, a, b) / bandRmsSteep(l, r, 20.0, 100.0, a, b))
        println("V028_STAGE bass: cut %+.2f dB | boosted request Δ %+.2f dB | heavy scene Δ %+.2f dB".format(cut, up, heavy))
        assertTrue("bass cut -1.2 dB applied on the LP2 100 Hz band ($cut)", cut <= -1.0 && cut >= -1.5)
        assertTrue("a positive bass request never boosts ($up)", abs(up) <= 0.25)
        assertTrue("bass independent from a heavy orbit/wide/side scene ($heavy)", abs(heavy) <= 0.35)
    }

    @Test
    fun guardianSoftFlagsAndHardVetoes() {
        fun tel(
            side: Float = 8f, inSide: Float = 6f, corr: Float = 0.85f, inCorr: Float = 0.88f,
            rmsD: Float = 0f, bassD: Float = 0f, bodyD: Float = 0f, outPeak: Float = 0.8f,
            az: Float = 0f, azH: Float = 0f, drift: Float = 0f,
        ) = StageTelemetryV028(
            active = true, blocks = 1L, guardianReductions = 0L, outPeak = outPeak,
            sidePct = side, inSidePct = inSide, correlation = corr, inCorrelation = inCorr,
            rmsDeltaDb = rmsD, bassBandDeltaDb = bassD, bodyDeltaDb = bodyD,
            appliedAzimuth = az, appliedAzimuthHigh = azH, driftDb = drift,
            snapshotL = FloatArray(0), snapshotR = FloatArray(0),
        )
        run {
            val g = AudioQualityGuardianV028(sr)
            val r = g.evaluate(tel(), 0L)
            assertTrue("nominal ok", r.evaluated && r.ok && !r.veto)
        }
        // Soft width (28 % / +7 points with a known source): adaptive trim, NEVER a neutral veto (even repeated).
        run {
            val g = AudioQualityGuardianV028(sr)
            var veto = false; var last: GuardianReportV028 = g.lastReport
            for (k in 0 until 8) { last = g.evaluate(tel(side = 30f, inSide = 5f), k * 64L); veto = veto || last.veto }
            assertTrue("soft width flagged (${last.reason})", !last.ok && last.reason.contains("largeur"))
            assertFalse("soft width never vetoes", veto)
            assertTrue("soft width flagged on the side component", last.vetoSide)
        }
        // Wide source: the limits move with the source (38 % with a 27 % source is only soft).
        run {
            val g = AudioQualityGuardianV028(sr)
            val r = g.evaluate(tel(side = 38f, inSide = 27f), 0L)
            assertFalse("relative width limit: wide master not vetoed", r.veto)
            assertFalse("wide master above soft margin is flagged", r.ok)
        }
        // Hard width: > max(44 %, source + 13) → veto 450 ms.
        run {
            val g = AudioQualityGuardianV028(sr)
            val r = g.evaluate(tel(side = 46f, inSide = 5f), 0L)
            assertTrue("hard width veto", r.veto && r.vetoSide && !r.vetoScene)
            assertEquals(AudioQualityGuardianV028.VETO_HOLD_MS, r.vetoHoldMs)
            assertTrue("veto active during the hold", g.vetoActive(300L) && !g.vetoActive(500L))
            assertTrue("veto reason names the width (${r.reason})", r.reason.contains("largeur"))
        }
        // Mono compatibility floor: negative correlation under the floor is a hard width veto.
        run {
            val g = AudioQualityGuardianV028(sr)
            val r = g.evaluate(tel(side = 20f, inSide = 8f, corr = -0.02f, inCorr = 0.85f), 0L)
            assertTrue("correlation below 0 vetoed (${r.reason})", r.veto && r.vetoSide)
        }
        // Bass soft flag: 3 ticks in a row → short neutral hold (never a hard veto counter).
        run {
            val g = AudioQualityGuardianV028(sr)
            val r1 = g.evaluate(tel(bassD = 2.0f), 0L)
            val r2 = g.evaluate(tel(bassD = 2.0f), 64L)
            assertFalse("1 soft tick: no neutral", r1.veto || r2.veto)
            assertTrue("bass flag reported", !r1.ok && r1.reason.contains("basses"))
            val r3 = g.evaluate(tel(bassD = 2.0f), 128L)
            assertTrue("3 soft ticks: short neutral hold", r3.veto && r3.vetoBass)
            assertEquals(450L, r3.vetoHoldMs)
            assertFalse("bass hold released after 450 ms", g.vetoActive(128L + 500L))
        }
        // Dynamics / body / drift hard rules.
        run {
            val g = AudioQualityGuardianV028(sr)
            assertFalse("RMS 2.0 dB tolerated (limit 2.2)", g.evaluate(tel(rmsD = 2.0f), 0L).veto)
            assertTrue("RMS 2.4 dB veto", AudioQualityGuardianV028(sr).evaluate(tel(rmsD = 2.4f), 0L).veto)
            assertFalse("body 3.3 dB tolerated (limit 3.5)", AudioQualityGuardianV028(sr).evaluate(tel(bodyD = 3.3f), 0L).veto)
            assertTrue("body/voice 3.7 dB veto", AudioQualityGuardianV028(sr).evaluate(tel(bodyD = 3.7f), 0L).veto)
            val r = g.evaluate(tel(drift = 6.8f), 0L)
            assertTrue("balance drift veto at az~0", r.veto && abs(r.balanceDriftDb - 6.8f) < 0.01f)
        }
        // A deliberate orbit is never treated as a balance drift: drift is ignored when azimuth is far from 0.
        run {
            val g = AudioQualityGuardianV028(sr)
            val r = g.evaluate(tel(az = 0.8f, azH = 0.8f, drift = 9.0f), 0L)
            assertFalse("intentional orbit not vetoed", r.veto)
            assertTrue("intentional orbit: drift reset to 0", r.balanceDriftDb == 0f && r.ok)
        }
        // Inactive stage → no evaluation, no veto.
        run {
            val g = AudioQualityGuardianV028(sr)
            val r = g.evaluate(StageTelemetryV028(active = false), 0L)
            assertTrue("inactive: not evaluated, no veto", !r.evaluated && !r.veto && r.ok)
        }
    }

    @Test
    fun integrationSmartEngineDrivesTheThreeIdentities() {
        val (l, r) = centredMix(14.0)
        val a = 3 * sr; val b = l.size - sr / 5
        class Res(val style: AtmosphereStyle, val sideGain: Double, val maxOrbit: Float, val maxWide: Float,
                  val maxAz: Float, val maxAzH: Float, val minAz: Float, val minAzH: Float, val maxItd: Double, val maxItdHi: Double,
                  val maxElev: Float, val maxBassDelta: Double, val maxSideDb: Float, val activeDir: Boolean, val ticks: Int, val vetoTicks: Int, val telOk: Boolean)
        fun run(style: AtmosphereStyle): Res {
            val smart = SmartEngine(sr, enableSpatialV028 = true)
            smart.updateConfig(smart.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = style))
            val engine = EngineCore(sr)
            engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
            val nBlocks = l.size / block
            val outL = FloatArray(nBlocks * block); val outR = FloatArray(nBlocks * block)
            val iL = FloatArray(block); val iR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
            var nextTick = 1_000_000L
            val tickMs = 64L
            var ticks = 0; var activeDir = false; var vetoTicks = 0; var telOk = false
            var maxOrbit = 0f; var maxWide = 0f; var maxAz = 0f; var maxAzH = 0f; var minAz = 0f; var minAzH = 0f
            var maxItd = 0.0; var maxItdHi = 0.0; var maxElev = 0f; var maxBassDelta = 0.0; var maxSideDb = 0f
            for (bk in 0 until nBlocks) {
                val tNow = bk.toLong() * block * 1_000_000L / sr
                val pos = bk * block
                if (tNow >= nextTick) {
                    ticks++
                    smart.tick(nextTick)
                    val d = smart.spatialDirectiveV028
                    engine.setMusicSpatialV028(d)
                    val tel = engine.musicSpatialTelemetryV028()
                    smart.spatialTelemetryV028 = tel
                    if (d.active && !d.neutral) {
                        activeDir = true
                        maxOrbit = max(maxOrbit, tel.appliedOrbitMix); maxWide = max(maxWide, tel.appliedWideMix)
                        maxAz = max(maxAz, abs(tel.appliedAzimuth)); maxAzH = max(maxAzH, abs(tel.appliedAzimuthHigh))
                        minAz = min(minAz, tel.appliedAzimuth); minAzH = min(minAzH, tel.appliedAzimuthHigh)
                        maxItd = max(maxItd, abs(tel.itdUs.toDouble())); maxItdHi = max(maxItdHi, abs(tel.itdHighUs.toDouble()))
                        maxElev = max(maxElev, abs(tel.appliedElevation))
                        maxBassDelta = max(maxBassDelta, abs(tel.bassBandDeltaDb.toDouble()))
                        maxSideDb = max(maxSideDb, tel.appliedSideBoostDb)
                        if (tel.active && tel.blocks > 0) telOk = telOk || engine.musicSpatialV028Active
                    }
                    if (d.guardianVeto) vetoTicks++
                    nextTick += tickMs * 1000L
                }
                System.arraycopy(l, pos, iL, 0, block); System.arraycopy(r, pos, iR, 0, block)
                smart.analyze(iL, iR, block)
                engine.render(iL, iR, oL, oR, block)
                System.arraycopy(oL, 0, outL, pos, block); System.arraycopy(oR, 0, outR, pos, block)
            }
            smart.musicAi.close()
            val sideGain = sidePct(outL, outR, a, b) - sidePct(l, r, a, b)
            return Res(style, sideGain, maxOrbit, maxWide, maxAz, maxAzH, minAz, minAzH, maxItd, maxItdHi, maxElev, maxBassDelta, maxSideDb, activeDir, ticks,
                vetoTicks, telOk)
        }
        val dir = run(AtmosphereStyle.DIRECTOR)
        val cin = run(AtmosphereStyle.CINEMATIC)
        val dre = run(AtmosphereStyle.DREAMSCAPE)
        for (x in listOf(dir, cin, dre)) {
            println("V028_STAGE integration %-10s side %+.2f pt orbit %.2f wide %.2f sideDb %.1f az %.2f/%.2f (min %+.2f/%+.2f) itd %.0f/%.0f elev %.2f bassΔ %.2f ticks %d veto %d".format(
                x.style.name, x.sideGain, x.maxOrbit, x.maxWide, x.maxSideDb, x.maxAz, x.maxAzH, x.minAz, x.minAzH, x.maxItd, x.maxItdHi, x.maxElev, x.maxBassDelta, x.ticks, x.vetoTicks))
            assertTrue("${x.style}: SMART spatial directive active", x.activeDir && x.telOk)
            assertTrue("${x.style}: bass telemetry delta <= 1.5 dB (${x.maxBassDelta})", x.maxBassDelta <= 1.5)
            assertTrue("${x.style}: guardian veto stays rare (${x.vetoTicks}/${x.ticks} ticks)", x.vetoTicks <= x.ticks / 8)
            assertTrue("${x.style}: side stage really applied (${x.maxSideDb} dB)", x.maxSideDb >= 2.5f)
        }
        // DIRECTOR: natural opening with a slight, real mobility (no longer immobile as in v0.27).
        assertTrue("DIRECTOR orbit applied (${dir.maxOrbit})", dir.maxOrbit >= 0.40f)
        // centredMix(14 s) is 0.16 % side at the source: DIRECTOR opens it by 1.01 pt (bench: +0.25..+6.7 pt).
        assertTrue("DIRECTOR opens the side image (>= +0.8 pt, ${dir.sideGain})", dir.sideGain >= 0.8)
        assertTrue("DIRECTOR moves gently: body az ${dir.maxAz} in [0.04, 0.30]", dir.maxAz >= 0.04f && dir.maxAz <= 0.30f)
        assertTrue("DIRECTOR crosses 0 (min body az ${dir.minAz})", dir.minAz <= -0.03f)
        assertTrue("DIRECTOR ITD ${dir.maxItd} us in [20, 110]", dir.maxItd >= 20.0 && dir.maxItd <= 110.0)
        // CINEMATIC: clearly wider/deeper, pronounced sway led by the high band.
        assertTrue("CINEMATIC body sway >= 0.25 (${cin.maxAz}) and <= 0.86", cin.maxAz >= 0.25f && cin.maxAz <= 0.86f)
        assertTrue("CINEMATIC high-band sway >= 0.45 (${cin.maxAzH}) and <= 0.96", cin.maxAzH >= 0.45f && cin.maxAzH <= 0.96f)
        assertTrue("CINEMATIC sway crosses 0 (min high az ${cin.minAzH})", cin.minAzH <= -0.10f)
        assertTrue("CINEMATIC body ITD >= 100 us (${cin.maxItd})", cin.maxItd >= 100.0)
        assertTrue("CINEMATIC high ITD >= 180 us (${cin.maxItdHi})", cin.maxItdHi >= 180.0)
        assertTrue("CINEMATIC wider than DIRECTOR (${cin.sideGain} vs ${dir.sideGain})", cin.sideGain >= dir.sideGain + 0.4)
        // DREAMSCAPE: free orbit on both sides, protected voice, strong ITD, elevation.
        // centredMix(14 s): DREAMSCAPE body az 0.48 / high az 0.78 (bench means 0.43 / 0.46; max 0.54 / 0.78).
        assertTrue("DREAMSCAPE orbit body az >= 0.40 (${dre.maxAz})", dre.maxAz >= 0.40f)
        assertTrue("DREAMSCAPE orbit high az >= 0.65 (${dre.maxAzH})", dre.maxAzH >= 0.65f)
        assertTrue("DREAMSCAPE body ITD >= 180 us (${dre.maxItd})", dre.maxItd >= 180.0)
        assertTrue("DREAMSCAPE elevation used (${dre.maxElev})", dre.maxElev >= 0.05f)
        assertTrue("DREAMSCAPE wider than DIRECTOR (${dre.sideGain} vs ${dir.sideGain})", dre.sideGain >= dir.sideGain + 0.8)
    }
}
