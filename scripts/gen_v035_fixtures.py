#!/usr/bin/env python3
"""v0.35 — deterministic WAV/MP3/M4A fixtures for the common pre-analysis tests.
Base: 30 s synthetic stereo 44.1 kHz programme (intro/verse/build/drop/calm/chorus/outro)
with centred voice-like tone, centred bass, panned chords and percussion transients.
Encoded with ffmpeg (libmp3lame for MP3 CBR/VBR, AAC-LC and ALAC for M4A)."""
import math, os, random, struct, subprocess, sys, wave

FF = "/opt/freebuff/ffmpeg/bin/ffmpeg"
OUT = "app/src/test/resources/v035"
SR = 44100
DUR = 30.0

def programme(mono=False, sr=SR):
    n = int(DUR * sr)
    rnd = random.Random(35035)
    out = []
    twopi = 2.0 * math.pi
    # section bounds (s): intro, verse, build, drop, calm, chorus, outro
    bounds = [0, 3, 9, 12, 18, 21, 27, 30]
    def sec(t):
        for i in range(7):
            if bounds[i] <= t < bounds[i + 1]: return i
        return 6
    energy = [0.28, 0.55, 0.75, 1.0, 0.35, 0.95, 0.30]
    padf = [(261.63, 329.63, 392.0), (220.0, 277.18, 329.63), (246.94, 311.13, 369.99), (196.0, 246.94, 293.66),
            (261.63, 311.13, 392.0), (220.0, 261.63, 329.63), (196.0, 246.94, 293.66)]
    bassf = [55.0, 55.0, 65.41, 49.0, 55.0, 65.41, 49.0]
    for i in range(n):
        t = i / sr
        s = sec(t)
        e = energy[s]
        env = min(1.0, t * 4.0) * (1.0 if s < 6 else max(0.0, 1.0 - (t - 27.0) / 3.0))
        a, b, c = padf[s]
        pad = 0.16 * e * (math.sin(twopi * a * t) + 0.8 * math.sin(twopi * b * t) + 0.7 * math.sin(twopi * c * t))
        # bass: centred, strong in drop/chorus
        bassEnv = (0.32 if s in (3, 5) else 0.12) * (0.55 if s in (3, 4, 5) else 0.25) + (0.22 if s == 3 else 0.0)
        bass = bassEnv * math.sin(twopi * bassf[s] * t) + 0.10 * (1.0 if s in (3, 5) else 0.25) * math.sin(twopi * bassf[s] * 0.5 * t)
        # voice-like centred tone (220 Hz + harmonics) only in verse/chorus/drop
        voice = 0.0
        if s in (1, 3, 5):
            vt = t % 0.5
            venv = 0.35 + 0.65 * math.exp(-((vt - 0.18) / 0.12) ** 2)
            voice = 0.20 * venv * (math.sin(twopi * 220.0 * t) + 0.5 * math.sin(twopi * 440.0 * t) + 0.25 * math.sin(twopi * 660.0 * t))
        # panned chord element L/R (intentional panorama)
        pan = (0.10 if s in (1, 3, 5) else 0.03) * math.sin(twopi * 523.25 * t)
        # kick + hat
        kick = 0.0; hat = 0.0
        step = 0.25 if s in (3, 5) else (0.5 if s in (1, 2) else 0.0)
        if step > 0:
            kt = t % step
            if kt < 0.09:
                kick = (0.55 if s in (3, 5) else 0.28) * math.exp(-kt / 0.03) * math.sin(twopi * (70.0 - 300.0 * kt) * kt)
            if s in (3, 5) and kt > step * 0.5 and kt < step * 0.5 + 0.025:
                hat = 0.07 * (rnd.random() * 2.0 - 1.0) * math.exp(-(kt - step * 0.5) / 0.01)
        l = env * (pad + bass + voice + kick) + pan + hat
        r = env * (pad + bass + voice + kick) - pan + hat * 0.7
        # gentle saturation to keep peaks musical (< 0.92)
        l = math.tanh(l * 1.1) * 0.85
        r = math.tanh(r * 1.1) * 0.85
        out.append((l, r))
    if mono:
        out = [((l + r) * 0.5, (l + r) * 0.5) for (l, r) in out]
    return out

def write_wav(path, data, sr=SR, bits=16, float32=False, ch=2):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    if float32:
        raw = bytearray()
        for l, r in data:
            raw += struct.pack('<f', l) if ch == 1 else struct.pack('<ff', l, r)
        fmt = 3; ba = ch * 4; br = sr * ba
    elif bits == 16:
        raw = bytearray()
        for l, r in data:
            if ch == 1:
                raw += struct.pack('<h', int(max(-1, min(1, l)) * 32767))
            else:
                raw += struct.pack('<hh', int(max(-1, min(1, l)) * 32767), int(max(-1, min(1, r)) * 32767))
        fmt = 1; ba = ch * 2; br = sr * ba
    else:
        raw = bytearray()
        for l, r in data:
            for v in ((l,) if ch == 1 else (l, r)):
                iv = int(max(-1, min(1, v)) * 8388607) & 0xFFFFFF
                raw += bytes((iv & 0xFF, (iv >> 8) & 0xFF, (iv >> 16) & 0xFF))
        fmt = 1; ba = ch * 3; br = sr * ba
    if float32:
        # WAVE_FORMAT_IEEE_FLOAT requires fmt chunk size 18 with cbSize 0
        fmtc = struct.pack('<HHIIHHH', fmt, ch, sr, br, ba, 32, 0)
    else:
        fmtc = struct.pack('<HHIIHH', fmt, ch, sr, br, ba, bits)
    with open(path, 'wb') as f:
        f.write(b'RIFF' + struct.pack('<I', 4 + 8 + len(fmtc) + 8 + len(raw)) + b'WAVE')
        f.write(b'fmt ' + struct.pack('<I', len(fmtc)) + fmtc)
        f.write(b'data' + struct.pack('<I', len(raw)) + raw)

def ff(args):
    subprocess.run([FF, '-y', '-loglevel', 'error'] + args, check=True)

def main():
    os.makedirs(OUT, exist_ok=True)
    stereo = programme(False)
    mono = programme(True)
    base = '/tmp/v035_base_stereo.wav'
    basem = '/tmp/v035_base_mono.wav'
    write_wav(base, stereo, ch=2); write_wav(basem, mono, ch=1)
    # WAV variants
    write_wav(f'{OUT}/mix_stereo_44100_16.wav', stereo[:int(8 * SR)], 44100, 16)
    write_wav(f'{OUT}/mix_mono_48000_24.wav', stereo[:int(4 * SR)], 48000, 24, ch=1)
    write_wav(f'{OUT}/mix_stereo_48000_32f.wav', stereo[:int(3 * SR)], 48000, 32, float32=True)
    # MP3 CBR 44.1k stereo 128 kbps with ID3 tags
    ff(['-i', base, '-t', '30', '-codec:a', 'libmp3lame', '-b:a', '128k', '-metadata', 'title=Fixture V035 CBR', '-metadata', 'artist=SonicSphere Tests', f'{OUT}/mix_stereo_44100_cbr128_id3.mp3'])
    # MP3 VBR 44.1k mono 32k, no metadata (VBR header present; actual positions from decoded samples)
    ff(['-i', basem, '-t', '30', '-codec:a', 'libmp3lame', '-q:a', '6', '-map_metadata', '-1', f'{OUT}/mix_mono_44100_vbr.mp3'])
    # MP3 short 48 kHz CBR 96k
    ff(['-i', base, '-t', '6', '-ar', '48000', '-codec:a', 'libmp3lame', '-b:a', '96k', f'{OUT}/short_stereo_48000_cbr96.mp3'])
    # M4A AAC-LC 48k stereo 128k with metadata
    ff(['-i', base, '-t', '30', '-ar', '48000', '-codec:a', 'aac', '-profile:a', 'aac_low', '-b:a', '128k', '-metadata', 'title=Fixture V035 AAC', '-metadata', 'artist=SonicSphere Tests', '-movflags', '+faststart', f'{OUT}/mix_stereo_48000_aaclc.m4a'])
    # M4A AAC-LC 44.1k mono 64k
    ff(['-i', basem, '-t', '30', '-ar', '44100', '-ac', '1', '-codec:a', 'aac', '-profile:a', 'aac_low', '-b:a', '64k', '-movflags', '+faststart', f'{OUT}/mix_mono_44100_aaclc.m4a'])
    # Long 120 s M4A (loop) AAC-LC 44.1k stereo 96k
    ff(['-stream_loop', '3', '-i', base, '-t', '120', '-codec:a', 'aac', '-profile:a', 'aac_low', '-b:a', '96k', '-movflags', '+faststart', f'{OUT}/long_120s_stereo_44100_aaclc.m4a'])
    # Long 120 s MP3 VBR 44.1k stereo
    ff(['-stream_loop', '3', '-i', base, '-t', '120', '-codec:a', 'libmp3lame', '-q:a', '7', f'{OUT}/long_120s_stereo_44100_vbr.mp3'])
    # M4A ALAC (unsupported by the Android V035 decoder: must be rejected clearly)
    ff(['-i', base, '-t', '3', '-codec:a', 'alac', '-movflags', '+faststart', f'{OUT}/unsupported_alac.m4a'])
    # Corrupt files
    open(f'{OUT}/corrupt.mp3', 'wb').write(b'ID3\x03\x00\x00\x00\x00\x00\x00' + bytes((i * 37) & 0xFF for i in range(4000)))
    open(f'{OUT}/corrupt.m4a', 'wb').write(b'\x00\x00\x00\x18ftypM4A ' + bytes((i * 53) & 0xFF for i in range(3000)))

if __name__ == '__main__':
    main()
