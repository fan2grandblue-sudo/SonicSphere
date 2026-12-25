package com.sonicsphere.core.engine

import com.sonicsphere.core.dsp.Biquad
import com.sonicsphere.core.dsp.FilterType
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

/** Engine-level checks that the ADAPTIVE_BASS layer really processes audio in the DSP graph. */
class AdaptiveBassEngineTest {
    private val sr = 48000
    private val block = 256
    private val frames = sr * 4
    private val skip = sr // ignore the first second (initial smoothing)

    private fun render(engine: EngineCore, l: FloatArray, r: FloatArray): Pair<FloatArray, FloatArray> {
        val outL = FloatArray(l.size)
        val outR = FloatArray(r.size)
        var pos = 0
        while (pos < l.size) {
            val bn = minOf(block, l.size - pos)
            val bl = l.copyOfRange(pos, pos + bn)
            val br = r.copyOfRange(pos, pos + bn)
            val ol = FloatArray(bn)
            val or = FloatArray(bn)
            engine.render(bl, br, ol, or, bn)
            System.arraycopy(ol, 0, outL, pos, bn)
            System.arraycopy(or, 0, outR, pos, bn)
            pos += bn
        }
        return Pair(outL, outR)
    }

    private fun lowEnergy(x: FloatArray): Double {
        val f = Biquad()
        f.set(FilterType.LOWPASS, sr, 150f, 0.7071f, 0f)
        var acc = 0.0
        for (i in skip until x.size) {
            val y = f.process(x[i]).toDouble()
            acc += y * y
        }
        return acc / (x.size - skip)
    }

    private fun program(bassAmp: Float, midAmp: Float): Pair<FloatArray, FloatArray> {
        val l = FloatArray(frames) { i ->
            (bassAmp * sin(2 * PI * 80 * i / sr) + midAmp * sin(2 * PI * 1000 * i / sr)).toFloat()
        }
        val r = FloatArray(frames) { i ->
            (bassAmp * sin(2 * PI * 80 * i / sr + 0.2) + midAmp * sin(2 * PI * 1000 * i / sr + 0.5)).toFloat()
        }
        return Pair(l, r)
    }

    private fun renderBypass(l: FloatArray, r: FloatArray): Pair<FloatArray, FloatArray> {
        val e = EngineCore(sr)
        e.setParams(EngineParams(bypass = true))
        return render(e, l, r)
    }

    private fun renderAdaptive(l: FloatArray, r: FloatArray): Pair<FloatArray, FloatArray> {
        val e = EngineCore(sr)
        val layer = LayerConfig("ab", EffectType.ADAPTIVE_BASS, mix = 1f, params = mapOf("maxBoost" to 6f, "target" to 0.35f))
        e.setParams(EngineParams(layers = listOf(layer), limiterCeiling = 0.97f))
        return render(e, l, r)
    }

    @Test
    fun adaptiveBassLayerBoostsBassPoorProgramInEngine() {
        val (l, r) = program(0.02f, 0.28f)
        val (dl, _) = renderBypass(l, r)
        val (wl, _) = renderAdaptive(l, r)
        val ratio = lowEnergy(wl) / lowEnergy(dl)
        println("[adaptive-bass] bass-poor low-band energy ratio = $ratio")
        assertTrue("ADAPTIVE_BASS must raise low-band energy on a bass-poor program (ratio=$ratio)", ratio > 1.35)
        assertTrue("output must stay finite", wl.all { it.isFinite() } && wl.all { it <= 0.98f + 1e-4f })
    }

    @Test
    fun adaptiveBassLayerLeavesBassHeavyProgramAlone() {
        val (l, r) = program(0.40f, 0.06f)
        val (dl, _) = renderBypass(l, r)
        val (wl, _) = renderAdaptive(l, r)
        val ratio = lowEnergy(wl) / lowEnergy(dl)
        println("[adaptive-bass] bass-heavy low-band energy ratio = $ratio")
        assertTrue("ADAPTIVE_BASS must not boost a bass-heavy program (ratio=$ratio)", ratio < 1.12)
    }
}
