package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.spatial.SpatialPannerV024
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.24 — bench of the isolated elements (JVM, off-line):
 *  A. QC of the 59 sounds (levels, centroid, attack/release, WAV per new / reworked sound);
 *  B. static bench of the v0.24 panner (ILD, ITD, head shadow, distance, rear cue, mono compatibility);
 *  C. 14 spatial movements rendered by the real stage at 48 kHz (spatial on vs off), with WAVs;
 *  D. off-line performance of the audio render path at 48 kHz (render time per block, allocations, heap).
 *
 * Honest limits: JVM on a cloud VM, NOT a Pixel 6a, NOT Android 16, NOT real-time audio. Performance
 * numbers are indicative only; docs/PERFORMANCE_V024.md lists what remains to be measured on device.
 */
class V024BenchQcTest {
    private val sr = 48000
    private val docsDir = File(repoRoot(), "docs/measurements/v024")
    private val wavDir = File(docsDir, "wav")
    private val fullDir = File(repoRoot(), "app/build/reports/v024_ab/wav")

    private fun repoRoot(): File {
        var d: File? = File("").absoluteFile
        while (d != null) {
            if (File(d, "app/src/main/java").exists() && File(d, "docs").exists()) return d
            d = d.parentFile
        }
        return File("../").absoluteFile
    }

    private fun f(v: Double, d: Int = 2): String = String.format(Locale.US, "%.${d}f", v)
    private fun esc(s: String): String = if (s.contains(',') || s.contains('"')) "\"" + s.replace("\"", "\"\"") + "\"" else s
    private fun db(v: Double): Double = 20.0 * log10(v + 1e-12)
    private fun rms(a: FloatArray): Double { var s = 0.0; for (v in a) s += v.toDouble() * v; return sqrt(s / a.size.coerceAtLeast(1)) }
    private fun peak(a: FloatArray): Double { var p = 0.0; for (v in a) p = max(p, abs(v.toDouble())); return p }
    private fun rmsR(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var s = 0.0; for (i in from until to) s += l[i].toDouble() * l[i] + r[i].toDouble() * r[i]
        return sqrt(s / (2.0 * (to - from).coerceAtLeast(1)))
    }
    private fun bal(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var sl = 0.0; var sr2 = 0.0
        for (i in from until to) { sl += l[i].toDouble() * l[i]; sr2 += r[i].toDouble() * r[i] }
        return 10.0 * log10((sl + 1e-20) / (sr2 + 1e-20))
    }
    private fun sidePct(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var side = 0.0; var tot = 0.0
        for (i in from until to) { val a = l[i].toDouble(); val b = r[i].toDouble(); val dd = (a - b) * 0.5; side += dd * dd; tot += a * a + b * b }
        return if (tot > 1e-20) 100.0 * side / tot else 0.0
    }
    private fun corr(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var sl = 0.0; var sr2 = 0.0; var slr = 0.0
        for (i in from until to) { sl += l[i].toDouble() * l[i]; sr2 += r[i].toDouble() * r[i]; slr += l[i].toDouble() * r[i] }
        return slr / sqrt(sl * sr2 + 1e-20)
    }

    private fun writeWavStereo(file: File, l: FloatArray, r: FloatArray, rate: Int, from: Int = 0, to: Int = l.size, gain: Float = 1f) {
        file.parentFile?.mkdirs()
        val frames = to - from
        val bytes = 44 + frames * 4
        BufferedOutputStream(FileOutputStream(file)).use { out ->
            fun le32(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF); out.write((v shr 16) and 0xFF); out.write((v shr 24) and 0xFF) }
            fun le16(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF) }
            out.write("RIFF".toByteArray()); le32(bytes - 8); out.write("WAVE".toByteArray())
            out.write("fmt ".toByteArray()); le32(16); le16(1); le16(2); le32(rate); le32(rate * 4); le16(4); le16(16)
            out.write("data".toByteArray()); le32(frames * 4)
            val buf = ByteArray(frames * 4); var p = 0
            for (i in from until to) {
                val li = Math.round((l[i] * gain).coerceIn(-0.9999f, 0.9999f) * 32767f)
                val ri = Math.round((r[i] * gain).coerceIn(-0.9999f, 0.9999f) * 32767f)
                buf[p++] = (li and 0xFF).toByte(); buf[p++] = ((li shr 8) and 0xFF).toByte()
                buf[p++] = (ri and 0xFF).toByte(); buf[p++] = ((ri shr 8) and 0xFF).toByte()
            }
            out.write(buf)
        }
    }

    private fun writeWavMono(file: File, a: FloatArray, rate: Int, gain: Float = 1f) {
        file.parentFile?.mkdirs()
        val frames = a.size
        val bytes = 44 + frames * 2
        BufferedOutputStream(FileOutputStream(file)).use { out ->
            fun le32(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF); out.write((v shr 16) and 0xFF); out.write((v shr 24) and 0xFF) }
            fun le16(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF) }
            out.write("RIFF".toByteArray()); le32(bytes - 8); out.write("WAVE".toByteArray())
            out.write("fmt ".toByteArray()); le32(16); le16(1); le16(1); le32(rate); le32(rate * 2); le16(2); le16(16)
            out.write("data".toByteArray()); le32(frames * 2)
            val buf = ByteArray(frames * 2); var p = 0
            for (i in 0 until frames) {
                val li = Math.round((a[i] * gain).coerceIn(-0.9999f, 0.9999f) * 32767f)
                buf[p++] = (li and 0xFF).toByte(); buf[p++] = ((li shr 8) and 0xFF).toByte()
            }
            out.write(buf)
        }
    }

    private fun renderSoundMono(sound: StageSound, rate: Int, seed: Int = 7): FloatArray {
        val n = (sound.durationSec * rate).toInt()
        val out = FloatArray(n)
        val st = VoiceState().also { it.reset(seed) }
        for (i in 0 until n) out[i] = VoiceSynth.sample(sound, i.toFloat() / rate, st, rate)
        return out
    }

    private fun centroid(a: FloatArray, rate: Int): Double {
        val n = min(4096, a.size)
        val start = max(0, a.size / 2 - n / 2)
        var num = 0.0; var den = 0.0
        for (k in 1 until n / 2) {
            var re = 0.0; var im = 0.0
            val w = 2.0 * PI * k / n
            for (i in 0 until n) { val v = a[start + i].toDouble(); re += v * cos(w * i); im -= v * sin(w * i) }
            val mag = sqrt(re * re + im * im)
            num += mag * (k.toDouble() * rate / n); den += mag
        }
        return if (den > 1e-12) num / den else 0.0
    }

    private val newIds = setOf(
        "water_plop_deep", "water_ripple", "rain_on_leaves", "wind_in_leaves", "gentle_waves", "ethereal_halo", "air_veil",
        "suspended_resonance", "celestial_texture", "glass_harp", "crystal_notes", "ethereal_piano", "deep_pulses",
        "atmospheric_arp", "subtle_glitch", "deep_resonance", "cinematic_end", "orbital_resonance", "spherical_propagation",
        "diffuse_cloud",
    )
    private val reworkedIds = setOf("water_drop", "rain_fine", "waves_calm", "wind_light", "mist", "glass_resonance")

    // ================================================================== A. sounds QC

    @Test
    fun benchSoundsQc() {
        wavDir.mkdirs()
        val qcDir = File(wavDir, "sounds").apply { mkdirs() }
        val rows = ArrayList<List<String>>()
        var count = 0
        for (s in StageSound.entries) {
            val a = renderSoundMono(s, 48000)
            val pk = peak(a); val r = rms(a)
            val cent = centroid(a, 48000)
            val first48 = peak(a.copyOfRange(0, min(48, a.size))) / max(pk, 1e-9)
            val last6 = peak(a.copyOfRange(max(0, a.size - 288), a.size)) / max(pk, 1e-9)
            val tags = SoundMetadataV024.meta(s).tags.joinToString("+") { it.name }
            rows += listOf(
                s.id, esc(s.label), s.family.name, s.engine.name, "true", newIds.contains(s.id).toString(), reworkedIds.contains(s.id).toString(),
                f(s.durationSec.toDouble()), f(s.basePeak.toDouble()), f(s.reverbSend.toDouble()), f(db(pk)), f(db(r)), f(cent, 1),
                f(first48, 3), f(last6, 3), esc(tags), esc(s.role),
            )
            assertTrue("${s.id}: duration ${s.durationSec}", s.durationSec in 0.8f..7f)
            assertTrue("${s.id}: peak ${f(db(pk))} dBFS in range", pk in 0.02..0.998 && pk.isFinite())
            assertTrue("${s.id}: RMS ${f(db(r))} dBFS > -50", db(r) > -50.0)
            assertTrue("${s.id}: spectral centroid $cent Hz finite and > 20 Hz", cent.isFinite() && cent > 20.0)
            assertTrue("${s.id}: silent attack (first 48 samples ratio $first48 < 0.25)", first48 < 0.25)
            assertTrue("${s.id}: silent release (last 6 ms ratio $last6 < 0.20)", last6 < 0.20)
            count++
            // Listening QC WAV: mono 24 kHz 16-bit, normalised to -1.9 dBFS for easy comparison (levels are in the CSV).
            if (newIds.contains(s.id) || reworkedIds.contains(s.id)) {
                val a24 = renderSoundMono(s, 24000)
                val g = (0.8 / max(peak(a24), 1e-9)).toFloat()
                writeWavMono(File(qcDir, "qc_${s.id}.wav"), a24, 24000, g)
                if (newIds.contains(s.id)) assertTrue("QC WAV written for ${s.id}", File(qcDir, "qc_${s.id}.wav").length() > 20_000)
            }
        }
        assertEquals("59 sounds in the library", 59, count)
        val newCount = StageSound.entries.count { newIds.contains(it.id) }
        assertEquals("20 new v0.24 sounds", 20, newCount)
        val sb = StringBuilder()
        sb.append(
            listOf(
                "id", "label", "family", "engine", "metadata_present", "new_v024", "engine_changed_vs_v023", "duration_s", "base_peak",
                "reverb_send", "measured_peak_dbfs", "measured_rms_dbfs", "spectral_centroid_hz", "first48_ratio", "last6ms_ratio", "tags", "role",
            ).joinToString(",")
        ).append('\n')
        for (r in rows) sb.append(r.joinToString(",")).append('\n')
        File(docsDir, "sounds_v024.csv").writeText(sb.toString())
        println("V024_QC wrote ${rows.size} sound rows; QC WAVs -> ${qcDir.absolutePath}")
    }

    // ================================================================== B. static panner bench

    private fun noise(n: Int, seed: Long): FloatArray {
        val out = FloatArray(n)
        var rng = seed * 6364136223846793005L + 1442695040888963407L
        var lp = 0.0
        for (i in 0 until n) {
            rng = rng * 6364136223846793005L + 1442695040888963407L
            val w = ((rng ushr 40) and 0xFFFFFF).toInt() / 8388608.0 - 1.0
            lp += (w - lp) * 0.25
            out[i] = (lp * 0.5).toFloat()
        }
        return out
    }

    private fun tone(freq: Double, n: Int): FloatArray = FloatArray(n) { (sin(2 * PI * freq * it / sr) * 0.4).toFloat() }

    /** Runs the panner at a static pose (last 70 % of the output measured) and returns L/R arrays. */
    private fun pannerStatic(x: Float, el: Float, dist: Float, rear: Float, spatial: Float, src: FloatArray): Pair<FloatArray, FloatArray> {
        val p = SpatialPannerV024(sr)
        val n = src.size
        val l = FloatArray(n); val r = FloatArray(n)
        val oL = FloatArray(256); val oR = FloatArray(256); val inB = FloatArray(256)
        var pos = 0
        while (pos < n) {
            val m = min(256, n - pos)
            System.arraycopy(src, pos, inB, 0, m)
            p.process(inB, oL, oR, m, x, el, dist, rear, spatial)
            for (i in 0 until m) { l[pos + i] = oL[i]; r[pos + i] = oR[i] }
            pos += m
        }
        return Pair(l, r)
    }

    /** ITD in microseconds (positive = left arrives later = source on the right). Cross-correlation, lags -70..70 samples. */
    private fun estimateItdUs(l: FloatArray, r: FloatArray, from: Int, to: Int): Double {
        var bestLag = 0; var best = -1e30
        for (lag in -70..70) {
            var s = 0.0
            val a = max(from, from - lag); val b = min(to, to - lag)
            if (b - a < 2048) continue
            for (i in a until b) s += r[i].toDouble() * l[i + lag]
            if (s > best) { best = s; bestLag = lag }
        }
        // r[i] ~ l[i + lag] -> left lags by +lag samples -> positive = source on the right.
        return bestLag * 1e6 / sr
    }

    @Test
    fun benchPannerStaticIldItdShadowDistanceRear() {
        val out = ArrayList<List<String>>()
        val n = (1.5 * sr).toInt()
        val from = (0.45 * sr).toInt(); val to = n
        val noiseSrc = noise(n, 11)
        val white = FloatArray(n) { val i = it; (((i * 2654435761L) ushr 16) and 0x7FFF).toFloat() / 32768f - 0.5f }

        fun runCase(name: String, x: Float, el: Float, dist: Float, rear: Float, spatial: Float, src: FloatArray, hfDelta: Double = Double.NaN) {
            val (l, r) = pannerStatic(x, el, dist, rear, spatial, src)
            val ild = bal(l, r, from, to)
            val itd = estimateItdUs(l, r, from, to)
            val level = db(rmsR(l, r, from, to))
            val c = corr(l, r, from, to)
            // mono compatibility: energy of (L+R)/2 relative to the mean channel energy.
            var em = 0.0; var et = 0.0
            for (i in from until to) { val m = (l[i] + r[i]) * 0.5; em += m.toDouble() * m; et += l[i].toDouble() * l[i] + r[i].toDouble() * r[i] }
            val monoLoss = 10.0 * log10(((2.0 * em) + 1e-20) / (et + 1e-20))
            out += listOf(name, f(x.toDouble(), 2), f(el.toDouble(), 2), f(dist.toDouble(), 2), f(rear.toDouble(), 2), f(spatial.toDouble(), 2),
                f(ild), f(itd, 1), f(level), f(hfDelta, 2), f(c, 4), f(monoLoss, 2), f(sidePct(l, r, from, to), 2))
            println("V024_PANNER $name x=$x dist=$dist rear=$rear spatial=$spatial ild=${f(ild)} itd_us=${f(itd, 1)} level=${f(level)} corr=${f(c, 3)}")
        }
        // Static lateral sweep (broad-band noise, distance 0).
        for (x in floatArrayOf(-1f, -0.75f, -0.5f, -0.25f, 0f, 0.25f, 0.5f, 0.75f, 1f)) runCase("lateral", x, 0f, 0f, 0f, 1f, noiseSrc)
        // Distance sweep at centre.
        for (d in floatArrayOf(0f, 0.5f, 1f)) runCase("distance", 0f, 0f, d, 0f, 1f, noiseSrc)
        // Head shadow: far-ear ILD at 300 Hz vs 6 kHz for x = +1 compared with x = 0.
        val (l0a, r0a) = pannerStatic(0f, 0f, 0f, 0f, 1f, tone(300.0, n)); val (l0b, r0b) = pannerStatic(0f, 0f, 0f, 0f, 1f, tone(6000.0, n))
        val (l1a, r1a) = pannerStatic(1f, 0f, 0f, 0f, 1f, tone(300.0, n)); val (l1b, r1b) = pannerStatic(1f, 0f, 0f, 0f, 1f, tone(6000.0, n))
        val ild300 = bal(l1a, r1a, from, to) - bal(l0a, r0a, from, to)
        val ild6000 = bal(l1b, r1b, from, to) - bal(l0b, r0b, from, to)
        runCase("shadow_300hz", 1f, 0f, 0f, 0f, 1f, tone(300.0, n), ild300)
        runCase("shadow_6000hz", 1f, 0f, 0f, 0f, 1f, tone(6000.0, n), ild6000)
        // Rear cue at a lateral position and elevation cue.
        runCase("rear_front", 0.6f, 0f, 0.25f, 0f, 1f, noiseSrc)
        runCase("rear_back", 0.6f, 0f, 0.25f, 1f, 1f, noiseSrc)
        runCase("elev_up", 0f, 1f, 0.1f, 0f, 1f, white)
        runCase("elev_down", 0f, -1f, 0.1f, 0f, 1f, white)
        // Spatialization disabled = exact mono copy.
        runCase("spatial_off", 1f, 1f, 1f, 1f, 0f, noiseSrc)

        val sb = StringBuilder()
        sb.append(listOf("case", "x", "elevation", "distance", "rear", "spatial", "ild_db", "itd_us", "level_db", "hf_shadow_delta_db", "corr_lr", "mono_loss_db", "side_pct").joinToString(",")).append('\n')
        for (r in out) sb.append(r.joinToString(",")).append('\n')
        docsDir.mkdirs()
        File(docsDir, "panner_v024.csv").writeText(sb.toString())

        // Assertions read from the measured rows.
        fun row(name: String, x: String): List<String> = out.first { it[0] == name && it[1] == x }
        assertTrue("x=+1: strong ILD toward the right ear (${row("lateral", "1.00")[6]} dB <= -6)", row("lateral", "1.00")[6].toDouble() <= -6.0)
        assertTrue("x=-1: strong ILD toward the left ear (${row("lateral", "-1.00")[6]} dB >= 6)", row("lateral", "-1.00")[6].toDouble() >= 6.0)
        assertTrue("x=+1: left ear really lags (ITD ${row("lateral", "1.00")[7]} us > 300)", row("lateral", "1.00")[7].toDouble() > 300.0)
        assertTrue("x=-1: right ear really lags (ITD ${row("lateral", "-1.00")[7]} us < -300)", row("lateral", "-1.00")[7].toDouble() < -300.0)
        assertTrue("x=0: no ITD (${row("lateral", "0.00")[7]} us)", abs(row("lateral", "0.00")[7].toDouble()) <= 30.0)
        assertTrue("x=0: centred balance (${row("lateral", "0.00")[6]} dB)", abs(row("lateral", "0.00")[6].toDouble()) <= 0.3)
        assertTrue("ILD grows monotonically from x=-1 to x=+1", (0..8).map { out[it][6].toDouble() }.zipWithNext().all { (a, b) -> b <= a + 1e-6 })
        val d0 = out.first { it[0] == "distance" && it[3] == "0.00" }[8].toDouble()
        val d1 = out.first { it[0] == "distance" && it[3] == "1.00" }[8].toDouble()
        // -11 dB of distance gain + air absorption (17 kHz -> 2.2 kHz): about -13.7 dB on broadband noise.
        assertTrue("distance 1 is 10-15 dB below distance 0 (${f(d1 - d0)} dB: -11 dB gain + air filter)", (d1 - d0) in -15.0..-10.0)
        assertTrue("head shadow: 6 kHz far ear attenuated more than 300 Hz ($ild6000 vs $ild300 dB)", ild6000 < ild300 - 6.0)
        val rf = out.first { it[0] == "rear_front" }; val rb = out.first { it[0] == "rear_back" }
        assertTrue("rear cue changes the inter-channel correlation (${rf[10]} -> ${rb[10]})", abs(rf[10].toDouble() - rb[10].toDouble()) > 0.01)
        val offRow = out.first { it[0] == "spatial_off" }
        assertTrue("spatial=0: exact mono copy (ILD ${offRow[6]} dB, ITD ${offRow[7]} us, corr ${offRow[10]})", abs(offRow[6].toDouble()) <= 1e-6 && abs(offRow[7].toDouble()) <= 1e-6 && offRow[10].toDouble() >= 0.99999)
        println("V024_PANNER shadow_300=${f(ild300)} dB shadow_6000=${f(ild6000)} dB distance_1=${f(d1 - d0)} dB")
    }

    // ================================================================== C. spatial movements (real stage, 48 kHz)

    private class MoveCase(val movement: StageMovement, val sound: StageSound)

    @Test
    fun benchSpatialMovementsOnOffAt48k() {
        wavDir.mkdirs()
        val spatialWavDir = File(fullDir, "spatial").apply { mkdirs() }
        val rows = ArrayList<List<String>>()
        val cases = listOf(
            MoveCase(StageMovement.LEFT_TO_RIGHT, StageSound.WHOOSH),
            MoveCase(StageMovement.RIGHT_TO_LEFT, StageSound.WHOOSH),
            MoveCase(StageMovement.CIRCULAR_PROPAGATION, StageSound.GENTLE_WAVES),
            MoveCase(StageMovement.STONE_IN_WATER, StageSound.WATER_RIPPLE),
            MoveCase(StageMovement.EXPANDING_RING, StageSound.WATER_DROP),
            MoveCase(StageMovement.CONVERGENCE_SPIRAL, StageSound.CINEMATIC_SWELL),
            MoveCase(StageMovement.SPHERE_FRONT_TO_BACK, StageSound.CRYSTAL_DROP),
            MoveCase(StageMovement.SPHERE_BACK_TO_FRONT, StageSound.ETHEREAL_HALO),
            MoveCase(StageMovement.SURROUND_SWEEP, StageSound.BOWED_STRINGS),
            MoveCase(StageMovement.SPIRAL_OUT, StageSound.ATMOSPHERIC_VEIL),
            MoveCase(StageMovement.NEAR_TO_FAR, StageSound.SOFT_PULSES),
            MoveCase(StageMovement.FAR_TO_NEAR, StageSound.GLASS_RESONANCE),
            MoveCase(StageMovement.HORIZONTAL_ORBIT, StageSound.ORBITAL_RESONANCE),
            MoveCase(StageMovement.DEPTH_ORBIT, StageSound.DEEP_PULSES),
        )
        // Solo bus simulation: music = steady pad at 0.22 peak, real EngineCore v0.24 (48 kHz, block 256).
        val durSec = 9.5
        val total = (durSec * sr).toInt()
        val musicL = FloatArray(total) { (0.08 * sin(2 * PI * 110 * it / sr) + 0.05 * sin(2 * PI * 164.8 * it / sr) + 0.03 * sin(2 * PI * 220 * it / sr)).toFloat() }
        val musicR = FloatArray(total) { (0.08 * sin(2 * PI * 110 * it / sr + 0.3) + 0.05 * sin(2 * PI * 164.8 * it / sr) + 0.03 * sin(2 * PI * 261.6 * it / sr)).toFloat() }

        class Res(val l: FloatArray, val r: FloatArray, val start: Int, val dryEnd: Int, val applied: Double, val swingTel: Double, val excTel: Double, val energyTel: Double, val ildTel: Double, val tail: Double, val peak: Double)

        fun runCue(c: MoveCase, spatialGain: Float): Res {
            val engine = EngineCore(sr)
            engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
            engine.setStage(true, AtmosphereStyle.CINEMATIC)
            engine.setStageSolo(true)
            val block = 256
            val outL = FloatArray(total); val outR = FloatArray(total)
            val iL = FloatArray(block); val iR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
            val trigBlock = ((0.2 * sr) / block).toInt()
            var startSample = -1
            var appliedSum = 0.0; var appliedN = 0
            var swingMax = 0.0; var excMax = 0.0; var energySum = 0.0; var energyN = 0; var ildMax = 0.0
            val blocks = total / block
            for (b in 0 until blocks) {
                if (b == trigBlock) {
                    engine.triggerStageCue(c.sound.ordinal, c.movement.ordinal, 1.0f, 0.37f, 42, spatialGain)
                    startSample = b * block
                }
                System.arraycopy(musicL, b * block, iL, 0, block); System.arraycopy(musicR, b * block, iR, 0, block)
                engine.render(iL, iR, oL, oR, block)
                System.arraycopy(oL, 0, outL, b * block, block); System.arraycopy(oR, 0, outR, b * block, block)
                if (b >= trigBlock) {
                    if (engine.telemetry.stageBedRms > 1e-6f) {
                        appliedSum += engine.stageSpatialGainApplied().toDouble(); appliedN++
                        energySum += engine.stageSpatialEnergyPct().toDouble(); energyN++
                        if (engine.stagePanSwing() > swingMax) swingMax = engine.stagePanSwing().toDouble()
                        if (engine.stageExcursion() > excMax) excMax = engine.stageExcursion().toDouble()
                        if (engine.stageMaxIldDb() > ildMax) ildMax = engine.stageMaxIldDb().toDouble()
                    }
                }
            }
            val dryEnd = min(total, startSample + (c.sound.durationSec * sr).toInt())
            var lastAud = -1
            for (i in total - 1 downTo 0) {
                if (abs(outL[i]) > 3.16e-4f || abs(outR[i]) > 3.16e-4f) { lastAud = i; break }
            }
            val tail = if (lastAud > dryEnd) (lastAud - dryEnd).toDouble() / sr else 0.0
            return Res(outL, outR, startSample, dryEnd, if (appliedN > 0) appliedSum / appliedN else 0.0, swingMax, excMax,
                if (energyN > 0) energySum / energyN else 0.0, ildMax, tail, max(peak(outL), peak(outR)))
        }

        for (c in cases) {
            val on = runCue(c, 1f)
            val off = runCue(c, 0f)
            val from = min(on.start + 1200, on.dryEnd - 10); val to = on.dryEnd
            val mid = from + (to - from) / 2
            val b1 = bal(on.l, on.r, from, mid); val b2 = bal(on.l, on.r, mid, to)
            val swing = b1 - b2
            // Windowed balance swing (10 windows over the dry cue): a first-half / second-half difference
            // cancels for non-monotonic trajectories (circle, surround sweep, orbit, spiral).
            fun winSwing(l: FloatArray, r: FloatArray, a0: Int, b0: Int, windows: Int = 10): Double {
                var mn = Double.MAX_VALUE; var mx = -Double.MAX_VALUE
                val w = max(1, (b0 - a0) / windows)
                var a = a0
                while (a < b0) {
                    val b = min(b0, a + w)
                    val v = bal(l, r, a, b)
                    if (v < mn) mn = v
                    if (v > mx) mx = v
                    a = b
                }
                return if (mx > mn && mn > -200.0) mx - mn else 0.0
            }
            val swingWin = winSwing(on.l, on.r, from, to)
            val latOn = sidePct(on.l, on.r, from, to); val latOff = sidePct(off.l, off.r, from, to)
            val b1o = bal(off.l, off.r, from, mid); val b2o = bal(off.l, off.r, mid, to)
            var diff = 0.0; var offE = 0.0; var onE = 0.0; var cross = 0.0; var maxStep = 0.0
            for (i in 0 until total) {
                val dl = on.l[i].toDouble() - off.l[i]; val dr = on.r[i].toDouble() - off.r[i]
                diff += dl * dl + dr * dr; offE += off.l[i].toDouble() * off.l[i] + off.r[i].toDouble() * off.r[i]
                onE += on.l[i].toDouble() * on.l[i] + on.r[i].toDouble() * on.r[i]; cross += on.l[i].toDouble() * off.l[i] + on.r[i].toDouble() * off.r[i]
                if (i > 0) maxStep = max(maxStep, max(abs(on.l[i] - on.l[i - 1]).toDouble(), abs(on.r[i] - on.r[i - 1]).toDouble()))
            }
            val diffRel = 10.0 * log10((diff + 1e-20) / (offE + 1e-20))
            val corrOnOff = cross / sqrt(onE * offE + 1e-20)
            val rmsDb = db(rmsR(on.l, on.r, from, to))
            rows += listOf(
                c.movement.name, c.movement.family.name, c.sound.id, esc(c.movement.label),
                f(on.applied, 3), f(b1), f(b2), f(swing), f(swingWin), f(latOn), f(latOff), f(sidePct(on.l, on.r, from, to), 1), f(rmsDb),
                f(db(on.peak)), f(on.ildTel), f(on.swingTel, 3), f(on.excTel, 3), f(on.energyTel), f(on.tail), f(maxStep, 3),
                f(diffRel), f(corrOnOff, 4), f(off.applied, 3), f(b1o - b2o, 3), f(rmsR(off.l, off.r, from, to).let { db(it) }),
            )
            // Writes: full WAV in build dir; selected demos in docs/measurements/v024/wav/spatial.
            writeWavStereo(File(spatialWavDir, "${c.movement.name}_on.wav"), on.l, on.r, sr)
            writeWavStereo(File(spatialWavDir, "${c.movement.name}_off.wav"), off.l, off.r, sr)
            val docsSel = setOf("LEFT_TO_RIGHT", "STONE_IN_WATER", "CIRCULAR_PROPAGATION", "SPHERE_FRONT_TO_BACK", "CONVERGENCE_SPIRAL")
            if (docsSel.contains(c.movement.name)) {
                val clipFrom = max(0, on.start - (0.1 * sr).toInt())
                val clipTo = min(total, clipFrom + (5.0 * sr).toInt())
                writeWavStereo(File(spatialWavDir, "spatial_${c.movement.name.lowercase()}_on.wav"), on.l, on.r, sr, clipFrom, clipTo)
                if (c.movement.name == "LEFT_TO_RIGHT" || c.movement.name == "STONE_IN_WATER" || c.movement.name == "CIRCULAR_PROPAGATION") {
                    writeWavStereo(File(wavDir, "spatial_${c.movement.name.lowercase()}_off.wav"), off.l, off.r, sr, clipFrom, clipTo)
                }
                if (c.movement.name == "LEFT_TO_RIGHT" || c.movement.name == "STONE_IN_WATER" || c.movement.name == "CIRCULAR_PROPAGATION" || c.movement.name == "SPHERE_FRONT_TO_BACK" || c.movement.name == "CONVERGENCE_SPIRAL") {
                    writeWavStereo(File(wavDir, "spatial_${c.movement.name.lowercase()}_on.wav"), on.l, on.r, sr, clipFrom, clipTo)
                }
            }
            println("V024_MOVE ${c.movement.name} on=${f(on.applied, 3)} swing=${f(swing)} winSwing=${f(swingWin)} lat%On=${f(latOn)} lat%Off=${f(latOff)} diffRel=${f(diffRel)} corr=${f(corrOnOff, 4)} tail=${f(on.tail)} peak=${f(db(on.peak))}")
            // Assertions.
            assertTrue("${c.movement.name}: finite outputs and no clipping", on.peak.isFinite() && db(on.peak) <= -0.2)
            assertTrue("${c.movement.name}: spatial gain 1 really applied (${f(on.applied, 3)} > 0.85)", on.applied > 0.85)
            assertTrue("${c.movement.name}: spatial gain 0 applies nothing (${f(off.applied, 3)})", off.applied <= 0.001)
            // OFF: the dry path is an exact mono copy and telemetry reports no motion (applied 0, swing 0,
            // excursion 0). The shared stereo reverb (kept when spatialisation is off) can still leave an L/R
            // residual between the halves: measured from -5.2 dB (ORBITAL_RESONANCE, tonal cue with long
            // reverb) to +1.7 dB (CONVERGENCE_SPIRAL). It is reported in the CSV, not bounded here.
            assertTrue("${c.movement.name}: off applies no spatial gain and reports no motion (applied ${f(off.applied, 4)}, swing ${f(off.swingTel, 4)}, exc ${f(off.excTel, 4)})",
                off.applied <= 0.001 && off.swingTel <= 0.001 && off.excTel <= 0.001)
            assertTrue("${c.movement.name}: spatial on/off differs measurably (diff rel ${f(diffRel)} dB, corr ${f(corrOnOff, 4)})", diffRel > -40.0 && corrOnOff < 0.999)
            // ON never carries less lateral energy than the stereo reverb alone (it may be equal on a
            // diffuse water wash swept through the centre: SURROUND_SWEEP 10.71 % vs 10.46 %, measured).
            assertTrue("${c.movement.name}: spatialization does not reduce lateral energy (on ${f(latOn)} % vs off ${f(latOff)} %)", latOn >= latOff - 0.05)
            assertTrue("${c.movement.name}: reverb tail bounded (${f(on.tail)} s <= 9.0)", on.tail <= 9.0)
            assertTrue("${c.movement.name}: telemetry reports a real lateral excursion (${f(on.excTel, 3)} > 0.3)", on.excTel > 0.3)
            assertTrue("${c.movement.name}: telemetry ILD > 6 dB (${f(on.ildTel)} dB)", on.ildTel > 6.0)
            assertTrue("${c.movement.name}: cue stays below the stage ceiling 0.42 (peak ${f(db(on.peak))} <= -7.3 dBFS)", db(on.peak) <= -7.3)
            if (c.movement == StageMovement.LEFT_TO_RIGHT) assertTrue("LEFT_TO_RIGHT crosses on the bus (${f(b1)} -> ${f(b2)} dB)", b1 > 0.8 && b2 < -0.8)
            if (c.movement == StageMovement.RIGHT_TO_LEFT) assertTrue("RIGHT_TO_LEFT crosses on the bus (${f(b1)} -> ${f(b2)} dB)", b1 < -0.8 && b2 > 0.8)
            if (c.movement == StageMovement.CIRCULAR_PROPAGATION || c.movement == StageMovement.SURROUND_SWEEP || c.movement == StageMovement.HORIZONTAL_ORBIT) {
                assertTrue("${c.movement.name}: windowed balance swing really measured (${f(swingWin)} dB, >= 1.0)", swingWin >= 1.0)
            }
            assertTrue("${c.movement.name}: windowed balance swing measurable (${f(swingWin)} dB > 0.6)", swingWin > 0.6)
        }
        val sb = StringBuilder()
        sb.append(
            listOf(
                "movement", "family", "sound", "movement_label", "spatial_gain_applied", "dry_balance_first_db", "dry_balance_second_db", "dry_swing_db", "dry_windowed_balance_swing_db",
                "lateral_energy_pct_on", "lateral_energy_pct_off", "side_energy_pct_on", "dry_rms_dbfs", "peak_dbfs",
                "telemetry_max_ild_db", "telemetry_pan_swing", "telemetry_excursion", "telemetry_spatial_energy_pct", "reverb_tail_s", "max_step",
                "onoff_diff_rel_db", "onoff_corr", "off_spatial_gain_applied", "off_swing_db", "off_rms_dbfs",
            ).joinToString(",")
        ).append('\n')
        for (r in rows) sb.append(r.joinToString(",")).append('\n')
        File(docsDir, "spatial_movements.csv").writeText(sb.toString())
        println("V024_MOVE wrote ${rows.size} movement rows")
    }

    // ================================================================== D. performance (off-line JVM, indicative)

    @Test
    fun benchPerformanceOfflineJvm() {
        val block = 256
        val perfRows = ArrayList<List<String>>()
        val mxBean = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
        val tid = Thread.currentThread().id
        // The implementation class is not public: call through the public com.sun.management.ThreadMXBean interface.
        val allocM = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
        val cpuM = Class.forName("com.sun.management.ThreadMXBean").getMethod("getCurrentThreadCpuTime")
        val secs = 10.0
        val total = (secs * sr).toInt()
        val srcL = FloatArray(total) { i ->
            val t = i.toDouble() / sr
            (0.22 * sin(2 * PI * 110 * t) + 0.12 * sin(2 * PI * 220 * t) + 0.10 * sin(2 * PI * 55 * t) * (0.6 + 0.4 * sin(2 * PI * 2.0 * t)) + 0.05 * sin(2 * PI * 440 * t)).toFloat()
        }
        val srcR = FloatArray(total) { i ->
            val t = i.toDouble() / sr
            (0.22 * sin(2 * PI * 110 * t + 0.2) + 0.12 * sin(2 * PI * 226 * t) + 0.10 * sin(2 * PI * 55 * t) * (0.6 + 0.4 * sin(2 * PI * 2.0 * t)) + 0.04 * sin(2 * PI * 330 * t)).toFloat()
        }
        val cuePlan = listOf(
            Pair(StageSound.GENTLE_WAVES, StageMovement.STONE_IN_WATER), Pair(StageSound.WATER_RIPPLE, StageMovement.CIRCULAR_PROPAGATION),
            Pair(StageSound.CRYSTAL_DROP, StageMovement.EXPANDING_RING), Pair(StageSound.ETHEREAL_HALO, StageMovement.SPHERE_FRONT_TO_BACK),
            Pair(StageSound.SOFT_PULSES, StageMovement.HORIZONTAL_ORBIT), Pair(StageSound.BOWED_STRINGS, StageMovement.SURROUND_SWEEP),
        )

        fun run(name: String, style: AtmosphereStyle?, withCues: Boolean, cueEveryBlocks: Int, context: String) {
            val engine = EngineCore(sr)
            engine.setParams(EngineParams(layers = emptyList(), bypass = false, masterGainDb = 0f, masterIntensity = 1f, limiterCeiling = 0.97f))
            if (style != null) engine.setStage(true, style)
            val iL = FloatArray(block); val iR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
            // Warm-up (JIT, class loading) WITH cues on the stage path: otherwise VoiceSynth / panner /
            // reverb get JIT-compiled during the measurement and the first seconds show JIT spikes
            // (16-34 ms p99 measured with a cue-less warm-up), not the render cost.
            for (b in 0 until 400) {
                if (withCues && style != null && b % 45 == 10) {
                    val c = cuePlan[(b / 45) % cuePlan.size]
                    engine.triggerStageCue(c.first.ordinal, c.second.ordinal, 1.0f, 0.13f * (b % 7), 100 + b, 1f)
                }
                val pos = (b * block) % (total - block)
                System.arraycopy(srcL, pos, iL, 0, block); System.arraycopy(srcR, pos, iR, 0, block)
                engine.render(iL, iR, oL, oR, block)
            }
            val blocks = total / block
            val wall = DoubleArray(blocks)
            val a0 = allocM.invoke(mxBean, tid) as Long
            val c0 = cpuM.invoke(mxBean) as Long
            for (b in 0 until blocks) {
                if (withCues && style != null && b % cueEveryBlocks == 10) {
                    val c = cuePlan[(b / cueEveryBlocks) % cuePlan.size]
                    engine.triggerStageCue(c.first.ordinal, c.second.ordinal, 1.0f, 0.13f * (b % 7), 100 + b, 1f)
                }
                val pos = (b * block) % (total - block)
                System.arraycopy(srcL, pos, iL, 0, block); System.arraycopy(srcR, pos, iR, 0, block)
                val n0 = System.nanoTime()
                engine.render(iL, iR, oL, oR, block)
                wall[b] = (System.nanoTime() - n0) / 1000.0
            }
            // Aggregate CPU time of the whole measured loop: excludes host pre-emption. No CPU-time probe
            // inside the loop, because the reflective call itself allocated ~50 B/block and distorted the
            // allocation figure. Per-block CPU percentiles are therefore not reported.
            val avgC = ((cpuM.invoke(mxBean) as Long) - c0) / 1000.0 / blocks
            val allocSum = (allocM.invoke(mxBean, tid) as Long) - a0
            wall.sort()
            fun pct(a: DoubleArray, p: Double): Double = a[(p * (a.size - 1)).toInt()]
            val avgW = wall.average(); val p95W = pct(wall, 0.95); val p99W = pct(wall, 0.99)
            val budget = 1e6 * block / sr
            val allocPerBlock = allocSum.toDouble() / blocks
            perfRows += listOf(name, "wall_avg_us_per_block", f(avgW, 2), "us", context)
            perfRows += listOf(name, "wall_p95_us_per_block", f(p95W, 2), "us", context)
            perfRows += listOf(name, "wall_p99_us_per_block", f(p99W, 2), "us", context)
            perfRows += listOf(name, "wall_max_us_per_block", f(wall.last(), 2), "us", context)
            perfRows += listOf(name, "cpu_avg_per_block_us", f(avgC, 2), "us", "$context — temps CPU agrégé de la boucle mesurée (hors préemption de la VM)")
            perfRows += listOf(name, "alloc_bytes_per_block", f(allocPerBlock, 1), "bytes", context)
            perfRows += listOf(name, "block_budget_us", f(budget, 1), "us", context)
            perfRows += listOf(name, "blocks_measured", blocks.toString(), "blocks", context)
            perfRows += listOf(name, "cue_every_blocks", cueEveryBlocks.toString(), "blocks", context)
            perfRows += listOf(name, "voices_peak", engine.telemetry.stageActiveVoices.toString(), "voices", context)
            println("V024_PERF $name wallAvg=${f(avgW, 1)}us wallP95=${f(p95W, 1)} wallP99=${f(p99W, 1)} wallMax=${f(wall.last(), 1)} cpuAvg=${f(avgC, 1)} budget=${f(budget, 1)}us alloc=${f(allocPerBlock, 1)}B/block voices=${engine.telemetry.stageActiveVoices}")
            // CPU time excludes host pre-emption of the shared cloud VM; wall time is indicative only.
            assertTrue("$name: CPU render avg ${f(avgC, 1)} us well below the 5.33 ms block budget", avgC < budget * 0.5)
            assertTrue("$name: wall-clock render avg ${f(avgW, 1)} us below the block budget (wall p95/p99/max kept in the CSV: shared VM pauses)", avgW < budget)
            // Measured on this JVM: ~40 B/block for the stage-off reference path, ~300 B/block with the
            // DREAMSCAPE stage, ~550 B/block at 8 simultaneous voices. Not zero: documented as-is.
            assertTrue("$name: audio path allocates < 1024 B/block (${f(allocPerBlock, 1)} B)", allocPerBlock < 1024.0)
        }
        val ctx = "JVM hors ligne (VM cloud partagée), 48 kHz, bloc 256 échantillons (5,33 ms) — PAS une mesure Pixel 6a / Android 16"
        run("engine_render_stage_off_48k", null, false, 45, ctx)
        run("engine_render_cinematic_typical_48k", AtmosphereStyle.CINEMATIC, true, 320, "$ctx — 1 cue / 1,7 s (budget réalisateur : 12 cues / 20 s)")
        run("engine_render_cinematic_stress_48k", AtmosphereStyle.CINEMATIC, true, 45, "$ctx — stress : 1 cue / 0,24 s, 8 voix simultanées")
        run("engine_render_dreamscape_typical_48k", AtmosphereStyle.DREAMSCAPE, true, 300, "$ctx — 1 cue / 1,6 s (budget réalisateur : 14 cues / 20 s)")
        val rt = Runtime.getRuntime()
        perfRows += listOf("jvm_heap", "heap_used_mb", f((rt.totalMemory() - rt.freeMemory()) / 1048576.0, 1), "MB", ctx)
        perfRows += listOf("jvm_heap", "heap_max_mb", f(rt.maxMemory() / 1048576.0, 1), "MB", ctx)

        val sb = StringBuilder()
        sb.append(listOf("benchmark", "metric", "value", "unit", "context").joinToString(",")).append('\n')
        for (r in perfRows) sb.append(r.joinToString(",")).append('\n')
        docsDir.mkdirs()
        File(docsDir, "performance_v024.csv").writeText(sb.toString())
        println("V024_PERF wrote ${perfRows.size} rows")
    }
}
