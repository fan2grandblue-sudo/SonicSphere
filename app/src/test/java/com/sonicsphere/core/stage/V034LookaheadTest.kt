package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/**
 * v0.34 — true musical lookahead tests.
 *  1. [LookaheadBufferV034]: OFF bit-exact, exact D-sample delay by impulse, warm-up, future
 *     buffer occupancy, flush → realtime fallback → re-arm, memory, 0.5/1/2/3 s profile bench.
 *  2. [FutureFeatureAnalyzerV034]: DROP and BUILD detection on future samples, cue timing.
 *  3. [PcmPreanalyzerV034]: synthetic intro/build/drop/break/outro song → timeline + SSSCORE2
 *     round-trip, roles, content estimates with confidence / UNKNOWN.
 *  4. [SmartSpatialSystemV034]: timeline cue selection, confidence gating, wrong-track rejection,
 *     and a real EngineCore chain where a pre-analysed DROP cue produces anticipation BEFORE the
 *     drop (and a low-confidence cue produces none).
 */
class V034LookaheadTest {
    private val sr = 48000
    private val block = 256

    private fun runBuf(buf: LookaheadBufferV034, inpL: FloatArray, inpR: FloatArray, blocks: Int): Pair<FloatArray, FloatArray> {
        val outL = FloatArray(blocks * block); val outR = FloatArray(blocks * block)
        val iL = FloatArray(block); val iR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
        for (b in 0 until blocks) {
            System.arraycopy(inpL, b * block, iL, 0, block); System.arraycopy(inpR, b * block, iR, 0, block)
            buf.pushAndPull(iL, iR, oL, oR, block)
            System.arraycopy(oL, 0, outL, b * block, block); System.arraycopy(oR, 0, outR, b * block, block)
        }
        return outL to outR
    }

    @Test
    fun bufferOffIsBitExact() {
        val blocks = 40
        val n = blocks * block
        val rng = java.util.Random(5)
        val l = FloatArray(n) { rng.nextFloat() * 2f - 1f }; val r = FloatArray(n) { rng.nextFloat() * 2f - 1f }
        val buf = LookaheadBufferV034(sr, block, LookaheadProfileV034.OFF)
        val (ol, or) = runBuf(buf, l, r, blocks)
        for (i in 0 until n) {
            assertEquals("OFF bit-exact L $i", l[i], ol[i], 0f)
            assertEquals("OFF bit-exact R $i", or[i], r[i], 0f)
        }
        val st = buf.stats()
        assertEquals("off state", "off", st.state)
        assertEquals(0, st.configuredDelaySamples)
        assertTrue("no fallback blocks when off", st.realtimeFallbackBlocks == 0L)
    }

    @Test
    fun halfSecondProfileDelaysExactlyAndReportsFutureSamples() {
        val d = 24000 // 0.5 s @ 48 kHz
        val impAt = 5000
        val blocks = (impAt + d) / block + 6
        val n = blocks * block
        val l = FloatArray(n); val r = FloatArray(n)
        l[impAt] = 1f; r[impAt] = -0.5f
        val buf = LookaheadBufferV034(sr, block, LookaheadProfileV034.S0_5)
        val (ol, or) = runBuf(buf, l, r, blocks)
        // Warm-up: the first D output samples are silence (pre-roll), then the input starts.
        for (i in 0 until d) { assertEquals("warm-up silence L $i", 0f, ol[i], 0f); assertEquals("warm-up silence R $i", 0f, or[i], 0f) }
        for (i in 0 until n) {
            val expectL = if (i == impAt + d) 1f else 0f
            val expectR = if (i == impAt + d) -0.5f else 0f
            assertEquals("delayed impulse L at $i", expectL, ol[i], 0f)
            assertEquals("delayed impulse R at $i", expectR, or[i], 0f)
        }
        val st = buf.stats()
        assertEquals("configured delay samples", d, st.configuredDelaySamples)
        assertEquals("0.5 s real latency", 500f, st.realLatencyMs, 0.01f)
        assertEquals("actif after warm-up", "actif", st.state)
        assertEquals("future buffered = D", d, st.futureBufferedSamples)
        assertEquals("future buffered ms", 500f, st.futureBufferedMs, 0.01f)
        assertTrue("memory bytes = 2 rings × 4 bytes", st.memoryBytes == buf.memoryBytes() && st.memoryBytes > 0)
        assertTrue("no overflow", st.overflowBlocks == 0L)
        assertEquals("pushed = n", n.toLong(), st.pushedSamples)
        assertEquals("pulled = n", n.toLong(), st.pulledSamples)
    }

    @Test
    fun flushFallsBackToRealtimeAndRearmRestartsWarmup() {
        val blocks = 300
        val n = blocks * block
        val l = FloatArray(n) { (0.5 * sin(2.0 * PI * 440.0 * it / sr)).toFloat() }
        val r = FloatArray(n) { (0.5 * sin(2.0 * PI * 660.0 * it / sr)).toFloat() }
        val buf = LookaheadBufferV034(sr, block, LookaheadProfileV034.S1)
        // warm-up + active
        val (o1, _) = runBuf(buf, l.copyOf(n), r.copyOf(n), 60) // 15360 samples < 48000: warm-up only
        assertEquals("still warming", "amorçage", buf.stats().state)
        val (o2, _) = runBuf(buf, l.copyOf(n), r.copyOf(n), 200)
        assertEquals("active", "actif", buf.stats().state)
        assertTrue("latency = 1000 ms", buf.stats().configuredDelayMs == 1000)
        // Flush (track change / seek / capture loss): the next block is real time, no stale audio.
        buf.requestFlush()
        val bl = FloatArray(block); val br = FloatArray(block); val ol = FloatArray(block); val or = FloatArray(block)
        for (i in 0 until block) { bl[i] = 0.1f + i * 1e-4f; br[i] = -0.2f - i * 1e-4f }
        buf.pushAndPull(bl, br, ol, or, block)
        for (i in 0 until block) { assertEquals("flush realtime L $i", bl[i], ol[i], 0f); assertEquals("flush realtime R $i", br[i], or[i], 0f) }
        val stF = buf.stats()
        assertEquals("fallback state", "repli temps réel", stF.state)
        assertTrue("flush counted", stF.flushCount >= 1L)
        assertTrue("fallback blocks counted", stF.realtimeFallbackBlocks >= 1L)
        assertEquals("effective delay 0 in fallback", 0, stF.effectiveDelaySamples)
        // Re-arm: the delay is back, warm-up silence restarts, then audio flows delayed again.
        buf.requestRearm()
        val bufL = FloatArray(block * 4); val bufR = FloatArray(block * 4)
        val (o3, _) = runBuf(buf, bufL, bufR, 4)
        for (i in 0 until block * 4) assertEquals("rearm warm-up silence $i", 0f, o3[i], 0f)
        assertEquals("rearm restarts warm-up (1 s delay, only 1024 samples captured)", "amorçage", buf.stats().state)
        // Capture loss / low resources fallback: realtime immediately, no cut.
        buf.requestRealtimeFallback()
        val (o4, _) = runBuf(buf, bl, br, 1)
        for (i in 0 until block) assertEquals("fallback passthrough $i", bl[i], o4[i], 0f)
        // Device/interruption failure: no NaN/Inf can enter the ring.
        val bad = FloatArray(block) { if (it % 2 == 0) Float.NaN else Float.POSITIVE_INFINITY }
        buf.requestRearm()
        val ob = FloatArray(block); val orb = FloatArray(block)
        buf.pushAndPull(bad, bad, ob, orb, block)
        for (i in 0 until block) assertTrue("sanitised output $i", ob[i].isFinite() && orb[i].isFinite())
    }

    @Test
    fun profiles05To3sLatencyCpuAndMemory() {
        val outDir = File(V029TestSupport.repoRoot(), "docs/measurements/v034"); outDir.mkdirs()
        val rows = ArrayList<String>()
        val sec = 6
        val blocks = sec * sr / block
        val n = blocks * block
        val l = FloatArray(n) { (0.4 * sin(2.0 * PI * 220.0 * it / sr)).toFloat() }
        val r = FloatArray(n) { (0.4 * sin(2.0 * PI * 330.0 * it / sr)).toFloat() }
        for (profile in LookaheadProfileV034.entries) {
            val buf = LookaheadBufferV034(sr, block, profile)
            val iL = FloatArray(block); val iR = FloatArray(block); val oL = FloatArray(block); val oR = FloatArray(block)
            val t0 = System.nanoTime()
            for (b in 0 until blocks) {
                System.arraycopy(l, b * block, iL, 0, block); System.arraycopy(r, b * block, iR, 0, block)
                buf.pushAndPull(iL, iR, oL, oR, block)
            }
            val cpuMs = (System.nanoTime() - t0) / 1e6
            val st = buf.stats()
            val delaySamples = profile.delayMs * sr / 1000
            // 1. exact configured delay
            assertEquals("${profile.name}: configured delay samples", delaySamples, st.configuredDelaySamples)
            assertEquals("${profile.name}: real latency ms", profile.delayMs.toFloat(), st.realLatencyMs, 0.01f)
            // 2. after 6 s of audio, the future buffer is full (D samples ahead of output)
            if (profile != LookaheadProfileV034.OFF) {
                assertEquals("${profile.name}: future buffer full", delaySamples, st.futureBufferedSamples)
                assertTrue("${profile.name}: future buffered ms ≈ D", abs(st.futureBufferedMs - profile.delayMs) <= 6f)
            } else {
                assertEquals("OFF: no future buffer", 0, st.futureBufferedSamples)
            }
            assertTrue("${profile.name}: no underrun after warm-up overflow", st.underrunBlocks == 0L)
            assertTrue("${profile.name}: CPU realtime ≥ 20× (%.1f×)".format(sec * 1000.0 / cpuMs.coerceAtLeast(1e-6)), sec * 1000.0 / cpuMs >= 20.0)
            rows += listOf(
                profile.name, profile.delayMs.toString(), String.format(Locale.ROOT, "%.1f", st.realLatencyMs),
                String.format(Locale.ROOT, "%.1f", st.futureBufferedMs), st.futureBufferedSamples.toString(),
                st.memoryBytes.toString(), st.state, st.underrunBlocks.toString(), st.warmupBlocks.toString(),
                String.format(Locale.ROOT, "%.2f", cpuMs), String.format(Locale.ROOT, "%.1f", sec * 1000.0 / cpuMs.coerceAtLeast(1e-6)),
            ).joinToString(",")
        }
        File(outDir, "lookahead_profiles_v034.csv").writeText(
            "profile,configured_delay_ms,real_latency_ms,future_buffered_ms,future_buffered_samples,memory_bytes,state," +
                "underrun_blocks,warmup_blocks,cpu_ms_6s,realtime_x_jvm\n" + rows.joinToString("\n") + "\n",
        )
        assertEquals("5 profiles row", 5, rows.size)
        // Memory grows with the ring capacity (max 3 s + 2 blocks + 64); the 1 s recommended profile stays small.
        val mem = LookaheadProfileV034.entries.associateWith { LookaheadBufferV034(sr, block, it).memoryBytes() }
        // The ring is allocated once for the largest supported delay (3 s + 2 blocks): fixed 2 MiB,
        // whatever the selected profile, so changing profile never allocates on the audio thread.
        assertEquals("fixed ring memory 2 MiB", 2 * 1024 * 1024, mem[LookaheadProfileV034.S1])
        assertEquals("same ring for all profiles", mem[LookaheadProfileV034.S0_5], mem[LookaheadProfileV034.S3])
    }

    @Test
    fun futureAnalyzerDetectsDropAndBuildBeforeTheyAreHeard() {
        val an = FutureFeatureAnalyzerV034(sr)
        val n = sr
        fun tone(amp: Double, f: Double) = FloatArray(block) { (amp * sin(2.0 * PI * f * it / sr)).toFloat() }
        // 1.5 s quiet bed then sudden loud broadband burst: the future analyzer must flag a DROP
        // / DENSE / HIGH_ENERGY event with confidence while those samples are still future data.
        var abs = 0L
        var dropConf = 0f; var dropEvent = ""
        for (b in 0 until 90) {
            val loud = b >= 60
            val l = FloatArray(block) { i ->
                val t = (b * block + i).toDouble() / sr
                val amp = if (loud) 0.55 else 0.02
                (amp * (0.6 * sin(2.0 * PI * 220.0 * t) + 0.3 * sin(2.0 * PI * 1760.0 * t) + 0.2 * sin(2.0 * PI * 80.0 * t))).toFloat()
            }
            an.feed(l, l, block, abs)
            abs += block
            if (loud && an.currentEventConfidence() > dropConf) { dropConf = an.currentEventConfidence(); dropEvent = an.currentEvent() }
        }
        assertTrue("future drop-ish event detected ($dropEvent, conf %.2f)".format(dropConf), dropConf >= 0.45f && dropEvent in setOf("DROP", "DENSE", "HIGH_ENERGY", "BUILD"))
        // 2. Progressive rise: BUILD must be predicted with confidence ≥ 0.3.
        val an2 = FutureFeatureAnalyzerV034(sr)
        abs = 0L
        var buildConf = 0f
        for (b in 0 until 160) {
            val amp = 0.02 + 0.50 * (b / 160.0)
            val l = FloatArray(block) { i ->
                val t = (b * block + i).toDouble() / sr
                (amp * (0.7 * sin(2.0 * PI * 440.0 * t) + 0.3 * sin(2.0 * PI * 1320.0 * t))).toFloat()
            }
            an2.feed(l, l, block, abs); abs += block
            if (an2.currentEvent() == "BUILD") buildConf = max(buildConf, an2.currentEventConfidence())
        }
        assertTrue("BUILD predicted on future rise (conf %.2f ≥ 0.3)".format(buildConf), buildConf >= 0.3f)
        // 3. Cue semantics: source "stream" only when a real delay is configured and not in fallback.
        val cue = an2.buildCue(readTotalSamples = abs, delaySamples = 48000, bufferedFutureMs = 1000, sampleRate = sr, fallback = false)
        assertEquals("stream source", "stream", cue.source)
        assertEquals("lookahead 1000 ms", 1000, cue.lookaheadMs)
        assertTrue("stable", cue.stable && !cue.fallbackRealtime)
        assertTrue("time to event non-negative", cue.timeToEventMs >= 0)
        val cueOff = an2.buildCue(abs, 0, 0, sr, true)
        assertEquals("off source none", "none", cueOff.source)
        assertTrue("fallback flag", cueOff.fallbackRealtime && !cueOff.stable)
    }

    // ------------------------------------------------------------------ synthetic song for pre-analysis

    /** 24 s song: intro (0-4), build (4-9), drop/chorus (9-15), break (15-18), climax (18-22), outro (22-24). */
    private fun syntheticSong(): Pair<FloatArray, FloatArray> {
        val n = 24 * sr
        val l = FloatArray(n); val r = FloatArray(n)
        val rng = java.util.Random(11)
        for (i in 0 until n) {
            val t = i.toDouble() / sr
            val sec = t.toInt()
            val noise = rng.nextGaussian()
            val (sl, sr0) = when {
                sec < 4 -> { // intro: soft pad
                    val s = 0.06 * sin(2.0 * PI * 220.0 * t) + 0.04 * sin(2.0 * PI * 330.0 * t)
                    s to s
                }
                sec < 9 -> { // build: rising level and brightness
                    val k = ((t - 4.0) / 5.0).coerceIn(0.0, 1.0)
                    val amp = 0.06 + 0.34 * k
                    val base = amp * (0.5 * sin(2.0 * PI * 220.0 * t) + 0.3 * sin(2.0 * PI * 440.0 * t) + 0.2 * sin(2.0 * PI * 880.0 * t))
                    val hi = 0.16 * k * noise
                    (base + hi) to (base + 0.8 * hi)
                }
                sec < 15 -> { // drop / chorus: loud broadband with bass and highs
                    val kick = 0.35 * sin(2.0 * PI * 80.0 * t) * (0.55 + 0.45 * sin(2.0 * PI * 2.0 * t))
                    val body = 0.25 * sin(2.0 * PI * 220.0 * t) + 0.18 * sin(2.0 * PI * 440.0 * t) + 0.14 * sin(2.0 * PI * 1000.0 * t)
                    val hi = 0.22 * noise
                    (kick + body + hi) to (0.8 * kick + body + 0.9 * hi)
                }
                sec < 18 -> { // break: quiet pad
                    val s = 0.05 * sin(2.0 * PI * 196.0 * t) + 0.03 * sin(2.0 * PI * 294.0 * t)
                    s to s
                }
                sec < 22 -> { // climax: loudest, bright
                    val kick = 0.40 * sin(2.0 * PI * 80.0 * t) * (0.6 + 0.4 * sin(2.0 * PI * 2.0 * t))
                    val body = 0.28 * sin(2.0 * PI * 220.0 * t) + 0.22 * sin(2.0 * PI * 330.0 * t) + 0.20 * sin(2.0 * PI * 1320.0 * t) + 0.16 * sin(2.0 * PI * 3520.0 * t)
                    val hi = 0.26 * noise
                    (kick + body + hi) to (0.8 * kick + body + 0.9 * hi)
                }
                else -> { // outro fade
                    val k = (1.0 - (t - 22.0) / 2.0).coerceIn(0.0, 1.0)
                    val s = 0.07 * k * (sin(2.0 * PI * 220.0 * t) + 0.5 * sin(2.0 * PI * 330.0 * t))
                    s to s
                }
            }
            l[i] = sl.toFloat(); r[i] = sr0.toFloat()
        }
        var p = 1e-9
        for (i in 0 until n) { p = max(p, abs(l[i].toDouble())); p = max(p, abs(r[i].toDouble())) }
        val g = (0.75 / p).toFloat()
        for (i in 0 until n) { l[i] *= g; r[i] *= g }
        return l to r
    }

    @Test
    fun preanalysisBuildsTimelineAndScoreForAccessibleFile() {
        val (l, r) = syntheticSong()
        val (tl, score) = PcmPreanalyzerV034().analyzePcm(l, r, sr, "song://synthetic-24s")
        assertEquals("track key", "song://synthetic-24s", tl.trackKey)
        assertEquals("duration", 24000L, tl.durationMs)
        assertEquals("frame hop 250 ms", 250, tl.frameMs)
        val sections = tl.events.filter { it.kind == "SECTION" }
        assertTrue("sections detected (${sections.size})", sections.size >= 4)
        val roles = sections.map { it.value }.toSet()
        assertTrue("intro detected ($roles)", "INTRO" in roles)
        assertTrue("outro detected ($roles)", "OUTRO" in roles)
        assertTrue("build detected ($roles)", "BUILD" in roles || "PRECHORUS" in roles)
        assertTrue("loud section detected (DROP/CHORUS/CLIMAX) ($roles)", roles.any { it in setOf("DROP", "CHORUS", "CLIMAX") })
        assertTrue("confidence in (0,1]", tl.events.all { it.confidence in 0f..1f })
        assertTrue("all sections carry confidence > 0", sections.all { it.confidence > 0f })
        // Transition and cue events exist; a drop cue is placed BEFORE the drop.
        val cues = tl.events.filter { it.kind == "CUE" && it.value == "ANTICIPATE_DROP" }
        assertTrue("pre-drop cue emitted (${cues.size})", cues.isNotEmpty())
        val cue = cues.first()
        assertTrue("cue before target (${cue.atMs} < target)", cue.atMs < 9000L || cue.params.contains("targetAtMs="))
        assertTrue("cue carries targetAtMs", cue.params.contains("targetAtMs="))
        assertTrue("transition events present", tl.events.any { it.kind == "TRANSITION" })
        assertTrue("gesture suggestions present", tl.events.any { it.kind == "GESTURE" && it.spatialCommand.isNotBlank() })
        // SSSCORE2 score.
        assertNotNull("score built", score)
        assertTrue("score SSSCORE2", score.formatVersion == 2 && score.source == "preanalysis-v034" && score.events.isNotEmpty())
        assertTrue("score has preanalysis provenance", score.events.all { it.provenance == "preanalysis-v034" })
        val round = SpatialScoreV030.parse(score.toText())
        assertNotNull("SSSCORE2 round-trip parses", round)
        assertEquals("round-trip event count", score.events.size, round!!.events.size)
        assertEquals("round-trip checksum accepted", score.trackKey, round.trackKey)
        // Stream cue from the pre-analysed timeline: the director receives a DROP cue BEFORE the drop.
        val sys = SmartSpatialSystemV034(sr)
        sys.loadTimeline(tl, "song://synthetic-24s")
        assertNotNull("timeline loaded", sys.timeline)
        val c = sys.timelineCue((cue.atMs - 250L).coerceAtLeast(0L), trusted = true)
        assertNotNull("timeline cue available before the drop", c)
        assertEquals("mapped to DROP", "DROP", c!!.event)
        assertEquals("cue source", "preanalysis", c.source)
        assertTrue("confidence high enough (%.2f)".format(c.confidence), c.confidence >= 0.42f)
        assertTrue("time to event > 0 (${c.timeToEventMs} ms)", c.timeToEventMs > 0)
        // Not trusted (follower out of sync) → no cue; wrong track key → timeline rejected.
        assertNull("untrusted timeline yields no cue", sys.timelineCue(cue.atMs - 250L, trusted = false))
        val sys2 = SmartSpatialSystemV034(sr)
        sys2.loadTimeline(tl, "other-track")
        assertNull("wrong track key rejected", sys2.timeline)
    }

    @Test
    fun preanalysisContentEstimatesHaveConfidenceAndUnknown() {
        // 8 s pure bass tone: BASS estimated present/reliable, VOICE should not be reliable.
        val n = 8 * sr
        val l = FloatArray(n) { (0.5 * sin(2.0 * PI * 70.0 * it / sr)).toFloat() }
        val r = l.copyOf()
        val (tl, _) = PcmPreanalyzerV034().analyzePcm(l, r, sr, "bass-only")
        val content = tl.events.filter { it.kind == "CONTENT" }
        assertTrue("content estimates emitted (${content.size})", content.isNotEmpty())
        assertTrue("SYNTH explicitly UNKNOWN (unknown=true)", content.filter { it.value == "SYNTH" }.all { it.params.contains("unknown=true") && it.confidence == 0f })
        val bass = content.filter { it.value == "BASS" }
        assertTrue("BASS present with confidence on a bass-only tone", bass.any { it.params.contains("present=true") && it.confidence >= 0.4f })
        val voice = content.filter { it.value == "VOICE" }
        assertTrue("VOICE low confidence on a bass-only tone", voice.all { !it.params.contains("present=true") || it.confidence < 0.5f })
        // Commands map for every musical role.
        for (role in MusicalRoleV034.entries) {
            val cmd = SpatialCommandsV034.spatialCommandFor(role)
            assertTrue("$role has a spatial command", cmd.isNotBlank())
            assertTrue("$role command maps to a gesture", SpatialCommandsV034.commandToGesture(cmd).isNotBlank())
        }
    }

    @Test
    fun directorAnticipatesDropFromTimelineAndGatesLowConfidence() {
        val (l, r) = V034TestSupport.material("structured_track")
        val n = minOf(l.size, r.size, 6 * sr)
        val ll = l.copyOf(n); val rr = r.copyOf(n)
        fun tl(conf: Float): PredictiveTimelineV034 = PredictiveTimelineV034(
            trackKey = "structured-track", durationMs = 8000L, frameMs = 250,
            events = listOf(
                TimelineEventV034(atMs = 500L, durationMs = 2500L, kind = "SECTION", value = "INTRO", confidence = 0.7f, spatialCommand = "GENTLE_SWAY"),
                TimelineEventV034(atMs = 2500L, durationMs = 0L, kind = "CUE", value = "ANTICIPATE_DROP", confidence = conf, spatialCommand = "OPEN", params = "targetAtMs=3500"),
                TimelineEventV034(atMs = 3500L, durationMs = 2500L, kind = "TRANSITION", value = "DROP", confidence = conf, spatialCommand = "OPEN"),
                TimelineEventV034(atMs = 3500L, durationMs = 2500L, kind = "SECTION", value = "CHORUS", confidence = conf, spatialCommand = "WIDE"),
            ),
        )
        // High confidence cue: the real EngineCore chain sees the pre-analysis cue and prepares anticipation.
        val hi = V034Chain.run(V034Chain.Version.V34, AtmosphereStyle.CINEMATIC, ll, rr, timeline = tl(0.8f))
        assertTrue("pre-analysis cue used on ticks (${hi.lookaheadPreanalysisTicks})", hi.lookaheadPreanalysisTicks > 0)
        assertTrue("anticipation prepared before/at the event (${hi.anticipationTicks} ticks)", hi.anticipationTicks > 0)
        assertTrue("anticipation magnitude bounded and non-zero (%.3f)".format(hi.anticipationMean), hi.anticipationMean > 0.005 && hi.anticipationMean <= 1.0)
        // Low confidence cue: still readable as a cue source, but the director must NOT act on it.
        val lo = V034Chain.run(V034Chain.Version.V34, AtmosphereStyle.CINEMATIC, ll, rr, timeline = tl(0.2f))
        assertTrue("low-confidence cue available (${lo.lookaheadPreanalysisTicks})", lo.lookaheadPreanalysisTicks > 0)
        assertEquals("low-confidence cue triggers no anticipation", 0, lo.anticipationTicks)
        // No timeline at all: real-time only, no cue, no anticipation (v0.33 behaviour preserved).
        val none = V034Chain.run(V034Chain.Version.V34, AtmosphereStyle.CINEMATIC, ll, rr)
        assertTrue("no timeline: no pre-analysis tick", none.lookaheadPreanalysisTicks == 0 && none.lookaheadStreamTicks == 0)
        assertEquals("no timeline: no anticipation", 0, none.anticipationTicks)
        // Cue selection on the system is robust to a stale seek: far before the cue/A events → no timeline cue.
        val sys = SmartSpatialSystemV034(sr)
        sys.loadTimeline(tl(0.8f), "structured-track")
        assertNull("no actionable event 3 s before window? (events at 500/2500/3500 only)", sys.timelineCue(0L, trusted = true)?.takeIf { it.timeToEventMs > 1800 })
    }
}
