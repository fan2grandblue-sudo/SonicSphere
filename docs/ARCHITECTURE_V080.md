# Architecture V0.8 — chaîne audio, analyse, directeur SMART et performance

> Document d'architecture de la version **0.8.0-alpha01**. Il décrit le chemin réel du signal
> dans le code livré. Les points non mesurés sur appareil sont signalés.

## 1. Chaîne complète du signal

```
 Source audio
 ├─ Fichiers locaux importés (SAF, sans copie) ── Media3/ExoPlayer ── décodage → PCM
 ├─ Générateur interne de démonstration ─────────────────────────────→ PCM
 └─ Capture d'une autre application (opt-in)
      ├─ AudioPlaybackCapture (API 29+) — flux autorisé par l'application source
      └─ MediaProjection (API 34+)     — audio du système selon la politique Android
                                   │
                                   ▼
                    Transport / lecture (Media3, AudioTrack)
                                   │
                                   ▼
      PcmDspStage (PCM 16 bits ↔ flottant, alignement bypass, blocs 256 frames)
                                   │
                 ┌─────────────────┴──────────────────┐
                 ▼                                    ▼
        SignalAnalyzer (thread audio)        EngineCore (thread audio)
        • fenêtre 4096 / hop 2048 (42,7 ms)  • tonal (EQ 10 bandes, basse, aigus, voix…)
        • RMS, crêtes, clip, silence         • spatial (3D, 4D, 8D, 16D, 360, binaural, FOA)
        • 10 bandes, centroïde, flux         • espace (réverbération Freeverb, Haas)
        • rolloff 85 %, flatness             • stéréo (widening mid/side, crossfeed)
        • sub / présence / air               • dynamique (compresseur, night, loudness, adaptatif)
        • corrélation L/R, side/mid          • limiteur maître (préécoute 64 éch., plafond 0,97)
        • percussivité, onset rate           • lissage par blocs, fondu sans clic
        • plage dynamique, ZCR
                 │ (snapshot immuable AnalysisMetrics, @Volatile)
                 ▼
      SmartEngine.tick(nowMs) — thread de contrôle, jamais le thread audio
        evaluate() (base v0.7.4 conservée)
          → TemporalMemory.push() (1 entrée / hop, 720 max ≈ 30,7 s)
          → MemorySnapshot (fenêtres 30 / 186 / 480 hops ≈ 1,3 / 8 / 20,5 s)
          → StructureTracker.update() (section + confiance + historique 16 segments)
          → SmartDirector.advise() (personnalité, cible profil/intensité/espace, intervene)
          → hystérésis / durée minimale / anti-oscillation existantes
          → SmartDecision (profil, intensité, explication, champs directeur)
                 │
                 ▼
      AutomationStack.smartPlan(...) ou plan statique du mode
        couches du mode + couches rapides (basse/clarté/espace) + Voice Anchor
        + smart_dynamic_env (SPATIAL_3D) + smart_ambience (REVERB ≤ 8 %, Immersive)
                 │
                 ▼
      EngineHub (thread de contrôle) → EngineParams → EngineCore.setParams()
                 │
                 ▼
      Sortie AudioTrack (volume logiciel 0–150 %, mute) + normalisation loudness
      + Peak Guard (mode #22 indépendant) + limiteur maître de sécurité
```

### Formats, taux, buffers, latences

| Élément | Valeur constatée dans le code |
|---|---|
| Taux d'échantillonnage | 44,1 kHz et 48 kHz (tests dédiés), le moteur s'adapte au taux du flux |
| Format interne | flottant 32 bits, blocs de 256 frames (≈ 5,3 ms à 48 kHz) |
| PcmDspStage | PCM 16 bits, trames multi-canaux, alignement du bypass |
| Analyse | FFT 4096 avec fenêtre de Hann, hop 2048 (≈ 42,7 ms à 48 kHz) |
| Mémoire temporelle | 720 entrées max, 1 par hop (≈ 30,7 s), 3 fenêtres de lecture |
| Limiteur maître | préécoute 64 échantillons (≈ 1,3 ms à 48 kHz), plafond par défaut 0,97 |
| Bypass (Stereo Reference) | latence 0 échantillon, sortie bit-exacte après le fondu d'entrée de 4 ms |
| Modes non-bypass | latence mesurée sur impulsion < 5 ms (préécoute limiteur + filtres) |
| Latence totale de sortie | **non mesurée sur appareil** (AudioTrack, Bluetooth, etc.) |

## 2. Séparation des responsabilités

| Bloc | Classes | Rôle |
|---|---|---|
| 1. Acquisition et transport | `PlaybackService`, `CaptureService`, `PcmDspStage`, générateur démo | Décoder, capturer (opt-in), produire du PCM |
| 2. Extraction de caractéristiques | `SignalAnalyzer` (`SmartEngine.kt`) | Mesures légères sur le thread audio, publication d'un snapshot |
| 3. Analyse musicale | `TemporalMemory`, `StructureTracker`, `MemorySnapshot` (`MusicMemory.kt`) | Mémoire multi-fenêtres, structure estimée, trajectoire |
| 4. Décision SMART | `SmartEngine`, `SmartDirector` | Classement de base + conseil du directeur + hystérésis + explication |
| 5. Traitement DSP | `EngineCore` + unités `dsp/*`, `AutomationStack` | Graphe d'effets, plans statiques/MIX/SMART, lissage |
| 6. Spatialisation | `SpatialUnit`, `OrbitUnit`, `ImmersiveUnit`, `BinauralUnit`, `AmbisonicsUnit`, `Widener`, `CrossfeedUnit` | Positions, orbites, champ large, largeur, crossfeed |
| 7. Protection et sortie | limiteur maître, mode `LIMITER` (Peak Guard), `LoudnessNormalizer`, volume logiciel | Headroom, crêtes, dynamique, volume |
| 8. Interface et visualisation | Compose (`ui/*`), WebView (`assets/plasma/*.html`, `bridge.js`), `EngineHub` | Affichage d'état réel, commandes, visualiseurs sur données du moteur |

### Threads et temps réel

- **Thread audio** : `SignalAnalyzer.analyze()` et `EngineCore.render()` uniquement. Aucune
  allocation lourde, aucun accès disque, aucun verrou long ; les paramètres arrivent par plans
  immuables (`setParams`) comparés par signature et fondus par blocs.
- **Thread de contrôle** (`EngineHub`) : `SmartEngine.tick()` toutes les ~20–50 ms, calcul des
  plans, publication de `HubState` (`StateFlow`) ; les opérations lourdes (profils, presets,
  JSON) restent hors du thread audio.
- **Thread principal** : Compose, WebView, pont `PlasmaBridge` ; les actions HTML passent par
  `PlasmaControl.handle()` → méthodes `EngineHub` qui `post {}` sur le thread de contrôle.
- **Aucun modèle ML, aucun réseau** : l'analyse est locale et hors ligne par défaut.

## 3. Interfaces clés

```kotlin
// Analyse → SMART (snapshot immuable publié par le thread audio)
SignalAnalyzer.analyze(l, r, frames)        // met à jour AnalysisMetrics
SmartEngine.tick(nowMs): SmartDecision     // thread de contrôle

data class SmartDecision(
  profile, intensity, reason, confidence, content, freezeMotion,
  clippingWarning, weakSignal, timestampMs, metrics, voiceAnchor, voiceConfidence,
  dynamicEnvironment, previousProfile, lastChangeReason,
  environmentDepth, environmentWidth, environmentDiffusion, pendingProfile,
  stableForMs, recentSwitches,
  // V0.8
  personality, section, sectionConfidence, dominantElement,
  intervene, transitionMs, energyTrendDb, tension, novelty, environmentAmbience,
)

// SMART → moteur
AutomationStack.smartPlan(
  profileLayers, profileName, freezeMotion, bypass,
  quickBassDb, quickClarity, quickSpace, decisionIntensity, masterIntensity,
  envDepth = 0f, envWidth = 0f, envDiffusion = 0f, envAmbience = 0f,
): Plan   // + smart_dynamic_env (SPATIAL_3D) et smart_ambience (REVERB ≤ 8 %)
```

## 4. Catalogue des modes (V0.8)

- **32 modes statiques** (`ModeId`, `Modes.all`) + **2 modes Intelligence** (#23 SMART Balanced,
  #24 SMART Immersive) portés par `SmartPersonality`/`ModeMeta.intelligence`.
- `ModeMeta` associe à chaque mode : `ModeFamily` (Spatial, Immersion, Ambient / Space, Music,
  Adaptive, Custom, Protection), numéro du guide (1–22, `null` pour les 10 outils
  complémentaires : Binaural, Ambisonics, Graphic EQ, Adaptive Bass, Treble, Dialogue,
  Compressor, Crossfeed, Widening, Loudness Balance), cas d'usage, gestion de la voix,
  comportement dynamique.
- Ordre d'affichage : `ModeMeta.ordered(Modes.all)` (familles puis n° de spécification).
- Détail des 24 modes et des 10 complémentaires : [MODES_V080.md](MODES_V080.md).

## 5. Stratégie de performance (Mobile, Pixel 6a)

| Poste | Évaluation | Statut |
|---|---|---|
| Analyse `SignalAnalyzer` | 1 FFT 4096 par hop de 2048 éch. (≈ 23,4 FFT/s à 48 kHz), + accumulateurs O(N) | Mesuré en JVM uniquement (débit de traitement) |
| `SmartEngine.tick` | O(1) par tick + `MemorySnapshot` O(720) max (moyennes sur 30/186/480 entrées) | Mesuré en JVM (tests de 30 s de signal) |
| `StructureTracker` | O(1), historique borné à 16 segments | JVM |
| Directeur | Arithmétique flottante simple, sans allocation lourde | JVM |
| Graphe DSP | 22 types d'effets, coût relatif documenté (1–4) ; 16D = plus lourd (4 orbites + réverbération) | Mesures CPU/RAM/thermie sur appareil **non réalisées** |
| Mémoire | Mémoire temporelle : 7 tableaux de 720 flottants ≈ 20 Ko | Par construction |
| Modèles ML | **Aucun** dans cette alpha | — |
| Latence / batterie / température | Non mesurées | **NON VÉRIFIÉ** |

## 6. Décisions d'architecture

1. **`evaluate()` conservé intact** : le directeur agit comme une couche de conseil autour de la
   classification de base ; les décisions historiques restent compatibles.
2. **Pas d'Oboe, pas de NDK, pas de Steam Audio** dans cette alpha : aucun prototype n'a pu
   démontrer un gain mesurable dans cet environnement sans appareil.
3. **Ambiance Immersive par couche DSP réelle** (`REVERB`) et non par un paramètre décoratif :
   elle traverse `EngineCore`, avec mix borné à 8 % et présent dans les signatures de plan.
4. **Overlay découplé du moteur audio** : `OverlayService` est un service de premier plan
   indépendant ; le hub ne fait que refléter son état confirmé.
5. **Aucune fusion dans `main`** : `main` conserve le code 0.6.0 et la documentation à jour.
