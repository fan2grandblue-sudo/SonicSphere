package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * v0.40 core invariants:
 *  - bytecode-size guard: the V0.38 CPU regression root cause was a HotSpot huge method
 *    (MusicSpatialStageV038.process = 8166 bytecodes > DontCompileHugeMethods 8000, interpreted).
 *    This test parses the real class files and asserts the hot V0.41 methods stay < 8000;
 *  - neutral/inactive passthrough, honest voice ITD telemetry (0 µs, no fake width);
 *  - stability on silence/DC/hot material: finite output, no NaN, true peak ≤ 1.000.
 * JVM desktop only; no listening claim, no Pixel 6a claim.
 */
class V041CoreTest {
    private val sr = 48000
    private val block = 256

    private fun methodCodeSizes(clazz: Class<*>): Map<String, Int> {
        val path = "/" + clazz.name.replace('.', '/') + ".class"
        val bytes = clazz.getResourceAsStream(path)?.use { it.readBytes() } ?: error("class introuvable: $path")
        val dis = DataInputStream(bytes.inputStream())
        fun skipFully(n: Int) { var left = n; while (left > 0) { val sk = dis.skipBytes(left); if (sk <= 0) { dis.readByte(); left -= 1 } else left -= sk } }
        assertEquals("magic", 0xCAFEBABE.toInt(), dis.readInt())
        dis.readUnsignedShort(); dis.readUnsignedShort()
        val cpCount = dis.readUnsignedShort()
        val utf8 = HashMap<Int, String>()
        var i = 1
        while (i < cpCount) {
            val tag = dis.readUnsignedByte()
            when (tag) {
                1 -> { val len = dis.readUnsignedShort(); val b = ByteArray(len); dis.readFully(b); utf8[i] = String(b, Charsets.UTF_8) }
                3, 4 -> skipFully(4)
                5, 6 -> { skipFully(8); i++ }
                7, 8, 16, 19, 20 -> skipFully(2)
                9, 10, 11, 12, 17, 18 -> skipFully(4)
                15 -> skipFully(3)
                else -> error("tag constant pool inconnu $tag")
            }
            i++
        }
        dis.readUnsignedShort(); dis.readUnsignedShort(); dis.readUnsignedShort()
        val ifaces = dis.readUnsignedShort(); skipFully(2 * ifaces)
        // fields
        val fields = dis.readUnsignedShort()
        repeat(fields) {
            skipFully(6)
            val ac = dis.readUnsignedShort()
            repeat(ac) { skipFully(2); val len = dis.readInt(); skipFully(len) }
        }
        val out = LinkedHashMap<String, Int>()
        val methods = dis.readUnsignedShort()
        repeat(methods) {
            skipFully(2) // access_flags
            val name = utf8[dis.readUnsignedShort()] ?: "?"
            dis.readUnsignedShort()
            val ac = dis.readUnsignedShort()
            var codeLen = 0
            var sawCode = false
            repeat(ac) {
                val an = utf8[dis.readUnsignedShort()] ?: ""
                val len = dis.readInt()
                if (an == "Code") {
                    dis.readUnsignedShort(); dis.readUnsignedShort()
                    codeLen = dis.readInt(); sawCode = true
                    skipFully(len - 8)
                } else skipFully(len)
            }
            if (sawCode) out[name] = maxOf(out[name] ?: 0, codeLen)
        }
        dis.close()
        return out
    }

    @Test
    fun hotMethodsStayBelowJvmDontCompileHugeMethodsLimit() {
        val s39 = methodCodeSizes(MusicSpatialStageV041::class.java)
        val s38 = methodCodeSizes(MusicSpatialStageV038::class.java)
        val core = methodCodeSizes(com.sonicsphere.core.engine.EngineCore::class.java)
        val dir39 = methodCodeSizes(SmartSpatialDirectorV040::class.java)
        val p39 = s39["process"] ?: error("process V041 introuvable")
        val p38 = s38["process"] ?: error("process V038 introuvable")
        val render = core["render"] ?: error("EngineCore.render introuvable")
        val upd = dir39["update"] ?: error("SmartSpatialDirectorV040.update introuvable")
        println("BYTECODE39 stageV041.process=%d stageV038.process=%d EngineCore.render=%d directorV040.update=%d (limite HotSpot DontCompileHugeMethods=8000)".format(
            p39, p38, render, upd))
        assertTrue("MusicSpatialStageV041.process %d < 8000".format(p39), p39 < 8000)
        assertTrue("EngineCore.render %d < 8000".format(render), render < 8000)
        assertTrue("SmartSpatialDirectorV040.update %d < 8000".format(upd), upd < 8000)
        // Reproduce the V0.38 defect on the same build: its hot method is above the JVM limit.
        assertTrue("MusicSpatialStageV038.process %d > 8000 (défaut reproduit)".format(p38), p38 > 8000)
        // Top-3 method map printed for the report.
        for ((n, m) in listOf("stageV041" to s39, "stageV038" to s38, "engineCore" to core).map { it.first to it.second }) {
            println("BYTECODE39_TOP $n " + m.entries.sortedByDescending { it.value }.take(3).joinToString(" | ") { "${it.key}=${it.value}" })
        }
    }

    @Test
    fun inactivePassthroughVoiceItdHonestAndFiniteOnStressSignals() {
        val stage = MusicSpatialStageV041(sr, 2048)
        val l = FloatArray(block) { (0.2 * sin(2.0 * PI * 440.0 * it / sr)).toFloat() }
        val r = FloatArray(block) { (0.2 * sin(2.0 * PI * 550.0 * it / sr)).toFloat() }
        val il = l.copyOf(); val ir = r.copyOf()
        stage.process(il, ir, block, SpatialDirectiveV035(active = false, neutral = true))
        assertTrue("inactif: passthrough bit-exact", il.contentEquals(l) && ir.contentEquals(r))
        // Active stage with non-zero azimuth: voice ITD must stay honestly 0 µs.
        val active = SpatialDirectiveV035(
            style = AtmosphereStyle.CINEMATIC, active = true, orbitMix = 0.80f, wideMix = 0.50f, airMix = 0.20f,
            azimuth = 0.60f, azimuthHigh = -0.40f, azimuthAir = 0.30f, distance = 0.40f, elevation = 0.10f,
            width = 0.70f, air = 0.50f, reflections = 0.40f, reverbDb = -18f, sideBoostDb = 5.0f,
            protectVoice = true, components = SpatialDirectiveV035.COMPONENT_ALL, neutral = false,
        )
        val n = 2 * sr
        val stress = listOf(
            "silence" to (FloatArray(n) to FloatArray(n)),
            "dc_0.9" to (FloatArray(n) { 0.9f } to FloatArray(n) { 0.9f }),
            "hot_square_0.95" to (FloatArray(n) { if (it % 64 < 32) 0.95f else -0.95f } to FloatArray(n) { if (it % 64 < 32) -0.95f else 0.95f }),
            "hot_sine_1.2" to (FloatArray(n) { (1.2 * sin(2.0 * PI * 1000.0 * it / sr)).toFloat() } to FloatArray(n) { (1.2 * sin(2.0 * PI * 1500.0 * it / sr + 0.4)).toFloat() }),
        )
        for ((name, sig) in stress) {
            val st = MusicSpatialStageV041(sr, 2048)
            val sl = FloatArray(block); val srh = FloatArray(block)
            val out = FloatArray(n) { 0f }; val outR = FloatArray(n) { 0f }
            var maxItd = 0f
            for (b in 0 until n / block) {
                System.arraycopy(sig.first, b * block, sl, 0, block); System.arraycopy(sig.second, b * block, srh, 0, block)
                st.process(sl, srh, block, active)
                System.arraycopy(sl, 0, out, b * block, block); System.arraycopy(srh, 0, outR, b * block, block)
                if (b > 40) maxItd = maxOf(maxItd, abs(st.lastItdUs()))
            }
            val peak = V034TestSupport.truePeak(out, outR)
            val finite = out.all { it.isFinite() } && outR.all { it.isFinite() }
            println("CORE39 %-16s finite=%s truePeak=%.4f itdMax=%.3f us blocks=%d".format(name, finite, peak, maxItd, st.blocksProcessed()))
            assertTrue("$name sortie finie", finite)
            assertTrue("$name true peak ≤ 1.000 (%.4f)".format(peak), peak <= 1.000)
            assertEquals("$name ITD voix honnête = 0 µs", 0.0, maxItd.toDouble(), 1e-4)
            assertTrue("$name blocs traités", st.blocksProcessed() == (n / block).toLong())
        }
    }
    /**
     * v0.41 second-audit fix: prove the stage really wires deliberate azimuth movement (C) into
     * the balance observer. The earlier direct-servo test called updateFinal(azMove=...) itself,
     * so this test goes through MusicSpatialStageV041.process with a moving directive.
     */
    @Test
    fun stageWiresMovementFreezeIntoBalanceObserver() {
        val stage = MusicSpatialStageV041(sr, 2048)
        val l = FloatArray(block) { (0.12 * sin(2.0 * PI * 440.0 * it / sr)).toFloat() }
        val r = FloatArray(block) { (0.10 * sin(2.0 * PI * 660.0 * it / sr)).toFloat() }
        val sl = FloatArray(block); val srh = FloatArray(block)
        fun dir(az: Float) = SpatialDirectiveV035(
            style = AtmosphereStyle.CINEMATIC, active = true, orbitMix = 0.80f, wideMix = 0.50f, airMix = 0.20f,
            azimuth = az, azimuthHigh = 0f, azimuthAir = 0f, distance = 0.40f, elevation = 0.10f,
            width = 0.60f, air = 0.40f, reflections = 0.40f, reverbDb = -18f, sideBoostDb = 5.0f,
            protectVoice = true, components = SpatialDirectiveV035.COMPONENT_ALL, neutral = false,
        )
        var moveMax = 0f; var learnMin = 1f
        // 4 s of deliberate azimuth gesture (sinusoid, period 2 s, amplitude 0.95 rad).
        for (b in 0 until 4 * sr / block) {
            val tSec = (b * block).toDouble() / sr
            val az = (0.95 * sin(2.0 * PI * tSec / 2.0)).toFloat()
            System.arraycopy(l, 0, sl, 0, block); System.arraycopy(r, 0, srh, 0, block)
            stage.process(sl, srh, block, dir(az))
            moveMax = maxOf(moveMax, stage.lastBalanceMove())
            learnMin = minOf(learnMin, stage.lastLearnWeightBus())
        }
        assertTrue("mouvement azimuth câblé: move max %.3f > 0.50".format(moveMax), moveMax > 0.50f)
        assertTrue("apprentissage gelé pendant mouvement: learn min %.3f ≤ 0.05".format(learnMin), learnMin <= 0.05f)
        // 3 s at rest (azimuth 0): the envelope decays and learning resumes.
        var learnRest = 0f
        for (b in 0 until 3 * sr / block) {
            System.arraycopy(l, 0, sl, 0, block); System.arraycopy(r, 0, srh, 0, block)
            stage.process(sl, srh, block, dir(0f))
            learnRest = stage.lastLearnWeightBus()
        }
        assertTrue("apprentissage reprend au repos: learn %.3f > 0.80".format(learnRest), learnRest > 0.80f)
    }

}
