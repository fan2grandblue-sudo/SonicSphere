# Mesures v0.27.0-alpha01 — banc A/B `V027AbComparisonTest`

**Date :** 29 décembre 2026 (UTC) · **Généré par :** `app/src/test/java/com/sonicsphere/core/stage/V027AbComparisonTest.kt` (JVM, 24 kHz, blocs de 256, ticks de 50 ms ; `./gradlew --no-daemon testDebugUnitTest --tests "com.sonicsphere.core.stage.V027AbComparisonTest"`).
**Contrôle automatique :** `V027BenchQcTest` (8 tests, relit ces CSV et ces WAV). **Aucune écoute humaine.**

| Fichier | Contenu |
|---|---|
| `ab_summary_v027.csv` | 154 lignes (14 matériaux × 11 configs) × 72 colonnes : niveaux, ΔRMS, Δ side, Δ low (20–180 Hz), **Δ sub 20–100 Hz**, Δ high, Δ voice, Δ body, balayages, crête, TP estimé, saut, zero-run, ticks/veto/actif/neutre, demandes du directeur, télémétrie appliquée, µs/bloc |
| `ab_modes_v027.csv` | 238 lignes = 14 matériaux × 17 paires : résidus brut et égalisé en niveau (large bande, low, mid, high), % de trames > 1 dB (dont bande voix), Δ side, largeur, corrélation, balayages, mode A/B, Δ low/body/high/RMS |
| `motion_v027.csv` | 8 679 lignes = 14 matériaux × 11 configs × ~56 échantillons temporels : équilibre L/R (large, aigu, corps, basses), side %, corrélation, équilibre télémétrique, ITD corps et aigu (µs) |
| `performance_v027.csv` | 154 lignes : µs/bloc, facteur temps réel, nombre de blocs |
| `wav/` | 22 WAV 10 s (2 matériaux `pop_voice_stereo` et `calm_piano` × 11 configs), PCM 16 bits 24 kHz, même niveau source |

## Configurations (11)

`original`, `3d`, `4d`, `8d`, `16d`, `atmos_360` (= `IMMERSIVE_360`, seul moteur « Atmos » du dépôt), `reverb_room`, `binaural` (7 anciens modes, vrais `EngineCore` + `Modes.paramsFor`), `director`, `cinematic`, `dreamscape` (`SmartEngine(enableSpatialV027 = true)` → `EngineCore` → `MusicSpatialStageV027`).

## Matériaux (14)

6 synthétiques : `pop_voice_stereo`, `electro_dance`, `piano_ballad_voice`, `rock_guitars`, `orchestra_crescendo`, `narrow_mono`.
8 extraits réels libres v0.21 (24 kHz, crédits `../v021/manifest.json`) : `calm_piano`, `melancholic_nocturne`, `epic_orchestra`, `dynamic_orchestra`, `voice_choir`, `electronic_dense`, `wide_stereo_electronic`, `wide_decay_stereo`.
**Aucun morceau commercial** : « Hikaru Nara » et « I Really Want to Stay at Your House » ne sont pas disponibles et n'ont pas été testés.

## Chiffres clés (relire les CSV pour le détail)

- Sécurité : crête sortie ≤ **−0,26 dBFS**, TP estimé ≤ **+0,11 dBTP** (SMART), aucun non-fini, zero-run max 478 ms, ΔRMS SMART −1,11…+1,12 dB.
- Basses : sub 20–100 Hz SMART **−0,83…+0,02 dB**, écart inter-modes ≤ 0,04 dB.
- Identités : résidus égalisés `director|cinematic` **−12,3 dB** [−18,4 ; −7,9], `director|dreamscape` **−10,7 dB** [−14,9 ; −5,9], `cinematic|dreamscape` **−9,5 dB** [−14,3 ; −3,6] ; trames > 1 dB : 2,9 / 4,1 / 3,9 %.
- Mouvement : ITD max corps/aigu — DIRECTOR 0/0 µs ; CINEMATIC 75/205 µs ; DREAMSCAPE 196/299 µs ; azimut appliqué max corps/aigu — 0/0 ; 0,28/0,63 ; 0,72/0,92.
- Gardien : veto moyen 0,97 / 0,91 / 0,89 % (max 5,3 / 5,3 / 5,9 %) ; actif ≥ 86,9 %.
- Performance (VM JVM partagée, 24 kHz) : DIRECTOR 123,7 µs/bloc, CINEMATIC 113,2, DREAMSCAPE 118,9 en moyenne ; ≥ 48× temps réel.

Interprétation et protocole d'écoute : [AB_COMPARISONS_V027.md](../../AB_COMPARISONS_V027.md).
