package com.sonicsphere.core.engine

import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * v0.18: objective left/right balance tests for the spatial engine.
 *
 * Measures RMS L/R (dB) on windows of 0.5 s, after a short settling time, on a broadband centre
 * signal (identical white noise in L and R) and on an uncorrelated stereo noise signal.
 * A positive bias means the right ear is louder: this is the "retour vers l'oreille droite" defect.
 *
 * Note: these are numerical measurements of the stereo engine, not a listening test.
 */
class V018StereoBalanceTest {
    companion object { const val SR = 48000; const val BLOCK = 256 }

    private fun render(params: EngineParams, l: FloatArray, r: FloatArray): Pair<FloatArray, FloatArray> {
        val e = EngineCore(SR); e.setParams(params)
        val outL = FloatArray(l.size); val outR = FloatArray(r.size)
        val iL = FloatArray(BLOCK); val iR = FloatArray(BLOCK); val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
        var pos = 0
        while (pos < l.size) {
            val bn = minOf(BLOCK, l.size - pos)
            System.arraycopy(l, pos, iL, 0, bn); System.arraycopy(r, pos, iR, 0, bn)
            e.render(iL, iR, oL, oR, bn)
            System.arraycopy(oL, 0, outL, pos, bn); System.arraycopy(oR, 0, outR, pos, bn)
            pos += bn
        }
        return Pair(outL, outR)
    }

    /** Stereo reference: same broadband noise in both channels (pure centre). */
    private fun centreNoise(n: Int): FloatArray {
        val rnd = Random(1801); return FloatArray(n) { (0.10 * (rnd.nextDouble() * 2 - 1)).toFloat() }
    }

    /** Stereo reference: two independent noise channels (real stereo content, no tonal comb artefact). */
    private fun stereoNoise(n: Int): Pair<FloatArray, FloatArray> {
        val rnd = Random(1802)
        val l = FloatArray(n) { (0.08 * (rnd.nextDouble() * 2 - 1)).toFloat() }
        val r = FloatArray(n) { (0.08 * (rnd.nextDouble() * 2 - 1)).toFloat() }
        return Pair(l, r)
    }

    private fun rms(a: FloatArray, from: Int, to: Int): Double {
        var s = 0.0; for (i in from until to) s += a[i].toDouble() * a[i]
        return sqrt(s / (to - from))
    }

    private class Bias(val meanDb: Float, val minDb: Float, val maxDb: Float, val windows: Int)

    private fun biasDb(outL: FloatArray, outR: FloatArray, winSamples: Int, skipWindows: Int = 1): Bias {
        val nWin = outL.size / winSamples
        var sum = 0.0; var minB = 99f; var maxB = -99f; var count = 0
        for (w in skipWindows until nWin) {
            val rl = rms(outL, w * winSamples, (w + 1) * winSamples)
            val rr = rms(outR, w * winSamples, (w + 1) * winSamples)
            val b = (20.0 * log10((rr + 1e-12) / (rl + 1e-12))).toFloat()
            sum += b; count++
            if (b < minB) minB = b
            if (b > maxB) maxB = b
        }
        return Bias((sum / count).toFloat(), minB, maxB, count)
    }

    @Test
    fun originalSignalWithoutDspIsBitExactAndBalanced() {
        val n = SR
        val noise = centreNoise(n)
        val p = EngineParams(bypass = true, masterGainDb = 0f, masterIntensity = 1f)
        val (ol, or) = render(p, noise.copyOf(), noise.copyOf())
        val warm = 2048
        for (i in warm until n) {
            assertTrue("Bypass left must equal input at $i", ol[i] == noise[i])
            assertTrue("Bypass right must equal input at $i", or[i] == noise[i])
        }
        val (sl, sr) = stereoNoise(n)
        val (ol2, or2) = render(p, sl, sr)
        // Two independent noise channels have a small statistical RMS difference (not a bias).
        val b = biasDb(ol2, or2, SR / 2)
        assertTrue("Original stereo signal must stay balanced (mean=${b.meanDb})", abs(b.meanDb) < 0.15f)
    }

    @Test
    fun spatial3dIsCentred() {
        val n = SR * 6
        val noise = centreNoise(n)
        val (ol, or) = render(Modes.paramsFor(ModeId.SPATIAL_3D), noise.copyOf(), noise.copyOf())
        val b = biasDb(ol, or, SR / 2)
        println("V018 3D Spatial centre: mean=%+.2f dB windows=[%+.2f..%+.2f]".format(b.meanDb, b.minDb, b.maxDb))
        // Before v0.18: focus=0.25 gave a constant +5.6 dB right bias on this reference.
        assertTrue("3D Spatial centre mean bias ${b.meanDb} dB", abs(b.meanDb) <= 0.5f)
        assertTrue("3D Spatial worst window ${b.maxDb} dB", b.maxDb <= 1.5f && b.minDb >= -1.5f)
    }

    @Test
    fun noStaticPresetPansToTheRight() {
        val n = SR * 5
        val noise = centreNoise(n)
        val stereo = stereoNoise(n)
        val staticModes = listOf(
            ModeId.SPATIAL_3D, ModeId.BINAURAL, ModeId.IMMERSIVE_360, ModeId.FOCUS, ModeId.HORIZON,
            ModeId.AMBIENT, ModeId.CONCERT, ModeId.CINEMA, ModeId.GAMING, ModeId.HEADPHONE_ADAPT,
            ModeId.REVERB, ModeId.WIDENING, ModeId.CROSSFEED, ModeId.MUSIC,
        )
        for (m in staticModes) {
            val p = Modes.paramsFor(m)
            val (cl, cr) = render(p, noise.copyOf(), noise.copyOf())
            val cb = biasDb(cl, cr, SR / 2)
            assertTrue("$m centre mean bias ${cb.meanDb} dB (windows ${cb.minDb}..${cb.maxDb})", abs(cb.meanDb) <= 0.6f)
            assertTrue("$m centre worst window ${cb.maxDb} dB", cb.maxDb <= 2.0f && cb.minDb >= -2.0f)
            val (sl, sr) = render(p, stereo.first.copyOf(), stereo.second.copyOf())
            val sb = biasDb(sl, sr, SR / 2)
            println("V018 static %-16s centre mean=%+.2f dB windows=[%+.2f..%+.2f] stereo mean=%+.2f dB".format(m, cb.meanDb, cb.minDb, cb.maxDb, sb.meanDb))
            assertTrue("$m stereo mean bias ${sb.meanDb} dB", abs(sb.meanDb) <= 0.6f)
        }
    }

    @Test
    fun noPresetLayerHasARightFocus() {
        for (mode in ModeId.entries) {
            if (mode == ModeId.CUSTOM) continue
            for (layer in Modes.spec(mode).layers) {
                if (layer.type != EffectType.SPATIAL_3D && layer.type != EffectType.BINAURAL) continue
                val focus = layer.params["focus"] ?: 0f
                assertTrue("${mode.name}/${layer.id} must not carry a static right focus ($focus)", abs(focus) < 1e-4f)
            }
        }
    }

    @Test
    fun orbitPresetsHaveNoDcBiasOverFullCycles() {
        // Durations cover at least two full orbit periods (4D 9.1 s, 8D 5.6 s, 16D slowest 14.3 s).
        val cases = listOf(
            ModeId.MOTION_4D to 20, ModeId.ORBIT_8D to 18, ModeId.MULTILAYER_16D to 30,
        )
        for ((m, sec) in cases) {
            val n = SR * sec
            val noise = centreNoise(n)
            val (ol, or) = render(Modes.paramsFor(m), noise.copyOf(), noise.copyOf())
            val b = biasDb(ol, or, SR) // 1 s windows; orbits alternate left/right symmetrically
            println("V018 orbit %-18s %2d s mean=%+.2f dB windows=[%+.2f..%+.2f]".format(m, sec, b.meanDb, b.minDb, b.maxDb))
            assertTrue("$m mean bias over $sec s = ${b.meanDb} dB (windows ${b.minDb}..${b.maxDb})", abs(b.meanDb) <= 0.8f)
            assertTrue("$m motion stays bounded (${b.minDb}..${b.maxDb})", b.maxDb <= 13.5f && b.minDb >= -13.5f)
        }
    }

    @Test
    fun ambisonicsRotationIsCentredOnAverageAndNeverHardPans() {
        val n = SR * 22 // > one full 0.05 Hz rotation (20 s)
        val noise = centreNoise(n)
        val (ol, or) = render(Modes.paramsFor(ModeId.AMBISONICS), noise.copyOf(), noise.copyOf())
        val b = biasDb(ol, or, SR)
        println("V018 Ambisonics 22 s mean=%+.2f dB windows=[%+.2f..%+.2f]".format(b.meanDb, b.minDb, b.maxDb))
        // Before v0.18: +16..+18 dB right quarter-turns and a double W gain error.
        assertTrue("Ambisonics mean bias over full rotation ${b.meanDb} dB", abs(b.meanDb) <= 0.8f)
        assertTrue("Ambisonics rotation must stay gentle (windows ${b.minDb}..${b.maxDb})", b.maxDb <= 7.0f && b.minDb >= -7.0f)
    }

    @Test
    fun switchingFromOrbitToStaticLeavesNoResidualRightPan() {
        val n = SR * 3
        val noise = centreNoise(n)
        // Start on 8D Orbit at t=0: the trajectory is on the right half during the first seconds.
        val e = EngineCore(SR)
        e.setParams(Modes.paramsFor(ModeId.ORBIT_8D))
        val iL = FloatArray(BLOCK); val iR = FloatArray(BLOCK); val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
        fun run(count: Int, captureL: FloatArray? = null, captureR: FloatArray? = null) {
            for (b in 0 until count) {
                val from = b * BLOCK
                System.arraycopy(noise, from, iL, 0, BLOCK); System.arraycopy(noise, from, iR, 0, BLOCK)
                e.render(iL, iR, oL, oR, BLOCK)
                if (captureL != null && captureR != null) {
                    System.arraycopy(oL, 0, captureL, from, BLOCK); System.arraycopy(oR, 0, captureR, from, BLOCK)
                }
            }
        }
        run(SR / BLOCK)
        e.setParams(Modes.paramsFor(ModeId.SPATIAL_3D))
        val outL = FloatArray(n); val outR = FloatArray(n)
        run(n / BLOCK, outL, outR)
        // After 1 s of transition, the image must be centred again (no lingering right position).
        val tailL = outL.copyOfRange(SR, outL.size)
        val tailR = outR.copyOfRange(SR, outR.size)
        val b = biasDb(tailL, tailR, SR / 2, skipWindows = 1)
        println("V018 switch 8D->3D residual mean=%+.2f dB windows=[%+.2f..%+.2f]".format(b.meanDb, b.minDb, b.maxDb))
        assertTrue("After switch 8D->3D residual bias ${b.meanDb} dB (windows ${b.minDb}..${b.maxDb})", abs(b.meanDb) <= 0.5f)
        assertTrue("After switch, no window stuck right (${b.maxDb} dB)", b.maxDb <= 1.5f)
    }
}
