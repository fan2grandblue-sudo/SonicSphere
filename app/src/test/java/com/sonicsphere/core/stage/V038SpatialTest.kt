package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * v0.38 — spatialisation bench on EngineCore/chain renders: final-signal pan/width/correlation
 * against v0.35/v0.37, depth & elevation variations, and mode identity (DIRECTOR / CINEMATIC /
 * DREAMSCAPE) on trajectory vocabulary, speed and amplitude. Writes
 * docs/measurements/v038/spatial_v038.csv. Signal measures only; no listening claim.
 */
class V038SpatialTest {
    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    @Test
    fun spatialMotionDepthAndModeIdentityV034ToV038() {
        val items = listOf("structured_track", "electronic_dense", "instrumental_groove", "voice_only", "hot_bass_voice", "fast_percussion", "calm_pad", "wide_stereo_electronic")
        val outDir = File(V029TestSupport.repoRoot(), "docs/measurements/v038"); outDir.mkdirs()
        val header = "item,style,version,pan_excursion_db,pan_speed_db_s,pan_sign_changes,side_mean_pct,side_excursion_pct," +
            "corr_mean,corr_min,width_excursion_pct,az_abs,az_high_abs,az_air_abs,dist_mean,dist_std,elev_std," +
            "orbit_mean,wide_mean,air_mean,gesture_distinct,gesture_runs,mean_gesture_s,trajectory_distinct"
        val rows = ArrayList<String>()
        val trajectories = LinkedHashMap<String, MutableSet<String>>()
        for (name in items) {
            if (name !in V034TestSupport.materials) continue
            val (l, r) = V034TestSupport.material(name)
            for (style in AtmosphereStyle.entries) {
                val outs = LinkedHashMap<String, V036ChainOut>()
                outs["v034"] = V036Chain.run(V036Chain.Version.V34, style, l, r)
                outs["v035"] = V036Chain.run(V036Chain.Version.V35, style, l, r)
                outs["v036"] = V036Chain.run(V036Chain.Version.V36, style, l, r)
                outs["v037"] = V036Chain.run(V036Chain.Version.V37, style, l, r)
                outs["v038"] = V036Chain.run(V036Chain.Version.V38, style, l, r)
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
                    if (vn == "v038") trajectories.getOrPut(style.name) { LinkedHashSet() }.addAll(o.trajectories)
                }
            }
        }
        File(outDir, "spatial_v038.csv").writeText(header + "\n" + rows.joinToString("\n") + "\n")
        val parsed = rows.map { it.split(",") }
        val idx = header.split(",").withIndex().associate { it.value to it.index }
        fun col(row: List<String>, k: String) = row[idx[k]!!].toDouble()
        fun mean(v: String, s: String, k: String): Double {
            val sub = parsed.filter { it[idx["version"]!!] == v && it[idx["style"]!!] == s }
            return sub.sumOf { col(it, k) } / sub.size
        }
        val modes = listOf("DIRECTOR", "CINEMATIC", "DREAMSCAPE")
        for (s in modes) {
            val pe37 = mean("v037", s, "pan_excursion_db"); val pe38 = mean("v038", s, "pan_excursion_db")
            println("SP38 %s pan=%.2f (37 %.2f) speed=%.2f side=%.2f corr=%.3f az=%.3f gestureRuns=%.1f distStd=%.3f".format(
                s, pe38, pe37, mean("v038", s, "pan_speed_db_s"), mean("v038", s, "side_mean_pct"), mean("v038", s, "corr_mean"),
                mean("v038", s, "az_abs"), mean("v038", s, "gesture_runs"), mean("v038", s, "dist_std")))
            assertTrue("$s pan excursion v0.38 %.2f ≥ v0.37 %.2f − 0.30".format(pe38, pe37), pe38 >= pe37 - 0.30)
            // V0.38 keeps CINEMATIC accents slightly softer/longer (voice protection): speed stays
            // within 5 % of V0.37 (documented in AUDIT_V038), not below.
            assertTrue("$s pan speed v0.38 %.2f ≥ 0.95 × v0.37 %.2f".format(mean("v038", s, "pan_speed_db_s"), mean("v037", s, "pan_speed_db_s")),
                mean("v038", s, "pan_speed_db_s") >= mean("v037", s, "pan_speed_db_s") * 0.95)
            assertTrue("$s side v0.38 %.1f%% ≥ v0.37 %.1f%% − 0.4 pp".format(mean("v038", s, "side_mean_pct"), mean("v037", s, "side_mean_pct")),
                mean("v038", s, "side_mean_pct") >= mean("v037", s, "side_mean_pct") - 0.4)
            // Tolerances 1 pp document the small shift from softer/longer accents (voice priority).
            assertTrue("$s side excursion v0.38 %.1f%% ≥ v0.37 %.1f%% − 1.0 pp".format(mean("v038", s, "side_excursion_pct"), mean("v037", s, "side_excursion_pct")),
                mean("v038", s, "side_excursion_pct") >= mean("v037", s, "side_excursion_pct") - 1.0)
            assertTrue("$s width excursion v0.38 %.1f%% ≥ v0.37 %.1f%% − 0.5 pp".format(mean("v038", s, "width_excursion_pct"), mean("v037", s, "width_excursion_pct")),
                mean("v038", s, "width_excursion_pct") >= mean("v037", s, "width_excursion_pct") - 0.5)
            assertTrue("$s real left/right transitions present (sign changes mean %.1f ≥ 5)".format(mean("v038", s, "pan_sign_changes")),
                mean("v038", s, "pan_sign_changes") >= 5.0)
            assertTrue("$s depth variation dist_std %.3f ≥ 0.015".format(mean("v038", s, "dist_std")), mean("v038", s, "dist_std") >= 0.015)
            val azMin = if (s == "DIRECTOR") 0.15 else 0.35
            assertTrue("$s azimuth commands non-trivial (%.3f ≥ %.2f)".format(mean("v038", s, "az_abs"), azMin), mean("v038", s, "az_abs") >= azMin)
            assertTrue("$s gestes exécutés ≥ v0.37 − 0.5 (%.1f vs %.1f)".format(mean("v038", s, "gesture_runs"), mean("v037", s, "gesture_runs")),
                mean("v038", s, "gesture_runs") >= mean("v037", s, "gesture_runs") - 0.5)
        }
        assertTrue("CINEMATIC pan excursion %.2f > DIRECTOR %.2f × 1.05".format(mean("v038", "CINEMATIC", "pan_excursion_db"), mean("v038", "DIRECTOR", "pan_excursion_db")),
            mean("v038", "CINEMATIC", "pan_excursion_db") > mean("v038", "DIRECTOR", "pan_excursion_db") * 1.05)
        assertTrue("DREAMSCAPE side %.1f%% > DIRECTOR %.1f%% + 1.0 pp".format(mean("v038", "DREAMSCAPE", "side_mean_pct"), mean("v038", "DIRECTOR", "side_mean_pct")),
            mean("v038", "DREAMSCAPE", "side_mean_pct") > mean("v038", "DIRECTOR", "side_mean_pct") + 1.0)
        assertTrue("CINEMATIC side %.1f%% > DIRECTOR %.1f%% + 1.0 pp".format(mean("v038", "CINEMATIC", "side_mean_pct"), mean("v038", "DIRECTOR", "side_mean_pct")),
            mean("v038", "CINEMATIC", "side_mean_pct") > mean("v038", "DIRECTOR", "side_mean_pct") + 1.0)
        val dir = trajectories["DIRECTOR"] ?: emptySet(); val cine = trajectories["CINEMATIC"] ?: emptySet(); val dream = trajectories["DREAMSCAPE"] ?: emptySet()
        val all = dir + cine + dream
        assertTrue("trajectory vocabulary ≥ 10 distinct (got ${all.size}: $all)", all.size >= 10)
        assertTrue("CINEMATIC amplitude paths present ($cine)", cine.any { it.startsWith("RAPID") || it == "CONVERGE_OPEN" || it == "DEPTH_PUSH" || it == "DEPTH_PULL" || it == "PING_PONG" })
        assertTrue("DREAMSCAPE organic/spiral paths present ($dream)", dream.any { it == "ORGANIC" || it.startsWith("SPIRAL") || it.startsWith("ORBIT") || it == "FIGURE8" })
        assertTrue("CINEMATIC and DREAMSCAPE trajectory sets differ", cine != dream)
    }

    private fun std(a: DoubleArray): Double {
        if (a.isEmpty()) return 0.0
        val m = a.average(); var s = 0.0
        for (v in a) { val d = v - m; s += d * d }
        return kotlin.math.sqrt(s / a.size)
    }
}
