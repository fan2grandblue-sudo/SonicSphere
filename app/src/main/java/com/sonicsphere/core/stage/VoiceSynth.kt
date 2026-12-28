package com.sonicsphere.core.stage

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * v0.23 — procedural synthesis of the 39 [StageSound]s. Allocation-free per sample:
 * every voice owns one preallocated [VoiceState]. Each [SoundEngine] is a real, distinct
 * DSP structure (modal resonators, Karplus-Strong delay line, additive pads, harmonic bow,
 * glissando chirps, swept band-limited noise, sub sweep, note sequences).
 *
 * Contract: output is exactly 0 at t <= 0 and t >= duration; every envelope has a soft attack
 * (>= 3 ms) and a smooth release, so a cue can never click.
 */
class VoiceState {
    val phase = FloatArray(8)
    val filt = FloatArray(4)
    val pluck = FloatArray(PLUCK_SIZE)
    var pluckPos = 0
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
    private val BELL_OFF = floatArrayOf(0f, 1.0f, 1.76f, 4.40f, 7.93f)
    private val BELL_AMP = floatArrayOf(1.0f, 0.55f, 0.42f, 0.24f, 0.13f)
    private val MODAL_AMP = floatArrayOf(1.0f, 0.42f, 0.22f, 0.10f)
    private val PAD_HARM = floatArrayOf(1.0f, 2.0f, 3.0f, 4.0f)
    private val PAD_AMP = floatArrayOf(1.0f, 0.34f, 0.20f, 0.11f)
    private val PIANO_AMP = floatArrayOf(1.0f, 0.48f, 0.26f, 0.14f, 0.08f, 0.05f)
    private val SEQ_STEPS = floatArrayOf(0f, 0.25f, 0.45f, 0.70f, 1.00f)
    private val SEQ_RATIOS = floatArrayOf(1.0f, 1.25f, 1.5f)
    private val SEQ_BELL_AMP = floatArrayOf(1.0f, 0.50f, 0.36f, 0.20f, 0.10f)

    fun sample(sound: StageSound, t: Float, st: VoiceState, sampleRate: Int): Float {
        val dur = sound.durationSec
        if (t < 0f || t >= dur) return 0f
        // Global click-free envelope: minimum 4 ms attack, smooth 45 ms release at the end.
        val attackEnd = maxOf(sound.attackSec.coerceAtMost(0.5f * dur), 0.004f)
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
        }
        val v = raw * head * sound.basePeak
        return if (v.isFinite()) v.coerceIn(-1.5f, 1.5f) else 0f
    }

    private fun smooth(x: Float): Float = x * x * (3f - 2f * x)

    // ---- Bell: inharmonic partials [1, 2, 2.76, 5.4, 8.93] stretched by ratio, mallet strike.
    private fun bell(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val sf = sr.toFloat()
        val off = BELL_OFF
        val amp = BELL_AMP
        val f0 = s.freq
        var v = 0f
        for (k in 0 until 5) {
            val f = f0 * (1f + s.ratio * off[k])
            if (f > 16000f) continue
            val ph = st.phase[k] + TWO_PI * f / sf
            st.phase[k] = ph
            val d = exp(-t * (1f + 0.85f * k) / s.decaySec)
            // Beat pair for a shimmering, living tail.
            v += amp[k] * d * (0.72f * sin(ph) + 0.28f * sin(ph * 1.0035f))
        }
        val strike = st.nextNoise() * exp(-t * 95f) * 0.16f / (1f + s.attackSec * 40f)
        return v * 0.62f + strike
    }

    // ---- Modal: tuned bar / drum / low boom, partials [1, 1+r, 1+2.2r, 1+3.9r].
    private fun modal(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val sf = sr.toFloat()
        val r = s.ratio
        val amp = MODAL_AMP
        var v = 0f
        for (k in 0 until 4) {
            val mult = when (k) { 0 -> 1f; 1 -> 1f + r; 2 -> 1f + 2.2f * r; else -> 1f + 3.9f * r }
            val f = s.freq * mult
            if (f > 16000f) continue
            val ph = st.phase[k] + TWO_PI * f / sf
            st.phase[k] = ph
            v += amp[k] * exp(-t * (1f + 1.15f * k) / s.decaySec) * sin(ph)
        }
        // Soft mallet/body noise, low-passed by a one-pole at ~1.8 kHz.
        val n = st.nextNoise()
        st.filt[0] += (n - st.filt[0]) * 0.12f
        val strike = st.filt[0] * exp(-t * 60f) * 0.35f
        // Low boom sub-pressure (impact) for deep foundations.
        val sub = if (s.freq < 70f) 0.35f * exp(-t * 1.6f / s.decaySec) * sin(TWO_PI * s.freq * 0.62f * t) else 0f
        return tanh((v * 0.62f + strike + sub) * 1.15f) / 1.15f
    }

    // ---- Karplus-Strong plucked string on a preallocated delay line.
    private fun pluck(s: StageSound, t: Float, st: VoiceState, sr: Int, freq: Float): Float {
        val n = (sr / freq.coerceAtLeast(20f)).toInt().coerceIn(8, VoiceState.PLUCK_SIZE - 2)
        val bright = s.ratio.coerceIn(0f, 1f)
        val burstSamples = (n * 0.55f).toInt().coerceAtLeast(2)
        val localN = (t * sr).toInt()
        val i = st.pluckPos
        val prev = st.pluck[(i - 1 + VoiceState.PLUCK_SIZE) % VoiceState.PLUCK_SIZE]
        val cur = st.pluck[i]
        val avg = 0.5f * (cur + prev)
        val loss = 0.996f - 0.006f * (1f - bright) - (freq / 9000f).coerceAtMost(0.02f)
        var feed = avg * loss
        if (localN < burstSamples) {
            val noise = st.nextNoise() * (1f - localN.toFloat() / burstSamples)
            feed += noise * (0.25f + 0.75f * bright)
        }
        // Body damping: gentle one-pole low-pass of the loop.
        st.filt[0] += (feed - st.filt[0]) * (0.35f + 0.55f * bright)
        val out = st.filt[0]
        st.pluck[i] = out
        st.pluckPos = if (i + 1 >= VoiceState.PLUCK_SIZE) 0 else i + 1
        val env = exp(-t / s.decaySec)
        return out * env * 2.2f
    }

    // ---- Additive pad: two detuned partial sets (root, octave, fifth, double octave).
    private fun pad(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val det = s.ratio
        val harm = PAD_HARM
        val amp = PAD_AMP
        val vib = 1f + 0.0022f * sin(TWO_PI * 0.13f * t + st.mod)
        var v = 0f
        for (k in 0 until 4) {
            val f = s.freq * harm[k] * vib
            if (f > 9000f) continue
            val inc = TWO_PI * f / sr
            val p1 = st.phase[k] + inc * (1f - det)
            val p2 = if (k < 4) st.phase[k + 4] + inc * (1f + det) else 0f
            st.phase[k] = p1
            if (k < 4) st.phase[k + 4] = p2
            v += amp[k] * (0.55f * sin(p1) + 0.45f * sin(p2))
        }
        // Slow breathing amplitude (not periodical LFO on the bus: a single bounded swell).
        val x = (t / s.durationSec).coerceIn(0f, 1f)
        val swell = 0.65f + 0.35f * sin(PI * x).toFloat()
        return v * 0.5f * swell
    }

    // ---- Bowed string: 8 harmonic partials, bow pressure, vibrato.
    private fun string(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val sf = sr.toFloat()
        val vib = 1f + 0.0035f * sin(TWO_PI * 4.8f * t + st.mod)
        val pressure = 0.78f + 0.22f * sin(TWO_PI * 0.21f * t + 1.1f + st.mod)
        var v = 0f
        val roll = 1f + s.ratio * 0.55f
        for (k in 1..8) {
            val f = s.freq * k * vib
            if (f > 9000f) break
            val inc = TWO_PI * f / sf
            val ph = st.phase[k - 1] + inc
            st.phase[k - 1] = ph
            val a = 1f / k.toFloat().pow(roll)
            v += a * sin(ph) * (if (k % 2 == 0) 0.85f else 1f)
        }
        // Bow arch: rises to 1 at ~55 % then falls; multiplied by the global envelope.
        val x = (t / s.durationSec).coerceIn(0f, 1f)
        val arch = 0.35f + 0.65f * sin(PI * x * 0.92f + 0.12f).toFloat()
        return v * pressure * arch * 0.55f
    }

    // ---- Piano-like struck string: inharmonic harmonics + hammer noise.
    private fun piano(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val sf = sr.toFloat()
        val amp = PIANO_AMP
        var v = 0f
        for (k in 0 until 6) {
            val h = k + 1
            val f = s.freq * h * kotlin.math.sqrt(1f + 0.0004f * h * h)
            if (f > 9000f) break
            val ph = st.phase[k] + TWO_PI * f / sf
            st.phase[k] = ph
            v += amp[k] * exp(-t * (1f + 0.55f * k) / s.decaySec) * sin(ph)
        }
        val n = st.nextNoise()
        st.filt[0] += (n - st.filt[0]) * 0.08f
        val hammer = st.filt[0] * exp(-t * 180f) * 0.22f
        return (v * 0.72f + hammer) * 0.85f
    }

    // ---- Sine glissando chirp (drop / bird / sparkle).
    private fun chirp(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val sf = sr.toFloat()
        val glide = s.attackSec.coerceAtLeast(0.005f)
        val x = (t / glide).coerceIn(0f, 1f)
        // Exponential glide from freq to freq * ratio.
        val f = s.freq * s.ratio.pow(x)
        val ph = st.phase[0] + TWO_PI * f / sf
        st.phase[0] = ph
        val env = exp(-t / s.decaySec)
        return (sin(ph) + 0.22f * sin(2f * ph)) * env * 0.85f
    }

    // ---- Band-limited noise gesture with cutoff sweep (and rising envelope when ratio < 0).
    private fun noiseGesture(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val reverse = s.ratio < 0f
        val sweep = kotlin.math.abs(s.ratio)
        val x = (t / s.durationSec).coerceIn(0f, 1f)
        val cut = (s.freq * sweep.pow(x)).coerceIn(40f, 9000f)
        val k = (1f - exp(-TWO_PI * cut / sr)).coerceIn(0.001f, 0.95f)
        val n = st.nextNoise()
        st.filt[0] += (n - st.filt[0]) * k
        // High-pass companion removes rumble for airy gestures.
        val hpCut = (s.freq * 0.55f).coerceIn(30f, 3000f)
        val kh = (1f - exp(-TWO_PI * hpCut / sr)).coerceIn(0.0005f, 0.95f)
        st.filt[1] += (st.filt[0] - st.filt[1]) * kh
        val band = st.filt[0] - st.filt[1]
        val env = when {
            reverse -> { // rise then cut
                val rise = x.pow(0.75f)
                if (x > 0.94f) rise * ((1f - x) / 0.06f) else rise
            }
            s.attackSec > 0.5f -> { // slow swell (wave, mist, wind, thunder)
                val a = (t / s.attackSec).coerceIn(0f, 1f)
                val d = exp(-((t - s.attackSec * 0.65f).coerceAtLeast(0f)) / s.decaySec)
                smooth(a) * d
            }
            else -> { // whoosh: bell-shaped
                val a = (t / s.attackSec).coerceIn(0f, 1f)
                val r = ((s.durationSec - t) / s.decaySec).coerceIn(0f, 1f)
                smooth(a) * smooth(r)
            }
        }
        // Band-pass gain compensation: narrow low cutoffs need a small boost.
        val comp = (1f + (s.freq / cut).coerceAtMost(6f) * 0.12f)
        return band * env * comp * 1.6f
    }

    // ---- Sub sweep: sine gliding down, soft saturation.
    private fun sub(s: StageSound, t: Float, st: VoiceState, sr: Int): Float {
        val sf = sr.toFloat()
        val x = (t / s.durationSec).coerceIn(0f, 1f)
        val f = (s.freq * s.ratio.pow(x.coerceAtMost(0.85f) / 0.85f)).coerceAtLeast(20f)
        val ph = st.phase[0] + TWO_PI * f / sf
        st.phase[0] = ph
        val env = exp(-t / s.decaySec) * (0.25f + 0.75f * exp(-t * 4f))
        return tanh(sin(ph) * 1.3f) / 1.3f * env
    }

    // ---- Sequences: sub-note engines with deterministic pseudo-random pitches.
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
            // New deterministic note state.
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
            st.pluckPos = 0
            st.filt[0] = 0f
            st.rng = (st.rng xor (idx * 0x9E3779B97F4A7C15uL.toLong())) or 1L
        }
        val steps = SEQ_STEPS // pentatonic-like rising ratio
        val step = steps[idx.coerceAtMost(steps.size - 1)] * (s.ratio - 0.25f)
        val freq = s.freq * (1f + step)
        return pluck(s, local, st, sr, freq) * exp(-local / s.decaySec) * 0.9f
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
            val f = f0 * (1f + 1.0f * off[k] * 0.9f)
            if (f > 12000f) continue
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
        val env = (local / 0.012f).coerceAtMost(1f) * exp(-local / s.decaySec)
        return (sin(ph) + 0.25f * sin(2f * ph) * exp(-local * 8f)) * env * dec * 0.85f
    }
}
