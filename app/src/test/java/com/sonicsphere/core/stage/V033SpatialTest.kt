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
 * v0.33 — spatialisation bench (mission §3, §4, §5). Final-signal measures on real chain
 * renders, stage-level tests of circular movement, convergence/dispersion, simulated depth and
 * elevation, mode distinctness, and the pre-analysed Spatial Score path in v0.33.
 * No measured HRTF, no listening claim.
 */
class V033SpatialTest {
    private val sr = 48000
    private val block = 256
    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    private fun d33(
        style: AtmosphereStyle = AtmosphereStyle.CINEMATIC, forest: Float = 0.80f, wide: Float = 0.50f, airMix: Float = 0.25f,
        az: Float = 0f, azH: Float = 0f, azA: Float = 0f, dist: Float = 0.55f, elev: Float = 0.15f,
        width: Float = 0.88f, air: Float = 0.70f, refl: Float = 0.70f, rev: Float = -60f, side: Float = 5.5f,
    ) = SpatialDirectiveV033(
        style = style, active = true, orbitMix = forest, wideMix = wide, airMix = airMix,
        azimuth = az, azimuthHigh = azH, azimuthAir = azA, distance = dist, elevation = elev,
        width = width, air = air, reflections = refl, reverbDb = rev, bassTrimDb = 0f, sideBoostDb = side, protectVoice = true,
    )

    private fun d32(
        style: AtmosphereStyle = AtmosphereStyle.CINEMATIC, forest: Float = 0.80f, wide: Float = 0.50f, airMix: Float = 0.25f,
        az: Float = 0f, azH: Float = 0f, azA: Float = 0f, dist: Float = 0.55f, elev: Float = 0.15f,
        width: Float = 0.88f, air: Float = 0.70f, refl: Float = 0.70f, rev: Float = -60f, side: Float = 5.5f,
    ) = SpatialDirectiveV032(
        style = style, active = true, orbitMix = forest, wideMix = wide, airMix = airMix,
        azimuth = az, azimuthHigh = azH, azimuthAir = azA, distance = dist, elevation = elev,
        width = width, air = air, reflections = refl, reverbDb = rev, bassTrimDb = 0f, sideBoostDb = side, protectVoice = true,
    )

    private fun runStage33(l: FloatArray, r: FloatArray, dAt: (Double) -> SpatialDirectiveV033): Pair<FloatArray, FloatArray> {
        val n = min(l.size, r.size)
        val outL = l.copyOf(n); val outR = r.copyOf(n)
        val bl = FloatArray(block); val br = FloatArray(block)
        val st = MusicSpatialStageV033(sr)
        var pos = 0
        while (pos + block <= n) {
            System.arraycopy(l, pos, bl, 0, block); System.arraycopy(r, pos, br, 0, block)
            st.process(bl, br, block, dAt((pos + block / 2).toDouble() / sr))
            System.arraycopy(bl, 0, outL, pos, block); System.arraycopy(br, 0, outR, pos, block)
            pos += block
        }
        return outL to outR
    }

    private fun runStage32(l: FloatArray, r: FloatArray, dAt: (Double) -> SpatialDirectiveV032): Pair<FloatArray, FloatArray> {
        val n = min(l.size, r.size)
        val outL = l.copyOf(n); val outR = r.copyOf(n)
        val bl = FloatArray(block); val br = FloatArray(block)
        val st = MusicSpatialStageV032(sr)
        var pos = 0
        while (pos + block <= n) {
            System.arraycopy(l, pos, bl, 0, block); System.arraycopy(r, pos, br, 0, block)
            st.process(bl, br, block, dAt((pos + block / 2).toDouble() / sr))
            System.arraycopy(bl, 0, outL, pos, block); System.arraycopy(br, 0, outR, pos, block)
            pos += block
        }
        return outL to outR
    }

    /** Windowing helper: band RMS (dB) per window on both channels. */
    private fun bandWindowsDb(l: FloatArray, r: FloatArray, lo: Double, hi: Double, startS: Double, winS: Double, hopS: Double): Pair<DoubleArray, DoubleArray> {
        val bl = V029TestSupport.band(l, lo, hi); val br = V029TestSupport.band(r, lo, hi)
        val n = min(bl.size, br.size)
        val w = (winS * sr).toInt(); val h = (hopS * sr).toInt()
        val vals = ArrayList<Double>(); val centres = ArrayList<Double>()
        var i = (startS * sr).toInt()
        while (i + w <= n) {
            var s = 0.0
            for (k in i until i + w) { val a = bl[k].toDouble(); val b = br[k].toDouble(); s += a * a + b * b }
            vals += 10.0 * log10(s / (2.0 * w) + 1e-20); centres += (i + w / 2.0) / sr
            i += h
        }
        return vals.toDoubleArray() to centres.toDoubleArray()
    }

    /** Windowed side energy percentage on the final signal. */
    private fun sideWindows(l: FloatArray, r: FloatArray, startS: Double, winS: Double, hopS: Double): Pair<DoubleArray, DoubleArray> {
        val n = min(l.size, r.size)
        val w = (winS * sr).toInt(); val h = (hopS * sr).toInt()
        val vals = ArrayList<Double>(); val centres = ArrayList<Double>()
        var i = (startS * sr).toInt()
        while (i + w <= n) {
            var m2 = 0.0; var s2 = 0.0
            for (k in i until i + w) {
                val a = l[k].toDouble(); val b = r[k].toDouble()
                val m = (a + b) * 0.5; val s = (a - b) * 0.5
                m2 += m * m; s2 += s * s
            }
            vals += 100.0 * s2 / (m2 + s2 + 1e-18); centres += (i + w / 2.0) / sr
            i += h
        }
        return vals.toDoubleArray() to centres.toDoubleArray()
    }

    private fun corrSeries(a: DoubleArray, b: DoubleArray): Double {
        val n = min(a.size, b.size)
        if (n < 3) return 0.0
        val ma = a.copyOf(n).average(); val mb = b.copyOf(n).average()
        var num = 0.0; var da = 0.0; var db = 0.0
        for (i in 0 until n) { val x = a[i] - ma; val y = b[i] - mb; num += x * y; da += x * x; db += y * y }
        return num / kotlin.math.sqrt(da * db + 1e-15)
    }

    @Test
    fun circularOrbitConvergenceDispersionDepthAreMeasurable() {
        val (ml, mr) = V033TestSupport.material("structured_track")
        val n = minOf(ml.size, mr.size, 8 * sr)
        val l = ml.copyOf(n); val r = mr.copyOf(n)

        // ---------- 1. circular orbit (azimuth body/high/air follow cos/sin at 0.45 Hz)
        val fOrb = 0.45
        val (o33l, o33r) = runStage33(l, r) { t ->
            val ph = 2.0 * PI * fOrb * t
            d33(az = (0.85 * cos(ph)).toFloat(), azH = (0.85 * sin(ph)).toFloat(), azA = (-0.70 * cos(ph)).toFloat())
        }
        val pan33 = V033TestSupport.panSignal(o33l, o33r, skipS = 1.5, winS = 0.05, hopS = 0.025)
        val wd33 = V033TestSupport.widthSignal(o33l, o33r, skipS = 1.5, winS = 0.05, hopS = 0.025)
        assertTrue("circle: pan movement perceptible (excursion %.2f dB ≥ 4)".format(pan33.excursionDb), pan33.excursionDb >= 4.0)
        assertTrue("circle: pan speed perceptible (%.1f dB/s ≥ 10)".format(pan33.speedDbS), pan33.speedDbS >= 10.0)
        assertTrue("circle: alternating left/right crossings (${pan33.signChanges} ≥ 4)".format(), pan33.signChanges >= 4)
        // Same directive with the spatial scene closed: only the delayed dry core, no movement.
        val (dl, dr) = runStage33(l, r) { _ -> d33(forest = 0f, wide = 0f, airMix = 0f, width = 0.3f, air = 0f, refl = 0f, side = 0f) }
        val panDry = V033TestSupport.panSignal(dl, dr, skipS = 1.5, winS = 0.05, hopS = 0.025)
        // The reference material carries its own intentional pans: the closed scene must transmit
        // them untouched (same excursion and speed as the input), adding no movement of its own.
        val panIn = V033TestSupport.panSignal(l, r, skipS = 1.5, winS = 0.05, hopS = 0.025)
        assertTrue("dry reference: original pan preserved (excursion %.2f vs input %.2f dB)".format(panDry.excursionDb, panIn.excursionDb),
            abs(panDry.excursionDb - panIn.excursionDb) < 0.35 && abs(panDry.speedDbS - panIn.speedDbS) < 0.10 * panIn.speedDbS + 0.5)
        val (o32l, o32r) = runStage32(l, r) { t ->
            val ph = 2.0 * PI * fOrb * t
            d32(az = (0.85 * cos(ph)).toFloat(), azH = (0.85 * sin(ph)).toFloat(), azA = (-0.70 * cos(ph)).toFloat())
        }
        val pan32 = V033TestSupport.panSignal(o32l, o32r, skipS = 1.5, winS = 0.05, hopS = 0.025)
        println("V033 circle: V033 exc=${f(pan33.excursionDb)} spd=${f(pan33.speedDbS)} chg=${pan33.signChanges} | V032 exc=${f(pan32.excursionDb)} spd=${f(pan32.speedDbS)}")

        // ---------- 2. convergence / dispersion: width + air + side sweep at 0.25 Hz
        val fWd = 0.25
        val (cl, cr) = runStage33(l, r) { t ->
            val s = sin(2.0 * PI * fWd * t).toFloat()
            d33(width = (0.70f + 0.28f * s).coerceIn(0.3f, 1f), air = (0.60f + 0.35f * s).coerceIn(0f, 1f),
                side = (5.5f + 3.5f * s).coerceIn(0f, 9f), forest = 0.55f, wide = 0.70f)
        }
        val (sw, sctr) = sideWindows(cl, cr, 1.0, 0.25, 0.125)
        val cmd = DoubleArray(sctr.size) { sin(2.0 * PI * fWd * sctr[it]) }
        val cc = corrSeries(sw, cmd)
        val sorted = sw.sortedArray(); val p05 = sorted[(0.05 * (sorted.size - 1)).toInt()]; val p95 = sorted[(0.95 * (sorted.size - 1)).toInt()]
        assertTrue("dispersion/convergence: side energy follows width command (corr %.2f ≥ 0.70)".format(cc), cc >= 0.70)
        assertTrue("dispersion/convergence: side excursion %.1f pp ≥ 5".format(p95 - p05), p95 - p05 >= 5.0)

        // ---------- 3. simulated depth (air absorption + distance gain) and elevation tilt
        val (zl, zr) = runStage33(l, r) { t ->
            val dist = (0.20 + 0.70 * (0.5 - 0.5 * cos(2.0 * PI * fWd * t))).toFloat()
            d33(dist = dist, elev = 0.30f, forest = 0.90f, airMix = 0.35f, wide = 0.45f, side = 4f)
        }
        val (hf, hctr) = bandWindowsDb(zl, zr, 4000.0, 10000.0, 1.5, 0.25, 0.125)
        // Sub band gain is measured against the same windows of the input (the material itself has
        // time-varying bass, so a raw near/far comparison would mix content and processing).
        val (sb, sctrSub) = bandWindowsDb(zl, zr, 20.0, 60.0, 1.5, 0.25, 0.125)
        val (sbi, _) = bandWindowsDb(l, r, 20.0, 60.0, 1.5, 0.25, 0.125)
        val distAt = DoubleArray(hctr.size) { 0.20 + 0.70 * (0.5 - 0.5 * cos(2.0 * PI * fWd * hctr[it])) }
        val near = hf.indices.filter { distAt[it] < 0.40 }; val far = hf.indices.filter { distAt[it] > 0.70 }
        val hfNear = near.map { hf[it] }.average(); val hfFar = far.map { hf[it] }.average()
        val subGain = sb.indices.map { sb[it] - sbi[it] }
        val subGainNear = near.map { subGain[it] }.average(); val subGainFar = far.map { subGain[it] }.average()
        assertTrue("depth: far high band attenuated (%.2f dB ≤ -0.15)".format(hfFar - hfNear), hfFar - hfNear <= -0.15)
        assertTrue("depth: sub band gain unaffected by distance (near %.2f / far %.2f dB, |Δ| ≤ 0.25)".format(subGainNear, subGainFar),
            abs(subGainFar - subGainNear) <= 0.25)
        // Elevation tilt: compare elevation +0.4 vs -0.4 with everything else fixed.
        val (el, er) = runStage33(l, r) { _ -> d33(elev = 0.40f) }
        val (el2, er2) = runStage33(l, r) { _ -> d33(elev = -0.40f) }
        val (hfUp, _) = bandWindowsDb(el, er, 4000.0, 10000.0, 1.5, 0.5, 0.25)
        val (hfDn, _) = bandWindowsDb(el2, er2, 4000.0, 10000.0, 1.5, 0.5, 0.25)
        val elDelta = hfUp.average() - hfDn.average()
        assertTrue("elevation: +0.4 vs -0.4 gives a high-band tilt (%+.2f dB, |Δ| ≥ 0.03)".format(elDelta), abs(elDelta) >= 0.03)
        println("V033 circle/convergence/depth: widthCorr=${f(cc)} sideExc=${f(p95 - p05)} hfDepth=${f(hfFar - hfNear)} subGainNear=${f(subGainNear)} subGainFar=${f(subGainFar)} elevHf=${f(elDelta)}")
    }

    @Test
    fun finalSignalSpatialGainsAndModeDistinctness() {
        val root = V029TestSupport.repoRoot()
        val outDir = File(root, "docs/measurements/v033"); outDir.mkdirs()
        val items = listOf("structured_track", "electronic_dense", "voice_only", "instrumental_groove")
        val header = "item,version,style,pan_excursion_db,pan_speed_db_s,pan_sign_changes,width_excursion_pct,width_speed_pct_s," +
            "side_pct,corr,az_abs,mean_gesture_s,gesture_distinct,gesture_runs,true_peak_est,peak"
        val rows = ArrayList<String>()
        // warm-up
        run { val w = V033TestSupport.material("structured_track"); V033Chain.run(V033Chain.Version.V33, AtmosphereStyle.CINEMATIC, w.first, w.second) }
        data class Stat(val pan: Double, val speed: Double, val wExc: Double, val side: Double, val corr: Double, val azAbs: Double, val gm: Double, val gd: Int, val gr: Int)
        val stats = HashMap<String, MutableList<Stat>>()
        for (name in items) {
            val (l, r) = V033TestSupport.material(name)
            for (version in listOf(V033Chain.Version.V32, V033Chain.Version.V33)) {
                val vName = if (version == V033Chain.Version.V32) "v032" else "v033"
                for (style in AtmosphereStyle.entries) {
                    val o = V033Chain.run(version, style, l, r)
                    val pan = V033TestSupport.panSignal(o.outL, o.outR)
                    val wd = V033TestSupport.widthSignal(o.outL, o.outR)
                    val gs = o.gestures.map { if (it.isBlank()) "HOLD" else it }
                    var runs = 1
                    for (i in 1 until gs.size) if (gs[i] != gs[i - 1]) runs++
                    val gm = gs.size * V033Chain.TICK_MS / 1000.0 / runs.coerceAtLeast(1)
                    val azAbs = if (o.az.isEmpty()) 0.0 else o.az.drop(3).sumOf { abs(it) } / (o.az.size - 3).coerceAtLeast(1)
                    val side = V033TestSupport.widthSignal(o.outL, o.outR).sideMeanPct
                    val corr = V030TestSupport.correlation(o.outL, o.outR)
                    val peak = V029TestSupport.peakOf(o.outL, o.outR, 0, minOf(o.outL.size, o.outR.size))
                    rows += listOf(
                        name, vName, style.name, f(pan.excursionDb, 2), f(pan.speedDbS, 2), pan.signChanges.toString(),
                        f(wd.sideExcursionPct, 2), f(wd.sideSpeedPctS, 2), f(side, 2), f(corr), f(azAbs), f(gm, 2),
                        gs.distinct().size.toString(), runs.toString(), f(V033TestSupport.truePeak(o.outL, o.outR), 4), f(peak, 4),
                    ).joinToString(",")
                    if (version == V033Chain.Version.V33) stats.getOrPut(style.name) { ArrayList() } += Stat(pan.excursionDb, pan.speedDbS, wd.sideExcursionPct, side, corr, azAbs, gm, gs.distinct().size, runs)
                }
            }
        }
        File(outDir, "spatial_v033.csv").writeText(header + "\n" + rows.joinToString("\n") + "\n")
        assertEquals("4 items × 2 versions × 3 modes", 24, rows.size)
        val parsed = rows.map { it.split(",") }
        val idx = header.split(",").withIndex().associate { it.value to it.index }
        fun mean(rows0: List<List<String>>, k: String) = rows0.map { it[idx[k]!!]!!.toDouble() }.average()
        for (s in listOf("DIRECTOR", "CINEMATIC", "DREAMSCAPE")) {
            val r33 = parsed.filter { it[1] == "v033" && it[2] == s }
            val r32 = parsed.filter { it[1] == "v032" && it[2] == s }
            assertTrue("$s pan excursion v0.33 %.2f ≥ 1.20 × v0.32 %.2f".format(mean(r33, "pan_excursion_db"), mean(r32, "pan_excursion_db")),
                mean(r33, "pan_excursion_db") >= mean(r32, "pan_excursion_db") * 1.20)
            assertTrue("$s pan speed v0.33 %.1f ≥ 1.08 × v0.32 %.1f".format(mean(r33, "pan_speed_db_s"), mean(r32, "pan_speed_db_s")),
                mean(r33, "pan_speed_db_s") >= mean(r32, "pan_speed_db_s") * 1.08)
            assertTrue("$s side v0.33 %.1f ≥ v0.32 %.1f + 1.0 pp".format(mean(r33, "side_pct"), mean(r32, "side_pct")),
                mean(r33, "side_pct") >= mean(r32, "side_pct") + 1.0)
            assertTrue("$s az_abs v0.33 %.2f ≥ 2 × v0.32 %.2f".format(mean(r33, "az_abs"), mean(r32, "az_abs")),
                mean(r33, "az_abs") >= 2.0 * mean(r32, "az_abs"))
        }
        // Mode identity measured on the 4-item subset: ratios are direction-stable.
        fun st(s: String): Stat {
            val list = stats[s]!!
            return Stat(list.map { it.pan }.average(), list.map { it.speed }.average(), list.map { it.wExc }.average(),
                list.map { it.side }.average(), list.map { it.corr }.average(), list.map { it.azAbs }.average(),
                list.map { it.gm }.average(), list.map { it.gd }.average().toInt(), list.map { it.gr }.average().toInt())
        }
        val d = st("DIRECTOR"); val c = st("CINEMATIC"); val m = st("DREAMSCAPE")
        println("V033 modes (4 items): DIR $d | CINE $c | DREAM $m")
        // DIRECTOR: most conservative azimuth and side, slowest gestures.
        assertTrue("DIRECTOR az_abs (%.2f) < CINEMATIC (%.2f)".format(d.azAbs, c.azAbs), d.azAbs < c.azAbs)
        assertTrue("DIRECTOR az_abs (%.2f) < DREAMSCAPE (%.2f)".format(d.azAbs, m.azAbs), d.azAbs < m.azAbs)
        assertTrue("DIRECTOR side (%.1f) lowest".format(d.side), d.side < c.side && d.side < m.side)
        // CINEMATIC: largest pan excursion and fastest gestures.
        assertTrue("CINEMATIC pan excursion (%.2f) largest vs DIR %.2f".format(c.pan, d.pan), c.pan > d.pan)
        assertTrue("CINEMATIC mean gesture (%.2f s) faster than DIRECTOR (%.2f s)".format(c.gm, d.gm), c.gm < d.gm)
        assertTrue("CINEMATIC mean gesture (%.2f s) faster than DREAMSCAPE (%.2f s)".format(c.gm, m.gm), c.gm < m.gm)
        // DREAMSCAPE: largest width excursion and side energy, lowest correlation, richer vocabulary than DIRECTOR.
        assertTrue("DREAMSCAPE width excursion (%.1f) largest".format(m.wExc), m.wExc > c.wExc && m.wExc > d.wExc)
        assertTrue("DREAMSCAPE side (%.1f) largest".format(m.side), m.side > c.side && m.side > d.side)
        assertTrue("DREAMSCAPE correlation (%.3f) lowest".format(m.corr), m.corr < c.corr && m.corr < d.corr)
        assertTrue("CINEMATIC gesture vocabulary (%d) > DIRECTOR (%d)".format(c.gd, d.gd), c.gd > d.gd)
        assertTrue("DREAMSCAPE gesture vocabulary (%d) > DIRECTOR (%d)".format(m.gd, d.gd), m.gd > d.gd)
        // No hard clipping and bounded peak on every row.
        for (r in parsed) {
            assertTrue("${r[0]}/${r[1]}/${r[2]}: peak ≤ 0.971", r[idx["peak"]!!]!!.toDouble() <= 0.971)
            assertTrue("${r[0]}/${r[1]}/${r[2]}: true peak ≤ 1.02", r[idx["true_peak_est"]!!]!!.toDouble() <= 1.02)
        }
    }

    @Test
    fun spatialScorePreanalysisIsFollowedByV033() {
        val score = SpatialScoreV030(
            trackKey = "score-v033", durationMs = 8_000, source = "preanalysis", confidence = 0.85f,
            events = listOf(
                ScoreEventV030(0, "SECTION", "VERSE", 0.7f),
                ScoreEventV030(0, "GESTURE", "SPIRAL", 0.7f),
                ScoreEventV030(2_500, "TRANSITION", "BUILD_UP", 0.7f),
                ScoreEventV030(4_500, "TRANSITION", "DROP", 0.8f),
                ScoreEventV030(4_500, "SECTION", "CHORUS", 0.8f),
                ScoreEventV030(4_800, "GESTURE", "ALTERNATE", 0.8f),
                ScoreEventV030(4_800, "GESTURE", "GATHER", 0.8f),
            ),
        )
        val (l, r) = V033TestSupport.material("structured_track")
        val o = V033Chain.run(V033Chain.Version.V33, AtmosphereStyle.CINEMATIC, l, r, score)
        assertTrue("score loaded for most ticks (${o.scoreLoadedTicks}/${o.ticks})", o.scoreLoadedTicks >= o.ticks * 0.9)
        assertTrue("score follower stayed in sync on ≥ 50 % of the ticks (${o.scoreInSyncTicks}/${o.ticks})", o.scoreInSyncTicks >= o.ticks * 0.5)
        val gs = o.gestures.map { if (it.isBlank()) "HOLD" else it }
        assertTrue("score-driven gestures are varied (${gs.distinct()})", gs.distinct().size >= 2)
        assertTrue("no hard clip with score", V029TestSupport.hardClipCount(o.outL, o.outR) == 0)
        assertTrue("finite output with score", V033TestSupport.truePeak(o.outL, o.outR).isFinite())
    }
}
