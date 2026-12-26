package com.sonicsphere.core.engine

import com.sonicsphere.core.dsp.Fft
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.7.1 DSP validation at the real engine rate (48 kHz, 256-frame blocks).
 *
 * Every measurement runs on the actual [EngineCore] output: sine, stereo
 * signal, white noise, impulse, low/high amplitude, bass-heavy signal and
 * transients. Checks cover peak, RMS, output level, numerical distortion (THD
 * when measurable), frequency response, stability, NaN/Inf and real-time cost.
 *
 * The numbers printed by this suite are the measured figures quoted in
 * docs/DSP_VALIDATION_V071.md. They are JVM measurements (desktop JIT), not
 * Pixel 6a measurements.
 */
class DspValidationTest {

    companion object {
        const val SR = 48000
        const val BLOCK = 256
        const val BLOCK_MS = BLOCK * 1000f / SR // 5.333 ms
        val SPATIAL_MODES = listOf(
            ModeId.SPATIAL_3D, ModeId.MOTION_4D, ModeId.ORBIT_8D,
            ModeId.MULTILAYER_16D, ModeId.IMMERSIVE_360,
        )
    }

    // ------------------------------------------------------------------ helpers

    private fun spatialParams(id: ModeId): EngineParams = EngineParams(
        layers = Modes.spec(id).layers,
        bypass = false,
        limiterCeiling = 0.97f,
        limiterReleaseMs = 140f,
        sourceLabel = id.name,
    )

    private fun render(params: EngineParams, l: FloatArray, r: FloatArray, engine: EngineCore = EngineCore(SR)): Pair<FloatArray, FloatArray> {
        engine.setParams(params)
        val n = l.size
        val outL = FloatArray(n)
        val outR = FloatArray(n)
        val inL = FloatArray(BLOCK); val inR = FloatArray(BLOCK)
        val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
        var pos = 0
        while (pos < n) {
            val bn = minOf(BLOCK, n - pos)
            System.arraycopy(l, pos, inL, 0, bn)
            System.arraycopy(r, pos, inR, 0, bn)
            engine.render(inL, inR, oL, oR, bn)
            System.arraycopy(oL, 0, outL, pos, bn)
            System.arraycopy(oR, 0, outR, pos, bn)
            pos += bn
        }
        return Pair(outL, outR)
    }

    private fun sine(freq: Float, amp: Float, n: Int, phase: Double = 0.0): FloatArray =
        FloatArray(n) { i -> (amp * sin(2.0 * PI * freq * i / SR + phase)).toFloat() }

    private fun monoSignal(kind: String, amp: Float, n: Int): Pair<FloatArray, FloatArray> {
        val rnd = Random(2026071)
        return when (kind) {
            "sine" -> {
                val s = sine(440f, amp, n); Pair(s, s.copyOf())
            }
            "stereo" -> Pair(
                FloatArray(n) { i ->
                    val t = i.toDouble() / SR
                    (amp * (0.62 * sin(2 * PI * 330 * t) + 0.25 * sin(2 * PI * 110 * t) + 0.13 * sin(2 * PI * 1400 * t + 0.4))).toFloat()
                },
                FloatArray(n) { i ->
                    val t = i.toDouble() / SR
                    (amp * (0.58 * sin(2 * PI * 550 * t + 0.6) + 0.25 * sin(2 * PI * 110 * t) + 0.17 * sin(2 * PI * 2100 * t))).toFloat()
                },
            )
            "noise" -> {
                val l = FloatArray(n) { (amp * (rnd.nextDouble() * 2 - 1)).toFloat() }
                val r = FloatArray(n) { (amp * (rnd.nextDouble() * 2 - 1)).toFloat() }
                Pair(l, r)
            }
            "impulse" -> {
                val l = FloatArray(n); val r = FloatArray(n)
                l[0] = amp; r[0] = amp
                Pair(l, r)
            }
            "bass" -> {
                val l = FloatArray(n) { i ->
                    val t = i.toDouble() / SR
                    (amp * (0.55 * sin(2 * PI * 45 * t) + 0.3 * sin(2 * PI * 80 * t) + 0.15 * sin(2 * PI * 120 * t))).toFloat()
                }
                Pair(l, l.copyOf())
            }
            "transients" -> {
                val l = FloatArray(n); val r = FloatArray(n)
                var start = SR / 10
                while (start + SR / 20 < n) {
                    for (i in 0 until SR / 20) {
                        val t = i.toDouble() / SR
                        val env = (1.0 - i.toDouble() / (SR / 20)) * amp
                        val v = (env * sin(2 * PI * 1200 * t)).toFloat()
                        l[start + i] = v; r[start + i] = v
                    }
                    start += SR / 4
                }
                Pair(l, r)
            }
            else -> error("unknown signal $kind")
        }
    }

    private fun peak(l: FloatArray, r: FloatArray): Float {
        var p = 0f
        for (i in l.indices) {
            p = max(p, abs(l[i])); p = max(p, abs(r[i]))
        }
        return p
    }

    private fun rms(l: FloatArray, r: FloatArray, from: Int = 0, to: Int = l.size): Double {
        var acc = 0.0
        for (i in from until to) acc += l[i].toDouble() * l[i] + r[i].toDouble() * r[i]
        return sqrt(acc / (2.0 * max(1, to - from)))
    }

    private fun finite(l: FloatArray, r: FloatArray): Boolean = l.all { it.isFinite() } && r.all { it.isFinite() }

    /** RMS of the mono fold-down (L+R)/2 after a 4th-order 150 Hz low-pass, from 0.5 s to the end. */
    private fun lowBandMonoRms(l: FloatArray, r: FloatArray): Double {
        val f1 = com.sonicsphere.core.dsp.Biquad(); val f2 = com.sonicsphere.core.dsp.Biquad()
        val g1 = com.sonicsphere.core.dsp.Biquad(); val g2 = com.sonicsphere.core.dsp.Biquad()
        for (f in listOf(f1, f2, g1, g2)) f.set(com.sonicsphere.core.dsp.FilterType.LOWPASS, SR, 150f, 0.7071f, 0f)
        var acc = 0.0
        for (i in 0 until l.size) {
            val ml = f2.process(f1.process(l[i]))
            val mr = g2.process(g1.process(r[i]))
            if (i >= SR / 2) {
                val m = 0.5 * (ml + mr).toDouble()
                acc += m * m
            }
        }
        return sqrt(acc / (l.size - SR / 2))
    }

    /** RMS gain in dB of a mono input rendered through [params] (measured on both output channels). */
    private fun gainDb(params: EngineParams, freq: Float, amp: Float = 0.05f): Float {
        val n = SR
        val s = sine(freq, amp, n)
        val e = EngineCore(SR)
        e.setParams(params)
        val inL = FloatArray(BLOCK); val inR = FloatArray(BLOCK); val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
        var phase = 0.0
        var inE = 0.0; var outE = 0.0
        val warm = 40; val measure = 120
        for (b in 0 until warm + measure) {
            for (i in 0 until BLOCK) {
                val v = (amp * sin(phase)).toFloat(); phase += 2.0 * PI * freq / SR
                inL[i] = v; inR[i] = v
            }
            e.render(inL, inR, oL, oR, BLOCK)
            if (b >= warm) for (i in 0 until BLOCK) {
                assertTrue("non-finite output at $freq Hz", oL[i].isFinite() && oR[i].isFinite())
                inE += inL[i].toDouble() * inL[i]
                outE += oL[i].toDouble() * oL[i] + oR[i].toDouble() * oR[i]
            }
        }
        return (10.0 * log10(max((outE / 2.0) / max(inE, 1e-30), 1e-30))).toFloat()
    }

    /** Total harmonic distortion of a 93.75 Hz sine (bin-aligned in an 8192-point FFT), in percent. */
    private fun thdPercent(params: EngineParams): Double {
        val fftSize = 8192
        val n = SR + fftSize // warm-up + analysis window
        val s = sine(93.75f, 0.2f, n)
        val (l, r) = render(params, s, s)
        val fft = Fft(fftSize)
        val window = Fft.hann(fftSize)
        val input = FloatArray(fftSize) { l[SR + it] }
        val re = FloatArray(fftSize); val im = FloatArray(fftSize); val p = FloatArray(fftSize / 2 + 1)
        fft.powerSpectrum(input, window, re, im, p)
        fun bandSum(center: Int): Double {
            var acc = 0.0
            for (k in max(1, center - 1)..minOf(fftSize / 2, center + 1)) acc += p[k]
            return acc
        }
        val fundamental = bandSum(16) // 16 * 48000 / 8192 = 93.75 Hz
        var harm = 0.0
        for (h in 2..15) {
            val bin = 16 * h
            if (bin + 1 > fftSize / 2) break
            harm += bandSum(bin)
        }
        assertTrue("fundamental missing", fundamental > 1e-6)
        return sqrt(harm / fundamental) * 100.0
    }

    // ------------------------------------------------------------------ tests

    @Test
    fun bypassIsBitExactAt48kForEverySignalType() {
        val n = SR // 1 s
        for (kind in listOf("sine", "stereo", "noise", "impulse", "bass", "transients")) {
            val (inL, inR) = monoSignal(kind, if (kind == "bass") 0.45f else 0.5f, n)
            val e = EngineCore(SR)
            val params = EngineParams(bypass = true, masterGainDb = 12f, masterIntensity = 1.5f)
            e.setParams(params)
            val outL = FloatArray(n); val outR = FloatArray(n)
            val iL = FloatArray(BLOCK); val iR = FloatArray(BLOCK); val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
            var pos = 0
            while (pos < n) {
                val bn = minOf(BLOCK, n - pos)
                System.arraycopy(inL, pos, iL, 0, bn); System.arraycopy(inR, pos, iR, 0, bn)
                e.render(iL, iR, oL, oR, bn)
                System.arraycopy(oL, 0, outL, pos, bn); System.arraycopy(oR, 0, outR, pos, bn)
                pos += bn
            }
            assertTrue("$kind bypass output must be finite", finite(outL, outR))
            // Count the blocks where the bypass copy is not yet bit-exact (short initial fade-in).
            val blocks = n / BLOCK
            var nonExactBlocks = 0
            var lastNonExactBlock = -1
            var maxErr = 0f
            for (b in 0 until blocks) {
                var blockErr = 0f
                for (i in b * BLOCK until (b + 1) * BLOCK) {
                    blockErr = max(blockErr, max(abs(outL[i] - inL[i]), abs(outR[i] - inR[i])))
                }
                if (blockErr > 0f) {
                    nonExactBlocks++
                    lastNonExactBlock = b
                    maxErr = max(maxErr, blockErr)
                }
            }
            println("[dsp] bypass $kind: non-exact blocks=$nonExactBlocks, last=$lastNonExactBlock, max fade error=$maxErr (total $blocks blocks)")
            assertTrue("$kind bypass must settle to a bit-exact copy quickly (last non-exact block=$lastNonExactBlock)", lastNonExactBlock <= 8)
        }
    }

    @Test
    fun sineOutputLevelMatchesMasterGainAndStaysBounded() {
        val neutral = EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, limiterCeiling = 0.97f)
        val unity = gainDb(neutral, 1000f, 0.08f)
        val plus6 = gainDb(neutral.copy(masterGainDb = 6f), 1000f, 0.08f)
        val minus6 = gainDb(neutral.copy(masterGainDb = -6f), 1000f, 0.08f)
        println("[dsp] sine 1 kHz gain: 0 dB -> $unity dB, +6 dB -> $plus6 dB, -6 dB -> $minus6 dB")
        assertTrue("unity gain must be ≈ 0 dB (measured $unity)", abs(unity) < 0.5f)
        assertTrue("+6 dB master gain must be ≈ +6 dB (measured $plus6)", plus6 in 5.0f..7.0f)
        assertTrue("-6 dB master gain must be ≈ -6 dB (measured $minus6)", minus6 in -7.0f..-5.0f)

        // Same sine at high level with +12 dB gain and max intensity: the limiter holds the ceiling.
        val loud = EngineParams(
            layers = listOf(LayerConfig("bass", EffectType.BASS_ENHANCE, mix = 1f, params = mapOf("boost" to 6f, "harmonics" to 0.3f))),
            bypass = false, masterGainDb = 12f, masterIntensity = 1.5f, limiterCeiling = 0.97f,
        )
        val s = sine(1000f, 0.6f, SR)
        val (l, r) = render(loud, s, s)
        val p = peak(l, r)
        println("[dsp] high-level sine (0.6, +12 dB, intensity 1.5): peak = $p, rms = ${rms(l, r)}")
        assertTrue("finite", finite(l, r))
        assertTrue("limiter ceiling must hold (peak=$p)", p <= 0.985f)
        assertTrue("output stays audible", rms(l, r) > 0.1)
    }

    @Test
    fun cleanSpatialModesKeepSineDistortionVeryLow() {
        for (id in SPATIAL_MODES) {
            val thd = thdPercent(spatialParams(id))
            println("[dsp] THD 93.75 Hz sine, $id: ${"%.4f".format(thd)} %")
            assertTrue("THD of $id must stay below 1 % (measured ${"%.4f".format(thd)} %)", thd < 1.0)
        }
        // Reference: pure linear path (no layers) should be essentially distortion-free.
        val ref = thdPercent(EngineParams(bypass = false, limiterCeiling = 0.97f))
        println("[dsp] THD reference (no layer): ${"%.4f".format(ref)} %")
        assertTrue("reference THD must stay below 0.25 % (measured ${"%.4f".format(ref)} %)", ref < 0.25)
    }

    @Test
    fun whiteNoiseStaysBoundedAndFiniteInEverySpatialModeAndInAHeavyStack() {
        val n = SR * 2
        val (inL, inR) = monoSignal("noise", 0.25f, n)
        val inRms = rms(inL, inR)
        for (id in SPATIAL_MODES) {
            val (l, r) = render(spatialParams(id), inL, inR)
            assertTrue("noise $id finite", finite(l, r))
            val p = peak(l, r); val o = rms(l, r)
            val gain = 20.0 * log10(o / inRms)
            println("[dsp] white noise $id: peak=$p rms=$o gain=${"%.2f".format(gain)} dB")
            assertTrue("noise $id peak <= 0.985 (was $p)", p <= 0.985f)
            assertTrue("noise $id must stay audible", o > 0.03)
            assertTrue("noise $id must not be boosted by more than +9 dB (was ${"%.1f".format(gain)} dB)", gain < 9.0)
            assertTrue("noise $id must not be attenuated by more than -15 dB (was ${"%.1f".format(gain)} dB)", gain > -15.0)
        }
        val heavyLayers = listOf(
            LayerConfig("eq", EffectType.CUSTOM_EQ, mix = 1f, params = (0 until 10).associate { "band$it" to 6f }),
            LayerConfig("bass", EffectType.BASS_ENHANCE, mix = 1f, params = mapOf("boost" to 8f, "harmonics" to 0.4f)),
            LayerConfig("clarity", EffectType.VOCAL_CLARITY, mix = 0.8f, params = mapOf("presence" to 5f, "warmth" to 2f, "deharsh" to 0.3f)),
            LayerConfig("orbit", EffectType.ORBIT_8D, mix = 0.8f, params = mapOf("speed" to 0.18f, "radius" to 0.9f, "hrtf" to 0.7f)),
            LayerConfig("reverb", EffectType.REVERB, mix = 0.25f, params = mapOf("room" to 0.8f, "damping" to 0.4f)),
            LayerConfig("comp", EffectType.COMPRESSOR, mix = 0.7f, params = mapOf("threshold" to -26f, "ratio" to 4f, "attack" to 8f, "release" to 180f, "makeup" to 3f)),
        )
        val (hl, hr) = render(EngineParams(layers = heavyLayers, bypass = false, masterGainDb = 6f, masterIntensity = 1.5f, limiterCeiling = 0.97f), inL, inR)
        val hp = peak(hl, hr); val ho = rms(hl, hr)
        println("[dsp] white noise heavy stack (+6 dB, intensity 1.5): peak=$hp rms=$ho")
        assertTrue("heavy stack finite", finite(hl, hr))
        assertTrue("heavy stack peak <= 0.985 (was $hp)", hp <= 0.985f)
        assertTrue("heavy stack remains audible (rms=$ho)", ho > 0.05)
    }

    @Test
    fun impulseResponseDecaysAndNeverBecomesNonFinite() {
        val n = SR * 3
        for (id in SPATIAL_MODES) {
            val (inL, inR) = monoSignal("impulse", 0.9f, n)
            val (l, r) = render(spatialParams(id), inL, inR)
            assertTrue("impulse $id finite", finite(l, r))
            val p = peak(l, r)
            val tail = rms(l, r, n - SR / 10, n)
            println("[dsp] impulse $id: peak=$p tail(last 100 ms)=$tail")
            assertTrue("impulse $id peak <= 1.0 (was $p)", p <= 1.0f)
            assertTrue("impulse $id tail must decay below 5e-3 (was $tail)", tail < 5e-3)
        }
    }

    @Test
    fun lowAmplitudeSignalSurvivesWithoutBeingKilledOrBoosted() {
        val n = SR * 2
        val s = sine(440f, 0.003f, n) // ≈ -50 dBFS
        val inRms = rms(s, s)
        for (id in listOf(ModeId.SPATIAL_3D, ModeId.ORBIT_8D, ModeId.IMMERSIVE_360)) {
            val (l, r) = render(spatialParams(id), s, s)
            assertTrue("low-level $id finite", finite(l, r))
            val o = rms(l, r)
            val gain = 20.0 * log10(max(o, 1e-12) / inRms)
            println("[dsp] low-amplitude sine (0.003, -50 dBFS) $id: rms=$o gain=${"%.2f".format(gain)} dB")
            assertTrue("low-level signal must not vanish in $id (rms=$o)", o > 0.0005)
            assertTrue("low-level gain in $id must stay within -8..+4 dB (was ${"%.2f".format(gain)})", gain in -8.0..4.0)
        }
        // The limiter must not act on a low-level signal: no gain reduction.
        val e = EngineCore(SR)
        e.setParams(EngineParams(layers = emptyList(), bypass = false, limiterCeiling = 0.97f))
        val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK); val iL = FloatArray(BLOCK); val iR = FloatArray(BLOCK)
        for (b in 0 until 100) {
            for (i in 0 until BLOCK) { val v = s[b * BLOCK + i]; iL[i] = v; iR[i] = v }
            e.render(iL, iR, oL, oR, BLOCK)
        }
        println("[dsp] low-amplitude limiter GR: ${e.telemetry.limiterGrDb} dB")
        assertEquals("limiter must not reduce a -50 dBFS signal", 0f, e.telemetry.limiterGrDb, 0.01f)
    }

    @Test
    fun bassHeavySignalKeepsLowEndControlledAndCentred() {
        val n = SR * 2
        val (inL, inR) = monoSignal("bass", 0.5f, n)
        val inRms = rms(inL, inR)
        val (byL, byR) = render(EngineParams(bypass = true), inL, inR)
        val bypassLowMono = lowBandMonoRms(byL, byR)
        for (id in SPATIAL_MODES) {
            val (l, r) = render(spatialParams(id), inL, inR)
            assertTrue("bass $id finite", finite(l, r))
            val p = peak(l, r); val o = rms(l, r)
            val gain = 20.0 * log10(o / inRms)
            // Low end (< 150 Hz) energy of the mono fold-down: a phase-inverted bass would cancel here.
            val lowGain = 20.0 * log10(max(lowBandMonoRms(l, r), 1e-12) / bypassLowMono)
            // L/R correlation: for the static spatial profiles the bass must stay centred.
            var sll = 0.0; var srr = 0.0; var slr = 0.0
            for (i in SR until n) {
                sll += l[i].toDouble() * l[i]; srr += r[i].toDouble() * r[i]; slr += l[i].toDouble() * r[i]
            }
            val corr = slr / sqrt(max(sll * srr, 1e-18))
            // Mean (DC) level must stay near zero.
            var sum = 0.0
            for (i in SR until n) sum += l[i] + r[i]
            val mean = abs(sum / (2.0 * (n - SR)))
            println("[dsp] bass-heavy $id: peak=$p rms=$o gain=${"%.2f".format(gain)} dB lowMonoGain=${"%.2f".format(lowGain)} dB corr=$corr dc=$mean")
            assertTrue("bass $id peak <= 0.985 (was $p)", p <= 0.985f)
            assertTrue("bass $id gain must stay within -12..+8 dB (was ${"%.2f".format(gain)})", gain in -12.0..8.0)
            assertTrue("bass $id low-end mono energy must not cancel (was ${"%.2f".format(lowGain)} dB)", lowGain in -12.0..6.0)
            if (id == ModeId.SPATIAL_3D || id == ModeId.IMMERSIVE_360) {
                assertTrue("bass $id must stay centred (corr=$corr)", corr > 0.85)
            }
            assertTrue("bass $id must not carry DC (mean=$mean)", mean < 1e-3)
        }
    }

    @Test
    fun transientSignalNeverOvershootsAndDecaysInSilence() {
        // 2 s of bursts followed by 1 s of silence: the reverb/limiter tails must die out.
        val burstLen = SR * 2
        val n = SR * 3
        val (bL, bR) = monoSignal("transients", 0.8f, burstLen)
        val inL = FloatArray(n); val inR = FloatArray(n)
        System.arraycopy(bL, 0, inL, 0, burstLen); System.arraycopy(bR, 0, inR, 0, burstLen)
        for (id in listOf(ModeId.MULTILAYER_16D, ModeId.IMMERSIVE_360, ModeId.ORBIT_8D)) {
            val (l, r) = render(spatialParams(id), inL, inR)
            assertTrue("transients $id finite", finite(l, r))
            val p = peak(l, r)
            // Last 100 ms are ~0.9 s after the last burst: the output must be near silent.
            val tail = peak(l.copyOfRange(n - SR / 10, n), r.copyOfRange(n - SR / 10, n))
            println("[dsp] transients $id: peak=$p tail(last 100 ms, 0.9 s after last burst)=$tail")
            assertTrue("transients $id peak <= 0.985 (was $p)", p <= 0.985f)
            assertTrue("transients $id must decay after the last burst (tail=$tail)", tail < 0.01f)
        }
    }

    @Test
    fun frequencyResponseOfSpatial3dStaysSmoothFrom125HzTo8kHz() {
        val params = spatialParams(ModeId.SPATIAL_3D)
        val freqs = floatArrayOf(125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f)
        val gains = freqs.map { f ->
            val g = gainDb(params, f, 0.05f)
            println("[dsp] 3D Spatial response at ${f.toInt()} Hz: ${"%.2f".format(g)} dB")
            g
        }
        for (i in freqs.indices) {
            assertTrue("3D gain at ${freqs[i]} Hz must stay within -12..+6 dB (was ${gains[i]})", gains[i] in -12f..6f)
        }
        // No narrow resonance: adjacent octave bands differ by less than 6 dB.
        for (i in 1 until gains.size) {
            val step = abs(gains[i] - gains[i - 1])
            assertTrue("3D response step between ${freqs[i - 1]} and ${freqs[i]} Hz must be < 6 dB (was $step)", step < 6f)
        }
    }

    @Test
    fun realTimeCostAt48kIsMeasuredForEverySpatialMode() {
        // Measured on the JVM after JIT warm-up. This is a relative cost indicator, not a phone measurement.
        val inputL = FloatArray(SR * 2) { i -> (0.2 * sin(2.0 * PI * 440 * i / SR)).toFloat() }
        val inputR = FloatArray(SR * 2) { i -> (0.2 * sin(2.0 * PI * 550 * i / SR)).toFloat() }
        for (id in SPATIAL_MODES) {
            val e = EngineCore(SR)
            e.setParams(spatialParams(id))
            val iL = FloatArray(BLOCK); val iR = FloatArray(BLOCK); val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
            var pos = 0
            // Warm-up: 400 blocks (~2.1 s).
            repeat(400) {
                System.arraycopy(inputL, pos, iL, 0, BLOCK); System.arraycopy(inputR, pos, iR, 0, BLOCK)
                e.render(iL, iR, oL, oR, BLOCK)
                pos = (pos + BLOCK) % (inputL.size - BLOCK)
            }
            val blocks = 1500
            val t0 = System.nanoTime()
            repeat(blocks) {
                System.arraycopy(inputL, pos, iL, 0, BLOCK); System.arraycopy(inputR, pos, iR, 0, BLOCK)
                e.render(iL, iR, oL, oR, BLOCK)
                pos = (pos + BLOCK) % (inputL.size - BLOCK)
            }
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
            val avgBlockMs = elapsedMs / blocks
            val cpuPercent = avgBlockMs / BLOCK_MS * 100.0
            println("[dsp] perf $id: avg ${"%.3f".format(avgBlockMs)} ms/block, ${"%.2f".format(cpuPercent)} % of real time, ${"%.1f".format(blocks * 1000.0 / elapsedMs)} blocks/s")
            assertTrue("$id must render a 256-frame block faster than real time (avg=${"%.3f".format(avgBlockMs)} ms, budget=$BLOCK_MS ms)", avgBlockMs < BLOCK_MS)
            assertTrue("$id CPU indicator must stay below 60 % of one core on this JVM (was ${"%.1f".format(cpuPercent)} %)", cpuPercent < 60.0)
        }
    }
}
