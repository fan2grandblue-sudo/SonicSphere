package com.sonicsphere.core.engine

import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.7.1 objective comparison of the five spatial modes (3D, 4D, 8D, 16D,
 * 360) on the SAME signals, mono and stereo. Measures stereo separation
 * (side/mid), L/R balance motion, centre stability, difference between modes,
 * limiter headroom, mono compatibility and click-free mode switching.
 *
 * These are numerical measurements of a stereo binaural approximation (HRTF-lite);
 * they do not replace a listening test. Numbers are printed for
 * docs/SPATIAL_VALIDATION_V071.md.
 */
class SpatialValidationTest {

    companion object {
        const val SR = 48000
        const val BLOCK = 256
        const val SECONDS = 2
        const val N = SR * SECONDS
        const val FROM = SR / 2
        val MODES = listOf(
            ModeId.SPATIAL_3D, ModeId.MOTION_4D, ModeId.ORBIT_8D,
            ModeId.MULTILAYER_16D, ModeId.IMMERSIVE_360,
        )
        const val STEREO_AMP = 0.40f
        const val MONO_AMP = 0.80f
    }

    private fun params(id: ModeId) = EngineParams(layers = Modes.spec(id).layers, bypass = false, limiterCeiling = 0.97f, limiterReleaseMs = 140f)

    private fun render(params: EngineParams, l: FloatArray, r: FloatArray): Pair<FloatArray, FloatArray> {
        val e = EngineCore(SR)
        e.setParams(params)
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

    /** Stereo test signal: two different tones L/R + shared bass + air (real stereo content). */
    private fun stereoSignal(): Pair<FloatArray, FloatArray> {
        val rnd = Random(2026071)
        val l = FloatArray(N) { i ->
            val t = i.toDouble() / SR
            (STEREO_AMP * (0.60 * sin(2 * PI * 330 * t) + 0.22 * sin(2 * PI * 100 * t) + 0.12 * sin(2 * PI * 1400 * t) + 0.06 * sin(2 * PI * 9000 * t)) + 0.01 * (rnd.nextDouble() * 2 - 1)).toFloat()
        }
        val r = FloatArray(N) { i ->
            val t = i.toDouble() / SR
            (STEREO_AMP * (0.55 * sin(2 * PI * 550 * t + 0.6) + 0.22 * sin(2 * PI * 100 * t) + 0.15 * sin(2 * PI * 2100 * t) + 0.08 * sin(2 * PI * 9000 * t + 0.2)) + 0.01 * (rnd.nextDouble() * 2 - 1)).toFloat()
        }
        return Pair(l, r)
    }

    /** Mono test signal: one 440 Hz tone in both channels (identical content). */
    private fun monoSignal(): Pair<FloatArray, FloatArray> {
        val s = FloatArray(N) { i -> (MONO_AMP * 0.5 * sin(2.0 * PI * 440.0 * i / SR)).toFloat() }
        return Pair(s, s.copyOf())
    }

    private fun peak(l: FloatArray, r: FloatArray): Float {
        var p = 0f
        for (i in l.indices) { p = max(p, abs(l[i])); p = max(p, abs(r[i])) }
        return p
    }

    private fun rms(l: FloatArray, r: FloatArray, from: Int = FROM, to: Int = N): Double {
        var acc = 0.0
        for (i in from until to) acc += l[i].toDouble() * l[i] + r[i].toDouble() * r[i]
        return sqrt(acc / (2.0 * (to - from)))
    }

    /** Side/mid RMS ratio over the analysis window (0 = mono, 1 = full wide). */
    private fun sideMid(l: FloatArray, r: FloatArray): Double {
        var side = 0.0; var mid = 0.0
        for (i in FROM until N) {
            val m = 0.5 * (l[i] + r[i]); val s = 0.5 * (l[i] - r[i])
            mid += m * m; side += s * s
        }
        return sqrt(side / max(mid, 1e-18))
    }

    private data class BalanceStats(val mean: Double, val variance: Double, val min: Double, val max: Double)

    /** L/R energy balance per 100 ms window, as rmsR / (rmsL + rmsR). */
    private fun balance(l: FloatArray, r: FloatArray): BalanceStats {
        val win = SR / 10
        val values = ArrayList<Double>()
        var pos = FROM
        while (pos + win <= N) {
            var el = 0.0; var er = 0.0
            for (i in pos until pos + win) { el += l[i].toDouble() * l[i]; er += r[i].toDouble() * r[i] }
            val rl = sqrt(el); val rr = sqrt(er)
            values.add(rr / (rl + rr + 1e-12))
            pos += win
        }
        val mean = values.average()
        val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
        return BalanceStats(mean, variance, values.min(), values.max())
    }

    private fun meanAbsDiff(l1: FloatArray, r1: FloatArray, l2: FloatArray, r2: FloatArray): Double {
        var acc = 0.0
        for (i in FROM until N) acc += abs(l1[i] - l2[i]) + abs(r1[i] - r2[i])
        return acc / (2.0 * (N - FROM))
    }

    /**
     * Highest normalised correlation between the mono output mix and the mono input over
     * lags 0..192 samples (4 ms): the mandatory limiter adds a 64-sample look-ahead, so a
     * raw zero-lag correlation would measure phase delay, not compatibility.
     */
    private fun monoCorrelation(l: FloatArray, r: FloatArray, monoIn: FloatArray): Double {
        var best = -1.0
        for (lag in 0..192) {
            var xy = 0.0; var xx = 0.0; var yy = 0.0
            for (i in FROM until N - lag) {
                val x = 0.5 * (l[i + lag] + r[i + lag]); val y = monoIn[i]
                xy += x * y; xx += x * x; yy += y * y
            }
            val c = xy / sqrt(max(xx * yy, 1e-18))
            if (c > best) best = c
        }
        return best
    }

    @Test
    fun sameSignalComparisonTableMonoAndStereo() {
        val stereo = stereoSignal()
        val mono = monoSignal()
        val bypass = render(EngineParams(bypass = true), stereo.first, stereo.second)
        val bypassBal = balance(bypass.first, bypass.second)
        val bypassInRms = rms(stereo.first, stereo.second, 0, N)

        println("[spatial] stereo input rms=${"%.4f".format(bypassInRms)} balance mean=${"%.3f".format(bypassBal.mean)} variance=${"%.5f".format(bypassBal.variance)} side/mid=${"%.3f".format(sideMid(stereo.first, stereo.second))}")
        println("[spatial] | mode | gain dB | peak | side/mid stereo | balance mean | balance var | balance range | mono corr | mono side/mid |")
        for (id in MODES) {
            val p = params(id)
            val (sl, sr) = render(p, stereo.first, stereo.second)
            val (ml, mr) = render(p, mono.first, mono.second)
            assertTrue("$id stereo finite", sl.all { it.isFinite() } && sr.all { it.isFinite() })
            assertTrue("$id mono finite", ml.all { it.isFinite() } && mr.all { it.isFinite() })
            val bal = balance(sl, sr)
            val gain = 20.0 * kotlin.math.log10(rms(sl, sr, 0, N) / bypassInRms)
            println(
                "[spatial] | $id | ${"%.2f".format(gain)} | ${"%.3f".format(max(peak(sl, sr), peak(ml, mr)))} | " +
                    "${"%.3f".format(sideMid(sl, sr))} | ${"%.3f".format(bal.mean)} | ${"%.5f".format(bal.variance)} | " +
                    "${"%.3f".format(bal.max - bal.min)} | ${"%.3f".format(monoCorrelation(ml, mr, mono.first))} | ${"%.3f".format(sideMid(ml, mr))} |"
            )
        }
    }

    @Test
    fun allModesAreStableAudibleAndNeverSaturateOnMonoOrStereo() {
        val stereo = stereoSignal()
        val mono = monoSignal()
        for (id in MODES) {
            val p = params(id)
            for ((label, sig) in listOf("stereo" to stereo, "mono" to mono)) {
                val (l, r) = render(p, sig.first, sig.second)
                assertTrue("$id/$label finite", l.all { it.isFinite() } && r.all { it.isFinite() })
                val pk = peak(l, r)
                val outRms = rms(l, r)
                val (sl, sr) = render(EngineParams(bypass = true), sig.first, sig.second)
                val inRms = rms(sl, sr)
                val gain = 20.0 * kotlin.math.log10(outRms / inRms)
                println("[spatial] stability $id/$label: peak=$pk rms=$outRms gain=${"%.2f".format(gain)} dB")
                assertTrue("$id/$label peak must stay under the limiter ceiling + margin (was $pk)", pk <= 0.99f)
                assertTrue("$id/$label must remain audible (rms=$outRms)", outRms > 0.03)
                assertTrue("$id/$label gain must stay within -10..+8 dB (was ${"%.2f".format(gain)})", gain in -10.0..8.0)
            }
        }
    }

    @Test
    fun modesProduceMeasurablyDifferentOutputsOnTheSameStereoSignal() {
        val stereo = stereoSignal()
        val outputs = MODES.associateWith { id -> render(params(id), stereo.first, stereo.second) }
        for (i in MODES.indices) for (j in i + 1 until MODES.size) {
            val a = outputs.getValue(MODES[i]); val b = outputs.getValue(MODES[j])
            val diff = meanAbsDiff(a.first, a.second, b.first, b.second)
            println("[spatial] diff ${MODES[i]} vs ${MODES[j]}: meanAbsDiff=$diff")
            assertTrue("${MODES[i]} and ${MODES[j]} must differ measurably (meanAbsDiff=$diff)", diff > 0.002)
        }
        // 360 is the widest profile on stereo content; the orbiting modes move the balance.
        val (il, ir) = outputs.getValue(ModeId.IMMERSIVE_360)
        val (l3, r3) = outputs.getValue(ModeId.SPATIAL_3D)
        assertTrue("360 side/mid must exceed 3D side/mid", sideMid(il, ir) > sideMid(l3, r3))
        val v3 = balance(l3, r3).variance
        val v4 = balance(outputs.getValue(ModeId.MOTION_4D).first, outputs.getValue(ModeId.MOTION_4D).second).variance
        val v8 = balance(outputs.getValue(ModeId.ORBIT_8D).first, outputs.getValue(ModeId.ORBIT_8D).second).variance
        val v16 = balance(outputs.getValue(ModeId.MULTILAYER_16D).first, outputs.getValue(ModeId.MULTILAYER_16D).second).variance
        println("[spatial] balance variance: 3D=$v3 4D=$v4 8D=$v8 16D=$v16")
        // 3D and 360 are static (no slow balance motion); 4D/8D/16D move the image.
        assertTrue("4D must move more than 3D", v4 > v3 * 2.0 + 1e-5)
        assertTrue("16D must move more than 3D", v16 > v3 * 2.0 + 1e-5)
        assertTrue("8D must move more than 3D", v8 > v3 * 2.0 + 1e-5)
        assertTrue("8D orbit must move the balance across the 2 s window (variance=$v8)", v8 > 5e-5)
        // 8D and 4D use different trajectories/speeds: their balance motion differs.
        val relMotion = abs(v8 - v4) / max(v8, v4)
        assertTrue("8D and 4D must have different motion magnitudes (4D=$v4, 8D=$v8)", relMotion > 0.2)
    }

    @Test
    fun staticModesKeepTheCentreStableRelativeToTheInput() {
        val stereo = stereoSignal()
        val bypass = render(EngineParams(bypass = true), stereo.first, stereo.second)
        val ref = balance(bypass.first, bypass.second)
        for (id in listOf(ModeId.SPATIAL_3D, ModeId.IMMERSIVE_360)) {
            val (l, r) = render(params(id), stereo.first, stereo.second)
            val bal = balance(l, r)
            val offset = abs(bal.mean - ref.mean)
            println("[spatial] centre stability $id: mean=${"%.3f".format(bal.mean)} ref=${"%.3f".format(ref.mean)} offset=${"%.3f".format(offset)} variance=${"%.5f".format(bal.variance)}")
            assertTrue("$id must keep the centre stable (offset=$offset)", offset < 0.10)
            assertTrue("$id must not add large slow balance motion (variance=${bal.variance})", bal.variance < 0.002)
        }
    }

    @Test
    fun monoContentStaysIntelligibleAndCompatibleInEveryMode() {
        val mono = monoSignal()
        for (id in MODES) {
            val (l, r) = render(params(id), mono.first, mono.second)
            val corr = monoCorrelation(l, r, mono.first)
            println("[spatial] mono compatibility $id: correlation with input=$corr side/mid=${"%.3f".format(sideMid(l, r))}")
            assertTrue("$id mono output must correlate with the input (corr=$corr)", corr > 0.55)
            if (id == ModeId.SPATIAL_3D) {
                assertTrue("3D must preserve mono content with high correlation (corr=$corr)", corr > 0.9)
            }
        }
    }

    @Test
    fun switchingModeDuringPlaybackIsClickFree() {
        val n = SR * 7
        val inL = FloatArray(n) { i -> (0.25 * sin(2.0 * PI * 440.0 * i / SR)).toFloat() }
        val inR = FloatArray(n) { i -> (0.25 * sin(2.0 * PI * 550.0 * i / SR)).toFloat() }
        val e = EngineCore(SR)
        e.setParams(params(ModeId.SPATIAL_3D))
        val outL = FloatArray(n); val outR = FloatArray(n)
        val iL = FloatArray(BLOCK); val iR = FloatArray(BLOCK); val oL = FloatArray(BLOCK); val oR = FloatArray(BLOCK)
        val switchBlocks = intArrayOf(SR / BLOCK, 2 * SR / BLOCK, 3 * SR / BLOCK, 4 * SR / BLOCK, 5 * SR / BLOCK)
        val order = listOf(ModeId.MOTION_4D, ModeId.ORBIT_8D, ModeId.MULTILAYER_16D, ModeId.IMMERSIVE_360, ModeId.SPATIAL_3D)
        var nextSwitch = 0
        val blocks = n / BLOCK
        for (b in 0 until blocks) {
            if (nextSwitch < switchBlocks.size && b == switchBlocks[nextSwitch]) {
                e.setParams(params(order[nextSwitch]))
                nextSwitch++
            }
            System.arraycopy(inL, b * BLOCK, iL, 0, BLOCK); System.arraycopy(inR, b * BLOCK, iR, 0, BLOCK)
            e.render(iL, iR, oL, oR, BLOCK)
            System.arraycopy(oL, 0, outL, b * BLOCK, BLOCK); System.arraycopy(oR, 0, outR, b * BLOCK, BLOCK)
        }
        assertTrue("switch output finite", outL.all { it.isFinite() } && outR.all { it.isFinite() })
        val pk = peak(outL, outR)
        assertEquals("no sample may be lost during switches around 0.5 amplitude reference", true, outL.any { abs(it) > 0.01f })
        // Maximum sample-to-sample jump over the whole run, and around the switch points.
        var maxJump = 0f; var maxJumpAt = 0
        for (i in 1 until n) {
            val j = max(abs(outL[i] - outL[i - 1]), abs(outR[i] - outR[i - 1]))
            if (j > maxJump) { maxJump = j; maxJumpAt = i }
        }
        var switchMaxJump = 0f
        for (sb in switchBlocks) {
            val from = sb * BLOCK - 64
            val to = sb * BLOCK + BLOCK * 4
            for (i in max(1, from) until minOf(n, to)) {
                switchMaxJump = max(switchMaxJump, max(abs(outL[i] - outL[i - 1]), abs(outR[i] - outR[i - 1])))
            }
        }
        // A 550 Hz sine at 0.25 naturally steps by 2*pi*550/48000*0.25 ≈ 0.018 per sample.
        println("[spatial] mode switching: max jump=$maxJump at sample $maxJumpAt (${"%.3f".format(maxJumpAt.toDouble() / SR)} s), switch-zone max jump=$switchMaxJump, peak=$pk")
        assertTrue("peak must stay under 0.99 during switches (was $pk)", pk <= 0.99f)
        assertTrue("mode switches must not click: jump in switch zones=$switchMaxJump", switchMaxJump < 0.12f)
    }
}
