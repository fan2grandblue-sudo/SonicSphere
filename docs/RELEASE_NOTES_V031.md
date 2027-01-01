# Notes de version — Sonic Sphere v0.31.0-alpha01 « Immersion Intensive, Voice-First Protection & Saturation Guard »

**Type :** pré-release de test · **Date :** 30 décembre 2026 · **versionName :** `0.31.0-alpha01` · **versionCode :** `38` · **Branche :** `v0.31.0-alpha01` · **Tag :** `v0.31.0-alpha01`.

## En bref

V0.31 pousse l'immersion spatiale (unité binaurale élargie, 20 gestes, orbites complètes, ellipses, spirales, avant/arrière, gestes plus rapides et plus amples) tout en ajoutant une **protection hiérarchique Voice-First** (voix > basses > reste > wet) et un **garde-fou de saturation** à l'étage, qui réduit d'abord la couche spatiale wet avant le limiteur. Les trois modes SMART ont des vocabulaires, des vitesses et des amplitudes distincts. **Aucune écoute humaine, aucun Pixel 6a et aucun morceau commercial n'ont été testés** : les résultats ci-dessous sont des mesures JVM/WAV.

## Ce qui change réellement

- **Nouvelle unité binaurale `BinauralExpansionUnitV031`** (fichier `SpatialEngineV031.kt`) : `PAN_BED` 0,25 → 0,06, `PAN_LIMIT` 0,90 → 0,985, ITD max 0,45 → 0,65 ms, ombre de tête 6 → 3,5 kHz, absorption d'air 7,5 → 4,2 kHz, distance max −5,3 dB, élévation 0,55, lissage 22 ms. Rapport oreille opposée/proche sur sinus 440 Hz : ×22 vs V030.
- **Étage `MusicSpatialStageV031`** : séparation dry/wet, lissage 90 ms, `restTrim` plafond 0,86, `restMakeup` max 1,10, rider max 1,05 ; garde-fou wet (plancher 0,5 = −6,02 dB, remontée 120 ms, rampe intra-bloc) ; tasseur de transitoires de basses (plafond 0,88 FS, plancher 0,80 = −1,94 dB, relâche 120 ms) ; télémétrie enrichie (crête pré-limiteur, pic estimé, gains wet/basses, blocs actifs).
- **Garde-fou `SaturationGuardV031`** + `VoiceFirstProtectionV031` : rapports de contrôle (`OK`/`VIGILANCE`/`ALERTE`, responsable, gains, voix/basses affectées), sans agir sur l'audio (l'action est dans l'étage).
- **Directeur `SmartSpatialDirectorV031`** : **20 gestes** (+ ORBIT_FULL, ELLIPSE, SPIRAL_UP, SPIRAL_DOWN, FRONT_BACK), slew azimut 0,24/0,26 par tick, durées réduites, cooldowns 1,4/1,8 s, vocabulaires par mode, `gScale` DIRECTOR 0,76 / CINEMATIC 1,14 / DREAMSCAPE 0,96 (tempérés si voix), protection voix sur les gestes.
- **Modes** : DIRECTOR maîtrisé (+14 % azimut, aucun geste spectaculaire) ; CINEMATIC ample et rapide (azimut ×2,26 vs DIRECTOR, orbite 0,786, 1,30 s/geste) ; DREAMSCAPE organique (air 0,280 vs 0,199 CINE, orbites complètes/ellipses/spirales/huit, 1,40 s/geste).
- **Intelligence musicale** : `MusicAnalysisEngineV030` conservé (99 % de ticks exploitables) ; mappings de sections par mode mis à jour ; SSSCORE2 branché et son influence prouvée par test ; **analyseur SSSCORE2 non étendu** aux zones voix/basses/intensité planifiée (limite documentée).
- **Câblage** : `EngineHub` → `SmartEngine(enableSpatialV031=true)` → `EngineCore.setMusicSpatialV031` ; limiteur prédictif activé si V030 ou V031 ; anciens fichiers V030 et antérieurs intacts ; anciens presets 3D/4D/8D/16D/360 conservés.

## Résultats mesurés (JVM 48 kHz, 9 matériaux × 3 modes, 8 s)

| Indicateur (moyenne 9 items) | v0.30 DIR / CINE / DREAM | v0.31 DIR / CINE / DREAM |
|---|---|---|
| Azimut moyen |az| | 0,063 / 0,157 / 0,144 | 0,072 / 0,163 / 0,149 |
| Azimut max moyen | 0,156 / 0,403 / 0,363 | 0,185 / 0,505 / 0,477 |
| Orbite moyenne | 0,552 / 0,653 / 0,726 | 0,594 / 0,786 / 0,760 |
| Air moyen | 0,056 / 0,136 / 0,213 | 0,088 / 0,199 / 0,280 |
| GR limiteur moyenne (dB) | 1,27 / 1,36 / 1,38 | 0,88 / 0,97 / 0,99 |
| GR limiteur max (pire item, dB) | 5,37 / 5,82 / 6,09 | 3,48 / 3,99 / 3,91 |
| Voix p05 moyenne (dB) | −0,64 / −0,85 / −0,87 | −0,97 / −1,54 / −1,83 |
| Pas vocal max moyen (dB) | 1,67 / 2,47 / 2,78 | 1,83 / 3,44 / 3,55 |
| Écrêtage dur | 0 | 0 |
| Crête max | 0,970 | 0,970 |

- **Qualité signal** : 0 écrêtage, crête 0,970 ; GR limiteur en baisse sur tous les items chauds (`brickwall_pop` 3,89/3,87/4,00 → 2,81/2,96/2,76 dB ; `electronic_dense` 5,37/5,82/6,09 → 3,48/3,99/3,91 dB ; `hot_bass_voice` 2,06/2,42/2,28 → 1,66/1,75/2,21 dB).
- **Voix** : reste dans les seuils V030 mais **CINEMATIC/DREAMSCAPE sont moins stables que V030** (p05 −1,54/−1,83 vs −0,85/−0,87 dB ; pas max 3,44/3,55 vs 2,47/2,78 dB). Point faible assumé, à écouter.
- **Basses** : Δ sub ≈ −0,2 dB, aucun boost/cut statique ; tasseur actif 0 % (plupart), 3,2 % `hot_bass_voice`, 29,6 % `powerful_bass`, 82,4 % `brickwall_pop` (min −1,92 dB).
- **Garde-fou wet** : actif 18–21 % des blocs en moyenne ; pire −6,02 dB (plancher 0,5) sur `brickwall_pop` (76,8 % des blocs) et `electronic_dense` (68–75 %) ; 0 % sur `calm_piano`, `dynamic_pop`, `instrumental_groove`, `melancholic_nocturne`, `powerful_bass`, `structured_track`.
- **Performance JVM** : 27,1 / 27,8 / 33,0× temps réel (v0.30 : 19,2 / 28,2 / 27,5×) ; delta de tas JVM +19,4 Mo pour 54 rendus (pas une RSS mobile).
- **WAV/CSV** : 15 WAV, 5 CSV dans [docs/measurements/v031/](measurements/v031/README.md), script `scripts/analysis_v031.py`.

## Non testé / limites

- **Aucune écoute humaine**, **aucun Pixel 6a / Android 16**, aucun émulateur, UI non vue, lint non relancé, latence/CPU/mémoire/batterie sur appareil non mesurés.
- **« I Really Want to Stay at Your House », « Hikaru Nara » (Your Lie in April OP1), « Grand Blue » de Shōnan no Kaze, « Black Sorrow — Alien Stage » non testés** (non disponibles) ; substituts synthétiques et extraits libres.
- **SSSCORE2 plus riche non implémenté** (pas de zones voix/basses/intensité planifiée dans l'analyseur) ; YouTube/Musicolet non testés.
- **Recherche open source non revérifiée en ligne** (outil web indisponible le 30 décembre 2026) ; aucune bibliothèque ajoutée.
- Le trim de noyau sec est désactivé ; la crête pré-limiteur peut atteindre 1,408 FS sur `hot_bass_voice` CINÉMATIQUE et le limiteur la ramène à 0,970.
- La dynamique n'a pas été remesurée comme métrique dédiée en V031.

Détails : [AUDIT_V031.md](AUDIT_V031.md), [VOICE_FIRST_PROTECTION_V031.md](VOICE_FIRST_PROTECTION_V031.md), [SATURATION_GUARD_V031.md](SATURATION_GUARD_V031.md), [SPATIAL_IMMERSION_V031.md](SPATIAL_IMMERSION_V031.md), [MUSIC_INTELLIGENCE_V031.md](MUSIC_INTELLIGENCE_V031.md), [AB_COMPARISONS_V031.md](AB_COMPARISONS_V031.md), [LIMITS_V031.md](LIMITS_V031.md), [OPEN_SOURCE_AUDIO_V031.md](OPEN_SOURCE_AUDIO_V031.md), [TEST_REPORT_V031.md](TEST_REPORT_V031.md).
