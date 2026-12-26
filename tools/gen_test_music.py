#!/usr/bin/env python3
"""Generates the original, royalty-free test music used by the Sonic Sphere v0.5 validation.

All tracks are synthesized from scratch by this script (no third-party samples, no copyrighted
material). They are released as CC0 / public domain with the project. Output: 16-bit PCM WAV.

Usage: python3 tools/gen_test_music.py [output_dir]
Default output: app/src/test/resources/music
"""
import array
import math
import os
import sys
import wave

TWO_PI = 2.0 * math.pi


def write_wav(path, sr, left, right, channels=2):
    peak = max(1e-9, max(max(abs(v) for v in left), max(abs(v) for v in right)))
    scale = min(1.0, 0.92 / peak)
    out = array.array('h')
    for i in range(len(left)):
        l = int(max(-1.0, min(1.0, left[i] * scale)) * 32767.0)
        if channels == 1:
            out.append(l)
        else:
            r = int(max(-1.0, min(1.0, right[i] * scale)) * 32767.0)
            out.append(l)
            out.append(r)
    with wave.open(path, 'wb') as w:
        w.setnchannels(channels)
        w.setsampwidth(2)
        w.setframerate(sr)
        w.writeframes(out.tobytes())
    print('wrote', path, 'sr', sr, 'ch', channels, 'frames', len(left), 'peak', round(peak, 4))


def env_ad(t, attack, decay):
    if t < 0:
        return 0.0
    a = min(1.0, t / attack) if attack > 0 else 1.0
    return a * math.exp(-t / decay)


def softclip(x):
    return math.tanh(x)


def track_bass_heavy(out_dir):
    sr = 48000
    dur = 6.0
    n = int(sr * dur)
    L = [0.0] * n
    R = [0.0] * n
    bpm = 100.0
    beat = 60.0 / bpm
    bass_notes = [41.2, 41.2, 49.0, 55.0, 41.2, 36.7, 49.0, 41.2]
    ns = 0x13579BDF
    for i in range(n):
        t = i / sr
        bi = int(t / beat)
        tb = t - bi * beat
        Lv = 0.0
        Rv = 0.0
        # Deep kick every beat with a distinct broadband click for onset detection.
        kf = 45.0 + 85.0 * math.exp(-tb / 0.045)
        kick = math.sin(TWO_PI * (45.0 * tb + 85.0 * 0.045 * (1.0 - math.exp(-tb / 0.045)))) * math.exp(-tb / 0.16)
        click = 0.0
        if tb < 0.004:
            ns = (ns * 1664525 + 1013904223) & 0xFFFFFFFF
            click = ((ns / 2147483648.0) - 1.0) * (1.0 - tb / 0.004) * 0.35
        # Sub / bass line, eighth notes.
        e8 = int(t / (beat / 2.0))
        t8 = t - e8 * (beat / 2.0)
        f = bass_notes[e8 % len(bass_notes)]
        b_env = env_ad(t8, 0.01, 0.22)
        bass = (0.62 * math.sin(TWO_PI * f * t8) + 0.16 * math.sin(TWO_PI * 2 * f * t8)) * b_env
        # Tiny harmonic layer above the sub for small speakers.
        harm = (0.10 * math.sin(TWO_PI * 3 * f * t8) + 0.05 * math.sin(TWO_PI * 5 * f * t8)) * b_env
        # Slow wide pad far above the bass.
        pad = 0.05 * math.sin(TWO_PI * 164.8 * t) * (0.6 + 0.4 * math.sin(TWO_PI * 0.2 * t))
        pad_r = 0.05 * math.sin(TWO_PI * 166.3 * t + 0.7) * (0.6 + 0.4 * math.sin(TWO_PI * 0.2 * t))
        Lv = 0.62 * kick + click + bass + harm + pad
        Rv = 0.62 * kick + click + bass + harm + pad_r
        L[i] = Lv
        R[i] = Rv
    write_wav(os.path.join(out_dir, 'bass_heavy_48k.wav'), sr, L, R)


def ks_pluck(sr, freq, dur, damping=0.996, seed=1, brightness=0.5):
    length = max(2, int(round(sr / freq)))
    buf = [0.0] * length
    ns = seed & 0x7FFFFFFF
    for i in range(length):
        ns = (ns * 1103515245 + 12345) & 0x7FFFFFFF
        buf[i] = (ns / 1073741824.0 - 1.0)
    # soften excitation (brightness)
    for _ in range(max(0, int((1.0 - brightness) * 6))):
        for i in range(length):
            buf[i] = 0.5 * (buf[i] + buf[(i + 1) % length])
    out = [0.0] * int(sr * dur)
    idx = 0
    prev = 0.0
    for i in range(len(out)):
        cur = buf[idx]
        nxt = buf[(idx + 1) % length]
        out[i] = cur
        buf[idx] = damping * 0.5 * (cur + nxt)
        idx = (idx + 1) % length
    return out


def track_acoustic(out_dir):
    sr = 44100
    n = int(sr * 6.0)
    L = [0.0] * n
    R = [0.0] * n
    # C major arpeggio (C4 E4 G4 C5) with alternating bass, 90 BPM eighth notes.
    seq = [261.63, 329.63, 392.0, 523.25, 392.0, 329.63, 261.63, 196.0,
           220.0, 261.63, 329.63, 440.0, 329.63, 261.63, 220.0, 196.0]
    step = 60.0 / 90.0 / 2.0
    events = int(6.0 / step)
    for e in range(events):
        start = int(e * step * sr)
        f = seq[e % len(seq)]
        pl = ks_pluck(sr, f, 1.4, damping=0.9965, seed=17 + e * 13, brightness=0.45 if e % 4 else 0.6)
        amp = 0.55 if e % 4 == 0 else 0.38
        pan = 0.35 + 0.3 * ((e * 7) % 3) / 2.0
        for i, v in enumerate(pl):
            if start + i >= n:
                break
            L[start + i] += v * amp * (1.0 - pan * 0.6)
            R[start + i] += v * amp * (0.4 + pan * 0.6)
    # Soft shaker on off-beats (broadband, low level).
    ns = 0x2468ACE
    for i in range(n):
        t = i / sr
        ts = t - int(t / (step * 2)) * step * 2
        if ts < 0.035:
            ns = (ns * 1664525 + 1013904223) & 0xFFFFFFFF
            sh = ((ns / 2147483648.0) - 1.0) * math.exp(-ts / 0.012) * 0.035
            L[i] += sh * 0.9
            R[i] += sh * 1.1
    write_wav(os.path.join(out_dir, 'acoustic_44k.wav'), sr, L, R)


def biquad_bandpass_coeffs(sr, f0, q):
    w0 = TWO_PI * f0 / sr
    alpha = math.sin(w0) / (2.0 * q)
    b0 = alpha
    b1 = 0.0
    b2 = -alpha
    a0 = 1.0 + alpha
    a1 = -2.0 * math.cos(w0)
    a2 = 1.0 - alpha
    return b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0


def biquad(x, z1, z2, c):
    b0, b1, b2, a1, a2 = c
    y = b0 * x + z1
    z1 = b1 * x - a1 * y + z2
    z2 = b2 * x - a2 * y
    return y, z1, z2


def track_vocal_focus(out_dir):
    sr = 48000
    n = int(sr * 6.0)
    L = [0.0] * n
    # One female-ish voice (~196 Hz) with formants F1 700, F2 1220, F3 2600 Hz.
    c1 = biquad_bandpass_coeffs(sr, 700.0, 6.0)
    c2 = biquad_bandpass_coeffs(sr, 1220.0, 8.0)
    c3 = biquad_bandpass_coeffs(sr, 2600.0, 10.0)
    s1 = [0.0, 0.0]
    s2 = [0.0, 0.0]
    s3 = [0.0, 0.0]
    melody = [196.0, 220.0, 246.94, 293.66, 246.94, 220.0, 196.0, 174.61]
    syllable = 60.0 / 90.0 / 2.0  # 90 BPM eighth-note syllables
    for i in range(n):
        t = i / sr
        sidx = int(t / syllable)
        ts = t - sidx * syllable
        if ts < 0.06 or ts > syllable - 0.03:
            exc = 0.0
            gate = 0.0
        else:
            gate = max(0.0, math.sin(math.pi * (ts - 0.06) / (syllable - 0.09))) ** 0.6
            f0 = melody[sidx % len(melody)] * (1.0 + 0.012 * math.sin(TWO_PI * 5.2 * t))
            ph = (t * f0) % 1.0
            # Band-limited-ish glottal pulse train.
            exc = (math.sin(TWO_PI * ph) + 0.5 * math.sin(2 * TWO_PI * ph) + 0.25 * math.sin(3 * TWO_PI * ph)) * gate
        v1, s1[0], s1[1] = biquad(exc, s1[0], s1[1], c1)
        v2, s2[0], s2[1] = biquad(exc, s2[0], s2[1], c2)
        v3, s3[0], s3[1] = biquad(exc, s3[0], s3[1], c3)
        voice = 0.9 * v1 + 0.55 * v2 + 0.22 * v3
        # Faint harmonic pad around the voice band.
        pad = 0.035 * math.sin(TWO_PI * 392.0 * t) + 0.03 * math.sin(TWO_PI * 523.25 * t)
        L[i] = voice + pad
    write_wav(os.path.join(out_dir, 'vocal_focus_48k_mono.wav'), sr, L, L, channels=1)


def saw_additive(f, t, harmonics=6):
    s = 0.0
    for k in range(1, harmonics + 1):
        s += math.sin(TWO_PI * k * f * t) / k
    return s * 0.55


def track_electronic(out_dir):
    sr = 48000
    dur = 6.0
    n = int(sr * dur)
    L = [0.0] * n
    R = [0.0] * n
    bpm = 128.0
    beat = 60.0 / bpm
    ns = 0x0BADCAFE
    roots = [110.0, 110.0, 130.81, 98.0]
    for i in range(n):
        t = i / sr
        bi = int(t / beat)
        tb = t - bi * beat
        beat_in_bar = bi % 4
        # Kick four-on-the-floor.
        kick = math.sin(TWO_PI * (48.0 * tb + 90.0 * 0.03 * (1.0 - math.exp(-tb / 0.03)))) * math.exp(-tb / 0.11)
        click = 0.0
        if tb < 0.003:
            ns = (ns * 1664525 + 1013904223) & 0xFFFFFFFF
            click = ((ns / 2147483648.0) - 1.0) * 0.4 * (1.0 - tb / 0.003)
        # Clap / snare on beats 2 and 4.
        snare = 0.0
        if beat_in_bar == 1 or beat_in_bar == 3:
            ns = (ns * 1664525 + 1013904223) & 0xFFFFFFFF
            noise = (ns / 2147483648.0) - 1.0
            snare = noise * math.exp(-tb / 0.07) * 0.3 + math.sin(TWO_PI * 190.0 * tb) * math.exp(-tb / 0.03) * 0.22
        # Off-beat open-ish hat (eighth note off-beat).
        th = tb - beat / 2.0
        hat = 0.0
        if th >= 0.0:
            ns = (ns * 1664525 + 1013904223) & 0xFFFFFFFF
            noise = (ns / 2147483648.0) - 1.0
            hat = noise * math.exp(-th / 0.02) * 0.13
        # Saw bass on eighths.
        e8 = int(t / (beat / 2.0))
        t8 = t - e8 * (beat / 2.0)
        root = roots[(bi // 4) % len(roots)]
        bf = root * (2.0 if e8 % 4 == 2 else 1.0)
        bass = saw_additive(bf, t8, 7) * env_ad(t8, 0.004, 0.16) * 0.42
        # Ping-pong arp on sixteenths.
        s16 = int(t / (beat / 4.0))
        t16 = t - s16 * (beat / 4.0)
        arp_notes = [1.0, 1.5, 2.0, 1.5, 1.0, 2.0, 2.5, 2.0]
        af = root * 4.0 * arp_notes[s16 % len(arp_notes)]
        arp = saw_additive(af, t16, 4) * env_ad(t16, 0.002, 0.055) * 0.15
        arp_l = arp * (0.95 if s16 % 2 == 0 else 0.25)
        arp_r = arp * (0.25 if s16 % 2 == 0 else 0.95)
        # Pad (wide).
        pad = 0.05 * math.sin(TWO_PI * root * 2.0 * t) * (0.7 + 0.3 * math.sin(TWO_PI * 0.25 * t))
        pad_r = 0.05 * math.sin(TWO_PI * root * 2.006 * t + 0.4) * (0.7 + 0.3 * math.sin(TWO_PI * 0.25 * t))
        center = 0.62 * kick + click + snare + bass + hat
        L[i] = center + arp_l + pad
        R[i] = center + 0.92 * hat + arp_r + pad_r
    write_wav(os.path.join(out_dir, 'electronic_48k.wav'), sr, L, R)


def track_orchestral(out_dir):
    sr = 44100
    dur = 6.0
    n = int(sr * dur)
    L = [0.0] * n
    R = [0.0] * n
    # C major -> A minor -> F major -> G major, slow swell with wide dynamics.
    chords = [
        [130.81, 261.63, 329.63, 392.0],
        [110.0, 220.0, 261.63, 329.63],
        [87.31, 174.61, 220.0, 261.63],
        [98.0, 196.0, 246.94, 293.66],
    ]
    bar = dur / 4.0
    ns = 0x55AA55AA
    for i in range(n):
        t = i / sr
        b = min(3, int(t / bar))
        tb = t - b * bar
        # Dynamics: crescendo to 3.5 s then decrescendo (quiet start/end).
        dyn = 0.18 + 0.82 * math.sin(math.pi * min(1.0, t / (dur * 0.92))) ** 1.6
        chord = chords[b]
        Lv = 0.0
        Rv = 0.0
        for idx, f in enumerate(chord):
            # Detuned string ensemble (3 voices per note, slow attack, vibrato).
            det = [-0.003, 0.0, 0.0035]
            for j, d in enumerate(det):
                vib = 1.0 + 0.003 * math.sin(TWO_PI * (4.6 + idx * 0.3 + j * 0.1) * t + idx)
                ph = TWO_PI * f * (1.0 + d) * vib * t
                s = (math.sin(ph) + 0.3 * math.sin(2 * ph) + 0.12 * math.sin(3 * ph)) * 0.085
                pan = 0.15 + 0.7 * ((idx * 3 + j) % 5) / 4.0
                Lv += s * (1.0 - pan * 0.8)
                Rv += s * (0.2 + pan * 0.8)
        # Cello/bass drone on the chord root one octave down.
        drone = 0.16 * math.sin(TWO_PI * chord[0] * 0.5 * t) * (0.7 + 0.3 * math.sin(TWO_PI * 0.11 * t))
        attack = min(1.0, tb / 0.35)
        fade = 1.0 - 0.15 * (tb / bar)
        # Timpani-like hit at each bar start and at 3.0 s.
        timp = 0.0
        if tb < 0.8:
            timp = math.sin(TWO_PI * (chord[0] * 0.75 * tb + 0.8 * 0.05 * (1 - math.exp(-tb / 0.05)))) * math.exp(-tb / 0.28) * 0.45
        ns = (ns * 1664525 + 1013904223) & 0xFFFFFFFF
        air = ((ns / 2147483648.0) - 1.0) * 0.012
        L[i] = (Lv * attack * fade + drone + timp + air) * dyn
        R[i] = (Rv * attack * fade + drone + timp - air) * dyn
    write_wav(os.path.join(out_dir, 'orchestral_44k.wav'), sr, L, R)


def track_wide_stereo(out_dir):
    sr = 48000
    n = int(sr * 6.0)
    L = [0.0] * n
    R = [0.0] * n
    # Decorrelated ambient material: independent left/right pads and pings, slow motion.
    for i in range(n):
        t = i / sr
        lp = (0.22 * math.sin(TWO_PI * 220.0 * t + 0.1 * math.sin(TWO_PI * 0.3 * t)) +
              0.18 * math.sin(TWO_PI * 330.0 * t * 1.004) +
              0.10 * math.sin(TWO_PI * 440.0 * t * 0.997 + 1.1))
        rp = (0.22 * math.sin(TWO_PI * 277.18 * t + 0.1 * math.sin(TWO_PI * 0.27 * t + 1.3)) +
              0.18 * math.sin(TWO_PI * 415.3 * t * 0.996) +
              0.10 * math.sin(TWO_PI * 554.37 * t * 1.003 + 0.4))
        # Periodic wide pings: one panned hard left, one hard right, with alternating phase.
        period = 0.5
        tp = t % period
        ping = math.exp(-tp / 0.06) * math.sin(TWO_PI * 1320.0 * tp) * 0.28
        pp = (t + period / 2.0) % period
        ping2 = math.exp(-pp / 0.06) * math.sin(TWO_PI * 1760.0 * pp + 1.57) * 0.28
        L[i] = lp + ping + 0.12 * ping2
        R[i] = rp - 0.8 * ping + ping2
        # Antiphase center component (decorrelates the channels further).
        anti = 0.10 * math.sin(TWO_PI * 660.0 * t) * (0.6 + 0.4 * math.sin(TWO_PI * 0.5 * t))
        L[i] += anti
        R[i] -= anti
    write_wav(os.path.join(out_dir, 'wide_stereo_48k.wav'), sr, L, R)


def track_dynamic(out_dir):
    sr = 48000
    n = int(sr * 6.0)
    L = [0.0] * n
    R = [0.0] * n
    ns = 0x0F1E2D3C
    notes = [(0.0, 261.63), (0.75, 329.63), (1.5, 392.0), (2.25, 329.63), (4.0, 261.63), (4.5, 329.63), (5.0, 392.0), (5.5, 523.25)]
    for i in range(n):
        t = i / sr
        Lv = 0.0
        Rv = 0.0
        if t < 2.0:
            # Soft, quiet passage (about -28 dBFS peak).
            for st, f in notes:
                if st <= t < st + 0.9:
                    ts = t - st
                    s = (math.sin(TWO_PI * f * ts) + 0.25 * math.sin(TWO_PI * 2 * f * ts)) * env_ad(ts, 0.008, 0.35) * 0.055
                    Lv += s
                    Rv += s * 0.95
            # Slow beat marker for SMART rhythm (very soft).
            tb = t % 0.5
            if tb < 0.02:
                ns = (ns * 1664525 + 1013904223) & 0xFFFFFFFF
                click = ((ns / 2147483648.0) - 1.0) * 0.03 * math.exp(-tb / 0.006)
                Lv += click; Rv += click
        elif t < 4.0:
            # Loud climax (about -3 dBFS peak): kick + saw chords + snare.
            beat = 0.5
            bi = int((t - 2.0) / beat)
            tb = (t - 2.0) - bi * beat
            kick = math.sin(TWO_PI * (46.0 * tb + 110.0 * 0.035 * (1 - math.exp(-tb / 0.035)))) * math.exp(-tb / 0.15) * 0.8
            snare = 0.0
            if bi % 2 == 1:
                ns = (ns * 1664525 + 1013904223) & 0xFFFFFFFF
                snare = ((ns / 2147483648.0) - 1.0) * math.exp(-tb / 0.09) * 0.5
            chord = [130.81, 164.81, 196.0, 261.63] if bi < 2 else [146.83, 174.61, 220.0, 293.66]
            for k, f in enumerate(chord):
                s = (math.sin(TWO_PI * f * t) + 0.3 * math.sin(TWO_PI * 2 * f * t)) * 0.16 * (0.75 + 0.25 * math.exp(-tb / 0.09))
                Lv += s * (0.8 + 0.1 * k)
                Rv += s * (1.1 - 0.1 * k)
            Lv += kick + snare
            Rv += kick + 0.9 * snare
        else:
            # Medium passage.
            for st, f in notes:
                if st <= t < st + 0.9:
                    ts = t - st
                    s = (math.sin(TWO_PI * f * ts) + 0.35 * math.sin(TWO_PI * 2 * f * ts)) * env_ad(ts, 0.006, 0.3) * 0.16
                    Lv += s
                    Rv += s * 1.03
            tb = (t - 4.0) % 0.5
            if tb < 0.03:
                ns = (ns * 1664525 + 1013904223) & 0xFFFFFFFF
                click = ((ns / 2147483648.0) - 1.0) * 0.12 * math.exp(-tb / 0.01)
                Lv += click; Rv += click
        L[i] = Lv
        R[i] = Rv
    write_wav(os.path.join(out_dir, 'dynamic_48k.wav'), sr, L, R)


def main():
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    out_dir = sys.argv[1] if len(sys.argv) > 1 else os.path.join(root, 'app', 'src', 'test', 'resources', 'music')
    os.makedirs(out_dir, exist_ok=True)
    track_bass_heavy(out_dir)
    track_acoustic(out_dir)
    track_vocal_focus(out_dir)
    track_electronic(out_dir)
    track_orchestral(out_dir)
    track_wide_stereo(out_dir)
    track_dynamic(out_dir)
    print('done ->', out_dir)


if __name__ == '__main__':
    main()
