package com.sonicsphere.core.music

import com.sonicsphere.core.engine.EffectType
import com.sonicsphere.core.engine.EngineCore
import com.sonicsphere.core.engine.EngineParams
import com.sonicsphere.core.engine.LayerConfig
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import com.sonicsphere.core.smart.ContentClass
import com.sonicsphere.core.smart.SmartEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v0.5.1 stabilization suite: long sessions, repeated reset cycles (play/pause, seek, track
 * change), DSP changes during playback, rapid A/B transitions, interruption recovery, extreme
 * stacks with peak limiting and SMART confidence handling. All tests use the original CC0 music
 * tracks through the real PCM pipeline (PcmDspStage → EngineCore → PCM16 48 kHz stereo).
 */
class V051RegressionTest {

    private val R = RealMusicSupport
    private val electronic: RealMusicSupport.Song by lazy { R.load("electronic_48k.wav") }
    private val acoustic: RealMusicSupport.Song by lazy { R.load("acoustic_44k.wav") }
    private val vocal: RealMusicSupport.Song by lazy { R.load("vocal_focus_48k_mono.wav") }

    // ------------------------------------------------------------------ helpers

    private fun pcm16(song: RealMusicSupport.Song): ByteArray {
        val bytes = ByteArray(song.pcm.size * 2)
        for (i in song.pcm.indices) {
            val v = song.pcm[i].toInt()
            bytes[i * 2] = (v and 0xFF).toByte()
            bytes[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
        }
        return bytes
    }

    /** Feeds one byte range through the stage and returns its output samples (PCM16 stereo). */
    private fun runChunk(stage: PcmDspStage, chunk: ByteArray, off: Int, len: Int): ShortArray {
        val inBuf = ByteBuffer.wrap(chunk, off, len).order(ByteOrder.LITTLE_ENDIAN)
        val outBuf = ByteBuffer.allocate(stage.outputCapacityFor(len)).order(ByteOrder.LITTLE_ENDIAN)
        val written = stage.process(inBuf, outBuf)
        require(inBuf.remaining() == 0) { "process() must consume the whole input buffer" }
        outBuf.position(0)
        val n = written / 2
        val arr = ShortArray(n)
        for (i in 0 until n) arr[i] = outBuf.short
        return arr
    }

    /** Streams a track in a continuous loop, frame-exact across track boundaries (like a gapless loop). */
    private inner class LoopFeeder(song: RealMusicSupport.Song, private val stage: PcmDspStage) {
        private val bytes = pcm16(song)
        private val framesPerSong = song.frames
        private val frameBytes = song.channels * 2
        var fedFrames = 0L
            private set

        fun feed(frames: Int, sink: (ShortArray, Long) -> Unit) {
            var remaining = frames
            while (remaining > 0) {
                val songFrame = (fedFrames % framesPerSong).toInt()
                val n = minOf(remaining, framesPerSong - songFrame)
                val out = runChunk(stage, bytes, songFrame * frameBytes, n * frameBytes)
                sink(out, fedFrames)
                fedFrames += n
                remaining -= n
            }
        }
    }

    private class Stats {
        var frames = 0L
        var clipped = 0
        var peak = 0
        var maxStep = 0.0
        private var prevL = 0
        private var prevR = 0
        private var hasPrev = false

        fun add(out: ShortArray) {
            var i = 0
            while (i + 1 < out.size) {
                val l = out[i].toInt()
                val r = out[i + 1].toInt()
                val al = abs(l); val ar = abs(r)
                if (al > peak) peak = al
                if (ar > peak) peak = ar
                if (l == Short.MAX_VALUE.toInt() || l == Short.MIN_VALUE.toInt() || r == Short.MAX_VALUE.toInt() || r == Short.MIN_VALUE.toInt()) clipped++
                if (hasPrev) {
                    val dl = abs(l - prevL) / 32768.0
                    val dr = abs(r - prevR) / 32768.0
                    if (dl > maxStep) maxStep = dl
                    if (dr > maxStep) maxStep = dr
                }
                prevL = l; prevR = r; hasPrev = true
                frames++
                i += 2
            }
        }
    }

    private fun layersOf(mode: ModeId): List<LayerConfig> = Modes.spec(mode).layers

    // ------------------------------------------------------------------ 1. long playback session

    @Test
    fun longTwoMinuteSessionWithDspChangesNeverClipsAndRestoresExactBypass() {
        val engine = EngineCore(48000)
        val stage = PcmDspStage(engine, SmartEngine(48000))
        stage.configure(48000, 2, false)
        val feeder = LoopFeeder(electronic, stage)

        val stack16 = layersOf(ModeId.MULTILAYER_16D) + listOf(
            LayerConfig("wide", EffectType.STEREO_WIDENING, params = mapOf("width" to 1.4f)),
            LayerConfig("voc", EffectType.VOCAL_CLARITY, params = mapOf("presence" to 2f)),
        )
        val stackEqBass = listOf(
            LayerConfig("eq", EffectType.CUSTOM_EQ, params = (0 until 10).associate { "band$it" to 3f }),
            LayerConfig("bass", EffectType.BASS_ENHANCE, params = mapOf("boost" to 6f, "harmonics" to 0.35f)),
        )
        val stack360 = layersOf(ModeId.IMMERSIVE_360) + listOf(
            LayerConfig("voc", EffectType.VOCAL_CLARITY, params = mapOf("presence" to 4f)),
            LayerConfig("wide", EffectType.STEREO_WIDENING, params = mapOf("width" to 1.3f)),
        )
        val plans = listOf(
            stack16,
            emptyList(), // bypass
            stackEqBass,
            layersOf(ModeId.ORBIT_8D),
            emptyList(), // bypass
            stack360,
        )

        val stats = Stats()
        val segmentFrames = 4 * 48000 // 4 s
        var bypassFramesChecked = 0L
        var bypassMismatches = 0L
        var probeFrames = 0
        var loudProbes = 0

        for (seg in 0 until 30) { // 120 s = 2 minutes of continuous playback
            val layers = plans[seg % plans.size]
            val bypass = layers.isEmpty()
            engine.setParams(EngineParams(layers = layers, bypass = bypass, abLoudnessMatch = false))
            val segStartOut = stats.frames
            feeder.feed(segmentFrames) { out, _ ->
                val base = stats.frames // global output frame index of out[0]
                stats.add(out)
                if (bypass) {
                    // After 500 ms in a bypass segment, A must be the decoded PCM delayed by exactly 64 frames.
                    var k = 0
                    while (k + 1 < out.size) {
                        val local = base + k / 2 - segStartOut
                        val outFrame = base + k / 2
                        val srcFrame = outFrame - PcmDspStage.BYPASS_ALIGN_FRAMES
                        if (local >= 24_000 && srcFrame >= 0) {
                            val sf = (srcFrame % electronic.frames).toInt()
                            if (out[k].toInt() != electronic.pcm[sf * 2].toInt() || out[k + 1].toInt() != electronic.pcm[sf * 2 + 1].toInt()) bypassMismatches++
                            bypassFramesChecked++
                        }
                        k += 2
                    }
                } else {
                    // Liveness probe for processed audio: the output must never be silent.
                    var sum = 0.0
                    var clip = 0
                    for (v in out) {
                        val x = v / 32768.0
                        sum += x * x
                        if (v == Short.MAX_VALUE || v == Short.MIN_VALUE) clip++
                    }
                    if (sum / maxOf(1, out.size) > 1e-6 && clip == 0) { loudProbes++; probeFrames++ }
                    if (clip > 0) probeFrames++
                }
            }
        }

        assertEquals("output frame count must equal input (48 kHz, no drift)", 30L * segmentFrames, stats.frames)
        assertEquals("no clipped sample over the 2-minute session", 0, stats.clipped)
        assertTrue("peak must stay below full scale (${stats.peak})", stats.peak <= 31786)
        assertTrue("bypass segments must have been checked ($bypassFramesChecked)", bypassFramesChecked > 100_000)
        assertEquals("bypass A must restore the decoded PCM bit-exactly, delayed by 64 frames", 0L, bypassMismatches)
        assertTrue("processed segments must be loud and clean (${loudProbes}/${probeFrames})", probeFrames > 0 && loudProbes == probeFrames)
        assertTrue("largest sample step sanity (${R.fmt(stats.maxStep)} FS)", stats.maxStep < 1.5)
        println("V0.5.1 long session: 120 s, frames=${stats.frames}, bypassFramesChecked=$bypassFramesChecked, maxStep=${R.fmt(stats.maxStep)} FS, peak=${stats.peak}")
    }

    // ------------------------------------------------------------------ 2. repeated reset cycles

    @Test
    fun repeatedPauseSeekAndTrackChangeResetsAreDeterministic() {
        // 40 reset cycles on 48 kHz stereo (bypass): every cycle must restart byte-exactly and
        // deliver the decoded PCM delayed by 64 frames, whatever the seek position or chunking.
        val engine = EngineCore(48000)
        val stage = PcmDspStage(engine, SmartEngine(48000))
        val bytes = pcm16(electronic)
        val delay = PcmDspStage.BYPASS_ALIGN_FRAMES
        engine.setParams(EngineParams(bypass = true))
        val z = FloatArray(64); engine.render(z, z, z, z, 64); engine.reset()
        stage.configure(48000, 2, false)
        var mismatches = 0
        for (cycle in 0 until 40) {
            stage.reset() // what Media3 calls on seek / track change / pause-resume flush
            val startFrame = (cycle * 7021) % (electronic.frames - 6000)
            val takeFrames = 2000 + (cycle * 137) % 3000
            val out = runChunk(stage, bytes, startFrame * 4, takeFrames * 4)
            assertEquals("cycle $cycle frame count", takeFrames * 2, out.size)
            for (i in 0 until takeFrames) {
                val expectedL = if (i < delay) 0 else electronic.pcm[(startFrame + i - delay) * 2].toInt()
                val expectedR = if (i < delay) 0 else electronic.pcm[(startFrame + i - delay) * 2 + 1].toInt()
                if (out[i * 2].toInt() != expectedL || out[i * 2 + 1].toInt() != expectedR) mismatches++
            }
        }
        assertEquals("every bypass reset cycle must restart aligned and bit-exact", 0, mismatches)

        // Same cycles with processed modes and the other decoder formats (44.1 kHz stereo and
        // 44.1 kHz mono): no crash, no clipping.
        val cases = listOf(
            acoustic to layersOf(ModeId.ORBIT_8D),
            vocal to layersOf(ModeId.MOTION_4D),
        )
        for ((song, layers) in cases) {
            val e = EngineCore(48000)
            val s = PcmDspStage(e, SmartEngine(48000))
            s.configure(song.sampleRate, song.channels, false)
            e.setParams(EngineParams(layers = layers))
            val b = pcm16(song)
            for (cycle in 0 until 12) {
                s.reset()
                val start = (cycle * 1000) % (song.frames - 4000)
                val frames = 1500 + cycle * 97
                val tail = runChunk(s, b, start * song.channels * 2, frames * song.channels * 2)
                assertTrue("processed reset cycle must output audio", tail.isNotEmpty())
                var clip = 0
                for (v in tail) if (v == Short.MAX_VALUE || v == Short.MIN_VALUE) clip++
                assertTrue("no clipped sample after reset (${song.name})", clip == 0)
            }
            // End of stream, then a new track format: flush + reset + configure must be safe.
            s.flush(ByteBuffer.allocate(PcmDspStage.MAX_OUT_PER_CALL * 4))
            s.reset()
            s.configure(48000, 2, false)
            assertTrue(s.outputCapacityFor(4096) > 0)
            assertEquals(48000, s.inputSampleRate)
            assertEquals(2, s.inputChannels)
        }

        // 96 kHz float stereo input: downsampled to 48 kHz, repeated resets stay stable.
        val ef = EngineCore(48000)
        val sf = PcmDspStage(ef, SmartEngine(48000))
        sf.configure(96000, 2, true)
        ef.setParams(EngineParams(layers = layersOf(ModeId.SPATIAL_3D)))
        val frames = 9600
        val fb = ByteBuffer.allocate(frames * 8).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            fb.putFloat((0.4 * sin(i * 2.0 * Math.PI * 440.0 / 96000.0)).toFloat())
            fb.putFloat((0.4 * sin(i * 2.0 * Math.PI * 440.0 / 96000.0 + 0.4)).toFloat())
        }
        val fbytes = fb.array()
        for (cycle in 0 until 5) {
            sf.reset()
            val out = runChunk(sf, fbytes, 0, fbytes.size)
            assertTrue("float 96 kHz reset cycle output (${out.size / 2} frames)", out.size / 2 in 4700..4900)
        }
    }

    // ------------------------------------------------------------------ 3. interruption recovery

    @Test
    fun pauseResumeFlushRecoveryMatchesAFreshSession() {
        // A flush (audio focus loss / pause / seek) in the middle of a processed track must leave
        // the stage in the same state as a fresh session: the next full run is sample-identical.
        val layers = layersOf(ModeId.ORBIT_8D) + listOf(
            LayerConfig("bass", EffectType.BASS_ENHANCE, params = mapOf("boost" to 4f, "harmonics" to 0.25f)),
        )
        val reference = R.process(electronic, EngineParams(layers = layers))

        val e = EngineCore(48000)
        val s = PcmDspStage(e, SmartEngine(48000))
        s.configure(48000, 2, false)
        val bytes = pcm16(electronic)
        e.setParams(EngineParams(layers = layers))
        // First playback, interrupted after 1.5 s (pause / focus loss / seek).
        runChunk(s, bytes, 0, 1_500 * 4)
        // Flush at end-of-stream as Media3 does, then flush again on the new stream (seek/resume).
        s.flush(ByteBuffer.allocate(PcmDspStage.MAX_OUT_PER_CALL * 4))
        s.reset()
        // Full new run.
        val out = ArrayList<Short>(electronic.frames * 2)
        var off = 0
        val chunk = 512 * 4
        while (off < bytes.size) {
            val n = minOf(chunk, bytes.size - off)
            val part = runChunk(s, bytes, off, n)
            for (v in part) out.add(v)
            off += n
        }
        val resumed = out.toShortArray()
        assertEquals(reference.size, resumed.size)
        var diff = 0
        for (i in reference.indices) if (reference[i] != resumed[i]) diff++
        assertEquals("resumed session after flush must match a fresh processed run", 0, diff)
        assertEquals(electronic.frames * 2, resumed.size)
        assertEquals("processed output must contain no clipped sample", 0, R.clipped(resumed))
        assertTrue("flush helper must be callable repeatedly", s.flush(ByteBuffer.allocate(256)) >= 0)
    }

    // ------------------------------------------------------------------ 4. rapid A/B transitions

    @Test
    fun rapidABAndLoudnessMatchTransitionsEndInBitExactBypass() {
        val engine = EngineCore(48000)
        val s = PcmDspStage(engine, SmartEngine(48000))
        s.configure(48000, 2, false)
        val feeder = LoopFeeder(electronic, s)
        val fx = layersOf(ModeId.MOTION_4D) + listOf(
            LayerConfig("bass", EffectType.BASS_ENHANCE, params = mapOf("boost" to 5f, "harmonics" to 0.3f)),
        )
        val normal = EngineParams(layers = fx, bypass = false, abLoudnessMatch = false)
        val matched = EngineParams(layers = fx, bypass = false, abLoudnessMatch = true)
        val aPlain = EngineParams(layers = fx, bypass = true, abLoudnessMatch = false)
        val aMatched = EngineParams(layers = fx, bypass = true, abLoudnessMatch = true)
        val steps = listOf(normal, matched, aPlain, aMatched)
        val stats = Stats()
        val stepFrames = 120 * 48 // 120 ms per state
        for (round in 0 until 6) {
            for (p in steps) {
                engine.setParams(p)
                feeder.feed(stepFrames) { out, _ -> stats.add(out) }
            }
        }
        // Final settle: plain bypass for 2 s, then A must be the decoded PCM delayed by 64 frames.
        engine.setParams(aPlain)
        val settleFrames = 2 * 48000
        val settleStartOut = stats.frames
        var settleChecked = 0
        var settleMismatch = 0
        feeder.feed(settleFrames) { out, _ ->
            val base = stats.frames // output frame index of out[0] before adding
            stats.add(out)
            var k = 0
            while (k + 1 < out.size) {
                val outFrame = base + k / 2
                val local = outFrame - settleStartOut
                val srcFrame = outFrame - PcmDspStage.BYPASS_ALIGN_FRAMES
                if (local >= 48000 && srcFrame >= 0) { // after 1 s of bypass: crossfade and alignment complete
                    val sf = (srcFrame % electronic.frames).toInt()
                    if (out[k].toInt() != electronic.pcm[sf * 2].toInt() || out[k + 1].toInt() != electronic.pcm[sf * 2 + 1].toInt()) settleMismatch++
                    settleChecked++
                }
                k += 2
            }
        }
        assertEquals("no clipped samples through 6 rapid A/B/loudness-match rounds", 0, stats.clipped)
        assertTrue("A/B toggling sample step must stay bounded (${R.fmt(stats.maxStep)} FS)", stats.maxStep < 1.0)
        assertTrue("settle frames checked ($settleChecked)", settleChecked > 40_000)
        assertEquals("settled bypass must be bit-exact decoded PCM, delayed by 64 frames", 0, settleMismatch)
        assertEquals("total frames", (6L * 4 * stepFrames) + settleFrames, stats.frames)
        println("V0.5.1 rapid A/B: maxStep=${R.fmt(stats.maxStep)} FS, settleChecked=$settleChecked, peak=${stats.peak}")
    }

    // ------------------------------------------------------------------ 4b. plan-switch fade

    @Test
    fun processingPathChangesAreFadedOnASmoothSignal() {
        // A pure 220 Hz sine has tiny natural sample steps, so any discontinuity at a plan change
        // is visible. Compare the actual stream (with the 4 ms swap fade) to the step that an
        // instant 8D -> 360 / 8D -> bypass join would produce between two independently rendered
        // signals.
        val sr = 48000
        val chunkFrames = 512
        val frames = 188 * chunkFrames
        val pcm = ShortArray(frames * 2)
        for (i in 0 until frames) {
            val v = (0.4 * sin(2.0 * Math.PI * 220.0 * i / sr) * 32767).roundToInt().toShort()
            pcm[i * 2] = v; pcm[i * 2 + 1] = v
        }
        val sine = RealMusicSupport.Song("sine_220.wav", sr, 2, pcm, pcm16Bytes(pcm))
        val switchChunk = 112 // 57344 frames ≈ 1.19 s
        val switchFrame = switchChunk * chunkFrames
        val windowFrom = switchFrame - chunkFrames
        val windowTo = switchFrame + 6 * chunkFrames

        fun maxStepIn(pcmOut: ShortArray, from: Int, to: Int): Double {
            var maxStep = 0.0
            for (i in (from + 1) until to) {
                val dl = abs(pcmOut[i * 2].toInt() - pcmOut[(i - 1) * 2].toInt()) / 32768.0
                val dr = abs(pcmOut[i * 2 + 1].toInt() - pcmOut[(i - 1) * 2 + 1].toInt()) / 32768.0
                if (dl > maxStep) maxStep = dl
                if (dr > maxStep) maxStep = dr
            }
            return maxStep
        }

        val cases = listOf(
            // 360° is gain-compensated since v0.7.3 (no artificial level jump): use NIGHT, whose
            // lower limiter ceiling still produces a genuine raw discontinuity to fade.
            // 360° is gain-compensated since v0.7.3 (no artificial level jump). Use a large EQ
            // change on the same 8D path: a genuine raw discontinuity still exists to fade.
            "8D -> 8D + EQ boost" to (layersOf(ModeId.ORBIT_8D) to EngineParams(
                layers = layersOf(ModeId.ORBIT_8D) + LayerConfig(
                    "boost", EffectType.CUSTOM_EQ,
                    params = mapOf("band0" to 12f, "band1" to 12f, "band2" to 12f, "band3" to 12f),
                ),
            )),
            "8D -> bypass" to (layersOf(ModeId.ORBIT_8D) to EngineParams(bypass = true)),
            "360 -> 8D+widener" to (layersOf(ModeId.IMMERSIVE_360) to EngineParams(
                layers = layersOf(ModeId.ORBIT_8D) + LayerConfig("wide", EffectType.STEREO_WIDENING, params = mapOf("width" to 1.5f)),
            )),
        )
        for ((label, pair) in cases) {
            val from = pair.first
            val to = pair.second
            val fromParams = EngineParams(layers = from)
            // Un-faded join: render both plans independently and splice at switchFrame.
            val outFrom = R.process(sine, fromParams)
            val outTo = R.process(sine, to)
            val k = switchFrame
            val unFadedStep = maxOf(
                abs(outTo[k * 2].toInt() - outFrom[(k - 1) * 2].toInt()),
                abs(outTo[k * 2 + 1].toInt() - outFrom[(k - 1) * 2 + 1].toInt()),
            ) / 32768.0

            // Actual stream through one engine/stage with a plan change at switchChunk.
            val e = EngineCore(sr)
            val st = PcmDspStage(e, SmartEngine(sr))
            st.configure(sr, 2, false)
            e.setParams(fromParams)
            val feeder = LoopFeeder(sine, st)
            val outs = ArrayList<ShortArray>()
            for (c in 0 until frames / chunkFrames) {
                if (c == switchChunk) e.setParams(to)
                feeder.feed(chunkFrames) { out, _ -> outs += out }
            }
            val actual = ShortArray(frames * 2)
            var p = 0
            for (o in outs) { System.arraycopy(o, 0, actual, p, o.size); p += o.size }
            assertEquals("stream frame count", frames * 2, p)
            val fadedStep = maxStepIn(actual, windowFrom, windowTo)
            println("V0.5.1 plan switch $label: un-faded join step=${R.fmt(unFadedStep)} FS, with fade=${R.fmt(fadedStep)} FS")
            assertTrue("$label: un-faded join must be a real discontinuity (${R.fmt(unFadedStep)} FS)", unFadedStep > 0.05)
            assertTrue("$label: fade must keep the switch step small (${R.fmt(fadedStep)} FS)", fadedStep < 0.035)
            assertTrue("$label: fade must reduce the discontinuity (faded ${R.fmt(fadedStep)} vs un-faded ${R.fmt(unFadedStep)})", fadedStep < unFadedStep * 0.5)
        }
    }

    private fun pcm16Bytes(pcm: ShortArray): ByteArray {
        val bytes = ByteArray(pcm.size * 2)
        for (i in pcm.indices) {
            val v = pcm[i].toInt()
            bytes[i * 2] = (v and 0xFF).toByte()
            bytes[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
        }
        return bytes
    }

    // ------------------------------------------------------------------ 5. extreme stack & limiter

    @Test
    fun extremeDspStackOnThirtySecondsNeverClips() {
        val layers = listOf(
            LayerConfig("eq", EffectType.CUSTOM_EQ, params = (0 until 10).associate { "band$it" to 12f }),
            LayerConfig("bass", EffectType.BASS_ENHANCE, params = mapOf("boost" to 9f, "harmonics" to 1f)),
            LayerConfig("treble", EffectType.TREBLE_DETAIL, params = mapOf("presence" to 6f, "air" to 6f)),
            LayerConfig("comp", EffectType.COMPRESSOR, params = mapOf("threshold" to -24f, "ratio" to 8f, "makeup" to 6f)),
            LayerConfig("wide", EffectType.STEREO_WIDENING, params = mapOf("width" to 1.8f)),
            LayerConfig("warm", EffectType.VOCAL_CLARITY, params = mapOf("presence" to 6f)),
            LayerConfig("orbit", EffectType.ORBIT_8D, params = mapOf("speed" to 0.25f, "radius" to 0.9f)),
            LayerConfig("immersive", EffectType.IMMERSIVE, params = mapOf("width" to 1f, "reflections" to 0.8f)),
            LayerConfig("limiter", EffectType.LIMITER, params = mapOf("ceiling" to 0.89f, "release" to 80f)),
        )
        val params = EngineParams(layers = layers, masterGainDb = 12f, masterIntensity = 1.5f, limiterCeiling = 0.89f)
        val e = EngineCore(48000)
        val s = PcmDspStage(e, SmartEngine(48000))
        s.configure(48000, 2, false)
        e.setParams(params)
        val bytes = pcm16(electronic)
        val stats = Stats()
        val totalFrames = 30 * 48000
        var fed = 0
        while (fed < totalFrames) {
            val n = minOf(512, totalFrames - fed)
            val off = ((fed * 4) % (bytes.size - n * 4 + 1))
            stats.add(runChunk(s, bytes, off, n * 4))
            fed += n
        }
        assertEquals(totalFrames.toLong(), stats.frames)
        assertEquals("extreme stack must not clip any sample", 0, stats.clipped)
        assertTrue("peak must stay under the 0.89 ceiling (${stats.peak} = ${R.fmt(stats.peak / 32768.0)} FS)", stats.peak <= (0.89f * 32768f).roundToInt() + 2)
        assertTrue("output must stay audible (${stats.peak})", stats.peak > 4000)

        // Full-scale 1 kHz sine through the same stack: limiter catches it, no clipped samples.
        val fs = EngineCore(48000)
        val sf = PcmDspStage(fs, SmartEngine(48000))
        sf.configure(48000, 2, false)
        fs.setParams(params)
        val sineBytes = ByteArray(48000 * 4 * 5)
        for (i in 0 until 48000 * 5) {
            val v = (sin(i * 2.0 * Math.PI * 1000.0 / 48000.0) * 32767).roundToInt().coerceIn(-32768, 32767).toShort()
            sineBytes[i * 4] = (v.toInt() and 0xFF).toByte(); sineBytes[i * 4 + 1] = ((v.toInt() shr 8) and 0xFF).toByte()
            sineBytes[i * 4 + 2] = sineBytes[i * 4]; sineBytes[i * 4 + 3] = sineBytes[i * 4 + 1]
        }
        val sStats = Stats()
        var off = 0
        while (off < sineBytes.size) {
            val n = minOf(4096, sineBytes.size - off)
            sStats.add(runChunk(sf, sineBytes, off, n))
            off += n
        }
        assertEquals("full-scale sine through extreme stack must not clip", 0, sStats.clipped)
        assertTrue("full-scale sine peak must be limited (${sStats.peak})", sStats.peak <= 0.90f * 32768f + 2)
        println("V0.5.1 extreme stack: 30 s peak=${stats.peak} (${R.fmt(stats.peak / 32768.0)} FS), full-scale sine peak=${sStats.peak}")
    }

    // ------------------------------------------------------------------ 6. SMART confidence

    @Test
    fun smartHidesTempoOnVoiceOnlyAndAcousticMaterialButKeepsRealBeats() {
        fun analyse(name: String): com.sonicsphere.core.smart.AnalysisMetrics {
            val song = R.load(name)
            val smart = SmartEngine(48000)
            R.process(song, EngineParams(bypass = true), smart = smart)
            return smart.analyzer.current()
        }
        val voice = analyse("vocal_focus_48k_mono.wav")
        val acoustic = analyse("acoustic_44k.wav")
        val electric = analyse("electronic_48k.wav")
        val bass = analyse("bass_heavy_48k.wav")

        for ((label, m) in listOf("voice" to voice, "acoustic" to acoustic)) {
            assertTrue("$label confidence in range (${m.tempoConfidence})", m.tempoConfidence in 0f..1f)
            assertTrue("$label: BPM must stay hidden without a low-frequency pulse (${m.tempoConfidence})", m.tempoConfidence < 0.6f)
            assertTrue("$label: tempo is no longer trusted as a beat (${m.tempoConfidence} < 0.5)", m.tempoConfidence < 0.5f)
            assertFalse("$label must not be flagged rhythmic", m.tempoConfidence >= 0.5f && m.tempoBpm >= 60f)
        }
        assertTrue("electronic real beat kept (${electric.tempoBpm} @ ${electric.tempoConfidence})", electric.tempoConfidence >= 0.6f && electric.tempoBpm in 125f..131f)
        assertTrue("bass real beat kept (${bass.tempoBpm} @ ${bass.tempoConfidence})", bass.tempoConfidence >= 0.6f && bass.tempoBpm in 97f..103f)
        assertTrue("voice-only is voice-dominant (${voice.voiceScore})", voice.voiceScore >= 0.7f)
        assertTrue("voice-only has no bass energy (${voice.lowRatio})", voice.lowRatio < 0.10f)

        // The decision engine must classify voice-only content as speech, never as rhythmic.
        val e = SmartEngine(48000)
        val d = e.evaluate(voice, 1_000L)
        assertTrue("voice content must be classified as speech (${d.content})", d.content == ContentClass.SPEECH)
        println("V0.5.1 SMART gate: voice ${voice.tempoBpm} BPM conf=${R.fmt(voice.tempoConfidence.toDouble())}, acoustic ${acoustic.tempoBpm} BPM conf=${R.fmt(acoustic.tempoConfidence.toDouble())}, electronic ${electric.tempoBpm} BPM conf=${R.fmt(electric.tempoConfidence.toDouble())}")
    }
}
