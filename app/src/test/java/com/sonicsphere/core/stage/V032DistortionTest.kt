package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * v0.32 — measurable distortion / nonlinearity bench (stage only, static directive, JVM 48 kHz).
 *
 * A pure tone or a two-tone pair is played through MusicSpatialStageV030 / V031 / V032 with a
 * fixed directive (no movement, no reverb). With a linear stage the output contains only the
 * input frequencies; any guard/limiter/AGC modulation adds harmonics and sidebands. The bench
 * reports:
 *  - THD: power of harmonics 2..10 relative to the fundamental (sine test);
 *  - THD+N: all non-fundamental power relative to the fundamental (captures modulation sidebands);
 *  - IMD: all power except the two fundamentals, relative to both fundamentals (two-tone test).
 * No engine limiter is included here (the chain bench measures it separately). No listening claim.
 */
class V032DistortionTest {
    private val sr = 48000
    private val block = 256

    private fun runStage(version: Int, l: FloatArray, r: FloatArray, az: Float = 0.35f): Pair<FloatArray, FloatArray> {
        val n = min(l.size, r.size)
        val outL = l.copyOf(n); val outR = r.copyOf(n)
        val bl = FloatArray(block); val br = FloatArray(block)
        val stage30 = if (version == 0) MusicSpatialStageV030(sr) else null
        val stage31 = if (version == 1) MusicSpatialStageV031(sr) else null
        val stage32 = if (version == 2) MusicSpatialStageV032(sr) else null
        val d32 = SpatialDirectiveV032(
            style = AtmosphereStyle.CINEMATIC, active = true, orbitMix = 0.80f, wideMix = 0.48f, airMix = 0.24f,
            azimuth = az, azimuthHigh = -az, azimuthAir = az, distance = 0.60f, elevation = 0.15f,
            width = 0.88f, air = 0.70f, reflections = 0.70f, reverbDb = -60f, bassTrimDb = 0f, sideBoostDb = 5.0f,
            protectVoice = true,
        )
        val d31 = SpatialDirectiveV031(
            style = AtmosphereStyle.CINEMATIC, active = true, orbitMix = 0.80f, wideMix = 0.48f, airMix = 0.24f,
            azimuth = az, azimuthHigh = -az, azimuthAir = az, distance = 0.60f, elevation = 0.15f,
            width = 0.88f, air = 0.70f, reflections = 0.70f, reverbDb = -60f, bassTrimDb = 0f, sideBoostDb = 5.0f,
        )
        val d30 = SpatialDirectiveV030(
            style = AtmosphereStyle.CINEMATIC, active = true, orbitMix = 0.80f, wideMix = 0.48f, airMix = 0.24f,
            azimuth = az, azimuthHigh = -az, azimuthAir = az, distance = 0.60f, elevation = 0.15f,
            width = 0.88f, air = 0.70f, reflections = 0.70f, reverbDb = -60f, bassTrimDb = 0f, sideBoostDb = 5.0f,
        )
        var pos = 0
        while (pos + block <= n) {
            System.arraycopy(l, pos, bl, 0, block); System.arraycopy(r, pos, br, 0, block)
            when (version) {
                0 -> stage30!!.process(bl, br, block, d30)
                1 -> stage31!!.process(bl, br, block, d31)
                else -> stage32!!.process(bl, br, block, d32)
            }
            System.arraycopy(bl, 0, outL, pos, block); System.arraycopy(br, 0, outR, pos, block)
            pos += block
        }
        return outL to outR
    }

    /** Exact DFT power at frequency f over [start, start+len) for both channels combined. */
    private fun tonePower(l: FloatArray, r: FloatArray, start: Int, len: Int, f: Double): Double {
        var reL = 0.0; var imL = 0.0; var reR = 0.0; var imR = 0.0
        val w = 2.0 * PI * f / sr
        for (i in 0 until len) {
            val c = cos(w * i); val s = sin(w * i)
            val a = l[start + i].toDouble(); val b = r[start + i].toDouble()
            reL += a * c; imL += a * s; reR += b * c; imR += b * s
        }
        return (reL * reL + imL * imL + reR * reR + imR * imR) * 2.0 / (len.toDouble() * len)
    }

    private fun totalPower(l: FloatArray, r: FloatArray, start: Int, len: Int): Double {
        var s = 0.0
        for (i in 0 until len) { val a = l[start + i].toDouble(); val b = r[start + i].toDouble(); s += a * a + b * b }
        return s / len
    }

    private fun db(v: Double): Double = 10.0 * log10(max(v, 1e-30))

    @Test
    fun measurableDistortionAcrossVersions() {
        // 5 s total: 2 s warm-up (slow AGC memories settle), 3 s analysis (integer periods for
        // 80 Hz, 440 Hz, 1 kHz and 1.35 kHz: 240, 1320, 3000 and 4050 periods).
        val dur = 5.0
        val n = (dur * sr).toInt()
        val start = 2 * sr
        val len = 3 * sr
        val rows = ArrayList<String>()
        fun f(v: Double, d: Int = 2) = String.format(Locale.ROOT, "%.${d}f", v)
        fun sine(amp: Double, f0: Double): FloatArray = FloatArray(n) { (amp * sin(2.0 * PI * f0 * it / sr)).toFloat() }
        fun twoTone(amp: Double, f1: Double, f2: Double): FloatArray = FloatArray(n) {
            (amp * sin(2.0 * PI * f1 * it / sr) + amp * sin(2.0 * PI * f2 * it / sr)).toFloat()
        }
        data class Case(val test: String, val inputMode: String, val amp: Double, val f1: Double, val f2: Double, val sig: FloatArray)
        val cases = listOf(
            Case("sine_440", "mono 440 Hz sine", 0.35, 440.0, 0.0, sine(0.35, 440.0)),
            Case("sine_440_hot", "mono 440 Hz sine", 0.90, 440.0, 0.0, sine(0.90, 440.0)),
            Case("two_tone_1k_1k35", "mono 1.00 + 1.35 kHz", 0.30, 1000.0, 1350.0, twoTone(0.30, 1000.0, 1350.0)),
            Case("two_tone_1k_1k35_hot", "mono 1.00 + 1.35 kHz", 0.42, 1000.0, 1350.0, twoTone(0.42, 1000.0, 1350.0)),
            Case("two_tone_80_1k", "mono 80 Hz + 1 kHz (bass + voice)", 0.30, 80.0, 1000.0, twoTone(0.30, 80.0, 1000.0)),
            Case("two_tone_80_1k_hot", "mono 80 Hz + 1 kHz (bass + voice)", 0.45, 80.0, 1000.0, twoTone(0.45, 80.0, 1000.0)),
        )
        val names = arrayOf("v030", "v031", "v032")
        for (c in cases) {
            for (v in 0..2) {
                val (ol, or) = runStage(v, c.sig.copyOf(), c.sig.copyOf())
                val tot = totalPower(ol, or, start, len)
                val p1 = tonePower(ol, or, start, len, c.f1)
                val p2 = if (c.f2 > 0.0) tonePower(ol, or, start, len, c.f2) else 0.0
                val fund = p1 + p2
                val thd = if (c.f2 == 0.0) {
                    var h = 0.0
                    for (k in 2..10) h += tonePower(ol, or, start, len, c.f1 * k)
                    db(h / max(p1, 1e-30))
                } else 0.0
                val thdn = if (c.f2 == 0.0) db((tot - p1) / max(p1, 1e-30)) else 0.0
                // Two-tone IMD: power at the intermodulation products (2f1−f2, 2f2−f1, f1+f2,
                // f2−f1, 3f1−2f2, 3f2−2f1) relative to both fundamentals. Slow AGC drift is not
                // counted here (it is visible only in the broadband residual `thdn_db`).
                val imd = if (c.f2 > 0.0) {
                    val products = doubleArrayOf(
                        kotlin.math.abs(2.0 * c.f1 - c.f2), kotlin.math.abs(2.0 * c.f2 - c.f1),
                        c.f1 + c.f2, c.f2 - c.f1,
                        kotlin.math.abs(3.0 * c.f1 - 2.0 * c.f2), kotlin.math.abs(3.0 * c.f2 - 2.0 * c.f1),
                    )
                    var ip = 0.0
                    for (f in products) if (f > 1.0) ip += tonePower(ol, or, start, len, f)
                    db(ip / max(fund, 1e-30))
                } else 0.0
                var peak = 0.0
                for (i in start until start + len) peak = max(peak, max(abs(ol[i]).toDouble(), abs(or[i]).toDouble()))
                rows += listOf(
                    c.test, names[v], c.inputMode, f(c.amp), f(c.f1, 1), f(c.f2, 1),
                    f(thd), f(thdn), f(imd), f(peak, 3),
                ).joinToString(",")
            }
        }
        val outDir = File(V029TestSupport.repoRoot(), "docs/measurements/v032"); outDir.mkdirs()
        File(outDir, "distortion_v032.csv").writeText(
            "test,version,input_mode,amplitude,f1_hz,f2_hz,thd_db,thdn_db,imd_db,out_peak\n" + rows.joinToString("\n") + "\n",
        )
        assertEquals("6 cases × 3 versions", 18, rows.size)
        // Moderate levels: the stage is linear to float precision on all versions.
        val moderate = rows.filter { !it.contains("_hot") }.map { it.split(",") }
        for (p in moderate) {
            val thd = p[6].toDouble(); val thdn = p[7].toDouble(); val imd = p[8].toDouble()
            if (p[5].toDouble() == 0.0) {
                // Sine rows: THD and THD+N are defined; two-tone rows are checked by IMD below.
                assertTrue("${p[0]}/${p[1]}: moderate-level THD+N finite (%.1f dB)".format(thdn), thdn.isFinite() && thdn < 0.0)
                assertTrue("${p[0]}/${p[1]}: moderate-level THD low (%.1f dB < -50)".format(thd), thd < -50.0)
            }
            if (p[5].toDouble() > 0.0) {
                assertTrue("${p[0]}/${p[1]}: moderate-level IMD products low (%.1f dB < -50)".format(imd), imd < -50.0)
            }
        }
        // Hot levels: every version stays finite; the nonlinear protections produce a measurable
        // but small residual (reported in the CSV, no target threshold is hidden).
        val hot = rows.filter { it.contains("_hot") }
        for (row in hot) {
            val p = row.split(",")
            assertTrue("${p[0]}/${p[1]}: finite distortion metrics", p[6].toDouble().isFinite() && p[7].toDouble().isFinite() && p[8].toDouble().isFinite())
            assertTrue("${p[0]}/${p[1]}: output finite peak (%.3f)".format(p[9].toDouble()), p[9].toDouble().isFinite() && p[9].toDouble() < 4.0)
        }
    }
}
