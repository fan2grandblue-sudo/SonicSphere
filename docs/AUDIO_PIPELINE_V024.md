# Pipeline audio et protection de la musique — v0.24

**Objet :** décrire le trajet de l'échantillon audio en v0.24, du bus de scène au limiteur, et les règles qui protègent la musique.
**Fichiers :** `core/engine/EngineCore.kt` (`mixStageV024`, `recordStageAfterLimiter`, anneau de cues, `triggerStageCue`), `core/stage/SpatialStageV024.kt`, `core/spatial/SpatialPannerV024.kt`, `core/stage/StageBus.kt`, `core/stage/SpatialStageV023.kt` (étage v0.23 conservé), `core/smart/SmartEngine.kt`, `service/EngineHub.kt`.
**Version :** `0.24.0-alpha01` (versionCode 31) · **Date :** 28 décembre 2026.
**Limites :** mesures hors ligne JVM, aucun test Pixel 6a / Android 16, aucune écoute humaine.

---

## 1. Chaîne complète

```
Décodage / lecture musique (hôte)
        │  blocs PCM stéréo (256–1024 échantillons)
        ▼
SmartEngine.analyze (contrôle, hors fil audio) ──► MusicEventDetectorV023 + MusicProfileAnalyzerV024
        │                                                   │
        │                                                   ▼
        │                                     CinematicDirectorV024 → StagePlan (cues + spatialGain)
        ▼                                                   │
EngineHub : file de cues (≤ 32, triée par échéance) ◄──────┘
        │  engine.triggerStageCue(sound, movement, gain, phase, seed, spatialGain)
        ▼
EngineCore (fil audio)
  ├─ anneau SPSC (32 entrées sans verrou) → SpatialStageV024.trigger(...)
  ├─ SpatialStageV024.render(stageL, stageR, n)
  │     synthèse VoiceSynth v0.24 → MovementTrajectoriesV024.pose → SpatialPannerV024 (par voix)
  │     → somme des voix → envoi de réverbération → ReverbUnit partagé → plafond doux du bus
  ├─ mixStageV024(musicL, musicR, n)  : musique + bus de scène, avant le limiteur
  ├─ recordStageAfterLimiter(...)      : télémétrie réelle (stageOutPeak = crête appliquée)
  └─ limiteur de sécurité (inchangé, ceiling 0,97) → sortie
```

- **Chemin DIRECTOR** : `EngineHub` appelle `engine.setAtmosphere(...)` (mixer v0.22 inchangé) ; le bus de scène reste désactivé ; `SmartEngine.stagePlan` est un plan inactif avec raison explicite.
- **Bypass** : `silenceStageForBypass()` vide l'anneau de cues, remet les états (duck, AGC, enveloppe) à leurs valeurs neutres et désactive l'étage : aucun cue résiduel.
- **Étages** : `EngineCore` contient `stageOld` (`SpatialStageV023`) et `stageNew` (`SpatialStageV024`), tous deux derrière l'interface `StageBus`. Le mode courant est v0.24 ; `setLegacyStageV023(true)` (ou `SmartEngine(sr, legacyStageV023 = true)`) rejoue le chemin v0.23 (tests v0.23 verts ; la synthèse des sons étant retravaillée, rejouer le banc A/B v0.23 diffère légèrement — les mesures v0.23 publiées sont conservées telles quelles).

## 2. Bus de scène (`SpatialStageV024`)

| Élément | Valeur |
|---|---|
| Polyphonie | 8 voix préallouées ; au-delà, la plus ancienne est volée (`cuesDropped++`). |
| Sous-bloc | 64 échantillons. |
| Gain de cue | 0,20–1,25. |
| Gain spatial par voix | `spatialGain ∈ [0, 1]` (paramètre du cue) × force du style (CINÉMATIQUE 0,92 ; DREAMSCAPE 1,0 ; défaut 0,85), borné 0..1. |
| Plafonds du bus | CINÉMATIQUE 0,42 ; DREAMSCAPE 0,40 ; défaut 0,36. Genou à 80 % du plafond, `tanh` sur les 20 % restants (jamais d'écrêtage dur). |
| Réverbération | `ReverbUnit` partagé, alimenté uniquement par les envois du bus de scène (jamais par la musique), width 0,96, pre-delay 24 ms (CINÉMATIQUE) / 38 ms (DREAMSCAPE). Retour **0,66** (abaissé de 0,80 : le direct panoramique reste dominant sur les textures d'eau). Envoi par voix : `reverbSend × (0,55 + 0,55 × spread) × gain × (1 − 0,85 × dist × spatialAmount)` — plus un son est lointain, moins il envoie de réverbération, pour que le direct spatialisé domine le retour. |
| Porte de fin | quand l'envoi et le retour passent sous le seuil (−90 dBFS) et qu'aucune voix n'est active, la réverbération est vidée : retour au silence numérique exact. |
| Télémétrie (par bloc) | crête, RMS, énergie spatiale (% = énergie side / énergie totale), équilibre L/R, ILD max, balayage de panorama, excursion, gain spatial demandé / appliqué (moyenne sur les voix contributrices ; `x` effectif = `x × spatialGain`). |

### 2.1 Panneur v0.24 (`SpatialPannerV024`)

Voir [AUDIT_SPATIAL_V024.md](AUDIT_SPATIAL_V024.md#32-ce-que-fait-concrètement-le-nouveau-traitement-spatial) pour les formules. Points utiles au mixage :
- `spatial = 0` → **copie mono exacte** (L = R = entrée, gain unitaire), sans filtre ni retard.
- Lissage 10 ms de toutes les cibles (pan, élévation, distance, arrière, spatial) : un changement brusque de trajectoire ne produit pas de clic.
- Sortie bornée à ±1 ; échantillons non finis remplacés par 0.
- Aucune allocation mémoire dans `process`.

## 3. Mixage `mixStageV024` — priorité à la musique

Appelé avant le limiteur de sécurité, sur le bus stéréo de la musique. Aucune modification directe de la musique pour « simuler » un espace : le bus de scène est ajouté, la musique n'est jamais filtrée, panoramisée ni traitée pour donner une impression spatiale.

1. **AGC du bus de scène** : le RMS du bus est comparé au RMS de la musique ; plafond relatif **0,55** (CINÉMATIQUE, ≈ −5,2 dB), **0,60** (DREAMSCAPE, ≈ −4,4 dB), **0,45** (défaut). Si le bus dépasse, `levelTarget = maxBed / bedRms` borné à **0,10 minimum** (jamais zéro) ; lissage 60 ms à la baisse, 300 ms à la hausse.
2. **Enveloppe de crête musique** : `stageMusicPeakEnv` suit la crête de la musique (attaque 4 ms, release 250 ms) pour éviter les pompages.
3. **Duck lié** : `need = (0,985 − crête_bus×level) / enveloppe_crête_musique`, borné à `[minDuck, 1]` avec **duck max 2,5 dB** (DREAMSCAPE), **2,0 dB** (CINÉMATIQUE), **1,5 dB** (défaut) ; attaque 10 ms, release 280 ms. Le duck n'est appliqué qu'au chemin musique, et seulement quand un cue est réellement présent.
4. **Garde-fou de crête résiduel** : `peakGain = (0,985 − crête_musique×duck) / (crête_bus×level)`, borné à **[0,10, 1]**, appliqué **uniquement au bus de scène**. Contrairement à la v0.23, ce garde-fou **n'annule jamais le bus**.
5. **Somme** : `sortie = musique × duck + bus × level × peakGain` (ou `0 + bus…` en mode solo de mesure). Échantillons non finis remplacés par 0.
6. **Télémétrie** : crête du bus appliquée (`stageAppliedPeak`), RMS, duck réel en dB, voix actives ; `stageOutPeak` = crête réellement envoyée au mixage.
7. **Limiteur de sécurité** : inchangé (plafond 0,97, gain reduction mesuré). Le bus de scène ne doit pas servir à « faire travailler » le limiteur : les mesures A/B vérifient que le gain reduction du limiteur avec scène ne dépasse pas celui de la source seule (+ 0,05 dB de tolérance).

### 3.1 Différences avec la v0.23

| | v0.23 (`mixStageBeforeLimiter`) | v0.24 (`mixStageV024`) |
|---|---|---|
| Marge de sécurité | `peakGain = 0` dès que `musicPeak ≥ 0,97` ou `musicAfter ≥ 0,9555` → **bus muet** | `peakGain` borné à 0,10 minimum, appliqué au bus seul → **jamais muet** |
| Plafond RMS relatif | 0,42 × musique (tous styles), repli à 0 quand la musique est chaude | 0,55 / 0,60 / 0,45 avec AGC lissé, plancher 0,10 |
| Duck | non lié à une enveloppe | lié à l'enveloppe de crête, borné 1,5–2,5 dB |
| Télémétrie de sortie | `stageOutPeak = stageBedPeak` (faux si muet) | `stageOutPeak = stageAppliedPeak` |

## 4. Fils, temps réel et allocations

- **Fil audio (`EngineCore.render`)** : aucune allocation dans `render`, `SpatialStageV024.render`, `SpatialPannerV024.process` (tampons préalloués, anneau SPSC sans verrou). Vérifié par `V024StageTest.v024AudioThreadRenderPathAllocatesAlmostNothing` (mesure `ThreadMXBean.getThreadAllocatedBytes` sur 300 blocs, seuil < 512 octets/bloc) et par `V024BenchQcTest` (~même mesure à 48 kHz).
- **Fil de contrôle (`SmartEngine.analyze` + `tick`)** : analyse des features et décision du directeur hors du fil audio (comme en v0.23). Les objets alloués par le directeur (plans, listes de candidats, chaînes de raison) restent sur ce fil.
- **Transport** : anneau SPSC de 32 entrées ; l'écriture d'un cue échoue proprement si l'anneau est plein (`cuesDropped`).
- **Changements de style / arrêt** : `EngineHub` appelle `setStage(false)` ou `setStage(true, autreStyle)` ; l'étage se vide et se réinitialise sans clic (fades de fin de cue, porte de réverbération).

## 5. Performances mesurées hors ligne et limites

Les chiffres mesurés sont dans [PERFORMANCE_V024.md](PERFORMANCE_V024.md) et `docs/measurements/v024/performance_v024.csv` (JVM hors ligne, 48 kHz, blocs de 256). Ils **ne remplacent pas** une mesure sur Pixel 6a Android 16 : voir [TEST_PROTOCOL_V024.md](TEST_PROTOCOL_V024.md), partie C, et `scripts/measure_android_v024.sh`.
