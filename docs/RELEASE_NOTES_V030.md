# Notes de version — Sonic Sphere v0.30.0-alpha01 « Spatial Restoration, True Music Intelligence & Dynamic Direction »

**Type :** pré-release de test · **Date :** 29 décembre 2026 · **Branche :** `v0.30.0-alpha01` ·
**versionCode :** 37 · **versionName :** `0.30.0-alpha01` · **Package :** `com.sonicsphere`

## Ce qui est corrigé
- **Spatialisation restaurée** : 3 unités spatiales (corps / aigu / **air contre-phase**), HRTF
  complète ; 15 gestes zéro-centrés (enveloppe `sin²(πp)`, paires symétriques LR/RL) ; largeur et side
  boost renforcés sur sources centrées et **réduits** sur sources déjà très larges.
- **Déséquilibre gauche/droite** : plus de gestes non centrés ni de résidu entre morceaux ;
  |Δ balance| ≤ 0,49 dB sur les 10 matériaux A/B (v0.29 : jusqu'à 0,93 dB), sans compensation
  arbitraire du canal opposé.
- **Basses / voix** : limiteur prédictif (cible sous plafond, `clampedSamples = 0`), `restTrim`
  ralenti (20 ms/500 ms, plancher 0,55), `restMakeup` sur mémoire longue 1,5 s (0,70–1,50), rider
  0,86–1,20 τ 0,5 s, `bassTrimDb = 0` ; gardien **technique uniquement** (plus de trim/veto sur la
  musique). 0 écrêtage, 0 veto, 0 trim sur les 12 items de stabilité.
- **Reverb Room** : demande −60 dB = off, gate par section/mode, montée 150 ms / descente 1,0 s,
  queue tenue à l'arrêt (56 ticks). v0.29 : 0 % de ticks off ; v0.30 : 0–70 % selon item (40–100 % sur
  les items calmes/électroniques/transitions). A/B ON/OFF : Δ sub ≤ 0,09 dB, Δ RMS ≤ 0,19 dB,
  Δ GR ≤ 0,20 dB → la reverb n'est pas la cause principale du pompage voix/basses ; interaction
  secondaire mesurée sur la voix (pas 5,35 vs 2,71 dB sur `structured_track`).
- **Anciens presets conservés** : 3D, 4D, 8D, 16D, 360/immersif, Reverb toujours exécutables et
  rendus ; aucun supprimé. 4D/8D restent plus spectaculaires mais déséquilibrent et baissent le niveau.

## Ce qui est ajouté
- **Intelligence musicale v0.30** (`MusicIntelligenceV030.kt`) : 14 sections (dont UNKNOWN,
  INSTRUMENTAL, VOCAL, TRANSITION), transitions (dont RHYTHM_CHANGE, STYLE_CHANGE), 11 émotions avec
  confiance, 8 instruments avec fiabilité honnête (synth/strings/guitar/piano « indéterminé »),
  mémoire 20 s, abstention UNKNOWN, anticipation de drop.
- **Spatial Score v2** (`SSSCORE 2`, checksum FNV-1a 64, import v1, `WavStreamV030`, analyse hors ligne
  des WAV accessibles, suivi avec pause/seek/dérive/fallback temps réel) relié au moteur via
  `SmartEngine`/`EngineHub` (pré-analyse en arrière-plan) et au directeur (hint non contraignant).
  YouTube/Musicolet : temps réel seulement, aucun score complet revendiqué.
- **Connaissances externes** : politique stricte hors ligne, cache local, aucune permission Internet,
  Google non branché, jamais de DSP direct.
- **Direction artistique** : DIRECTOR naturel (az max 0,08–0,21), CINÉMATIQUE ample (0,25–0,48),
  DREAMSCAPE libre (0,28–0,43) ; gestes distincts, convergence/dispersion/alternance/huit/spirale/
  profondeur ; réactions build/drop/refrain/instrumental/bridge/climax/transition.
- **Banc v0.30** : 67 WAV, 8 CSV, `scripts/analysis_v030.py`, tests dédiés.

## Modèles / bibliothèques
**Aucun modèle embarqué, aucune nouvelle bibliothèque, aucun poids.** Comparatif open source
(Essentia, YAMNet, MERT, Music2Emo, CLAP, EfficientAT, Open-Unmix, Demucs, Spleeter, Basic Pitch,
CREPE) dans `docs/OPEN_SOURCE_MUSIC_AI_V030.md` ; recherche en ligne indisponible, licences des poids
à revérifier.

## Validation
- Tests JVM : résultats complets dans `docs/TEST_REPORT_V030.md`.
- **NON testés** : écoute humaine, Pixel 6a / Android 16, UI, lint, YouTube/Musicolet, morceaux
  commerciaux « I Really Want to Stay at Your House », « Grand Blue OP1 », « Black Sorrow ».
- **Limites** : voir `docs/LIMITS_V030.md` (masters saturés GR jusqu'à 6,6 dB, voix p05 −5,8 dB,
  couplage résiduel, heuristiques non calibrées, biais INTRO < 14 s, pré-analyse WAV seulement).

## APK
Voir `docs/releases/v0.30.0-alpha01.md` pour taille, SHA-256, signature et liens vérifiés.
