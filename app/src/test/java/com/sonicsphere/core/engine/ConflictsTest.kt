package com.sonicsphere.core.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM unit tests for the layer conflict detector and its explicit user fixes.
 * Nothing is changed silently: applyFix returns a new list and never mutates
 * the input.
 */
class ConflictsTest {

    private fun layer(
        id: String,
        type: EffectType,
        mix: Float = 1f,
        gainDb: Float = 0f,
        vararg params: Pair<String, Float>,
    ): LayerConfig = LayerConfig(
        id = id, type = type, enabled = true, mix = mix, gainDb = gainDb, params = params.toMap(),
    )

    private fun analyze(layers: List<LayerConfig>): List<Conflict> = ConflictDetector.analyze(layers)

    private fun codes(layers: List<LayerConfig>): List<String> = analyze(layers).map { it.code }

    /** Applies the suggested fix of every reported conflict until stable (bounded iterations). */
    private fun applyAllFixes(layers: List<LayerConfig>): List<LayerConfig> {
        var current = layers
        repeat(6) {
            val conflicts = analyze(current)
            if (conflicts.isEmpty()) return current
            var next = current
            for (c in conflicts) next = ConflictDetector.applyFix(next, c)
            if (next == current) return current
            current = next
        }
        return current
    }

    // ------------------------------------------------------------------ clean input

    @Test
    fun cleanLayersProduceNoConflict() {
        assertTrue(analyze(emptyList()).isEmpty())
        val single = listOf(layer("s", EffectType.SPATIAL_3D, 0.8f, 0f, "width" to 0.6f, "depth" to 0.2f))
        assertTrue(analyze(single).isEmpty())
        val full = listOf(
            layer("s", EffectType.ORBIT_4D, 0.7f, 0f, "speed" to 0.14f, "radius" to 0.8f),
            layer("bass", EffectType.BASS_ENHANCE, 0.4f, 0f, "boost" to 4f, "harmonics" to 0.3f),
            layer("rev", EffectType.REVERB, 0.25f, 0f, "room" to 0.7f),
            layer("wide", EffectType.STEREO_WIDENING, 0.3f, 0f, "width" to 1.5f, "protectMono" to 1f),
            layer("comp", EffectType.COMPRESSOR, 0.4f, 0f, "threshold" to -22f, "ratio" to 2.5f, "makeup" to 1.5f),
            layer("cross", EffectType.CROSSFEED, 0.3f, 0f, "level" to 0.3f),
        )
        assertTrue("unexpected: ${codes(full)}", analyze(full).isEmpty())
    }

    @Test
    fun disabledOrSilentLayersAreIgnored() {
        val layers = listOf(
            layer("r1", EffectType.REVERB, 0.2f).copy(enabled = false),
            layer("r2", EffectType.REVERB, 0.2f),
            layer("s", EffectType.SPATIAL_3D, 0f, 0f, "width" to 0.5f),
        )
        assertTrue(codes(layers).isEmpty())
    }

    // ------------------------------------------------------------------ duplicates

    @Test
    fun duplicateReverbIsReportedAndFixed() {
        val layers = listOf(
            layer("rev_soft", EffectType.REVERB, 0.2f, 0f, "room" to 0.6f),
            layer("rev_strong", EffectType.REVERB, 0.4f, 0f, "room" to 0.8f),
        )
        val conflicts = analyze(layers)
        assertEquals(listOf("DUPLICATE_REVERB"), conflicts.map { it.code })
        val c = conflicts[0]
        assertEquals(Conflict.Severity.INFO, c.severity)
        assertEquals(listOf("rev_soft", "rev_strong"), c.layerIds)
        assertEquals(2, c.message.filter { it.isDigit() }.first().digitToInt())

        val fixed = ConflictDetector.applyFix(layers, c)
        assertEquals(listOf(false, true), fixed.map { it.enabled }) // the strongest (mix 0.4) is kept
        assertTrue(analyze(fixed).isEmpty())
    }

    @Test
    fun duplicateSingletonOtherThanReverbIsAlsoMerged() {
        val layers = listOf(
            layer("i1", EffectType.IMMERSIVE, 0.3f, 0f, "width" to 0.5f),
            layer("i2", EffectType.IMMERSIVE, 0.25f, 0f, "width" to 0.5f),
        )
        assertEquals(listOf("DUPLICATE_IMMERSIVE"), codes(layers))
        val fixed = applyAllFixes(layers)
        assertEquals(1, fixed.count { it.enabled })
        assertTrue(analyze(fixed).isEmpty())
    }

    @Test
    fun strongSingleReverbIsReportedAndSoftened() {
        val layers = listOf(layer("rev", EffectType.REVERB, 0.6f, 0f, "room" to 0.8f))
        val conflicts = analyze(layers)
        assertEquals(listOf("REVERB_HIGH"), conflicts.map { it.code })
        val fixed = ConflictDetector.applyFix(layers, conflicts[0])
        assertEquals(0.35f, fixed[0].mix, 1e-6f)
        assertTrue(analyze(fixed).isEmpty())
    }

    // ------------------------------------------------------------------ spatial stack

    @Test
    fun fiveSpatialProducersHitTheLimit() {
        val layers = (0 until 5).map { i -> layer("o$i", EffectType.ORBIT_4D, 0.2f, 0f, "speed" to 0.1f + i * 0.02f) }
        val conflicts = analyze(layers)
        assertEquals(listOf("SPATIAL_LIMIT"), conflicts.map { it.code })
        assertEquals(Conflict.Severity.WARNING, conflicts[0].severity)
        assertEquals(listOf("o4"), conflicts[0].layerIds)

        val fixed = ConflictDetector.applyFix(layers, conflicts[0])
        assertFalse(fixed.first { it.id == "o4" }.enabled)
        assertEquals(4, fixed.count { it.enabled })
        assertTrue(analyze(fixed).isEmpty())
    }

    @Test
    fun spatialMixSumAboveOneAndQuarterReportsStack() {
        val layers = listOf(
            layer("s3d", EffectType.SPATIAL_3D, 0.9f, 0f, "width" to 0.6f),
            layer("imm", EffectType.IMMERSIVE, 0.6f, 0f, "width" to 0.5f),
        )
        val conflicts = analyze(layers)
        assertEquals(listOf("SPATIAL_STACK"), conflicts.map { it.code })
        assertEquals(listOf("s3d", "imm"), conflicts[0].layerIds)
        assertTrue(
            "message should mention the 1.5 sum: ${conflicts[0].message}",
            conflicts[0].message.contains("1.50") || conflicts[0].message.contains("1,50"),
        )

        val fixed = ConflictDetector.applyFix(layers, conflicts[0])
        val sum = fixed.filter { it.enabled && it.type.isSpatialStage }.sumOf { it.mix.toDouble() }.toFloat()
        assertEquals(1f, sum, 1e-4f)
        assertEquals(0.6f, fixed.first { it.id == "s3d" }.mix, 1e-4f)
        assertEquals(0.4f, fixed.first { it.id == "imm" }.mix, 1e-4f)
        assertTrue(analyze(fixed).isEmpty())
    }

    @Test
    fun spatialSumAtExactLimitIsAccepted() {
        val layers = listOf(
            layer("s3d", EffectType.SPATIAL_3D, 0.75f, 0f, "width" to 0.5f),
            layer("imm", EffectType.IMMERSIVE, 0.5f, 0f, "width" to 0.4f),
        )
        assertTrue(codes(layers).isEmpty())
    }

    // ------------------------------------------------------------------ widening / phase

    @Test
    fun wideWidenerWithImmersiveFieldReportsPhaseRisk() {
        val layers = listOf(
            layer("wide", EffectType.STEREO_WIDENING, 1f, 0f, "width" to 2.0f, "bassMono" to 140f, "protectMono" to 1f),
            layer("imm", EffectType.IMMERSIVE, 0.3f, 0f, "width" to 0.8f, "air" to 0.5f, "reflections" to 0.5f),
        )
        val conflicts = analyze(layers)
        assertEquals(listOf("PHASE_RISK"), conflicts.map { it.code })
        assertEquals(Conflict.Severity.RISK, conflicts[0].severity)
        assertEquals(listOf("wide", "imm"), conflicts[0].layerIds)

        val fixed = ConflictDetector.applyFix(layers, conflicts[0])
        val wide = fixed.first { it.id == "wide" }
        assertEquals(1.5f, wide.param("width", 0f), 1e-4f)
        assertEquals(1f, wide.param("protectMono", 0f), 1e-4f)
        assertTrue(codes(fixed).isEmpty())
    }

    @Test
    fun wideWidenerWithReverbAlsoReportsPhaseRisk() {
        val layers = listOf(
            layer("wide", EffectType.STEREO_WIDENING, 1f, 0f, "width" to 2.2f, "protectMono" to 0f),
            layer("rev", EffectType.REVERB, 0.25f, 0f, "room" to 0.7f),
        )
        val found = codes(layers)
        assertTrue(found.contains("PHASE_RISK"))
        assertTrue(found.contains("MONO_UNPROTECTED"))
        // Fixing the phase risk also re-enables mono protection, clearing both conflicts.
        val fixed = applyAllFixes(layers)
        assertFalse(codes(fixed).contains("PHASE_RISK"))
        assertFalse(codes(fixed).contains("MONO_UNPROTECTED"))
    }

    @Test
    fun unprotectedWidenerReportsMonoRisk() {
        val layers = listOf(
            layer("wide", EffectType.STEREO_WIDENING, 1f, 0f, "width" to 1.6f, "bassMono" to 120f, "protectMono" to 0f),
        )
        val conflicts = analyze(layers)
        assertEquals(listOf("MONO_UNPROTECTED"), conflicts.map { it.code })
        assertEquals(Conflict.Severity.WARNING, conflicts[0].severity)
        assertEquals(listOf("wide"), conflicts[0].layerIds)

        val fixed = ConflictDetector.applyFix(layers, conflicts[0])
        val wide = fixed.first { it.id == "wide" }
        assertEquals(1f, wide.param("protectMono", 0f), 1e-4f)
        assertEquals(140f, wide.param("bassMono", 0f), 1e-4f)
        assertTrue(codes(fixed).isEmpty())
    }

    // ------------------------------------------------------------------ dynamics / gain / bass

    @Test
    fun compressorPlusNightModeReportsDynamicsStackAndSoftensNight() {
        val layers = listOf(
            layer("comp", EffectType.COMPRESSOR, 0.8f, 0f, "threshold" to -20f, "ratio" to 4f, "makeup" to 3f),
            layer("night", EffectType.NIGHT_MODE, 0.8f, 0f, "amount" to 0.7f),
        )
        val conflicts = analyze(layers)
        assertEquals(listOf("DYNAMICS_STACK"), conflicts.map { it.code })
        assertEquals(listOf("comp", "night"), conflicts[0].layerIds)

        val fixed = ConflictDetector.applyFix(layers, conflicts[0])
        assertEquals(0.8f, fixed.first { it.id == "comp" }.mix, 1e-4f)
        assertEquals(0.35f, fixed.first { it.id == "night" }.mix, 1e-4f)
        assertTrue(codes(fixed).isEmpty())
    }

    @Test
    fun compressorPlusLoudnessSoftensLoudness() {
        val layers = listOf(
            layer("comp", EffectType.COMPRESSOR, 0.7f, 0f, "threshold" to -20f, "ratio" to 3f),
            layer("loud", EffectType.LOUDNESS_BALANCE, 0.7f, 0f, "target" to -19f, "maxBoost" to 5f),
        )
        val conflicts = analyze(layers)
        assertEquals(listOf("DYNAMICS_STACK"), conflicts.map { it.code })

        val fixed = ConflictDetector.applyFix(layers, conflicts[0])
        assertEquals(0.7f, fixed.first { it.id == "comp" }.mix, 1e-4f)
        assertEquals(0.25f, fixed.first { it.id == "loud" }.mix, 1e-4f)
        assertTrue(codes(fixed).isEmpty())
    }

    @Test
    fun loudnessAloneWithCompressorBelowHalfMixIsAccepted() {
        val layers = listOf(
            layer("comp", EffectType.COMPRESSOR, 0.4f, 0f, "threshold" to -20f, "ratio" to 3f),
            layer("loud", EffectType.LOUDNESS_BALANCE, 0.4f, 0f, "target" to -19f, "maxBoost" to 5f),
        )
        assertTrue(codes(layers).isEmpty())
    }

    @Test
    fun cumulativeGainReportsGainStackAndFixZeroesGains() {
        val layers = listOf(
            layer("s", EffectType.SPATIAL_3D, 0.5f, 6f, "width" to 0.6f),
            layer("r", EffectType.REVERB, 0.2f, 6f, "room" to 0.6f),
        )
        val conflicts = analyze(layers)
        assertEquals(listOf("GAIN_STACK"), conflicts.map { it.code })
        assertEquals(listOf("s", "r"), conflicts[0].layerIds)
        assertTrue(
            "message should mention the +12 dB sum: ${conflicts[0].message}",
            conflicts[0].message.contains("+12.0") || conflicts[0].message.contains("+12,0"),
        )

        val fixed = ConflictDetector.applyFix(layers, conflicts[0])
        assertTrue(fixed.all { it.gainDb == 0f })
        assertTrue(codes(fixed).isEmpty())
    }

    @Test
    fun loudBassWithLoudnessBoostReportsClipRiskAndFixLowersBoth() {
        val layers = listOf(
            layer("bass", EffectType.BASS_ENHANCE, 1f, 0f, "boost" to 8f, "harmonics" to 0.4f),
            layer("loud", EffectType.LOUDNESS_BALANCE, 0.5f, 0f, "target" to -19f, "maxBoost" to 8f),
        )
        val conflicts = analyze(layers)
        assertEquals(listOf("BASS_CLIP_RISK"), conflicts.map { it.code })
        assertEquals(Conflict.Severity.RISK, conflicts[0].severity)
        assertEquals(listOf("bass", "loud"), conflicts[0].layerIds)

        val fixed = ConflictDetector.applyFix(layers, conflicts[0])
        assertEquals(6f, fixed.first { it.id == "bass" }.param("boost", 0f), 1e-4f)
        assertEquals(4f, fixed.first { it.id == "loud" }.param("maxBoost", 0f), 1e-4f)
        assertTrue(codes(fixed).isEmpty())
    }

    @Test
    fun moderateBassAndLoudnessDoNotTriggerClipRisk() {
        val layers = listOf(
            layer("bass", EffectType.BASS_ENHANCE, 1f, 0f, "boost" to 6f, "harmonics" to 0.4f),
            layer("loud", EffectType.LOUDNESS_BALANCE, 0.5f, 0f, "target" to -19f, "maxBoost" to 6f),
        )
        assertFalse(codes(layers).contains("BASS_CLIP_RISK"))
    }

    // ------------------------------------------------------------------ ambisonics / orbits

    @Test
    fun ambisonicsWithWidenerReportsPhaseInformation() {
        val layers = listOf(
            layer("ambi", EffectType.AMBISONICS, 0.5f, 0f, "rotationSpeed" to 0.05f, "speakerAngle" to 1.1f, "binaural" to 1f),
            layer("wide", EffectType.STEREO_WIDENING, 0.3f, 0f, "width" to 1.5f, "protectMono" to 1f),
        )
        val conflicts = analyze(layers)
        assertEquals(listOf("AMBISONICS_PHASE"), conflicts.map { it.code })
        assertEquals(Conflict.Severity.INFO, conflicts[0].severity)
        assertEquals(listOf("ambi", "wide"), conflicts[0].layerIds)

        val fixed = ConflictDetector.applyFix(layers, conflicts[0])
        assertFalse(fixed.first { it.id == "wide" }.enabled)
        assertTrue(fixed.first { it.id == "ambi" }.enabled)
        assertTrue(codes(fixed).isEmpty())
    }

    @Test
    fun orbit4DAndOrbit8DOverOneReportMotionConflict() {
        val layers = listOf(
            layer("o4", EffectType.ORBIT_4D, 0.6f, 0f, "speed" to 0.11f),
            layer("o8", EffectType.ORBIT_8D, 0.6f, 0f, "speed" to 0.18f),
        )
        val conflicts = analyze(layers)
        assertEquals(listOf("MOTION_CONFLICT"), conflicts.map { it.code })
        assertEquals(Conflict.Severity.INFO, conflicts[0].severity)
        assertEquals(listOf("o8", "o4"), conflicts[0].layerIds)

        val fixed = ConflictDetector.applyFix(layers, conflicts[0])
        assertEquals(0.3f, fixed.first { it.id == "o4" }.mix, 1e-4f)
        assertEquals(0.6f, fixed.first { it.id == "o8" }.mix, 1e-4f)
        assertTrue(codes(fixed).isEmpty())
    }

    @Test
    fun orbit4DAndOrbit8DAtSumOneAreAccepted() {
        val layers = listOf(
            layer("o4", EffectType.ORBIT_4D, 0.5f, 0f, "speed" to 0.11f),
            layer("o8", EffectType.ORBIT_8D, 0.5f, 0f, "speed" to 0.18f),
        )
        assertFalse(codes(layers).contains("MOTION_CONFLICT"))
        assertFalse(codes(layers).contains("SPATIAL_STACK"))
    }

    // ------------------------------------------------------------------ fix purity & effectiveness

    @Test
    fun applyFixNeverMutatesTheInputListAndRemovesTheReportedCode() {
        val scenarios: List<Pair<String, List<LayerConfig>>> = listOf(
            "SPATIAL_LIMIT" to (0 until 5).map { i -> layer("o$i", EffectType.ORBIT_4D, 0.2f, 0f, "speed" to 0.1f) },
            "SPATIAL_STACK" to listOf(
                layer("s3d", EffectType.SPATIAL_3D, 0.9f, 0f, "width" to 0.6f),
                layer("imm", EffectType.IMMERSIVE, 0.6f, 0f, "width" to 0.5f),
            ),
            "DUPLICATE_REVERB" to listOf(
                layer("r1", EffectType.REVERB, 0.3f, 0f, "room" to 0.6f),
                layer("r2", EffectType.REVERB, 0.2f, 0f, "room" to 0.5f),
            ),
            "REVERB_HIGH" to listOf(layer("r", EffectType.REVERB, 0.7f, 0f, "room" to 0.8f)),
            "PHASE_RISK" to listOf(
                layer("wide", EffectType.STEREO_WIDENING, 1f, 0f, "width" to 2.1f, "protectMono" to 1f),
                layer("imm", EffectType.IMMERSIVE, 0.3f, 0f, "width" to 0.8f),
            ),
            "MONO_UNPROTECTED" to listOf(layer("wide", EffectType.STEREO_WIDENING, 1f, 0f, "width" to 1.7f, "protectMono" to 0f)),
            "DYNAMICS_STACK" to listOf(
                layer("comp", EffectType.COMPRESSOR, 0.8f, 0f, "threshold" to -20f, "ratio" to 4f),
                layer("night", EffectType.NIGHT_MODE, 0.8f, 0f, "amount" to 0.7f),
            ),
            "GAIN_STACK" to listOf(
                layer("s", EffectType.SPATIAL_3D, 0.5f, 5f, "width" to 0.5f),
                layer("r", EffectType.REVERB, 0.2f, 5f, "room" to 0.6f),
            ),
            "BASS_CLIP_RISK" to listOf(
                layer("bass", EffectType.BASS_ENHANCE, 1f, 0f, "boost" to 8f),
                layer("loud", EffectType.LOUDNESS_BALANCE, 0.5f, 0f, "maxBoost" to 8f),
            ),
            "AMBISONICS_PHASE" to listOf(
                layer("ambi", EffectType.AMBISONICS, 0.5f, 0f, "rotationSpeed" to 0.05f, "speakerAngle" to 1.1f, "binaural" to 1f),
                layer("wide", EffectType.STEREO_WIDENING, 0.3f, 0f, "width" to 1.5f, "protectMono" to 1f),
            ),
            "MOTION_CONFLICT" to listOf(
                layer("o4", EffectType.ORBIT_4D, 0.6f, 0f, "speed" to 0.11f),
                layer("o8", EffectType.ORBIT_8D, 0.6f, 0f, "speed" to 0.18f),
            ),
        )
        for ((expectedCode, layers) in scenarios) {
            val before = layers.map { it.copy(params = it.params.toMap()) }
            val conflicts = analyze(layers)
            assertTrue("$expectedCode not reported (got ${conflicts.map { it.code }})", conflicts.any { it.code == expectedCode })
            val target = conflicts.first { it.code == expectedCode }

            val fixed = ConflictDetector.applyFix(layers, target)
            // The input list and its elements are unchanged.
            assertEquals("$expectedCode mutated the input", before, layers)
            // The targeted code is gone after the fix.
            val afterCodes = analyze(fixed).map { it.code }
            assertFalse("$expectedCode still reported after fix: $afterCodes", afterCodes.contains(expectedCode))

            // Applying every suggested fix removes all conflicts and never mutates the original.
            val fullyFixed = applyAllFixes(layers)
            assertEquals("$expectedCode mutated the input during full fix", before, layers)
            assertTrue(
                "$expectedCode: conflicts remain after applying all fixes: ${analyze(fullyFixed).map { it.code }}",
                analyze(fullyFixed).isEmpty(),
            )
        }
    }

    @Test
    fun applyFixWithUnknownCodeReturnsEquivalentList() {
        val layers = listOf(
            layer("s", EffectType.SPATIAL_3D, 0.8f, 0f, "width" to 0.6f),
            layer("r", EffectType.REVERB, 0.2f, 0f, "room" to 0.6f),
        )
        val unknown = Conflict("SOMETHING_ELSE", Conflict.Severity.INFO, "t", "m", "s", listOf("s"))
        val result = ConflictDetector.applyFix(layers, unknown)
        assertEquals(layers, result)
    }
}
