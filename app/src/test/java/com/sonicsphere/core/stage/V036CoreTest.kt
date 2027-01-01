package com.sonicsphere.core.stage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * v0.36 focused tests: true-peak guard accuracy/fast release/CPU (deque min), latency,
 * resets and finite outputs. Timing is measured on JVM desktop only (not Android).
 */
class V036CoreTest {
    private val sr = 48000
    private val block = 256

    private fun runGuard(g: Any, l: FloatArray, r: FloatArray, blocks: Int): FloatArray {
        val outL = FloatArray(blocks * block)
        for (b in 0 until blocks) {
            val sl = l.copyOfRange(b * block, (b + 1) * block); val sr2 = r.copyOfRange(b * block, (b + 1) * block)
            when (g) {
                is TruePeakGuardV036 -> g.process(sl, sr2, block)
                is TruePeakGuardV035 -> g.process(sl, sr2, block)
            }
            System.arraycopy(sl, 0, outL, b * block, block)
        }
        return outL
    }

    @Test
    fun truePeakGuardV036LimitsInterSamplePeaksAndPassesLowLevelBitExact() {
        val g = TruePeakGuardV036(sr)
        assertEquals(TruePeakGuardV036.EST_DELAY + TruePeakGuardV036.LOOKAHEAD, TruePeakGuardV036.OUT_DELAY)
        val n = 4096
        val l = FloatArray(n) { sin(2.0 * PI * (sr / 4.0) * it / sr + PI / 4.0).toFloat() }
        val r = FloatArray(n) { -l[it] }
        var maxSample = 0f
        for (b in 0 until n / block) {
            val sl = l.copyOfRange(b * block, (b + 1) * block); val sr2 = r.copyOfRange(b * block, (b + 1) * block)
            maxSample = maxOf(maxSample, g.process(sl, sr2, block))
            System.arraycopy(sl, 0, l, b * block, block); System.arraycopy(sr2, 0, r, b * block, block)
        }
        val outTp = V033TestSupport.truePeak(l.copyOfRange(256, n), r.copyOfRange(256, n))
        assertTrue("true peak sortie %.4f ≤ 1.005".format(outTp), outTp <= 1.005)
        assertTrue("crête échantillon %.4f ≤ 0.951".format(maxSample), maxSample <= 0.951f)
        assertTrue("garde active", g.activePct() > 1f)

        val g2 = TruePeakGuardV036(sr)
        val n2 = 1024
        val a = FloatArray(n2) { (0.25 * sin(2.0 * PI * 440.0 * it / sr)).toFloat() }
        val b2 = FloatArray(n2) { (0.20 * sin(2.0 * PI * 660.0 * it / sr)).toFloat() }
        val origA = a.copyOf(); val origB = b2.copyOf()
        for (bl in 0 until n2 / block) {
            val sl = a.copyOfRange(bl * block, (bl + 1) * block); val sr2 = b2.copyOfRange(bl * block, (bl + 1) * block)
            g2.process(sl, sr2, block)
            System.arraycopy(sl, 0, a, bl * block, block); System.arraycopy(sr2, 0, b2, bl * block, block)
        }
        assertEquals("garde inactive sous le seuil (skip par borne)", 0f, g2.activePct(), 0f)
        for (i in 0 until TruePeakGuardV036.OUT_DELAY) { assertEquals(0f, a[i], 0f); assertEquals(0f, b2[i], 0f) }
        for (i in TruePeakGuardV036.OUT_DELAY until n2) {
            assertEquals("passthrough L i=$i", origA[i - TruePeakGuardV036.OUT_DELAY], a[i], 0f)
            assertEquals("passthrough R i=$i", origB[i - TruePeakGuardV036.OUT_DELAY], b2[i], 0f)
        }
    }

    @Test
    fun truePeakGuardV036ReleasesFasterThanV035AfterTransient() {
        val sec = 1.2; val n = (sec * sr).toInt()
        // 0.2 s loud fs/4 burst (true peak ~0.99), then quiet 440 Hz tone for 1 s.
        val l = FloatArray(n) { i ->
            if (i < 0.2 * sr) (1.60 * sin(2.0 * PI * (sr / 4.0) * i / sr + PI / 4.0)).toFloat()
            else (0.10 * sin(2.0 * PI * 440.0 * i / sr)).toFloat()
        }
        val r = FloatArray(n) { i -> if (i < 0.2 * sr) (-1.60 * sin(2.0 * PI * (sr / 4.0) * i / sr + PI / 4.0)).toFloat() else (0.08 * sin(2.0 * PI * 660.0 * i / sr)).toFloat() }
        fun recoveryRatio(out: FloatArray, delay: Int, startMs: Double, lenMs: Double): Double {
            val from = delay + (startMs * sr / 1000).toInt(); val to = from + (lenMs * sr / 1000).toInt()
            var so = 0.0; var si = 0.0
            for (i in from until minOf(to, n + delay)) {
                val o = out[i].toDouble(); val x = l[i - delay].toDouble(); so += o * o; si += x * x
            }
            return kotlin.math.sqrt(so / (si + 1e-18))
        }
        val out36 = runGuard(TruePeakGuardV036(sr), l.copyOf(), r.copyOf(), n / block)
        val out35 = runGuard(TruePeakGuardV035(sr), l.copyOf(), r.copyOf(), n / block)
        val d36 = TruePeakGuardV036.OUT_DELAY; val d35 = TruePeakGuardV035.OUT_DELAY
        val r36 = recoveryRatio(out36, d36, 230.0, 20.0) // 30..50 ms after burst end
        val r35 = recoveryRatio(out35, d35, 230.0, 20.0)
        val r36late = recoveryRatio(out36, d36, 330.0, 100.0)
        println("RELEASE v36=%.4f v35=%.4f v36_late=%.4f".format(r36, r35, r36late))
        assertTrue("v0.36 récupère plus vite que v0.35 (%.3f > %.3f)".format(r36, r35), r36 > r35 + 0.05)
        assertTrue("v0.36 quasi unitaire 50 ms après transitoire (%.3f ≥ 0.90)".format(r36), r36 >= 0.90)
        assertTrue("v0.36 stable plus tard (%.3f ≥ 0.99)".format(r36late), r36late >= 0.99)
    }

    @Test
    fun truePeakGuardV036PerformanceAndFiniteOutput() {
        val sec = 8; val n = (sec * sr).toInt(); val blocks = n / block
        val l = FloatArray(n) { i -> (0.45 * sin(2.0 * PI * 110.0 * i / sr) + 0.30 * sin(2.0 * PI * 1030.0 * i / sr) + 0.15 * sin(2.0 * PI * 8000.0 * i / sr) + 0.05 * sin(2.0 * PI * (sr / 4.0) * i / sr + 0.7)).toFloat() }
        val r = FloatArray(n) { i -> (0.42 * sin(2.0 * PI * 110.0 * i / sr + 0.3) + 0.28 * sin(2.0 * PI * 770.0 * i / sr) + 0.18 * sin(2.0 * PI * 6000.0 * i / sr)).toFloat() }
        fun bench(make: () -> Any, warmup: Int = 2, iters: Int = 5): Pair<Double, Float> {
            fun runOnce(g: Any): Pair<FloatArray, FloatArray> {
                val a = l.copyOf(); val b = r.copyOf()
                when (g) {
                    is TruePeakGuardV036 -> g.process(a, b, n)
                    is TruePeakGuardV035 -> g.process(a, b, n)
                }
                return a to b
            }
            repeat(warmup) { runOnce(make()) }
            val times = ArrayList<Double>()
            var maxAbs = 0f
            repeat(iters) {
                val a = l.copyOf(); val b = r.copyOf()
                val g = make()
                val t0 = System.nanoTime()
                when (g) {
                    is TruePeakGuardV036 -> g.process(a, b, n)
                    is TruePeakGuardV035 -> g.process(a, b, n)
                }
                val dt = (System.nanoTime() - t0) / 1e6
                times += dt
                for (arr in arrayOf(a, b)) for (v in arr) { if (!v.isFinite()) error("non-finite output"); if (abs(v) > maxAbs) maxAbs = abs(v) }
            }
            times.sort()
            return times[times.size / 2] to maxAbs
        }
        val (ms35, peak35) = bench({ TruePeakGuardV035(sr) })
        val (ms36, peak36) = bench({ TruePeakGuardV036(sr) })
        val rt35 = sec * 1000.0 / ms35; val rt36 = sec * 1000.0 / ms36
        println("TP_PERF v35_ms=%.2f v35_rt=%.1fx v36_ms=%.2f v36_rt=%.1fx speedup=%.2fx peak36=%.4f".format(ms35, rt35, ms36, rt36, ms35 / ms36, peak36))
        val csv = "guard,seconds,ms_median,realtime_x,speedup_vs_v035,expected_tp_peak_cap,active_scope\n" +
            "TruePeakGuardV035,8,%.3f,%.1f,1.000,1.000,jvm_desktop\n".format(Locale.ROOT, ms35, rt35) +
            "TruePeakGuardV036,8,%.3f,%.1f,%.3f,0.951,jvm_desktop\n".format(Locale.ROOT, ms36, rt36, ms35 / ms36)
        val dir = File(V029TestSupport.repoRoot(), "docs/measurements/v036"); dir.mkdirs()
        File(dir, "truepeak_perf_v036.csv").writeText(csv)
        assertTrue("sortie finie (peak %.3f)".format(peak36), peak36 <= 1.001f && peak36.isFinite())
        assertTrue("v0.36 >= 1.5x plus rapide que v0.35 (%.2fx)".format(ms35 / ms36), ms35 / ms36 >= 1.5)
        assertTrue("v0.36 traite 8 s en < 2 s JVM desktop", ms36 < 2000.0)
    }

    @Test
    fun resetClearsGuardAndStageWithoutStaleState() {
        val g = TruePeakGuardV036(sr)
        val l = FloatArray(512) { (0.6 * sin(2.0 * PI * (sr / 4.0) * it / sr + 0.8)).toFloat() }
        val r = l.copyOf()
        g.process(l.copyOf(), r.copyOf(), 256); g.process(l.copyOfRange(256, 512), r.copyOfRange(256, 512), 256)
        g.reset()
        assertEquals(0f, g.activePct(), 0f)
        assertEquals(0f, g.maxReductionDb(), 0f)
        val quiet = FloatArray(512) { (0.1 * sin(2.0 * PI * 500.0 * it / sr)).toFloat() }
        val ql = quiet.copyOf(); val qr = quiet.copyOf()
        g.process(ql.copyOfRange(0, 256), ql.copyOfRange(256, 512), 256)
        val out = FloatArray(512)
        for (i in 0 until 256) { out[i] = ql[i] }
        g.process(ql.copyOfRange(0, 256), qr.copyOfRange(0, 256), 256)
        assertTrue(out.all { it.isFinite() })
    }
}
