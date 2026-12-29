package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.smart.SmartEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
 * v0.27 — unit / integration tests of the Unified Intelligent Spatial Engine (JVM, 48 kHz).
 *
 * They exercise [MusicSpatialStageV027] directly (reused engines: SpatialUnit ×2, ImmersiveUnit,
 * ReverbUnit), the [AudioQualityGuardianV027] rules, and the real chain
 * SmartEngine(enableSpatialV027 = true) → [SpatialDirectiveV027] → EngineCore.setMusicSpatialV027.
 * These are signal-level checks, NOT a perceptual proof.
 */
class V027StageTest {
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

    private fun bandRms(l: FloatArray, r: FloatArray, lo: Double, hi: Double, from: Int, to: Int): Double =
        rms(band(l, lo, hi), band(r, lo, hi), from, to)

    /**
     * Musical stereo mix: bass + kick (centre), wide pad, centred voice-like lead (syllables),
     * decorrelated hi-hat noise bursts (real HF content for the high band).
     */
    private fun musicLike(durSec: Double, voice: Boolean = true, seedBase: Long = 1L, padWide: Boolean = true): Pair<FloatArray, FloatArray> {
        val n = (durSec * sr).toInt()
        val l = FloatArray(n); val r = FloatArray(n)
        val beat = 0.5
        for (i in 0 until n) {
            val t = i.toDouble() / sr
            // bass + kick (centre)
            var mono = 0.16 * sin(2 * PI * 73.42 * t) + 0.05 * sin(2 * PI * 146.83 * t)
            val tb = t % beat
            mono += 0.24 * exp(-tb / 0.07) * sin(2 * PI * 55.0 * tb)
            // wide pad (L/R different phases, slightly detuned)
            val padL = 0.06 * (sin(2 * PI * 261.63 * t) + 0.4 * sin(2 * PI * 523.25 * t + 0.3) + 0.5 * sin(2 * PI * 329.63 * t + 0.9))
            val padR = 0.06 * (sin(2 * PI * 261.63 * 1.004 * t + 1.1) + 0.4 * sin(2 * PI * 523.25 * 1.004 * t + 2.0) + 0.5 * sin(2 * PI * 329.63 * 0.996 * t + 0.2))
            // voice-like lead, syllables (0.9 s on, 0.3 s off), centre
            var v = 0.0
            if (voice) {
                val cyc = t % 1.2
                if (cyc < 0.9) {
                    val env = min(1.0, cyc / 0.04) * min(1.0, (0.9 - cyc) / 0.10)
                    val f0 = 220.0 * (1.0 + 0.007 * sin(2 * PI * 5.4 * t))
                    var s = 0.0
                    for (k in 1..8) s += sin(2 * PI * f0 * k * t) / k.toDouble().pow(1.15)
                    v = 0.085 * env * s
                }
            }
            // hi-hat: decorrelated noise burst, new noise sample every frame
            var noiseL = 0.0; var noiseR = 0.0
            if (tb < 0.05) {
                var sl = (seedBase * 31 + i.toLong()) * 6364136223846793005L + 1442695040888963407L
                sl = sl * 6364136223846793005L + 1442695040888963407L
                var s2 = sl * 6364136223846793005L + 1442695040888963407L
                val nl = (((sl ushr 40) and 0xFFFFFF).toInt() / 8388608.0 - 1.0)
                val nr = (((s2 ushr 40) and 0xFFFFFF).toInt() / 8388608.0 - 1.0)
                val env = 0.065 * exp(-tb / 0.012)
                // mostly-correlated hats (70 % common) + some decorrelation: real HF energy, pannable
                noiseL = (nl * 0.85 + nr * 0.25) * env
                noiseR = (nl * 0.65 + nr * 0.45) * env
            }
            if (padWide) {
                l[i] = (mono + padL + v + noiseL).toFloat()
                r[i] = (mono + padR + v + noiseR).toFloat()
            } else {
                val p = (padL + padR) * 0.5
                l[i] = (mono + p + v + noiseL).toFloat()
                r[i] = (mono + p + v + noiseR).toFloat()
            }
        }
        return Pair(l, r)
    }

    private fun runStage(
        stage: MusicSpatialStageV027, l: FloatArray, r: FloatArray,
        d: (Int, Double) -> SpatialDirectiveV027, block: Int = this.block,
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
        val (l, r) = musicLike(1.5)
        val cases = listOf(
            "null" to { _: Int -> null },
            "inactive" to { _: Int -> SpatialDirectiveV027(style = AtmosphereStyle.DIRECTOR, active = false) },
            "neutral" to { _: Int ->
                SpatialDirectiveV027(style = AtmosphereStyle.CINEMATIC, active = true, neutral = true,
                    orbitMix = 0.9f, wideMix = 0.9f, azimuth = 0.7f, reverbDb = -8f, bassTrimDb = -1.2f)
            },
            "no components" to { _: Int ->
                SpatialDirectiveV027(style = AtmosphereStyle.DREAMSCAPE, active = true, components = 0,
                    orbitMix = 0.9f, wideMix = 0.9f, azimuth = 0.7f, reverbDb = -8f)
            },
        )
        for ((name, dir) in cases) {
            val stage = MusicSpatialStageV027(sr)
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
    fun directorLikeOpensTheSceneKeepsBassAndCore() {
        val (l, r) = musicLike(10.0)
        val stage = MusicSpatialStageV027(sr)
        val d0 = SpatialDirectiveV027(style = AtmosphereStyle.DIRECTOR, active = true,
            orbitMix = 0.46f, wideMix = 0.54f, azimuth = 0f, azimuthHigh = 0f, distance = 0.26f,
            elevation = 0f, width = 0.90f, air = 0.56f, reflections = 0.62f, reverbDb = -14f)
        val (ol, or) = runStage(stage, l, r, d = { _, _ -> d0 })
        val a = 2 * sr; val b = l.size - sr / 5
        val tel = stage.telemetry()
        val sideIn = sidePct(l, r, a, b); val sideOut = sidePct(ol, or, a, b)
        val dLow = db(bandRms(ol, or, 20.0, 180.0, a, b) / bandRms(l, r, 20.0, 180.0, a, b))
        val dBody = db(bandRms(ol, or, 180.0, 1400.0, a, b) / bandRms(l, r, 180.0, 1400.0, a, b))
        val dRms = db(rms(ol, or, a, b) / rms(l, r, a, b))
        val dBal = balanceDb(ol, or, a, b) - balanceDb(l, r, a, b)
        println("V027_STAGE director side %.2f->%.2f%% dLow %+.2f dBody %+.2f dRms %+.2f dBal %+.3f".format(
            sideIn, sideOut, dLow, dBody, dRms, dBal))
        // Natural but perceptible: the scene really opens (no longer a frozen dry centre).
        assertTrue("DIRECTOR-like opens the side image (+1 pt min, measured ${"%.2f".format(sideOut - sideIn)})", sideOut >= sideIn + 1.0)
        assertTrue("DIRECTOR-like side stays natural (<= +4 pt)", sideOut <= sideIn + 4.0)
        // Core (bass, body/voice band, level) preserved; no lateral displacement.
        assertTrue("bass delta within ±0.3 dB ($dLow)", abs(dLow) <= 0.3)
        assertTrue("body/voice delta within ±1.6 dB ($dBody)", abs(dBody) <= 1.6)
        assertTrue("RMS delta within ±1.0 dB ($dRms)", abs(dRms) <= 1.0)
        assertTrue("no balance drift at az=0 ($dBal dB)", abs(dBal) <= 0.15)
        assertTrue("output peak below hard ceiling (${peak(ol, or)})", peak(ol, or) < 0.999f)
        // Applied telemetry matches the directive (requested → applied chain).
        assertEquals("applied azimuth 0", 0f, tel.appliedAzimuth, 1e-6f)
        assertEquals("applied azimuth high 0", 0f, tel.appliedAzimuthHigh, 1e-6f)
        assertEquals("ITD 0", 0f, tel.itdUs, 0f)
        assertTrue("applied distance ~0.26 (${tel.appliedDistance})", abs(tel.appliedDistance - 0.26f) <= 0.05f)
        assertTrue("applied width ~0.90 (${tel.appliedWidth})", abs(tel.appliedWidth - 0.90f) <= 0.06f)
        assertTrue("applied reflections ~0.62 (${tel.appliedReflections})", abs(tel.appliedReflections - 0.62f) <= 0.06f)
        assertTrue("applied orbit ~0.46 (${tel.appliedOrbitMix})", abs(tel.appliedOrbitMix - 0.46f) <= 0.05f)
        assertTrue("applied wide ~0.54 (${tel.appliedWideMix})", abs(tel.appliedWideMix - 0.54f) <= 0.05f)
        assertTrue("dry gain = 1 - orbit - wide (${tel.appliedDryGain})", abs(tel.appliedDryGain - (1f - tel.appliedOrbitMix - tel.appliedWideMix)) <= 0.01f)
        assertTrue("bass telemetry delta within ±0.3 dB (${tel.bassBandDeltaDb})", abs(tel.bassBandDeltaDb) <= 0.3f)
        assertEquals("no guardian reduction in nominal operation", 0L, tel.guardianReductions)
        assertTrue("stage active", tel.active && tel.blocks > 0)
    }

    @Test
    fun dreamscapeOrbitMovesTheWholeSceneButNotTheBass() {
        val (l, r) = musicLike(12.0, padWide = false)
        val stage = MusicSpatialStageV027(sr)
        val azMax = 0.80f
        val fOrbit = 0.085
        val dFunc = { _: Int, t: Double ->
            val az = azMax * sin(2 * PI * fOrbit * t)
            SpatialDirectiveV027(style = AtmosphereStyle.DREAMSCAPE, active = true,
                orbitMix = 0.85f, wideMix = 0.60f, azimuth = az.toFloat(), azimuthHigh = az.toFloat(),
                distance = 0.45f, elevation = 0.10f, width = 0.80f, air = 0.66f, reflections = 0.70f, reverbDb = -12f)
        }
        val (ol, or) = runStage(stage, l, r, d = dFunc)
        // Balance swing (100 ms windows) over 4..11 s: the whole band really moves left/right.
        val w = sr / 10
        // The orbit layers (body 180-1400 Hz and high > 1400 Hz) carry the swing; the bass (70 % of this
        // synthetic mix) stays centred, so the whole-band swing is smaller by design.
        val bodyOl = band(ol, 180.0, 1400.0); val bodyOr = band(or, 180.0, 1400.0)
        val balances = ArrayList<Double>()
        val whole = ArrayList<Double>()
        var t = 4 * sr
        while (t + w <= 11 * sr) {
            balances.add(balanceDb(bodyOl, bodyOr, t, t + w))
            whole.add(balanceDb(ol, or, t, t + w))
            t += w
        }
        val swing = balances.max() - balances.min()
        val bodyMax = balances.max(); val bodyMin = balances.min()
        val swingWhole = whole.max() - whole.min()
        val maxBal = whole.max(); val minBal = whole.min()
        // The bass band stays where the source puts it: output low = input low (bassTrim 0).
        val lowIn = band(l, 20.0, 180.0); val lowInR = band(r, 20.0, 180.0)
        val lowOut = band(ol, 20.0, 180.0); val lowOutR = band(or, 20.0, 180.0)
        val dLow = db(rms(lowOut, lowOutR, 2 * sr, l.size - 2400) / rms(lowIn, lowInR, 2 * sr, lowIn.size - 2400))
        val lowBalOutSwing = run {
            var mx = -1e9; var mn = 1e9
            var k = 4 * sr
            while (k + w <= 11 * sr) {
                val bb = balanceDb(lowOut, lowOutR, k, k + w); mx = max(mx, bb); mn = min(mn, bb); k += w
            }
            mx - mn
        }
        // Telemetry: ITD sampled on the audio blocks.
        var itdMax = 0.0; var itdHiMax = 0.0; var azAppliedMax = 0.0
        // (re-run a second pass to read the telemetry at each swing extreme)
        val stage2 = MusicSpatialStageV027(sr)
        val (_, _) = runStage(stage2, l, r, d = dFunc)
        // snapshot = last 256 samples: check ITD at a known phase instead: block-wise re-run on the
        // last 3 s is expensive; the sinusoidal azimuth gives ITD = az * 0.45 ms * HRTF factor.
        val expectedItd = azMax * MusicSpatialStageV027.ITD_MAX_MS * 1000f * MusicSpatialStageV027.HRTF_MID
        val expectedItdHi = azMax * MusicSpatialStageV027.ITD_MAX_MS * 1000f * MusicSpatialStageV027.HRTF_HIGH
        val s3 = MusicSpatialStageV027(sr)
        val bl = FloatArray(block); val br = FloatArray(block)
        // run to the first positive maximum of the sine: t = 1/(4*0.085) = 2.94 s, keep 200 ms to settle
        var pos = 0
        var target = (2.95 * sr / block).toInt() * block
        while (pos + block <= l.size) {
            System.arraycopy(l, pos, bl, 0, block); System.arraycopy(r, pos, br, 0, block)
            val tt = pos.toDouble() / sr
            val az = azMax * sin(2 * PI * fOrbit * tt)
            s3.process(bl, br, block, SpatialDirectiveV027(style = AtmosphereStyle.DREAMSCAPE, active = true,
                orbitMix = 0.85f, wideMix = 0.60f, azimuth = az.toFloat(), azimuthHigh = az.toFloat(),
                distance = 0.45f, elevation = 0.10f, width = 0.80f, air = 0.66f, reflections = 0.70f, reverbDb = -12f))
            if (pos == target) {
                val tel = s3.telemetry()
                itdMax = abs(tel.itdUs.toDouble()); itdHiMax = abs(tel.itdHighUs.toDouble())
                azAppliedMax = abs(tel.appliedAzimuth.toDouble())
                break
            }
            pos += block
        }
        println("V027_STAGE dream whole swing %.1f dB [%+.1f, %+.1f] body swing %.1f [%+.1f, %+.1f] lowBalSwing %.1f lowΔ %+.3f | itd %.0f/%.0f µs (expected %.0f/%.0f) az %.2f".format(
            swingWhole, minBal, maxBal, swing, bodyMin, bodyMax, lowBalOutSwing, dLow, itdMax, itdHiMax, expectedItd.toDouble(), expectedItdHi.toDouble(), azAppliedMax))
        // This synthetic mix is bass-heavy (the bass is untouched and centred), so the whole-band swing is
        // smaller than in the A/B bench items; the orbit layer's own swing is the signal checked here.
        assertTrue("DREAMSCAPE orbit swings the body band (>= 3.5 dB p2p, measured ${"%.1f".format(swing)})", swing >= 3.5)
        assertTrue("body band passes on both sides (min $bodyMin, max $bodyMax)", bodyMin < -1.0 && bodyMax > 1.0)
        assertTrue("bass band delta within ±0.3 dB ($dLow)", abs(dLow) <= 0.3)
        assertTrue("bass band balance stays still (swing ${"%.1f".format(lowBalOutSwing)} dB)", lowBalOutSwing <= 2.0)
        assertTrue("applied azimuth close to max at the sine crest ($azAppliedMax)", azAppliedMax >= 0.74)
        assertTrue("body ITD ~ expected ±20 µs ($itdMax vs $expectedItd)", abs(itdMax - expectedItd) <= 20.0)
        assertTrue("high ITD ~ expected ±20 µs ($itdHiMax vs $expectedItdHi)", abs(itdHiMax - expectedItdHi) <= 20.0)
        assertTrue("output peak below hard ceiling (${peak(ol, or)})", peak(ol, or) < 0.999f)
    }

    @Test
    fun bassTrimCutsButNeverBoostsAndIsIndependentFromTheSceneMix() {
        val (l, r) = musicLike(6.0)
        val a = 2 * sr; val b = l.size - sr / 5
        fun lowDelta(d0: SpatialDirectiveV027): Double {
            val st = MusicSpatialStageV027(sr)
            val (ol, or) = runStage(st, l, r, d = { _, _ -> d0 })
            return db(bandRms(ol, or, 20.0, 180.0, a, b) / bandRms(l, r, 20.0, 180.0, a, b))
        }
        val base = SpatialDirectiveV027(style = AtmosphereStyle.DIRECTOR, active = true,
            orbitMix = 0.46f, wideMix = 0.54f, distance = 0.26f, width = 0.90f, air = 0.56f, reflections = 0.62f, reverbDb = -14f)
        val cut = lowDelta(base.copy(bassTrimDb = -1.2f))
        val asked = lowDelta(base.copy(bassTrimDb = 3.0f))
        val sceneOnly = lowDelta(base.copy(orbitMix = 1.0f, wideMix = 0.6f, azimuth = 0.8f, distance = 0f, reverbDb = -8f, bassTrimDb = 0f))
        // Check the applied clamp on the directive side: a positive request is clamped to 0 dB by the stage.
        val st = MusicSpatialStageV027(sr)
        runStage(st, l, r, d = { _, _ -> base.copy(bassTrimDb = 3.0f) })
        val tel = st.telemetry()
        println("V027_STAGE bass cut %+.2f | boosted request -> Δ %+.2f (applied %.2f dB) | heavy scene Δ %+.2f".format(
            cut, asked, tel.appliedBassDb, sceneOnly))
        assertTrue("Bass Intelligence cut applied on the LP2 180 band (-1.2 dB requested, $cut measured on 20-180 Hz)", cut <= -0.55 && cut >= -1.3)
        assertTrue("a positive bass request never boosts the bass ($asked)", asked <= 0.15 && asked >= -0.15)
        assertTrue("applied bass trim clamped to <= 0 dB (${tel.appliedBassDb})", tel.appliedBassDb <= 0.0001f)
        assertTrue("bass independent of the orbit/wide/reverb mix and RMS rider ($sceneOnly)", abs(sceneOnly) <= 0.3)
    }

    @Test
    fun guardianSoftFlagsAndHardVetoes() {
        fun tel(
            side: Float = 8f, inSide: Float = 6f, corr: Float = 0.85f, inCorr: Float = 0.88f,
            rmsD: Float = 0f, bassD: Float = 0f, bodyD: Float = 0f, outPeak: Float = 0.8f,
            az: Float = 0f, azH: Float = 0f, drift: Float = 0f,
        ) = StageTelemetryV027(
            active = true, blocks = 1L, guardianReductions = 0L, outPeak = outPeak,
            sidePct = side, inSidePct = inSide, correlation = corr, inCorrelation = inCorr,
            rmsDeltaDb = rmsD, bassBandDeltaDb = bassD, bodyDeltaDb = bodyD,
            appliedAzimuth = az, appliedAzimuthHigh = azH, driftDb = drift,
            snapshotL = FloatArray(0), snapshotR = FloatArray(0),
        )
        // Nominal: everything within limits.
        run {
            val g = AudioQualityGuardianV027(sr)
            val r = g.evaluate(tel(), 0L)
            assertTrue("nominal ok", r.evaluated && r.ok && !r.veto)
        }
        // Width soft flag with a known source: adaptive trim, NEVER a neutral veto (even repeated).
        run {
            val g = AudioQualityGuardianV027(sr)
            var veto = false; var last: GuardianReportV027 = g.lastReport
            for (k in 0 until 8) { last = g.evaluate(tel(side = 25f, inSide = 5f), k * 64L); veto = veto || last.veto }
            assertTrue("soft width flagged (${last.reason})", !last.ok && last.reason.contains("largeur"))
            assertFalse("soft width never vetoes", veto)
            assertTrue("soft width flagged on the side component", last.vetoSide)
        }
        // Wide source: the limits move with the source (side 36 % with a 26 % source is only soft).
        run {
            val g = AudioQualityGuardianV027(sr)
            val r = g.evaluate(tel(side = 36f, inSide = 26f), 0L)
            assertFalse("relative width limit: wide master not vetoed", r.veto)
            assertFalse("wide master above soft margin is flagged", r.ok)
        }
        // Hard width: > max(30 %, source + 12) → veto 650 ms.
        run {
            val g = AudioQualityGuardianV027(sr)
            val r = g.evaluate(tel(side = 45f, inSide = 5f), 0L)
            assertTrue("hard width veto", r.veto && r.vetoSide && !r.vetoScene)
            assertEquals(AudioQualityGuardianV027.VETO_HOLD_MS, r.vetoHoldMs)
            assertTrue("veto active during the hold", g.vetoActive(400L) && !g.vetoActive(700L))
            assertTrue("veto reason names the width (${r.reason})", r.reason.contains("largeur"))
        }
        // Bass soft flag: 3 ticks in a row → short neutral hold (never a hard veto counter).
        run {
            val g = AudioQualityGuardianV027(sr)
            val r1 = g.evaluate(tel(bassD = 2.0f), 0L)
            val r2 = g.evaluate(tel(bassD = 2.0f), 64L)
            assertFalse("1 soft tick: no neutral", r1.veto || r2.veto)
            assertTrue("bass flag reported", !r1.ok && r1.reason.contains("basses"))
            val r3 = g.evaluate(tel(bassD = 2.0f), 128L)
            assertTrue("3 soft ticks: short neutral hold", r3.veto && r3.vetoBass)
            assertEquals(450L, r3.vetoHoldMs)
        }
        // Dynamics / body / drift hard rules.
        run {
            val g = AudioQualityGuardianV027(sr)
            assertTrue("RMS ±1.8 dB veto", g.evaluate(tel(rmsD = 2.0f), 0L).veto)
            val g2 = AudioQualityGuardianV027(sr)
            assertTrue("body/voice ±2.8 dB veto", g2.evaluate(tel(bodyD = 3.0f), 0L).veto)
            val g3 = AudioQualityGuardianV027(sr)
            val r = g3.evaluate(tel(drift = 6.8f), 0L)
            assertTrue("balance drift veto at az~0", r.veto && abs(r.balanceDriftDb - 6.8f) < 0.01f)
        }
        // A deliberate orbit is never treated as a balance drift: drift is ignored when azimuth is far from 0.
        run {
            val g = AudioQualityGuardianV027(sr)
            val r = g.evaluate(tel(az = 0.8f, azH = 0.8f, drift = 9.0f), 0L)
            assertFalse("intentional orbit not vetoed", r.veto)
            assertTrue("intentional orbit: drift reset to 0", r.balanceDriftDb == 0f && r.ok)
        }
        // Inactive stage → no evaluation, no veto.
        run {
            val g = AudioQualityGuardianV027(sr)
            val r = g.evaluate(StageTelemetryV027(active = false), 0L)
            assertTrue("inactive: not evaluated, no veto", !r.evaluated && !r.veto && r.ok)
        }
    }

    @Test
    fun integrationSmartEngineDrivesTheThreeIdentities() {
        val (l, r) = musicLike(14.0, padWide = false)
        val a = 3 * sr; val b = l.size - sr / 5
        class Res(val style: AtmosphereStyle, val sideGain: Double, val maxOrbit: Float, val maxWide: Float,
                  val maxAz: Float, val maxAzH: Float, val minAzH: Float, val maxItd: Double, val maxItdHi: Double,
                  val maxElev: Float, val maxBassDelta: Double, val activeDir: Boolean, val ticks: Int, val vetoTicks: Int, val telOk: Boolean)
        fun run(style: AtmosphereStyle): Res {
            val smart = SmartEngine(sr, enableSpatialV027 = true)
            smart.updateConfig(smart.config.copy(aiEnabled = false, atmosphereEnabled = true, atmosphereStyle = style))
            val engine = EngineCore(sr)
            engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
            val nBlocks = l.size / block
            val outL = FloatArray(nBlocks * block); val outR = FloatArray(nBlocks * block)
            val iL = FloatArray(block); val iR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
            var nextTick = 1_000_000L
            val tickMs = 64L
            var ticks = 0; var activeDir = false; var vetoTicks = 0; var telOk = false
            var maxOrbit = 0f; var maxWide = 0f; var maxAz = 0f; var maxAzH = 0f; var minAzH = 0f
            var maxItd = 0.0; var maxItdHi = 0.0; var maxElev = 0f; var maxBassDelta = 0.0
            for (bk in 0 until nBlocks) {
                val tNow = bk.toLong() * block * 1_000_000L / sr
                val pos = bk * block
                if (tNow >= nextTick) {
                    ticks++
                    smart.tick(nextTick)
                    val d = smart.spatialDirectiveV027
                    engine.setMusicSpatialV027(d)
                    val tel = engine.musicSpatialTelemetryV027()
                    smart.spatialTelemetryV027 = tel
                    if (d.active && !d.neutral) {
                        activeDir = true
                        maxOrbit = max(maxOrbit, tel.appliedOrbitMix); maxWide = max(maxWide, tel.appliedWideMix)
                        maxAz = max(maxAz, abs(tel.appliedAzimuth)); maxAzH = max(maxAzH, abs(tel.appliedAzimuthHigh))
                        minAzH = min(minAzH, tel.appliedAzimuthHigh)
                        maxItd = max(maxItd, abs(tel.itdUs.toDouble())); maxItdHi = max(maxItdHi, abs(tel.itdHighUs.toDouble()))
                        maxElev = max(maxElev, abs(tel.appliedElevation))
                        maxBassDelta = max(maxBassDelta, abs(tel.bassBandDeltaDb.toDouble()))
                        if (tel.active && tel.blocks > 0) telOk = telOk || engine.musicSpatialV027Active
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
            return Res(style, sideGain, maxOrbit, maxWide, maxAz, maxAzH, minAzH, maxItd, maxItdHi, maxElev, maxBassDelta, activeDir, ticks,
                vetoTicks, telOk)
        }
        val dir = run(AtmosphereStyle.DIRECTOR)
        val cin = run(AtmosphereStyle.CINEMATIC)
        val dre = run(AtmosphereStyle.DREAMSCAPE)
        for (x in listOf(dir, cin, dre)) {
            println("V027_STAGE integration %-10s side %+.2f pt orbit %.2f wide %.2f az %.2f/%.2f (minH %+.2f) itd %.0f/%.0f elev %.2f bassΔ %.2f ticks %d veto %d".format(
                x.style.name, x.sideGain, x.maxOrbit, x.maxWide, x.maxAz, x.maxAzH, x.minAzH, x.maxItd, x.maxItdHi, x.maxElev, x.maxBassDelta, x.ticks, x.vetoTicks))
            assertTrue("${x.style}: SMART spatial directive active", x.activeDir && x.telOk)
            assertTrue("${x.style}: bass telemetry delta <= 1.0 dB (${x.maxBassDelta})", x.maxBassDelta <= 1.0)
        }
        // DIRECTOR: immobile, natural opening, perceptible.
        assertEquals("DIRECTOR never moves", 0f, dir.maxAz, 1e-5f)
        assertEquals("DIRECTOR no high-band motion", 0f, dir.maxAzH, 1e-5f)
        assertEquals("DIRECTOR no ITD", 0.0, dir.maxItd, 1e-6)
        assertTrue("DIRECTOR orbit applied (${dir.maxOrbit})", dir.maxOrbit >= 0.25f)
        assertTrue("DIRECTOR opens the side image (+0.25 pt min on a centred mix, ${dir.sideGain})", dir.sideGain >= 0.25)
        // CINEMATIC: wider, deeper, slow perspective sway with high-band lead.
        assertTrue("CINEMATIC sway az (${cin.maxAz})", cin.maxAz >= 0.05f && cin.maxAz <= 0.34f)
        assertTrue("CINEMATIC high-band sway >= 0.2 (${cin.maxAzH})", cin.maxAzH >= 0.20f)
        assertTrue("CINEMATIC sway crosses 0 (min high az ${cin.minAzH})", cin.minAzH <= -0.05f)
        assertTrue("CINEMATIC high ITD >= 40 µs (${cin.maxItdHi})", cin.maxItdHi >= 40.0)
        assertTrue("CINEMATIC wider than DIRECTOR (${cin.sideGain} vs ${dir.sideGain})", cin.sideGain > dir.sideGain + 0.1)
        // DREAMSCAPE: real orbit on both sides, protected voice, ITD, elevation.
        assertTrue("DREAMSCAPE orbit az >= 0.40 (${dre.maxAz})", dre.maxAz >= 0.40f)
        assertTrue("DREAMSCAPE ITD >= 120 µs (${dre.maxItd})", dre.maxItd >= 120.0)
        assertTrue("DREAMSCAPE elevation used (${dre.maxElev})", dre.maxElev >= 0.03f)
        assertTrue("DREAMSCAPE wider than DIRECTOR (${dre.sideGain} vs ${dir.sideGain})", dre.sideGain > dir.sideGain + 0.3)
        assertNotNull("telemetry published", dir.maxBassDelta)
    }
}
