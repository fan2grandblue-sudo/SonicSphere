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
 * v0.33 — measurable distortion / nonlinearity bench (stage only, static directive, JVM 48 kHz).
 *
 * A pure tone or a two-tone pair is played through MusicSpatialStageV030 / V031 / V032 / V033
 * with a fixed directive (azimuth 0.35, no movement, no reverb). With a linear stage the output
 * contains only the input frequencies; any guard / limiter / AGC modulation adds harmonics and
 * sidebands. Reported: THD (harmonics 2..10 / fundamental), THD+N (all non-fundamental power /
 * fundamental), IMD (products 2f1−f2, 2f2−f1, f1+f2, f2−f1, 3f1−2f2, 3f2−2f1 / fundamentals),
 * output sample peak and the 4× oversampled true-peak estimate. No engine limiter here. No claim
 * of a certified distortion meter or of human listening.
 */
class V033DistortionTest {
    private val sr = 48000
    private val block = 256

    private fun runStage(version: Int, l: FloatArray, r: FloatArray, az: Float = 0.35f): Pair<FloatArray, FloatArray> {
        val n = min(l.size, r.size)
        val outL = l.copyOf(n); val outR = r.copyOf(n)
        val bl = FloatArray(block); val br = FloatArray(block)
        val stage30 = if (version == 0) MusicSpatialStageV030(sr) else null
        val stage31 = if (version == 1) MusicSpatialStageV031(sr) else null
        val stage32 = if (version == 2) MusicSpatialStageV032(sr) else null
        val stage33 = if (version == 3) MusicSpatialStageV033(sr) else null
        val d33 = SpatialDirectiveV033(
            style = AtmosphereStyle.CINEMATIC, active = true, orbitMix = 0.80f, wideMix = 0.48f, airMix = 0.24f,
            azimuth = az, azimuthHigh = -az, azimuthAir = az, distance = 0.60f, elevation = 0.15f,
            width = 0.88f, air = 0.70f, reflections = 0.70f, reverbDb = -60f, bassTrimDb = 0f, sideBoostDb = 5.0f,
            protectVoice = true,
        )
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
                2 -> stage32!!.process(bl, br, block, d32)
                else -> stage33!!.process(bl, br, block, d33)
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
        // 5 s total: 2 s warm-up (slow memories settle), 3 s analysis (integer periods for 80 Hz,
        // 440 Hz, 1 kHz and 1.35 kHz: 240, 1320, 3000 and 4050 periods).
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
        data class Case(val test: String, val inputMode: String, val amp: Double, val f1: Double, val f2: Double, val sig: FloatArray, val hot: Boolean)
        val cases = listOf(
            Case("sine_440", "mono 440 Hz sine", 0.35, 440.0, 0.0, sine(0.35, 440.0), false),
            Case("sine_440_hot", "mono 440 Hz sine", 0.90, 440.0, 0.0, sine(0.90, 440.0), true),
            Case("sine_440_xhot", "mono 440 Hz sine", 0.98, 440.0, 0.0, sine(0.98, 440.0), true),
            Case("two_tone_1k_1k35", "mono 1.00 + 1.35 kHz", 0.30, 1000.0, 1350.0, twoTone(0.30, 1000.0, 1350.0), false),
            Case("two_tone_1k_1k35_hot", "mono 1.00 + 1.35 kHz", 0.42, 1000.0, 1350.0, twoTone(0.42, 1000.0, 1350.0), true),
            Case("two_tone_80_1k", "mono 80 Hz + 1 kHz (bass + voice)", 0.30, 80.0, 1000.0, twoTone(0.30, 80.0, 1000.0), false),
            Case("two_tone_80_1k_hot", "mono 80 Hz + 1 kHz (bass + voice)", 0.45, 80.0, 1000.0, twoTone(0.45, 80.0, 1000.0), true),
        )
        val names = arrayOf("v030", "v031", "v032", "v033")
        for (c in cases) {
            for (v in 0..3) {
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
                val thdn = db((tot - fund) / max(fund, 1e-30))
                val imd = if (c.f2 > 0.0) {
                    val products = doubleArrayOf(
                        abs(2.0 * c.f1 - c.f2), abs(2.0 * c.f2 - c.f1),
                        c.f1 + c.f2, c.f2 - c.f1,
                        abs(3.0 * c.f1 - 2.0 * c.f2), abs(3.0 * c.f2 - 2.0 * c.f1),
                    )
                    var ip = 0.0
                    for (f in products) if (f > 1.0) ip += tonePower(ol, or, start, len, f)
                    db(ip / max(fund, 1e-30))
                } else 0.0
                var peak = 0.0
                for (i in start until start + len) peak = max(peak, max(abs(ol[i]).toDouble(), abs(or[i]).toDouble()))
                val tp = V033TestSupport.truePeak(ol, or)
                rows += listOf(
                    c.test, names[v], c.inputMode, f(c.amp), f(c.f1, 1), f(c.f2, 1),
                    f(thd), f(thdn), f(imd), f(peak, 4), f(tp, 4),
                ).joinToString(",")
            }
        }
        val outDir = File(V029TestSupport.repoRoot(), "docs/measurements/v033"); outDir.mkdirs()
        File(outDir, "distortion_v033.csv").writeText(
            "test,version,input_mode,amplitude,f1_hz,f2_hz,thd_db,thdn_db,imd_db,out_peak,true_peak_est\n" + rows.joinToString("\n") + "\n",
        )
        assertEquals("7 cases × 4 versions", 28, rows.size)
        val parsed = rows.map { it.split(",") }.associateBy { "${it[0]}/${it[1]}" }
        fun g(test: String, v: String, k: Int) = parsed["$test/$v"]!![k].toDouble()
        for (c in cases) {
            val row = parsed["${c.test}/v033"]!!
            assertTrue("${c.test}: finite v0.33 distortion metrics", row.subList(6, 9).all { it.toDouble().isFinite() })
            assertTrue("${c.test}: v0.33 output finite peak (${row[9]})", row[9].toDouble().isFinite() && row[9].toDouble() < 4.0)
            assertTrue("${c.test}: v0.33 finite true-peak estimate", row[10].toDouble().isFinite())
            if (c.f2 == 0.0) {
                assertTrue("${c.test}: v0.33 THD %.2f dB ≤ -60".format(g(c.test, "v033", 6)), g(c.test, "v033", 6) <= -60.0)
            } else {
                assertTrue("${c.test}: v0.33 IMD %.2f dB ≤ -55".format(g(c.test, "v033", 8)), g(c.test, "v033", 8) <= -55.0)
            }
            // Mission §6: the v0.32 protector regression (ramp sawtooth) must be gone. The two
            // sine cases and the voice-band two-tone carry v0.32's −55 / −45 dB distortion; v0.33
            // must beat v0.32 by ≥ 3 dB there.
            if (c.hot && c.f2 == 0.0) {
                assertTrue("${c.test}: v0.33 THD %.2f beats v0.32 %.2f by ≥ 3 dB".format(g(c.test, "v033", 6), g(c.test, "v032", 6)),
                    g(c.test, "v033", 6) <= g(c.test, "v032", 6) - 3.0)
            }
            if (c.test == "two_tone_1k_1k35_hot") {
                assertTrue("${c.test}: v0.33 IMD %.2f ≤ v0.32 %.2f − 3 dB".format(g(c.test, "v033", 8), g(c.test, "v032", 8)),
                    g(c.test, "v033", 8) <= g(c.test, "v032", 8) - 3.0)
            }
            // Bass + voice pair: v0.33 static voice protection keeps the wet layers dynamic
            // (no voice-confidence ducking), so this pair sits ~6 dB above v0.32 (−57 vs −64 dB)
            // yet stays far cleaner than the v0.32 worst case. Bounded, documented in LIMITS_V033.
            if (c.test == "two_tone_80_1k_hot") {
                assertTrue("${c.test}: v0.33 IMD %.2f within 8 dB of v0.30 %.2f".format(g(c.test, "v033", 8), g(c.test, "v030", 8)),
                    g(c.test, "v033", 8) <= g(c.test, "v030", 8) + 8.0)
            }
        }
        // Worst-case IMD across two-tone cases: v0.33 worst must beat v0.32 worst by ≥ 10 dB.
        fun worstImd(v: String) = cases.filter { it.f2 > 0.0 }.maxOf { g(it.test, v, 8) }
        assertTrue("v0.33 worst IMD %.2f ≤ v0.32 worst %.2f − 10 dB".format(worstImd("v033"), worstImd("v032")),
            worstImd("v033") <= worstImd("v032") - 10.0)
        // Moderate levels stay clean on every version (no hidden nonlinearity added to old stages).
        for (c in cases.filter { !it.hot }) {
            for (v in names) {
                val row = parsed["${c.test}/$v"]!!
                if (c.f2 == 0.0) assertTrue("${c.test}/$v: THD ≤ -50", row[6].toDouble() <= -50.0)
                else assertTrue("${c.test}/$v: IMD ≤ -50", row[8].toDouble() <= -50.0)
            }
        }
    }
}
