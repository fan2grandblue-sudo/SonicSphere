package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * v0.41 — spatialisation bench on EngineCore/chain renders: final-signal pan/width/correlation
 * against v0.35/v0.37, depth & elevation variations, and mode identity (DIRECTOR / CINEMATIC /
 * DREAMSCAPE) on trajectory vocabulary, speed and amplitude. Writes
 * docs/measurements/v042/spatial_v042.csv. Signal measures only; no listening claim.
 */
class V042SpatialTest {
    private fun f(v: Double, d: Int = 3) = String.format(Locale.ROOT, "%.${d}f", v)

    @Test
    fun spatialMotionDepthAndModeIdentityV034ToV040() {
        val items = listOf("structured_track", "electronic_dense", "instrumental_groove", "voice_only", "hot_bass_voice", "fast_percussion", "calm_pad", "wide_stereo_electronic")
        val outDir = File(V029TestSupport.repoRoot(), "docs/measurements/v042"); outDir.mkdirs()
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
                outs["v039"] = V036Chain.run(V036Chain.Version.V39, style, l, r)
                outs["v040"] = V036Chain.run(V036Chain.Version.V40, style, l, r)
                outs["v041"] = V036Chain.run(V036Chain.Version.V41, style, l, r)
                outs["v042"] = V036Chain.run(V036Chain.Version.V42, style, l, r)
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
                    if (vn == "v042") trajectories.getOrPut(style.name) { LinkedHashSet() }.addAll(o.trajectories)
                }
            }
        }
        File(outDir, "spatial_v042.csv").writeText(header + "\n" + rows.joinToString("\n") + "\n")
        val parsed = rows.map { it.split(",") }
        val idx = header.split(",").withIndex().associate { it.value to it.index }
        fun col(row: List<String>, k: String) = row[idx[k]!!].toDouble()
        fun mean(v: String, s: String, k: String): Double {
            val sub = parsed.filter { it[idx["version"]!!] == v && it[idx["style"]!!] == s }
            return if (sub.isEmpty()) Double.NaN else sub.sumOf { col(it, k) } / sub.size
        }
        val modes = listOf("DIRECTOR", "CINEMATIC", "DREAMSCAPE")
        for (s in modes) {
            val pe42 = mean("v042", s, "pan_excursion_db"); val pe41 = mean("v041", s, "pan_excursion_db"); val pe37 = mean("v037", s, "pan_excursion_db")
            val sp42 = mean("v042", s, "pan_speed_db_s"); val sp41 = mean("v041", s, "pan_speed_db_s"); val sp37 = mean("v037", s, "pan_speed_db_s")
            val sd42 = mean("v042", s, "side_mean_pct"); val sd41 = mean("v041", s, "side_mean_pct"); val sd40 = mean("v040", s, "side_mean_pct"); val sd37 = mean("v037", s, "side_mean_pct")
            val se42 = mean("v042", s, "side_excursion_pct"); val se41 = mean("v041", s, "side_excursion_pct"); val se37 = mean("v037", s, "side_excursion_pct")
            val we42 = mean("v042", s, "width_excursion_pct"); val we41 = mean("v041", s, "width_excursion_pct"); val we37 = mean("v037", s, "width_excursion_pct")
            println("SP42 %s pan=%.2f (v41 %.2f v37 %.2f) speed=%.2f (v41 %.2f v37 %.2f) side=%.2f (v41 %.2f v40 %.2f v37 %.2f) sideExc=%.2f (v41 %.2f v37 %.2f) widthExc=%.2f (v41 %.2f v37 %.2f) az=%.3f gestureRuns=%.1f distStd=%.3f".format(
                s, pe42, pe41, pe37, sp42, sp41, sp37, sd42, sd41, sd40, sd37, se42, se41, se37, we42, we41, we37,
                mean("v042", s, "az_abs"), mean("v042", s, "gesture_runs"), mean("v042", s, "dist_std")))
            assertTrue("$s pan excursion V0.42 %.2f >= 0.85 x V0.41 %.2f and >= V0.37 %.2f - 0.30".format(pe42, pe41, pe37), pe42 >= pe41 * 0.85 && pe42 >= pe37 - 0.30)
            // V0.42 removes the whole-mix morph; DIRECTOR output pan speed drops ~12 % vs V0.41
            // (documented); CINEMATIC/DREAMSCAPE stay within 3 %. Bound relative to both bases.
            assertTrue("$s pan speed V0.42 %.2f >= 0.85 x V0.41 %.2f and >= 0.85 x V0.37 %.2f".format(sp42, sp41, sp37), sp42 >= sp41 * 0.85 && sp42 >= sp37 * 0.85)
            // V0.42: whole-mix morph removed; side returns to V0.40 level (wet-only gesture lift), not V0.41 peak.
            assertTrue("$s side V0.42 %.2f >= V0.40 %.2f - 0.50 pp and >= V0.37 %.2f - 0.8 pp".format(sd42, sd40, sd37), sd42 >= sd40 - 0.50 && sd42 >= sd37 - 0.8)
            // Width/side excursion targets V0.40 (whole-mix morph of V0.41 is intentionally removed).
            assertTrue("$s side excursion V0.42 %.2f >= 0.90 x V0.40 and >= V0.37 %.2f - 1.0 pp".format(se42, se37), se42 >= mean("v040", s, "side_excursion_pct") * 0.90 && se42 >= se37 - 1.0)
            assertTrue("$s width excursion V0.42 %.2f >= 0.90 x V0.40 and >= V0.37 %.2f - 0.5 pp".format(we42, we37), we42 >= mean("v040", s, "width_excursion_pct") * 0.90 && we42 >= we37 - 0.5)
            assertTrue("$s real left/right transitions present (sign changes mean %.1f >= 5)".format(mean("v042", s, "pan_sign_changes")), mean("v042", s, "pan_sign_changes") >= 5.0)
            assertTrue("$s depth variation dist_std %.3f >= 0.015".format(mean("v042", s, "dist_std")), mean("v042", s, "dist_std") >= 0.015)
            val azMin = if (s == "DIRECTOR") 0.15 else 0.35
            assertTrue("$s azimuth commands non-trivial (%.3f >= %.2f)".format(mean("v042", s, "az_abs"), azMin), mean("v042", s, "az_abs") >= azMin)
            assertTrue("$s gestes executes >= V0.37 - 0.5 (%.1f vs %.1f)".format(mean("v042", s, "gesture_runs"), mean("v037", s, "gesture_runs")), mean("v042", s, "gesture_runs") >= mean("v037", s, "gesture_runs") - 0.5)
            assertTrue("$s gestes executes >= V0.41 - 0.5 (%.1f vs %.1f)".format(mean("v042", s, "gesture_runs"), mean("v041", s, "gesture_runs")), mean("v042", s, "gesture_runs") >= mean("v041", s, "gesture_runs") - 0.5)
        }
        assertTrue("CINEMATIC pan excursion %.2f > DIRECTOR %.2f x 1.05".format(mean("v042", "CINEMATIC", "pan_excursion_db"), mean("v042", "DIRECTOR", "pan_excursion_db")),
            mean("v042", "CINEMATIC", "pan_excursion_db") > mean("v042", "DIRECTOR", "pan_excursion_db") * 1.05)
        assertTrue("DREAMSCAPE side %.1f%% > DIRECTOR %.1f%% + 1.0 pp".format(mean("v042", "DREAMSCAPE", "side_mean_pct"), mean("v042", "DIRECTOR", "side_mean_pct")),
            mean("v042", "DREAMSCAPE", "side_mean_pct") > mean("v042", "DIRECTOR", "side_mean_pct") + 1.0)
        assertTrue("CINEMATIC side %.1f%% > DIRECTOR %.1f%% + 1.0 pp".format(mean("v042", "CINEMATIC", "side_mean_pct"), mean("v042", "DIRECTOR", "side_mean_pct")),
            mean("v042", "CINEMATIC", "side_mean_pct") > mean("v042", "DIRECTOR", "side_mean_pct") + 1.0)
        val dir = trajectories["DIRECTOR"] ?: emptySet(); val cine = trajectories["CINEMATIC"] ?: emptySet(); val dream = trajectories["DREAMSCAPE"] ?: emptySet()
        val all = dir + cine + dream
        assertTrue("trajectory vocabulary ≥ 10 distinct (got ${all.size}: $all)", all.size >= 10)
        assertTrue("CINEMATIC amplitude paths present ($cine)", cine.any { it.startsWith("RAPID") || it == "CONVERGE_OPEN" || it == "DEPTH_PUSH" || it == "DEPTH_PULL" || it == "PING_PONG" })
        assertTrue("DREAMSCAPE organic/spiral paths present ($dream)", dream.any { it == "ORGANIC" || it.startsWith("SPIRAL") || it.startsWith("ORBIT") || it == "FIGURE8" })
        assertTrue("CINEMATIC and DREAMSCAPE trajectory sets differ", cine != dream)
    }


    @Test
    fun v040ModesProduceDistinctDspCommands() {
        // V0.41 deliberately changes the director grammar (context weights, point accents,
        // expansion/approach alternation, stronger depth/width shapes). The three SMART modes
        // must produce distinct DSP command streams on the same fixture (not just labels).
        val items = listOf("structured_track", "electronic_dense", "instrumental_groove")
        var compared = 0
        for (name in items) {
            val (l, r) = V034TestSupport.material(name)
            val outs = AtmosphereStyle.entries.associateWith { V036Chain.run(V036Chain.Version.V42, it, l, r) }
            fun maxDiff(x: DoubleArray, y: DoubleArray): Double {
                val n = minOf(x.size, y.size); var m = 0.0
                for (i in 0 until n) m = maxOf(m, abs(x[i] - y[i]))
                return m
            }
            val dir = outs[AtmosphereStyle.DIRECTOR]!!; val cine = outs[AtmosphereStyle.CINEMATIC]!!; val dream = outs[AtmosphereStyle.DREAMSCAPE]!!
            val dAz = maxDiff(cine.az, dir.az) + maxDiff(dream.az, dir.az) + maxDiff(cine.az, dream.az)
            val dMix = maxDiff(cine.orbitMix, dir.orbitMix) + maxDiff(dream.wideMix, dir.wideMix) + maxDiff(cine.dist, dream.dist)
            val dTraj = (cine.trajectories.toSet() - dir.trajectories.toSet()).size + (dream.trajectories.toSet() - dir.trajectories.toSet()).size
            println("SP40_MODES $name azDiff=%.3f mixDiff=%.3f trajDiff=%d gestures dir=%s cine=%s dream=%s".format(
                dAz, dMix, dTraj, dir.gestures.distinct(), cine.gestures.distinct(), dream.gestures.distinct()))
            assertTrue("$name commandes azimut distinctes entre modes (%.3f > 0.2)".format(dAz), dAz > 0.2)
            assertTrue("$name commandes mix/profondeur distinctes entre modes (%.3f > 0.2)".format(dMix), dMix > 0.2)
            assertTrue("$name vocabulaires de trajectoires distincts (trajDiff=%d ≥ 2)".format(dTraj), dTraj >= 2)
            assertTrue("$name gestes distincts entre modes", dir.gestures != cine.gestures && dir.gestures != dream.gestures)
            compared++
        }
        assertTrue("3 comparaisons de modes", compared == 3)
    }

    @Test
    fun v040DirectorAccentResetDoesNotLeak() {
        fun field(d: Any, name: String): java.lang.reflect.Field =
            d.javaClass.getDeclaredField(name).apply { isAccessible = true }
        val d39 = SmartSpatialDirectorV040(48000)
        val f39 = field(d39, "accentUntilMs")
        // Simulate a pending accent from before a reset / seek / track change.
        f39.setLong(d39, 5000L)
        d39.reset()
        assertEquals("reset() efface accentUntilMs V0.41", 0L, f39.getLong(d39))
        f39.setLong(d39, 5000L)
        d39.resetAnticipation()
        assertEquals("resetAnticipation() efface accentUntilMs V0.41", 0L, f39.getLong(d39))
        f39.setLong(d39, 5000L)
        d39.startupDirective(AtmosphereStyle.CINEMATIC, 1000L)
        assertEquals("startupDirective() efface accentUntilMs V0.41", 0L, f39.getLong(d39))
        // Reproduce the V0.38 defect for the record: V0.38 reset() left the stale field.
        val d38 = SmartSpatialDirectorV038(48000)
        val f38 = field(d38, "accentUntilMs")
        f38.setLong(d38, 5000L)
        d38.reset()
        println("SP39_ACCENT v38_after_reset=${f38.getLong(d38)} v39_after_reset=${f39.getLong(d39)}")
        assertTrue("défaut V0.38 reproduit (champ non effacé)", f38.getLong(d38) == 5000L)
    }

    private fun std(a: DoubleArray): Double {
        if (a.isEmpty()) return 0.0
        val m = a.average(); var s = 0.0
        for (v in a) { val d = v - m; s += d * d }
        return kotlin.math.sqrt(s / a.size)
    }
}
