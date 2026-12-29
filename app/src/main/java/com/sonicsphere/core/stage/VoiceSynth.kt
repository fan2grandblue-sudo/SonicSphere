package com.sonicsphere.core.stage

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * v0.24 — procedural synthesis of the 59 [StageSound]s. Allocation-free per sample: every voice
 * owns one preallocated [VoiceState]. Each [SoundEngine] is a real, distinct DSP structure.
 *
 * v0.24 rebuilt the engines that sounded synthetic in v0.23 (audit in docs/SOUND_LIBRARY_V024.md):
 *  - PLUCK: v0.23 fed a 4096-sample delay line (pitch ~12 Hz, not the note!). It is now a real
 *    Karplus-Strong string tuned to `freq` (one-period delay line, damping, brightness);
 *  - CHIRP -> PLOP for water drops: Minnaert bubble chirp that RISES in pitch, cavity plop and a
 *    delayed micro-bubble (a water drop, not a descending sine blip);
 *  - NOISE: one-pole low-pass replaced by a swept band-pass (low-pass + companion high-pass);
 *  - BREATH / STREAM / LIQUID: formant-swept air, granular patter (rain, leaves) and resonant
 *    water swells with deterministic bubbles (no white noise, no permanent hiss);
 *  - GLASS / CHIME / GLITCH: new engines for struck glass, soft chime notes and musical blips;
 *  - BELL / MODAL / PAD / STRING / PIANO / SUB / sequences: richer harmonics, beating pairs,
 *    soft mallet/bow/hammer noise, pitch-drop boom on deep impacts, softer partials.
 *
 * Contract: output is exactly 0 at t <= 0 and t >= duration; every envelope has a soft attack
 * (>= 4 ms) and a smooth release, so a cue can never click.
 */
class VoiceState {
    val phase = FloatArray(12)
    val filt = FloatArray(6)
    val pluck = FloatArray(PLUCK_SIZE)
    var pluckPos = 0
    var pluckN = 0
    var noteIndex = -1
    var rng = 1L
    var lfo = 0f
    var mod = 0f
    var extra = 0f

    fun reset(seed: Int) {
        java.util.Arrays.fill(phase, 0f)
        java.util.Arrays.fill(filt, 0f)
        java.util.Arrays.fill(pluck, 0f)
        pluckPos = 0
        pluckN = 0
        noteIndex = -1
        rng = seed.toLong() * 0x9E3779B97F4A7C15uL.toLong() + 0x1234567L
        if (rng == 0L) rng = 0x2545F4914F6CDD1DL
        lfo = 0f; mod = 0f; extra = 0f
    }

    fun nextNoise(): Float {
        var x = rng
        x = x xor (x shl 13); x = x xor (x ushr 7); x = x xor (x shl 17)
        rng = x
        return (((x ushr 40) and 0xFFFFFF).toInt() / 8388608f - 1f).coerceIn(-1f, 1f)
    }

    companion object {
        const val PLUCK_SIZE = 4096
    }
}

object VoiceSynth {
    private const val TWO_PI = (2.0 * PI).toFloat()

    // Preallocated constant tables (audio thread: no allocation per sample).
    private val BELL_OFF = floatArrayOf(0f, 1.0f, 2.76f, 5.40f, 8.93f)
    private val BELL_AMP = floatArrayOf(1.0f, 0.50f, 0.32f, 0.16f, 0.07f)
    private val MODAL_AMP = floatArrayOf(1.0f, 0.42f, 0.22f, 0.10f)
    private val PAD_HARM = floatArrayOf(1.0f, 2.0f, 3.0f, 4.0f)
    private val PAD_AMP = floatArrayOf(1.0f, 0.30f, 0.16f, 0.08f)
    private val PIANO_AMP = floatArrayOf(1.0f, 0.46f, 0.24f, 0.13f, 0.07f, 0.04f)
    private val SEQ_STEPS = floatArrayOf(0f, 0.25f, 0.45f, 0.70f, 1.00f)
    private val SEQ_RATIOS = floatArrayOf(1.0f, 1.25f, 1.5f)
    private val SEQ_BELL_AMP = floatArrayOf(1.0f, 0.44f, 0.26f, 0.13f, 0.06f)
    private val GLASS_OFF = floatArrayOf(0f, 1.32f, 3.25f, 5.63f, 8.38f)
    private val GLASS_AMP = floatArrayOf(1.0f, 0.50f, 0.26f, 0.11f, 0.045f)
    private val CHIME_AMP = floatArrayOf(1.0f, 0.40f, 0.22f, 0.10f)
    private val CHIME_RATIOS = floatArrayOf(1.0f, 1.125f, 1.25f, 1.5f, 2.0f)

    fun sample(sound: StageSound, t: Float, st: VoiceState, sampleRate: Int): Float {
        val dur = sound.durationSec
        if (t < 0f || t >= dur) return 0f
        // Global click-free envelope: minimum 4 ms attack, smooth 45 ms release at the end.
        val attackEnd = maxOf(minOf(sound.attackSec, 0.35f).coerceAtMost(0.5f * dur), 0.004f)
        val attack = if (t < attackEnd) t / attackEnd else 1f
        val releaseStart = dur - minOf(0.045f, 0.25f * dur)
        val release = if (t > releaseStart) ((dur - t) / (dur - releaseStart)).coerceIn(0f, 1f) else 1f
        val head = smooth(attack) * smooth(release)
        val raw = when (sound.engine) {
            SoundEngine.BELL -> bell(sound, t, st, sampleRate)
            SoundEngine.MODAL -> modal(sound, t, st, sampleRate)
            SoundEngine.PLUCK -> pluck(sound, t, st, sampleRate, sound.freq)
            SoundEngine.PAD -> pad(sound, t, st, sampleRate)
            SoundEngine.STRING -> string(sound, t, st, sampleRate)
            SoundEngine.PIANO -> piano(sound, t, st, sampleRate)
            SoundEngine.CHIRP -> chirp(sound, t, st, sampleRate)
            SoundEngine.NOISE -> noiseGesture(sound, t, st, sampleRate)
            SoundEngine.SUB -> sub(sound, t, st, sampleRate)
            SoundEngine.SEQ_CHIRP -> seqChirp(sound, t, st, sampleRate)
            SoundEngine.SEQ_PLUCK -> seqPluck(sound, t, st, sampleRate)
            SoundEngine.SEQ_BELL -> seqBell(sound, t, st, sampleRate)
            SoundEngine.SEQ_PULSE -> seqPulse(sound, t, st, sampleRate)
            SoundEngine.PLOP -> plop(sound, t, st, sampleRate)
            SoundEngine.LIQUID -> liquid(sound, t, st, sampleRate)
            SoundEngine.STREAM -> stream(sound, t, st, sampleRate)
            SoundEngine.BREATH -> breath(sound, t, st, sampleRate)
            SoundEngine.GLASS -> glass(sound, t, st, sampleRate)
            SoundEngine.CHIME -> chime(sound, t, st, sampleRate)
            SoundEngine.GLITCH -> glitch(sound, t, st, sampleRate)
        }
        val v = raw * head * sound.basePeak
        return if (v.isFinite()) v.coerceIn(-1.2f, 1.2f) else 0f
    }

    private fun smooth(x: Float): Float = x * x * (3f - 2f * x)

    // ---- Bell: inharmonic partials [1, 2, 3.76, 6.4, 9.93] stretched by ratio, soft mallet. ----
    private fun bell(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val sf = sr.toFloat()
        val off = BELL_OFF
        val amp = BELL_AMP
        val f0 = s.freq
        var v = 0f
        for (k in 0 until 5) {
            val f = f0 * (1f + s.ratio * off[k])
            if (f > 15000f) continue
            val ph = st.phase[k] + TWO_PI * f / sf
            st.phase[k] = ph
            val d = exp(-t * (1f + 0.95f * k) / s.decaySec)
            // Slightly detuned twin: a slow, living beat instead of a static sine.
            v += amp[k] * d * (0.80f * sin(ph) + 0.20f * sin(ph * 1.0035f))
        }
        val n = st.nextNoise()
        st.filt[0] += (n - st.filt[0]) * 0.30f
        val strike = st.filt[0] * exp(-t * 75f) * 0.11f / (1f + s.attackSec * 30f)
        return v * 0.60f + strike
    }

    // ---- Modal: tuned bar / drum / low boom with a pitch-drop start on deep impacts. ----
    private fun modal(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val sf = sr.toFloat()
        val r = s.ratio
        val amp = MODAL_AMP
        val drop = if (s.freq < 80f) 0.45f * exp(-t * 14f) else 0f
        var v = 0f
        for (k in 0 until 4) {
            val mult = when (k) { 0 -> 1f; 1 -> 1f + r; 2 -> 1f + 2.2f * r; else -> 1f + 3.9f * r }
            val f = s.freq * mult * (1f + drop * (if (k == 0) 1f else 0.5f))
            if (f > 15000f) continue
            val ph = st.phase[k] + TWO_PI * f / sf
            st.phase[k] = ph
            v += amp[k] * exp(-t * (1f + 1.1f * k) / s.decaySec) * sin(ph)
        }
        // Soft mallet/body noise, low-passed around 1.2 kHz.
        val n = st.nextNoise()
        st.filt[0] += (n - st.filt[0]) * 0.07f
        val strike = st.filt[0] * exp(-t * 55f) * 0.45f
        // Low boom sub-pressure for deep foundations.
        val sub = if (s.freq < 70f) 0.50f * (1f - exp(-t * 60f)) * exp(-t * 1.4f / s.decaySec) * sin(TWO_PI * s.freq * 0.55f * t) else 0f
        return tanh((v * 0.60f + strike + sub) * 1.10f) / 1.10f
    }

    // ---- Karplus-Strong plucked string: one-period delay line tuned to `freq`. ----
    private fun pluck(s: StageSound, t: Float, st: VoiceState, sr: Int, freq: Float): Float {
        val period = (sr / freq.coerceAtLeast(20f)).coerceIn(8f, 1500f)
        // The two-point averaging filter adds half a sample of delay: tune the loop accordingly.
        val n = (period - 0.5f).roundToInt().coerceIn(4, VoiceState.PLUCK_SIZE / 2)
        if (st.pluckN != n) {
            java.util.Arrays.fill(st.pluck, 0f)
            st.pluckPos = 0; st.pluckN = n; st.filt[0] = 0f
        }
        val bright = s.ratio.coerceIn(0f, 1f)
        val loss = (0.9968f - 0.0065f * (1f - bright) - (freq / 14000f).coerceIn(0f, 0.012f)).coerceIn(0.90f, 0.999f)
        val total = (t * sr).toInt().coerceAtLeast(0)
        val i = st.pluckPos.coerceIn(0, n - 1)
        val cur = st.pluck[i]
        val nxt = st.pluck[(i + 1) % n]
        val filtered = 0.5f * (cur + nxt) * loss
        var exc = 0f
        if (total < n) {
            val noise = st.nextNoise()
            st.filt[0] += (noise - st.filt[0]) * (0.18f + 0.55f * bright)
            exc = (noise * (0.35f + 0.45f * bright) + st.filt[0] * (0.65f - 0.45f * bright)) * (1f - total.toFloat() / n)
        }
        st.pluck[i] = (filtered + exc * 0.85f).coerceIn(-2f, 2f)
        st.pluckPos = if (i + 1 >= n) 0 else i + 1
        val env = exp(-t / (s.decaySec * 2.4f))
        return (cur * 2.1f * env).coerceIn(-1.4f, 1.4f)
    }

    // ---- Additive pad: two detuned partial sets (root, octave, fifth, double octave). ----
    private fun pad(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val det = s.ratio
        val harm = PAD_HARM
        val amp = PAD_AMP
        val vib = 1f + 0.0024f * sin(TWO_PI * 0.13f * t + s.freq * 0.011f)
        var v = 0f
        for (k in 0 until 4) {
            val f = s.freq * harm[k] * vib
            if (f > 9000f) continue
            val inc = TWO_PI * f / sr
            val p1 = st.phase[k] + inc * (1f - det)
            val p2 = st.phase[k + 4] + inc * (1f + det)
            st.phase[k] = p1
            st.phase[k + 4] = p2
            v += amp[k] * (0.55f * sin(p1) + 0.45f * sin(p2))
        }
        // One bounded swell (no periodic LFO on the bus).
        val x = (t / s.durationSec).coerceIn(0f, 1f)
        val swell = 0.62f + 0.38f * sin(PI * x).toFloat()
        return v * 0.5f * swell
    }

    // ---- Bowed string: 10 harmonic partials, bow pressure, vibrato, soft bow noise. ----
    private fun string(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val sf = sr.toFloat()
        val vib = 1f + 0.0034f * sin(TWO_PI * 4.8f * t + st.mod)
        val pressure = 0.78f + 0.22f * sin(TWO_PI * 0.21f * t + 1.1f + st.mod)
        val roll = 1f + s.ratio * 0.55f
        var v = 0f
        for (k in 1..10) {
            val f = s.freq * k * vib
            if (f > 8000f) break
            val ph = st.phase[k - 1] + TWO_PI * f / sf
            st.phase[k - 1] = ph
            val a = 1f / k.toFloat().pow(roll)
            v += a * sin(ph) * (if (k % 2 == 0) 0.85f else 1f)
        }
        // Soft bow noise, band-limited around 1.5 kHz.
        val n = st.nextNoise()
        st.filt[1] += (n - st.filt[1]) * 0.16f
        val bow = st.filt[1] * 0.08f * pressure
        val x = (t / s.durationSec).coerceIn(0f, 1f)
        val arch = 0.35f + 0.65f * sin(PI * x * 0.92f + 0.12f).toFloat()
        return (v * pressure + bow) * arch * 0.50f
    }

    // ---- Piano-like struck string: inharmonic harmonics, detuned twins, felt hammer noise. ----
    private fun piano(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val sf = sr.toFloat()
        val amp = PIANO_AMP
        var v = 0f
        for (k in 0 until 6) {
            val h = k + 1
            val f = s.freq * h * sqrt(1f + 0.0004f * h * h)
            if (f > 9000f) break
            val inc = TWO_PI * f / sf
            val ph = st.phase[k] + inc
            val ph2 = st.phase[6 + k] + inc * 1.0009f
            st.phase[k] = ph
            st.phase[6 + k] = ph2
            val d = exp(-t * (1f + 0.55f * k) / s.decaySec)
            v += amp[k] * d * (0.62f * sin(ph) + 0.38f * sin(ph2))
        }
        val n = st.nextNoise()
        st.filt[0] += (n - st.filt[0]) * 0.06f
        val hammer = st.filt[0] * exp(-t * 150f) * 0.26f
        return (v * 0.70f + hammer) * 0.85f
    }

    // ---- Sine glissando chirp (crystal drop, bird call, sparkle). ----
    private fun chirp(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val sf = sr.toFloat()
        val glide = s.attackSec.coerceAtLeast(0.005f)
        val x = (t / glide).coerceIn(0f, 1f)
        val f = s.freq * s.ratio.pow(x)
        val ph = st.phase[0] + TWO_PI * f / sf
        st.phase[0] = ph
        val env = exp(-t / s.decaySec)
        return (sin(ph) + 0.16f * sin(2f * ph) * exp(-t * 13f)) * env * 0.85f
    }

    // ---- Swept band-pass noise gesture (whoosh, thunder, riser). ----
    private fun noiseGesture(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val reverse = s.ratio < 0f
        val sweep = kotlin.math.abs(s.ratio)
        val x = (t / s.durationSec).coerceIn(0f, 1f)
        val cut = (s.freq * sweep.pow(x)).coerceIn(40f, 8500f)
        val k = (1f - exp(-TWO_PI * cut / sr).toFloat()).coerceIn(0.001f, 0.9f)
        val n = st.nextNoise()
        st.filt[0] += (n - st.filt[0]) * k
        val kh = (k * 0.45f).coerceIn(0.0004f, 0.9f)
        st.filt[1] += (st.filt[0] - st.filt[1]) * kh
        val band = st.filt[0] - st.filt[1]
        val env = when {
            reverse -> {
                val rise = x.pow(0.75f)
                if (x > 0.94f) rise * ((1f - x) / 0.06f) else rise
            }
            s.attackSec > 0.5f -> {
                val a = (t / s.attackSec).coerceIn(0f, 1f)
                val d = exp(-((t - s.attackSec * 0.65f).coerceAtLeast(0f)) / s.decaySec)
                smooth(a) * d
            }
            else -> {
                val a = (t / s.attackSec).coerceIn(0f, 1f)
                val r = ((s.durationSec - t) / s.decaySec).coerceIn(0f, 1f)
                smooth(a) * smooth(r)
            }
        }
        val comp = 1f + (s.freq / cut).coerceAtMost(6f) * 0.10f
        return band * env * comp * 2.1f
    }

    // ---- Sub sweep: sine gliding down, soft saturation. ----
    private fun sub(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val sf = sr.toFloat()
        val x = (t / s.durationSec).coerceIn(0f, 1f)
        val f = (s.freq * s.ratio.pow(x.coerceAtMost(0.85f) / 0.85f)).coerceAtLeast(20f)
        val ph = st.phase[0] + TWO_PI * f / sf
        st.phase[0] = ph
        val env = exp(-t / s.decaySec) * (0.25f + 0.75f * exp(-t * 4f))
        return tanh(sin(ph) * 1.3f) / 1.3f * env
    }

    // ---- v0.24 PLOP: water drop physics (Minnaert bubble chirp rising + cavity plop + micro-bubble). ----
    private fun plop(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val sf = sr.toFloat()
        val f0 = s.freq
        val glide = s.ratio.coerceAtLeast(1.05f)
        val dec = s.decaySec.coerceAtLeast(0.03f)
        // Main bubble: its resonance rises quickly as the bubble shrinks while it collapses.
        val f = f0 * (1f + (glide - 1f) * (1f - exp(-t / (dec * 0.20f))))
        val ph = st.phase[0] + TWO_PI * f / sf
        st.phase[0] = ph
        var v = sin(ph) * (1f - exp(-t * 900f)) * exp(-t / (dec * 0.46f))
        // Cavity plop one octave below, shorter.
        val f1 = f0 * 0.5f * (1f + 0.25f * (1f - exp(-t * 26f)))
        val ph1 = st.phase[1] + TWO_PI * f1 / sf
        st.phase[1] = ph1
        v += 0.55f * sin(ph1) * (1f - exp(-t * 650f)) * exp(-t / (dec * 0.32f))
        // Delayed micro-bubble: the little "blip" that makes a drop recognisable.
        val t2 = t - dec * 0.55f
        if (t2 > 0f) {
            val f2 = f0 * (glide * 1.05f)
            val ph2 = st.phase[2] + TWO_PI * f2 / sf
            st.phase[2] = ph2
            v += 0.30f * sin(ph2) * (1f - exp(-t2 * 1600f)) * exp(-t2 / (dec * 0.24f))
        }
        // Tiny 6 ms splash, band-limited.
        val n = st.nextNoise()
        st.filt[0] += (n - st.filt[0]) * 0.42f
        st.filt[1] += (st.filt[0] - st.filt[1]) * 0.22f
        v += (st.filt[0] - st.filt[1]) * 0.20f * exp(-t * 240f)
        return v * 0.82f
    }

    // ---- v0.24 LIQUID: resonant water swell with slow rings and deterministic bubbles. ----
    private fun liquid(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val dur = s.durationSec
        val x = (t / dur).coerceIn(0f, 1f)
        val rings = (1f + (s.ratio - 1f)).coerceIn(1f, 3f)
        // Moving band-pass on noise: the lapping surface.
        val cut = (s.freq * (0.85f + 0.45f * sin(TWO_PI * rings * x + s.freq * 0.01f))).coerceIn(70f, 6500f)
        val k = (1f - exp(-TWO_PI * cut / sr).toFloat()).coerceIn(0.001f, 0.9f)
        val n = st.nextNoise()
        st.filt[0] += (n - st.filt[0]) * k
        st.filt[1] += (st.filt[0] - st.filt[1]) * (k * 0.5f).coerceIn(0.0005f, 0.9f)
        val band = st.filt[0] - st.filt[1]
        // Successive swells: the wave passes and comes back.
        val swells = 0.45f + 0.55f * (0.5f + 0.5f * sin(2f * (PI * x * rings).toFloat() - 1.5708f))
        val surf = band * swells * 1.35f
        // Deterministic bubbles (soft plops) at fixed pseudo-random times.
        var bub = 0f
        for (b in 0 until 4) {
            val at = 0.06f + 0.80f * hash(0x51EDL, b)
            if (t >= at) {
                val dt = t - at
                val bf = s.freq * (1.5f + 1.5f * hash(0x9E37L, b))
                val ph = st.phase[4 + b] + TWO_PI * bf / sr
                st.phase[4 + b] = ph
                bub += (1f - exp(-dt * 900f)) * exp(-dt / 0.085f) * sin(ph) * (0.22f + 0.20f * hash(7L, b))
            }
        }
        // Crest foam: a soft high band, only around the swells.
        st.filt[2] += (n - st.filt[2]) * 0.34f
        st.filt[3] += (st.filt[2] - st.filt[3]) * 0.09f
        val foam = (st.filt[2] - st.filt[3]) * 0.16f * (0.5f + 0.5f * sin(PI * x).toFloat())
        val e = smooth((t / s.attackSec).coerceIn(0f, 1f)) * exp(-((t - s.attackSec * 0.5f).coerceAtLeast(0f)) / s.decaySec)
        return (surf + bub + foam) * (0.40f + 0.60f * e)
    }

    // ---- v0.24 STREAM: granular shaped noise (rain on leaves, wind in leaves). ----
    private fun stream(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val dur = s.durationSec
        val x = (t / dur).coerceIn(0f, 1f)
        val grainRate = (6f + s.freq / 350f).coerceIn(6f, 22f)
        val cut = (s.freq * (0.82f + 0.25f * sin(TWO_PI * 0.21f * t + s.freq * 0.003f))).coerceIn(120f, 6800f)
        val k = (1f - exp(-TWO_PI * cut / sr).toFloat()).coerceIn(0.001f, 0.9f)
        val n = st.nextNoise()
        st.filt[0] += (n - st.filt[0]) * k
        st.filt[1] += (st.filt[0] - st.filt[1]) * (k * 0.55f).coerceIn(0.0005f, 0.9f)
        val band = st.filt[0] - st.filt[1]
        // Two extra low-pass poles at the moving cut-off: the patter stays band-limited (no raw
        // hiss; measured centroid 1.5-3.2 kHz at 48 kHz) with a steeper slope above the cut.
        val kt = (1f - exp(-TWO_PI * cut * 1.15f / sr).toFloat()).coerceIn(0.001f, 0.9f)
        st.filt[4] += (band - st.filt[4]) * kt
        st.filt[5] += (st.filt[4] - st.filt[5]) * kt
        val shaped = st.filt[5]
        // Two incommensurate grains rates: irregular patter, never a periodic machine.
        val g1 = 0.5f + 0.5f * sin(TWO_PI * grainRate * t + 1.3f * sin(TWO_PI * 0.37f * t))
        val g2 = 0.5f + 0.5f * sin(TWO_PI * grainRate * 1.618f * t + 1.7f)
        val grains = 0.22f + 0.78f * (g1 * g2).pow(1.5f)
        val e = smooth((t / s.attackSec).coerceIn(0f, 1f)) * exp(-((t - s.attackSec * 0.35f).coerceAtLeast(0f)) / s.decaySec)
        val comp = 1f + (s.freq / cut).coerceIn(1f, 2f) * 0.08f
        return shaped * grains * e * comp * 5.4f + shaped * 0.10f * x
    }

    // ---- v0.24 BREATH: formant-swept air (two moving band-passes, slow breath swell). ----
    private fun breath(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val dur = s.durationSec
        val x = (t / dur).coerceIn(0f, 1f)
        val f1 = (s.freq * (0.85f + 0.30f * sin(PI * x + 0.4f).toFloat())).coerceIn(80f, 6200f)
        val f2 = (s.freq * s.ratio * (1f + 0.12f * sin(TWO_PI * 0.17f * t))).coerceIn(120f, 6200f)
        val n = st.nextNoise()
        val k1 = (1f - exp(-TWO_PI * f1 / sr).toFloat()).coerceIn(0.001f, 0.9f)
        st.filt[0] += (n - st.filt[0]) * k1
        st.filt[1] += (st.filt[0] - st.filt[1]) * (k1 * 0.45f).coerceIn(0.0005f, 0.9f)
        val b1 = st.filt[0] - st.filt[1]
        val k2 = (1f - exp(-TWO_PI * f2 / sr).toFloat()).coerceIn(0.001f, 0.9f)
        st.filt[2] += (n - st.filt[2]) * k2
        st.filt[3] += (st.filt[2] - st.filt[3]) * (k2 * 0.45f).coerceIn(0.0005f, 0.9f)
        val b2 = st.filt[2] - st.filt[3]
        val swell = sin(PI * x).toFloat().pow(0.85f) * (0.72f + 0.28f * sin(TWO_PI * 0.9f * x + 0.7f).toFloat())
        return (b1 * 1.55f + b2 * 0.75f) * swell * 2.3f
    }

    // ---- v0.24 GLASS: struck glass, high inharmonic partials, soft mallet, shimmering decay. ----
    private fun glass(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val sf = sr.toFloat()
        val f0 = s.freq * (1f + 0.0008f * sin(TWO_PI * 0.21f * t + st.mod))
        var v = 0f
        for (k in 0 until 5) {
            val f = f0 * (1f + s.ratio * GLASS_OFF[k])
            if (f > 14000f) continue
            val ph = st.phase[k] + TWO_PI * f / sf
            st.phase[k] = ph
            val d = exp(-t * (1f + 0.75f * k) / s.decaySec)
            v += GLASS_AMP[k] * d * (0.80f * sin(ph) + 0.20f * sin(ph * 1.004f))
        }
        val n = st.nextNoise()
        st.filt[0] += (n - st.filt[0]) * 0.18f
        val strike = st.filt[0] * exp(-t * 55f) * 0.09f
        return v * 0.58f + strike
    }

    // ---- v0.24 CHIME: up to five soft bell notes, close partials, gentle spacing. ----
    private fun chime(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val sf = sr.toFloat()
        val spacing = s.attackSec.coerceAtLeast(0.18f)
        val idx = (t / spacing).toInt()
        if (idx >= 5) return 0f
        val local = t - idx * spacing
        if (idx != st.noteIndex) { st.noteIndex = idx; st.phase.fill(0f) }
        val f0 = s.freq * CHIME_RATIOS[idx.coerceIn(0, 4)]
        var v = 0f
        for (k in 0..3) {
            val f = f0 * (1f + 0.55f * s.ratio * (BELL_OFF[k] / 2.2f))
            if (f > 9000f) continue
            val ph = st.phase[k] + TWO_PI * f / sf
            st.phase[k] = ph
            v += CHIME_AMP[k] * exp(-local * (1f + 0.8f * k) / s.decaySec) * (0.80f * sin(ph) + 0.20f * sin(ph * 1.003f))
        }
        return v * 0.56f
    }

    // ---- v0.24 GLITCH: musical micro-cells (pitched blips with rests), never a noise burst. ----
    private fun glitch(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val sf = sr.toFloat()
        val spacing = s.attackSec.coerceAtLeast(0.04f)
        val idx = (t / spacing).toInt()
        val local = t - idx * spacing
        if (idx != st.noteIndex) { st.noteIndex = idx; st.phase[0] = 0f }
        val h0 = hash(0x6C17L, idx * 3 + 1)
        if (h0 < 0.30f) return 0f
        val h1 = hash(0x6C17L, idx * 3 + 2)
        val h2 = hash(0x6C17L, idx * 3 + 3)
        val semis = ((h1 * 12f).toInt() - 6)
        val f = s.freq * 2f.pow(semis / 12f) * (1f + 0.12f * (h2 - 0.5f))
        val ph = st.phase[0] + TWO_PI * f / sf
        st.phase[0] = ph
        val dec = s.decaySec * (0.7f + 0.6f * h2)
        val env = (local / 0.004f).coerceAtMost(1f) * exp(-local / dec)
        val len = smooth((1f - local / spacing).coerceIn(0f, 1f))
        return (sin(ph) + 0.26f * sin(2f * ph) * exp(-local * 18f)) * env * len * s.ratio.coerceIn(0.5f, 2f) * 0.8f
    }

    // ---- Sequences: sub-note engines with deterministic pseudo-random pitches. ----
    private fun hash(seed: Long, n: Int): Float {
        var h = seed * 374761393L + n * 668265263L
        h = (h xor (h ushr 13)) * 1274126177L
        h = h xor (h ushr 16)
        return (h and 0x7FFFFFFFL).toFloat() / 0x7FFFFFFFL.toFloat()
    }

    private fun noteIndex(s: StageSound, t: Float): Int = (t / s.attackSec).toInt()

    private fun seqChirp(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val sf = sr.toFloat()
        val idx = noteIndex(s, t)
        val local = t - idx * s.attackSec
        if (idx != st.noteIndex) {
            st.noteIndex = idx
            st.phase.fill(0f)
            st.rng = (st.rng xor (idx * 0x9E3779B97F4A7C15uL.toLong())) or 1L
        }
        val r1 = hash(st.rng, idx)
        val r2 = hash(st.rng, idx + 37)
        val base = s.freq * (1f + (r1 - 0.5f) * (s.ratio - 1f) * 2f).coerceAtLeast(0.25f)
        val glide = 0.05f
        val x = (local / glide).coerceIn(0f, 1f)
        val f = base * (if (r2 > 0.5f) (1f + 0.35f * x) else (1f - 0.28f * x))
        val ph = st.phase[0] + TWO_PI * f / sf
        st.phase[0] = ph
        val env = (local / 0.004f).coerceAtMost(1f) * exp(-local / s.decaySec)
        return sin(ph) * env * 0.8f
    }

    private fun seqPluck(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val idx = noteIndex(s, t)
        val local = t - idx * s.attackSec
        if (idx != st.noteIndex) {
            st.noteIndex = idx
            st.pluck.fill(0f)
            st.pluckPos = 0; st.pluckN = 0
            st.filt[0] = 0f
            st.rng = (st.rng xor (idx * 0x9E3779B97F4A7C15uL.toLong())) or 1L
        }
        val steps = SEQ_STEPS
        val step = steps[idx.coerceAtMost(steps.size - 1)] * (s.ratio - 0.25f)
        val freq = s.freq * (1f + step)
        return pluck(s, local, st, sr, freq) * exp(-local / (s.decaySec * 1.4f)) * 0.85f
    }

    private fun seqBell(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val sf = sr.toFloat()
        val idx = noteIndex(s, t)
        val local = t - idx * s.attackSec
        if (idx != st.noteIndex) {
            st.noteIndex = idx
            st.phase.fill(0f)
            st.rng = (st.rng xor (idx * 0x9E3779B97F4A7C15uL.toLong())) or 1L
        }
        val ratios = SEQ_RATIOS
        val ratio = ratios[idx % ratios.size]
        val f0 = s.freq * ratio
        val off = BELL_OFF
        val amp = SEQ_BELL_AMP
        var v = 0f
        for (k in 0 until 5) {
            val f = f0 * (1f + 1.0f * off[k] * 0.85f)
            if (f > 11000f) continue
            val ph = st.phase[k] + TWO_PI * f / sf
            st.phase[k] = ph
            v += amp[k] * exp(-local * (1f + 0.85f * k) / s.decaySec) * sin(ph)
        }
        return v * 0.60f
    }

    private fun seqPulse(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val sf = sr.toFloat()
        val idx = noteIndex(s, t)
        val local = t - idx * s.attackSec
        if (idx != st.noteIndex) {
            st.noteIndex = idx
            st.phase[0] = 0f
        }
        val dec = s.ratio.pow(idx)
        val f = s.freq * (1f - 0.015f * idx)
        val ph = st.phase[0] + TWO_PI * f / sf
        st.phase[0] = ph
        val env = (local / 0.014f).coerceAtMost(1f) * exp(-local / s.decaySec)
        val body = sin(ph) + 0.25f * sin(2f * ph) * exp(-local * 8f)
        return tanh(body * 1.1f) / 1.1f * env * dec * 0.85f
    }
}
