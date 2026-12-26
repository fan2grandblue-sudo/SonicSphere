# Validation DSP sur musique réelle — Sonic Sphere v0.5.0-alpha01

Date : 26/12/2026. Suite : `app/src/test/java/com/sonicsphere/core/music/RealMusicDspTest.kt`
(9 tests, tous verts) + `RealMusicSupport.kt` + `tools/gen_test_music.py`.

## Matériel de test

7 pistes originales de 6,0 s, générées par `tools/gen_test_music.py` (contenu original, aucune
œuvre tierce ; ressources de test `app/src/test/resources/music/`, 7 Mo) :

| Fichier | Format | Caractéristiques |
|---|---|---|
| `bass_heavy_48k.wav` | 48 kHz stéréo | basses fortes 40–100 Hz, kick + sub, 100 BPM |
| `acoustic_44k.wav` | 44,1 kHz stéréo | guitare/notes acoustiques 90 BPM (croches), image quasi mono |
| `vocal_focus_48k_mono.wav` | 48 kHz mono | voix synthétique (formants 300–3400 Hz, enveloppe syllabique) |
| `electronic_48k.wav` | 48 kHz stéréo | kick/snare/hats/chords, 128 BPM |
| `orchestral_44k.wav` | 44,1 kHz stéréo | cordes/cuivres, nappe large, sans pulsation nette |
| `wide_stereo_48k.wav` | 48 kHz stéréo | image très large (décorrélée), pings 120/min |
| `dynamic_48k.wav` | 48 kHz stéréo | passage calme (−40 dBFS RMS), climax (−16 dBFS RMS), passage moyen |

Chaque piste est réellement décodée en PCM, passée dans `PcmDspStage` → `EngineCore` → PCM 16 bits
48 kHz stéréo, puis mesurée (RMS, crête, écrêtage, spectre par bandes, corrélation L/R, side/mid,
équilibre L/R glissant, comparaison au signal sec). Les tableaux ci-dessous sont générés par le
test lui-même (`app/build/reports/music-validation-v05.md`).

Notes de lecture :
- « diff vs dry » = RMS(B − A) / RMS(A) en dB : plus la valeur est basse, plus B diffère de A.
- « 40–100 », « 1.5–3.5k »… = énergie RMS de la bande en dBFS, mesurée par FFT 4096 fenêtrée Hann,
  canaux sommés.
- A (bypass) est le PCM décodé bit-exact retardé de 64 trames (1,33 ms) pour être aligné sur B
  (avance du limiteur de sécurité) ; les colonnes RMS/crête de A sont donc identiques à l'entrée.
- Aucun échantillon écrêté (valeur pleine échelle ±32768/32767) n'a été mesuré sur aucun test.

## Résumé des seuils vérifiés par les assertions

- Bypass 48 kHz : PCM décodé bit-exact (mono dupliqué L/R), identique quels que soient les blocs
  d'entrée (137 vs 1024 trames), même nombre de trames A et B (288 000 = 6,0 s).
- EQ 5 bandes (mappage HTML basse/médiums/aigus → bandes 1/3/5/7/9) et EQ 10 bandes : +6 dB à
  62 Hz ⇒ +3,5 à +4,8 dB mesurés dans 40–100 Hz ; −4/−6 dB à 4 kHz ⇒ −1,9 à −4,0 dB dans
  3,5–8 kHz ; bandes voisines < 1 dB ; 0 écrêtage.
- Empilement extrême (EQ +9 dB partout, basses +9 dB/harmoniques 1,0, 360, master +12 dB) :
  0 écrêtage sur les 7 pistes, crête ≤ −0,26 dBFS.
- Basses : +6 dB ⇒ +4,0 à +4,1 dB (40–100 Hz) ; harmoniques 0,35 ⇒ +0,3 dB de plus en 100–250 Hz ;
  Sub-Harmonic (ENHANCE) électronique ⇒ +3,5 dB (40–100 Hz) et +1,7 dB (100–250 Hz) ; Adaptive
  Bass laisse l'orchestral inchangé (0,0 dB).
- Clarté vocale (présence 5 dB) : +1,4 dB (voix mono) et +2,3 dB (acoustique) en 1,5–3,5 kHz,
  250–600 Hz < 0,4 dB.
- Tube Warmth : +2,5 à +2,8 dB (40–100 Hz), −1,3 à −1,8 dB (3,5–8 kHz), −0,9 à −1,5 dB
  (8–16 kHz).
- Widener : side/mid +4,5 dB (acoustique), +4,5 dB (électronique), corrélation en baisse ;
  matériau mono inchangé (side/mid < −100 dB, écart < −80 dB).
- 5 modes spatiaux × 7 pistes : aucun écrêtage, sortie audible, modes deux à deux distincts,
  4D/8D balance L/R > 0,5 (mesuré 1,8–1,9), 16D > 0,25, 360 élargit l'image ; 8D décorrèle la voix
  mono (corrélation < 0,8 ; mesuré 0,25).
- A/B égalisé : |RMS(B égalisé) − RMS(A)| ≤ 1 dB (mesuré ≤ 0,27 dB), signal toujours traité ;
  A égalisé vs B égalisé 0,18 dB ; bascule A↔B en cours de lecture : A bit-exact aligné à
  64 trames, retour à B effectif, saut max 0,01 FS.
- SMART : métriques finies, ratios low+mid+high = 1, BPM électronique 125–131 (128,02), basses
  97–103 (100,02), orchestral confiance < 0,45 (0,27) donc BPM masqué, voix mid > 0,9 et score
  voix > 0,8, acoustique ~180/min (double temps), suivi du niveau calme→fort (22 dB), écrêtage
  détecté sur signal saturé et pas sur le même passage à niveau sûr, silence et signal faible
  détectés.
- Cas limites : flux d'1 trame à 44,1 kHz (flush 1–4 trames), octets aléatoires en PCM (pas de
  crash, 0 saturation pleine échelle), trames partielles ignorées, PCM flottant 96 kHz mono
  rééchantillonné vers 48 kHz stéréo.
- Débit : chaque configuration rend plus de 5× le temps réel sur l'hôte JVM (mesuré 31× à 740×).

## Tableaux mesurés

## 1. Real PCM pipeline: input/output levels, bypass and A/B timing

| Track | Source | In RMS dBFS | In peak dBFS | Out bypass RMS | Out peak | Frames in → out (48 kHz, 6.0 s) | A/B frame diff |
|---|---|---|---|---|---|---|---|
| bass_heavy_48k.wav | 48000 Hz · 2 ch | -11.73 | -0.72 | -11.73 | -0.72 | 288000 → 288000 | -4.20 dB |
| acoustic_44k.wav | 44100 Hz · 2 ch | -25.01 | -7.00 | -25.01 | -7.24 | 264600 → 288000 | -2.82 dB |
| vocal_focus_48k_mono.wav | 48000 Hz · 1 ch | -19.14 | -0.72 | -19.14 | -0.72 | 288000 → 288000 | -2.80 dB |
| electronic_48k.wav | 48000 Hz · 2 ch | -16.74 | -0.72 | -16.74 | -0.72 | 288000 → 288000 | -3.82 dB |
| orchestral_44k.wav | 44100 Hz · 2 ch | -18.40 | -4.24 | -18.40 | -4.27 | 264600 → 288000 | -3.67 dB |
| wide_stereo_48k.wav | 48000 Hz · 2 ch | -12.95 | -2.34 | -12.95 | -2.34 | 288000 → 288000 | -1.69 dB |
| dynamic_48k.wav | 48000 Hz · 2 ch | -20.57 | -0.72 | -20.57 | -0.72 | 288000 → 288000 | -4.12 dB |


## 2. EQ on real music (band RMS change vs dry, dB)

| Track | EQ | 40-100 | 100-250 | 250-600 | 600-1500 | 1500-3500 | 3500-8000 | 8000-16000 | clipped |
|---|---|---|---|---|---|---|---|---|
| electronic_48k.wav | EQ 5 bandes (+6 @62 Hz, -4 @4 kHz) | 4.53 | 1.46 | 0.07 | -0.12 | -1.07 | -2.03 | -0.26 | 0 |
| acoustic_44k.wav | EQ 5 bandes (+6 @62 Hz, -4 @4 kHz) | 3.52 | 0.34 | 0.06 | -0.13 | -1.03 | -2.73 | -0.35 | 0 |
| orchestral_44k.wav | EQ 5 bandes (+6 @62 Hz, -4 @4 kHz) | 4.84 | 1.29 | 0.13 | -0.05 | -1.47 | -1.95 | -0.21 | 0 |
| dynamic_48k.wav | EQ 5 bandes (+6 @62 Hz, -4 @4 kHz) | 4.45 | 0.99 | 0.11 | -0.12 | -1.65 | -2.08 | -0.35 | 0 |
| acoustic_44k.wav | EQ 10 bandes (+6 @62 Hz, -6 @4 kHz) | 3.52 | 0.34 | 0.05 | -0.21 | -1.53 | -3.98 | -0.54 | 0 |
| electronic_48k.wav | EQ 10 bandes (+6 @62 Hz, -6 @4 kHz) | 4.53 | 1.46 | 0.07 | -0.17 | -1.54 | -2.91 | -0.37 | 0 |

Extreme stack (5-band +9 dB everywhere, bass +9 dB/harmonics 1.0, 360 layer, master +12 dB): 0 clipped samples on all 7 tracks, peak ≤ -0.26 dBFS.


## 3. Bass enhancement and sub-harmonic bass on real music (band RMS change vs dry, dB)

| Track | Setting | 40-100 | 100-250 | 250-600 | 600-1500 | peak dBFS | clipped |
|---|---|---|---|---|---|---|
| bass_heavy_48k.wav | Bass Boost (+6 dB, 0 harmonics) | 4.10 | 0.58 | -0.94 | 0.21 | -0.26 | 0 |
| bass_heavy_48k.wav | Bass Enhancement (+6 dB, 0.35 harmonics) | 4.03 | 0.91 | -0.51 | 0.19 | -0.26 | 0 |
| electronic_48k.wav | Studio Sub-Harmonic Bass (ENHANCE) | 3.47 | 1.71 | 0.10 | -0.12 | -0.26 | 0 |
| orchestral_44k.wav | Studio Adaptive Bass | 0.00 | 0.00 | -0.00 | -0.00 | -4.27 | 0 |


## 4. Vocal Clarity, Tube Warmth and Stereo Widener on real music

| Track | Effect | 40-100 | 100-250 | 250-600 | 600-1500 | 1500-3500 | 3500-8000 | 8000-16000 | corr dry→wet | side/mid dB dry→wet | peak | clip |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| vocal_focus_48k_mono.wav | Vocal Clarity (presence 5 dB) | 0.08 | 0.46 | 0.32 | 0.31 | 1.36 | 1.93 | 2.56 | 1.00→1.00 | -185.45→-185.78 | -0.31 | 0 |
| acoustic_44k.wav | Vocal Clarity (presence 5 dB) | 0.04 | 0.51 | 0.38 | 0.48 | 2.33 | 0.51 | -0.58 | 0.98→0.98 | -19.71→-19.74 | -6.15 | 0 |
| electronic_48k.wav | Tube Warmth | 2.48 | 2.82 | 1.71 | 0.45 | -0.96 | -1.82 | -1.45 | 0.97→0.97 | -18.40→-18.84 | -0.26 | 0 |
| orchestral_44k.wav | Tube Warmth | 2.77 | 2.86 | 2.17 | 0.91 | -0.67 | -1.32 | -0.93 | 0.91→0.92 | -13.41→-13.66 | -1.71 | 0 |
| acoustic_44k.wav | Stereo Widener | -0.04 | 0.05 | 0.09 | 0.10 | 0.09 | 0.10 | 0.09 | 0.98→0.94 | -19.71→-15.23 | -6.30 | 0 |
| electronic_48k.wav | Stereo Widener | -0.00 | 0.10 | 0.35 | 0.55 | 0.83 | 0.23 | 0.14 | 0.97→0.92 | -18.40→-13.90 | -0.57 | 0 |
| vocal_focus_48k_mono.wav | Stereo Widener (mono) | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 0.00 | 1.00→1.00 | -185.45→-185.45 | -0.72 | 0 |


## 5. Spatial modes on real music (3D / 4D / 8D / 16D / 360)

| Track | Mode | RMS dBFS | peak dBFS | diff vs dry dB | L/R corr | side/mid dB | balance range | clipped |
|---|---|---|---|---|---|---|---|---|
| bass_heavy_48k.wav | SPATIAL_3D | -14.28 | -3.37 | -11.84 | 1.00 | -31.11 | 0.01 | 0 |
| bass_heavy_48k.wav | MOTION_4D | -16.84 | -3.21 | -4.81 | 0.65 | -6.23 | 1.92 | 0 |
| bass_heavy_48k.wav | ORBIT_8D | -16.26 | -1.46 | -4.20 | 0.62 | -6.32 | 1.91 | 0 |
| bass_heavy_48k.wav | MULTILAYER_16D | -17.74 | -5.21 | -5.16 | 0.93 | -13.12 | 0.75 | 0 |
| bass_heavy_48k.wav | IMMERSIVE_360 | -11.55 | -0.90 | -6.78 | 0.98 | -19.08 | 0.27 | 0 |
| acoustic_44k.wav | SPATIAL_3D | -28.43 | -11.66 | -9.45 | 0.99 | -24.12 | 0.26 | 0 |
| acoustic_44k.wav | MOTION_4D | -30.21 | -11.39 | -3.10 | 0.29 | -2.51 | 1.93 | 0 |
| acoustic_44k.wav | ORBIT_8D | -30.02 | -11.36 | -2.82 | 0.29 | -2.59 | 1.93 | 0 |
| acoustic_44k.wav | MULTILAYER_16D | -32.29 | -14.77 | -3.96 | 0.90 | -11.71 | 0.78 | 0 |
| acoustic_44k.wav | IMMERSIVE_360 | -27.20 | -6.94 | -4.36 | 0.92 | -14.05 | 0.52 | 0 |
| vocal_focus_48k_mono.wav | SPATIAL_3D | -22.54 | -4.22 | -9.55 | 1.00 | -182.06 | 0.00 | 0 |
| vocal_focus_48k_mono.wav | MOTION_4D | -24.17 | -3.11 | -3.89 | 0.45 | -4.03 | 1.93 | 0 |
| vocal_focus_48k_mono.wav | ORBIT_8D | -24.72 | -3.94 | -2.80 | 0.25 | -2.23 | 1.93 | 0 |
| vocal_focus_48k_mono.wav | MULTILAYER_16D | -26.17 | -8.18 | -4.26 | 0.88 | -10.75 | 0.75 | 0 |
| vocal_focus_48k_mono.wav | IMMERSIVE_360 | -21.11 | -2.19 | -7.17 | 0.92 | -13.54 | 0.23 | 0 |
| electronic_48k.wav | SPATIAL_3D | -19.48 | -3.74 | -11.01 | 0.99 | -23.89 | 0.11 | 0 |
| electronic_48k.wav | MOTION_4D | -21.86 | -3.37 | -4.59 | 0.63 | -6.04 | 1.92 | 0 |
| electronic_48k.wav | ORBIT_8D | -22.04 | -3.21 | -3.82 | 0.53 | -5.17 | 1.93 | 0 |
| electronic_48k.wav | MULTILAYER_16D | -23.47 | -5.92 | -4.65 | 0.92 | -11.79 | 0.71 | 0 |
| electronic_48k.wav | IMMERSIVE_360 | -17.99 | -1.74 | -4.24 | 0.93 | -14.65 | 0.14 | 0 |
| orchestral_44k.wav | SPATIAL_3D | -21.15 | -7.46 | -10.85 | 0.98 | -19.10 | 0.06 | 0 |
| orchestral_44k.wav | MOTION_4D | -24.26 | -8.37 | -3.69 | 0.67 | -4.11 | 1.92 | 0 |
| orchestral_44k.wav | ORBIT_8D | -23.78 | -6.75 | -3.67 | 0.50 | -4.71 | 1.93 | 0 |
| orchestral_44k.wav | MULTILAYER_16D | -25.19 | -9.65 | -4.56 | 0.90 | -11.77 | 0.66 | 0 |
| orchestral_44k.wav | IMMERSIVE_360 | -20.15 | -4.90 | -4.09 | 0.85 | -11.03 | 0.25 | 0 |
| wide_stereo_48k.wav | SPATIAL_3D | -17.85 | -7.30 | -6.28 | 0.48 | -4.54 | 0.06 | 0 |
| wide_stereo_48k.wav | MOTION_4D | -20.93 | -7.80 | -2.63 | 0.44 | -3.88 | 1.78 | 0 |
| wide_stereo_48k.wav | ORBIT_8D | -21.16 | -7.23 | -1.69 | 0.47 | -4.40 | 1.90 | 0 |
| wide_stereo_48k.wav | MULTILAYER_16D | -23.01 | -9.83 | -2.20 | 0.76 | -8.20 | 0.67 | 0 |
| wide_stereo_48k.wav | IMMERSIVE_360 | -14.55 | -2.22 | -0.89 | -0.73 | 7.81 | 0.11 | 0 |
| dynamic_48k.wav | SPATIAL_3D | -23.28 | -3.74 | -11.16 | 1.00 | -30.01 | 0.05 | 0 |
| dynamic_48k.wav | MOTION_4D | -26.48 | -3.68 | -3.63 | 0.66 | -3.51 | 1.93 | 0 |
| dynamic_48k.wav | ORBIT_8D | -25.62 | -3.76 | -4.12 | 0.55 | -5.30 | 1.94 | 0 |
| dynamic_48k.wav | MULTILAYER_16D | -27.56 | -7.86 | -4.67 | 0.93 | -13.90 | 0.88 | 0 |
| dynamic_48k.wav | IMMERSIVE_360 | -23.04 | -3.07 | -3.24 | 0.96 | -17.04 | 0.74 | 0 |


## 6. A/B comparison: original (A) vs processed (B), loudness-matched validation mode

| Track | Effect | dry RMS | B RMS (normal) | B RMS (loudness-matched) | A/B matched Δ vs dry | B peak matched | clipped |
|---|---|---|---|---|---|---|---|
| bass_heavy_48k.wav | Bass Enhancement | -11.73 | -7.84 | -11.55 | 0.18 dB | -0.41 | 0 |
| acoustic_44k.wav | Bass Enhancement | -25.01 | -23.94 | -25.08 | -0.07 dB | -7.78 | 0 |
| vocal_focus_48k_mono.wav | Bass Enhancement | -19.14 | -18.99 | -19.13 | 0.01 dB | -0.68 | 0 |
| electronic_48k.wav | Bass Enhancement | -16.74 | -13.84 | -16.47 | 0.27 dB | -1.76 | 0 |
| orchestral_44k.wav | Bass Enhancement | -18.40 | -14.66 | -18.25 | 0.15 dB | -3.73 | 0 |
| wide_stereo_48k.wav | Bass Enhancement | -12.95 | -12.52 | -12.94 | 0.01 dB | -2.09 | 0 |
| dynamic_48k.wav | Bass Enhancement | -20.57 | -17.97 | -20.36 | 0.22 dB | -3.03 | 0 |
| bass_heavy_48k.wav | A side (bypass + loudness match) | -11.73 | — | A matched: -11.73 | A vs B matched: -0.18 dB | -0.72 | 0 |

Controlled A/B switch during playback (real player path): A = bit-exact decoded PCM delayed by exactly 64 frames (1.33 ms), the same latency as B's safety limiter; B restored after switching back; largest sample step around both switches 0.01 FS. One stream, one engine, no restart, no duplicate playback.


## 7. SMART analysis of the real decoded signal (last-hop snapshot while playing)

| Track | RMS dBFS | peak | crest dB | dyn spread dB | centroid Hz | low / mid / high | voice score | BPM | tempo conf | BPM shown (≥0.60) | clip |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| bass_heavy_48k.wav | -17.60 | 0.24 | 5.12 | 3.50 | 62.27 | 0.99 / 0.01 / 0.00 | 0.21 | 100.02 | 0.74 | yes | false |
| acoustic_44k.wav | -25.96 | 0.15 | 9.74 | 2.59 | 765.09 | 0.01 / 0.99 / 0.00 | 0.86 | 179.90 | 0.98 | yes | false |
| vocal_focus_48k_mono.wav | -15.67 | 0.42 | 8.15 | 6.95 | 688.35 | 0.00 / 1.00 / 0.00 | 1.00 | 180.07 | 0.72 | yes | false |
| electronic_48k.wav | -21.29 | 0.21 | 7.77 | 4.17 | 183.59 | 0.83 / 0.17 / 0.00 | 0.35 | 128.02 | 0.74 | yes | false |
| orchestral_44k.wav | -32.11 | 0.06 | 8.17 | 6.26 | 163.10 | 0.75 / 0.25 / 0.00 | 0.35 | 127.63 | 0.27 | no | false |
| wide_stereo_48k.wav | -16.93 | 0.45 | 9.95 | 0.39 | 321.23 | 0.27 / 0.73 / 0.00 | 0.06 | 119.97 | 0.98 | yes | false |
| dynamic_48k.wav | -36.93 | 0.02 | 4.66 | 6.69 | 580.44 | 0.00 / 1.00 / 0.00 | 0.86 | 120.40 | 0.74 | yes | false |

SMART adaptation checks: quiet -42.21 dBFS, loud -20.07 dBFS (Δ 22.14 dB); clipping flag=true (clean-passage flag=false, peak ×3.2 = 1.00); silence 3925 ms; weak flag=true; loud-segment dynamic spread 3.11 dB; quiet-segment spread 4.88 dB.

SMART decision on real electronic track: profile=MOTION_4D, intensity=0.75, content=RHYTHMIC, reason=Pulsation rythmique estimée à ≈ 128 BPM (confiance 73 %) : mouvement 4D

## 8. DSP throughput on real music (JVM CI host, 48 kHz stereo, 1024-frame blocks)

| Configuration | µs per 1024-frame block | CPU % of one core at real time | x real-time |
|---|---|---|---|
| Bypass (A) | 45.96 | 0.22 % | 464.13× |
| EQ 10 bands | 127.01 | 0.60 % | 167.96× |
| 8D Orbit | 245.48 | 1.15 % | 86.91× |
| 16D multilayer + widener + warmth | 447.75 | 2.10 % | 47.65× |
| 360 + bass + clarity | 436.42 | 2.05 % | 48.88× |
| SMART analyzer alone (FFT 4096 / hop 2048) | 109.92 | 0.52 % | 194.09× |


