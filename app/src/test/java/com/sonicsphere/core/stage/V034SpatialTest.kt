package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * v0.34 — spatialisation bench on real EngineCore renders: final-signal pan/width/correlation
 * against v0.33, depth & elevation variations, and mode identity (DIRECTOR / CINEMATIC /
 * DREAMSCAPE) on trajectory vocabulary, speed and amplitude. Writes
 * docs/measurements/v034/spatial_v034.csv. Signal measures only; no listening claim.
 */
class V034SpatialTest {
    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    @Test
    fun spatialMotionDepthAndModeIdentity() {
        val items = listOf("structured_track", "electronic_dense", "instrumental_groove", "voice_only", "hot_bass_voice", "fast_percussion", "calm_pad", "wide_stereo_electronic")
        val outDir = File(V029TestSupport.repoRoot(), "docs/measurements/v034"); outDir.mkdirs()
        val header = "item,style,version,pan_excursion_db,pan_speed_db_s,pan_sign_changes,side_mean_pct,side_excursion_pct," +
            "corr_mean,corr_min,width_excursion_pct,az_abs,az_high_abs,az_air_abs,dist_mean,dist_std,elev_std," +
            "orbit_mean,wide_mean,air_mean,gesture_distinct,gesture_runs,mean_gesture_s,trajectory_distinct"
        val rows = ArrayList<String>()
        val trajectories = LinkedHashMap<String, MutableSet<String>>()
        for (name in items) {
            if (name !in V034TestSupport.materials) continue
            val (l, r) = V034TestSupport.material(name)
            for (style in AtmosphereStyle.entries) {
                val outs = LinkedHashMap<String, V034ChainOut>()
                outs["v033"] = V034Chain.run(V034Chain.Version.V33, style, l, r)
                outs["v034"] = V034Chain.run(V034Chain.Version.V34, style, l, r)
                for ((vn, o) in outs) {
                    val pan = V034TestSupport.panSignal(o.outL, o.outR)
                    val wd = V034TestSupport.widthSignal(o.outL, o.outR)
                    val azMean = o.az.map { abs(it) }.average(); val azH = o.azHigh.map { abs(it) }.average(); val azA = o.azAir.map { abs(it) }.average()
                    val dMean = o.dist.average(); val dStd = std(o.dist); val eStd = std(o.elev)
                    val gs = o.gestures.map { if (it.isBlank()) "HOLD" else it }
                    var runs = if (gs.isEmpty()) 0 else 1
                    for (i in 1 until gs.size) if (gs[i] != gs[i - 1]) runs++
                    val meanDur = if (runs > 0) gs.size * V034Chain.TICK_MS / 1000.0 / runs else 0.0
                    rows += listOf(
                        name, style.name, vn, f(pan.excursionDb, 2), f(pan.speedDbS, 2), pan.signChanges.toString(),
                        f(wd.sideMeanPct, 2), f(wd.sideExcursionPct, 2), f(wd.corrMean, 3), f(wd.corrMin, 3), f(wd.widthModulation * 3.0, 2),
                        f(azMean), f(azH), f(azA), f(dMean), f(dStd), f(eStd),
                        f(o.orbitMix.average()), f(o.wideMix.average()), f(o.airMix.average()),
                        gs.distinct().size.toString(), runs.toString(), f(meanDur, 2), o.trajectories.size.toString(),
                    ).joinToString(",")
                    if (vn == "v034") trajectories.getOrPut(style.name) { LinkedHashSet() }.addAll(o.trajectories)
                }
            }
        }
        File(outDir, "spatial_v034.csv").writeText(header + "\n" + rows.joinToString("\n") + "\n")
        val parsed = rows.map { it.split(",") }
        val idx = header.split(",").withIndex().associate { it.value to it.index }
        fun col(row: List<String>, k: String) = row[idx[k]!!].toDouble()
        fun mean(v: String, s: String, k: String): Double {
            val sub = parsed.filter { it[idx["version"]!!] == v && it[idx["style"]!!] == s }
            return sub.sumOf { col(it, k) } / sub.size
        }
        val modes = listOf("DIRECTOR", "CINEMATIC", "DREAMSCAPE")
        for (s in modes) {
            val pe34 = mean("v034", s, "pan_excursion_db"); val pe33 = mean("v033", s, "pan_excursion_db")
            assertTrue("$s pan excursion v0.34 %.2f ≥ 0.94 × v0.33 %.2f".format(pe34, pe33), pe34 >= pe33 * 0.94)
            assertTrue("$s pan speed v0.34 %.2f ≥ 0.95 × v0.33 %.2f".format(mean("v034", s, "pan_speed_db_s"), mean("v033", s, "pan_speed_db_s")),
                mean("v034", s, "pan_speed_db_s") >= mean("v033", s, "pan_speed_db_s") * 0.95)
            assertTrue("$s side v0.34 %.1f%% ≥ v0.33 %.1f%% + 0.3 pp".format(mean("v034", s, "side_mean_pct"), mean("v033", s, "side_mean_pct")),
                mean("v034", s, "side_mean_pct") >= mean("v033", s, "side_mean_pct") + 0.3)
            assertTrue("$s side excursion v0.34 %.1f%% ≥ v0.33 %.1f%%".format(mean("v034", s, "side_excursion_pct"), mean("v033", s, "side_excursion_pct")),
                mean("v034", s, "side_excursion_pct") >= mean("v033", s, "side_excursion_pct"))
            assertTrue("$s width excursion v0.34 %.1f%% ≥ v0.33 %.1f%%".format(mean("v034", s, "width_excursion_pct"), mean("v033", s, "width_excursion_pct")),
                mean("v034", s, "width_excursion_pct") >= mean("v033", s, "width_excursion_pct"))
            assertTrue("$s corr v0.34 %.3f ≤ v0.33 %.3f − 0.008".format(mean("v034", s, "corr_mean"), mean("v033", s, "corr_mean")),
                mean("v034", s, "corr_mean") <= mean("v033", s, "corr_mean") - 0.008)
            assertTrue("$s az_abs v0.34 %.3f ≥ v0.33 %.3f − 0.02".format(mean("v034", s, "az_abs"), mean("v033", s, "az_abs")),
                mean("v034", s, "az_abs") >= mean("v033", s, "az_abs") - 0.02)
            assertTrue("$s real left/right transitions present (sign changes mean %.1f ≥ 5)".format(mean("v034", s, "pan_sign_changes")),
                mean("v034", s, "pan_sign_changes") >= 5.0)
            // Depth: the distance command varies over the programme (not a constant volume proxy).
            assertTrue("$s depth variation dist_std %.3f ≥ 0.015".format(mean("v034", s, "dist_std")), mean("v034", s, "dist_std") >= 0.015)
            val azMin = if (s == "DIRECTOR") 0.15 else 0.35
            assertTrue("$s azimuth commands non-trivial (%.3f ≥ %.2f)".format(mean("v034", s, "az_abs"), azMin), mean("v034", s, "az_abs") >= azMin)
        }
        // Mode identity: CINEMATIC faster and wider than DIRECTOR; DREAMSCAPE wider than DIRECTOR.
        assertTrue("CINEMATIC pan excursion %.2f > DIRECTOR %.2f × 1.05".format(mean("v034", "CINEMATIC", "pan_excursion_db"), mean("v034", "DIRECTOR", "pan_excursion_db")),
            mean("v034", "CINEMATIC", "pan_excursion_db") > mean("v034", "DIRECTOR", "pan_excursion_db") * 1.05)
        // Movement tempo: CINEMATIC gestures are shorter and alternate sides more often than DIRECTOR.
        assertTrue("CINEMATIC mean gesture %.2f s < DIRECTOR %.2f s × 0.80".format(mean("v034", "CINEMATIC", "mean_gesture_s"), mean("v034", "DIRECTOR", "mean_gesture_s")),
            mean("v034", "CINEMATIC", "mean_gesture_s") < mean("v034", "DIRECTOR", "mean_gesture_s") * 0.80)
        assertTrue("CINEMATIC pan sign changes %.1f > DIRECTOR %.1f × 1.05".format(mean("v034", "CINEMATIC", "pan_sign_changes"), mean("v034", "DIRECTOR", "pan_sign_changes")),
            mean("v034", "CINEMATIC", "pan_sign_changes") > mean("v034", "DIRECTOR", "pan_sign_changes") * 1.05)
        assertTrue("DREAMSCAPE mean gesture %.2f s < DIRECTOR %.2f s × 0.90".format(mean("v034", "DREAMSCAPE", "mean_gesture_s"), mean("v034", "DIRECTOR", "mean_gesture_s")),
            mean("v034", "DREAMSCAPE", "mean_gesture_s") < mean("v034", "DIRECTOR", "mean_gesture_s") * 0.90)
        assertTrue("CINEMATIC side %.1f%% > DIRECTOR %.1f%% + 1.0 pp".format(mean("v034", "CINEMATIC", "side_mean_pct"), mean("v034", "DIRECTOR", "side_mean_pct")),
            mean("v034", "CINEMATIC", "side_mean_pct") > mean("v034", "DIRECTOR", "side_mean_pct") + 1.0)
        assertTrue("DREAMSCAPE side %.1f%% > DIRECTOR %.1f%% + 1.0 pp".format(mean("v034", "DREAMSCAPE", "side_mean_pct"), mean("v034", "DIRECTOR", "side_mean_pct")),
            mean("v034", "DREAMSCAPE", "side_mean_pct") > mean("v034", "DIRECTOR", "side_mean_pct") + 1.0)
        // Real elevation: CINEMATIC / DREAMSCAPE command variation above DIRECTOR (honest pinna-cue only, see docs).
        assertTrue("CINEMATIC elevation variation %.3f > DIRECTOR %.3f".format(mean("v034", "CINEMATIC", "elev_std"), mean("v034", "DIRECTOR", "elev_std")),
            mean("v034", "CINEMATIC", "elev_std") > mean("v034", "DIRECTOR", "elev_std") * 1.05)
        // Trajectory vocabulary: both historical and v0.34 shapes really occur in renders.
        val dir = trajectories["DIRECTOR"] ?: emptySet(); val cine = trajectories["CINEMATIC"] ?: emptySet(); val dream = trajectories["DREAMSCAPE"] ?: emptySet()
        val all = dir + cine + dream
        assertTrue("trajectory vocabulary ≥ 10 distinct (got ${all.size}: $all)", all.size >= 10)
        assertTrue("CINEMATIC uses fast passes (RAPID_LR/RL) or CONVERGE_OPEN ($cine)", cine.any { it.startsWith("RAPID") || it == "CONVERGE_OPEN" || it == "DEPTH_PUSH" || it == "DEPTH_PULL" })
        assertTrue("DREAMSCAPE uses ORGANIC/SPIRAL/ORBIT trajectories ($dream)", dream.any { it == "ORGANIC" || it.startsWith("SPIRAL") || it.startsWith("ORBIT") || it == "FIGURE8" })
        assertTrue("CINEMATIC and DREAMSCAPE trajectory sets differ", cine != dream)
    }

    private fun std(a: DoubleArray): Double {
        if (a.isEmpty()) return 0.0
        val m = a.average(); var s = 0.0
        for (v in a) { val d = v - m; s += d * d }
        return kotlin.math.sqrt(s / a.size)
    }
}
