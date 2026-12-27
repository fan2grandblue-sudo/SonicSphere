package com.sonicsphere.core.smart

import com.sonicsphere.core.modes.ModeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * V0.8 SMART Music Director JVM validation (synthetic controlled signals only, no Android):
 * multi-window temporal memory, heuristic section estimate, two distinct reproducible
 * personalities, "knowing how to do nothing", clipping handling and absence of frenzy.
 */
class V080SmartDirectorTest {

    private companion object {
        const val SR = 48000
        const val TWO_PI = 2.0 * PI
    }

    // ------------------------------------------------------------------ helpers

    /** Feeds 256-frame blocks and calls [onTick] every 50 ms of simulated audio (like the control loop). */
    private fun run(engine: SmartEngine, l: FloatArray, r: FloatArray, onTick: (Long, SmartDecision) -> Unit) {
        val bl = FloatArray(256)
        val br = FloatArray(256)
        var pos = 0
        var nextTick = 2400L
        while (pos < l.size) {
            val n = minOf(256, l.size - pos)
            System.arraycopy(l, pos, bl, 0, n)
            System.arraycopy(r, pos, br, 0, n)
            engine.analyze(bl, br, n)
            pos += n
            while (pos >= nextTick) {
                val nowMs = nextTick * 1000L / SR
                onTick(nowMs, engine.tick(nowMs))
                nextTick += 2400L
            }
        }
    }

    private fun drumPacket(phase: Double, amp: Double): Double {
        if (phase < 0.0 || phase > 0.09) return 0.0
        val env = exp(-phase * 32.0)
        return amp * env * sin(TWO_PI * (52.0 + 55.0 * exp(-phase * 28.0)) * phase)
    }

    /** Steady, mono, moderate-level pad: no rhythm, no transient, no level change. */
    private fun steadyPad(seconds: Double, amp: Double): Pair<FloatArray, FloatArray> {
        val n = (seconds * SR).toInt()
        val l = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            l[i] = (amp * (sin(TWO_PI * 220.0 * t) + sin(TWO_PI * 277.0 * t) + sin(TWO_PI * 330.0 * t))).toFloat()
        }
        return l to l.copyOf()
    }

    /** Dense, loud, rhythmic climax material (4-on-floor kick, bass, cymbal-like noise). */
    private fun climax(seconds: Double, kickAmp: Double = 0.80, bassAmp: Double = 0.42): Pair<FloatArray, FloatArray> {
        val n = (seconds * SR).toInt()
        val l = FloatArray(n)
        val r = FloatArray(n)
        val rnd = Random(42)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            val beat = t % 0.5
            val eighth = t % 0.25
            val noise = (rnd.nextFloat() * 2f - 1f).toDouble()
            val hat = if (eighth < 0.04) noise * 0.14 * exp(-eighth * 70.0) else 0.0
            val padL = 0.28 * sin(TWO_PI * 220.0 * t) + 0.22 * sin(TWO_PI * 330.0 * t)
            val padR = 0.28 * sin(TWO_PI * 220.0 * t + 0.25) + 0.22 * sin(TWO_PI * 330.0 * t + 0.4)
            val bass = bassAmp * sin(TWO_PI * 110.0 * t) * (0.75 + 0.25 * sin(TWO_PI * 0.5 * t))
            val kick = drumPacket(beat, kickAmp)
            l[i] = (kick + bass + padL + hat).toFloat()
            r[i] = (kick + bass + padR + hat * 0.8 - 0.06 * noise * if (eighth < 0.04) 1.0 else 0.0).toFloat()
        }
        return l to r
    }

    /** 30 s musical scenario: verse (0-8 s), build-up (8-16 s), climax (16-24 s), break (24-30 s). */
    private fun scenario(): Pair<FloatArray, FloatArray> {
        val n = (30.0 * SR).toInt()
        val l = FloatArray(n)
        val r = FloatArray(n)
        val rnd = Random(7)
        val cl = climax(8.0)
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            when {
                t < 8.0 -> {
                    val beat = t % 0.5
                    val bass = 0.22 * sin(TWO_PI * 82.0 * t)
                    val padL = 0.12 * sin(TWO_PI * 220.0 * t) + 0.10 * sin(TWO_PI * 330.0 * t)
                    val padR = 0.12 * sin(TWO_PI * 220.0 * t + 0.3) + 0.10 * sin(TWO_PI * 330.0 * t + 0.35)
                    val kick = drumPacket(beat, 0.45)
                    l[i] = (kick + bass + padL).toFloat()
                    r[i] = (kick + bass + padR).toFloat()
                }
                t < 16.0 -> {
                    val p = (t - 8.0) / 8.0
                    val beat = t % 0.5
                    val eighth = t % 0.25
                    val noise = (rnd.nextFloat() * 2f - 1f).toDouble()
                    val hat = if (eighth < 0.035) noise * (0.04 + 0.10 * p) * exp(-eighth * 75.0) else 0.0
                    val bass = (0.24 + 0.06 * p) * sin(TWO_PI * 82.0 * t)
                    val bright = (0.04 + 0.22 * p) * sin(TWO_PI * 1200.0 * t) * (0.6 + 0.4 * sin(TWO_PI * 2.0 * t))
                    val pad = (0.12 + 0.08 * p) * (sin(TWO_PI * 220.0 * t) + sin(TWO_PI * 330.0 * t))
                    val kick = drumPacket(beat, 0.45 + 0.15 * p)
                    l[i] = (kick + bass + pad + bright + hat).toFloat()
                    r[i] = (kick + bass + pad * 0.95 + bright * 0.9 + hat * 0.7).toFloat()
                }
                t < 24.0 -> {
                    val j = ((t - 16.0) * SR).toInt().coerceIn(0, cl.first.size - 1)
                    l[i] = cl.first[j]
                    r[i] = cl.second[j]
                }
                else -> {
                    val pad = 0.028 * (sin(TWO_PI * 220.0 * t) + sin(TWO_PI * 330.0 * t))
                    l[i] = pad.toFloat()
                    r[i] = pad.toFloat()
                }
            }
        }
        return l to r
    }

    private fun runAll(signal: Pair<FloatArray, FloatArray>, personality: SmartPersonality, config: SmartConfig = SmartConfig()): Pair<SmartEngine, List<SmartDecision>> {
        val e = SmartEngine(SR)
        e.updateConfig(config.copy(personality = personality))
        val out = ArrayList<SmartDecision>()
        run(e, signal.first, signal.second) { _, d -> out += d }
        return e to out
    }

    private fun key(d: SmartDecision): List<Any> = listOf(
        d.profile, d.intensity, d.section, d.intervene, d.environmentDepth, d.environmentWidth,
        d.environmentDiffusion, d.environmentAmbience,
    )

    // ------------------------------------------------------------------ tests

    @Test
    fun balancedAndImmersiveAreDistinctAndReproducible() {
        val sig = climax(14.0)
        val (_, b1) = runAll(sig, SmartPersonality.BALANCED)
        val (_, b2) = runAll(sig, SmartPersonality.BALANCED)
        val (_, im) = runAll(sig, SmartPersonality.IMMERSIVE)

        assertTrue("balanced decisions recorded", b1.size > 200)
        assertEquals("same input + same personality must be deterministic", b1.map(::key), b2.map(::key))
        assertNotEquals("the two personalities must differ", b1.map(::key), im.map(::key))
        assertTrue(b1.all { it.personality == SmartPersonality.BALANCED })
        assertTrue(im.all { it.personality == SmartPersonality.IMMERSIVE })
        assertTrue("every decision is explained", b1.all { it.reason.isNotBlank() } && im.all { it.reason.isNotBlank() })

        val bMax = b1.maxOf { it.intensity }
        val iMax = im.maxOf { it.intensity }
        assertTrue("Balanced caps intensity at 85 %: $bMax", bMax <= 0.851f)
        assertTrue("Immersive caps intensity at 95 %: $iMax", iMax <= 0.951f)
        assertTrue("Immersive goes higher than Balanced ($iMax vs $bMax)", iMax > bMax + 0.02f)
        assertTrue("Balanced adds no ambience reverb", b1.all { it.environmentAmbience < 0.01f })
        assertTrue("Immersive opens ambience on dense material", im.any { it.environmentAmbience > 0.05f })
        assertTrue("Immersive ambience stays bounded", im.all { it.environmentAmbience <= 0.86f })
        assertTrue("Immersive opens a wider field", im.maxOf { it.environmentWidth } > b1.maxOf { it.environmentWidth } + 0.05f)
        assertTrue("Immersive adds depth", im.maxOf { it.environmentDepth } > b1.maxOf { it.environmentDepth } + 0.03f)
    }

    @Test
    fun directorKnowsHowToDoNothingOnAStableSignal() {
        val (engine, out) = runAll(steadyPad(24.0, 0.08), SmartPersonality.BALANCED)
        assertTrue("ticks recorded", out.size >= 450)
        val late = out.filter { it.timestampMs >= 10_000L }
        val idle = late.count { !it.intervene }
        assertTrue("most late ticks must not intervene ($idle/${late.size})", idle >= late.size / 2)
        assertTrue("no intervention is explained", late.filter { !it.intervene }.any { it.reason.contains("aucune nouvelle intervention") } || out.any { it.reason.contains("aucune nouvelle intervention") })
        assertTrue("steady signal keeps a stable profile", out.map { it.profile }.distinct().size <= 2)
        assertTrue("no frenzy on a steady signal", out.zipWithNext().count { (a, b) -> a.profile != b.profile } <= 1)
        assertTrue("section stays calm", late.all { it.section == SectionType.UNKNOWN || it.section == SectionType.INTRO || it.section == SectionType.VERSE || it.section == SectionType.CHORUS })
        val mem = engine.memorySnapshot
        assertTrue("memory is ready", mem.ready)
        assertTrue("medium window filled", mem.hasMedium)
        assertTrue("memory holds at least 400 ticks: ${mem.samples}", mem.samples >= 400)
        assertTrue("memory spans the track: ${mem.durationMs}", mem.durationMs >= 18_000L)
        assertTrue("memory values are finite", mem.shortRmsDb.isFinite() && mem.mediumRmsDb.isFinite() && mem.longRmsDb.isFinite() && mem.novelty.isFinite())
    }

    @Test
    fun musicalScenarioProducesStructureAndTrajectory() {
        val (engine, out) = runAll(scenario(), SmartPersonality.BALANCED)
        assertTrue(out.size >= 550)
        val sections = out.map { it.section }.toSet()
        assertTrue("climax must be estimated during the loud rhythmic part: $sections", sections.contains(SectionType.CLIMAX))
        assertTrue("break must be estimated after the drop: $sections", sections.contains(SectionType.BREAK))
        assertTrue("at least two distinct sections: $sections", sections.count { it != SectionType.UNKNOWN } >= 2)
        assertTrue("section changes stay rare", out.zipWithNext().count { (a, b) -> a.section != b.section } <= 8)
        assertTrue("section confidence is reported", out.any { it.section != SectionType.UNKNOWN && it.sectionConfidence in 0.3f..0.9f })
        assertTrue("dominant element is reported", out.any { it.dominantElement != DominantElement.UNKNOWN })
        assertTrue("tension is measured", out.any { it.tension > 0.02f })
        assertTrue("energy trend is measured", out.any { abs(it.energyTrendDb) >= 0.5f })
        assertTrue("reasons mention the director", out.any { it.reason.contains("SMART Balanced") })
        val segs = engine.structureHistory
        assertTrue("structure history recorded: ${segs.size}", segs.size in 2..16)
        for (i in 1 until segs.size) assertTrue("segments are ordered", segs[i].startMs >= segs[i - 1].startMs)
        assertTrue("earlier segments are closed", segs.dropLast(1).all { it.endMs != null })
    }

    @Test
    fun directorsStaysCalmOnContrastingSectionsAndHandlesClipping() {
        val (_, out) = runAll(scenario(), SmartPersonality.IMMERSIVE)
        val changes = out.zipWithNext().filter { (a, b) -> a.profile != b.profile }.map { it.second }
        assertTrue("at most 6 profile switches in 30 s: ${changes.size}", changes.size <= 6)
        for (i in 1 until changes.size) {
            assertTrue("dwell respected between switches", changes[i].timestampMs - changes[i - 1].timestampMs >= 5_900L)
        }
        assertTrue("intensity stays in range", out.all { it.intensity in 0.2f..1f })

        // Stabilised level before the drop: Immersive must have used some space.
        val climaxPart = out.filter { it.timestampMs in 18_000L..24_000L }
        assertTrue("Immersive adds space in the climax", climaxPart.any { it.environmentDepth > 0.2f && it.environmentWidth > 0.2f })
        val breakPart = out.filter { it.timestampMs >= 26_000L }
        val climaxDepth = climaxPart.map { it.environmentDepth }.average()
        val breakDepth = breakPart.map { it.environmentDepth }.average()
        assertTrue("space shrinks in the break ($breakDepth vs $climaxDepth)", breakDepth < climaxDepth - 0.08)
        assertTrue("space stays modest in the break", breakPart.all { it.environmentDepth < 0.5f && it.environmentWidth < 0.5f })

        // Clipping input: warning raised, intensity lowered, no spatial expansion.
        val n = (6.0 * SR).toInt()
        val hot = FloatArray(n) { (1.4 * sin(TWO_PI * 440.0 * it / SR)).toFloat() }
        val (_, clipOut) = runAll(hot to hot.copyOf(), SmartPersonality.BALANCED)
        val after = clipOut.filter { it.timestampMs >= 1_000L }
        assertTrue("clipping warning raised", after.any { it.clippingWarning })
        assertTrue("clipping lowers intensity: ${after.maxOf { it.intensity }}", after.all { it.intensity <= 0.45f })
        assertTrue("clipping closes the environment", after.all { it.environmentDepth < 0.01f && it.environmentWidth < 0.01f && it.environmentAmbience < 0.01f })
        assertTrue("clipping suspends new interventions while the safety reduction applies", after.all { !it.intervene })
    }

    @Test
    fun availableProfilesAndUnknownContentStayHonest() {
        // Only the default allowed profiles are selected; unknown/reset state is neutral and explained.
        val e = SmartEngine(SR)
        val before = e.current()
        assertEquals(SectionType.UNKNOWN, before.section)
        assertTrue(before.reason.isNotBlank())
        val (_, out) = runAll(scenario(), SmartPersonality.BALANCED)
        assertTrue("profiles come from allowed set", out.all { it.profile in SmartConfig.DEFAULT_PROFILES || it.profile == ModeId.CUSTOM })
        val e2 = SmartEngine(SR)
        e2.updateConfig(SmartConfig(personality = SmartPersonality.IMMERSIVE))
        e2.reset()
        assertTrue("reset clears memory", e2.memorySnapshot.samples == 0)
        assertTrue("reset clears structure", e2.structureHistory.isEmpty())
        val d = e2.tick(0L)
        assertEquals(SectionType.UNKNOWN, d.section)
        assertEquals(SmartPersonality.IMMERSIVE, d.personality)
        assertTrue("idle tick stays honest: ${d.reason}", d.reason.isNotBlank())
        var last: SmartDecision? = null
        run(e2, steadyPad(2.0, 0.08).first, steadyPad(2.0, 0.08).second) { _, dec -> last = dec }
        val analysed = last!!
        assertEquals(SmartPersonality.IMMERSIVE, analysed.personality)
        assertTrue("analysed tick explained: ${analysed.reason}", analysed.reason.contains("SMART Immersive"))
    }

    @Test
    fun memoryIsBoundedAndFiniteUnderExtremeInput() {
        val n = (8.0 * SR).toInt()
        val rnd = Random(99)
        val l = FloatArray(n) { if (it % 7 == 0) Float.NaN else (rnd.nextFloat() * 4f - 2f) }
        val r = FloatArray(n) { if (it % 11 == 0) Float.POSITIVE_INFINITY else (rnd.nextFloat() * 4f - 2f) }
        val e = SmartEngine(SR)
        var ticks = 0
        run(e, l, r) { _, d ->
            ticks++
            assertTrue(d.intensity.isFinite() && d.intensity in 0.2f..1f)
            assertTrue(d.environmentDepth.isFinite() && d.environmentWidth.isFinite() && d.environmentAmbience.isFinite())
            assertTrue(d.environmentDepth in 0f..1f && d.environmentWidth in 0f..1f && d.environmentAmbience in 0f..1f)
            assertTrue(d.reason.isNotBlank())
        }
        assertTrue(ticks > 100)
        val mem = e.memorySnapshot
        assertTrue(mem.samples in 1..TemporalMemory.LONG)
        val rms = sqrt(0.25)
        assertTrue(rms.isFinite())
    }
}
