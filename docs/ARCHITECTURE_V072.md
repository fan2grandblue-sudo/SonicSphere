# Sonic Sphere v0.7.2-alpha01 — Architecture

Date : 26/12/2026 · base `v0.7.1-alpha01` (arbre `31495d67…`, commit distant `9db38edb…`) ·
branche `v0.7.2-alpha01` · `versionName 0.7.2-alpha01` · `versionCode 11`.

## 1. Vue d'ensemble

```
 UI Compose (Home, Settings, Visualiseur, Outils)   Pages HTML Plasma (WebView + bridge.js)
                    │                                        │ window.SonicBridge.post/nav/back
                    ▼                                        ▼
             EngineHub (thread de contrôle, tick 50 ms) : état, profils, volume, loudness, seed piste
                    │  setParams / setLoudness / setVolume / setTrackSeed (hand-offs volatils)
                    ▼
 Media3 → PcmDspStage → EngineCore.render()
            resample 48k   → effets → master gain → [normalisation → volume] → bypass → limiteur
            SMART (pré-DSP)   analyse loudness sur PCM dry (avant effets, avant gain)
                    │
                    ├── AudioTrack 48 kHz stéréo
                    └── buffers lock-free : spectre 48 bandes, waveform 256 pts, sources spatiales
```

Aucune dépendance, permission, Activity ou page HTML ajoutée. Media3, PcmDspStage, les
algorithmes MIX/SMART/spatiaux et les coefficients DSP existants ne sont pas modifiés.

## 2. Nouveaux modules (JVM pur, testables sans Android)

| Fichier | Rôle |
|---|---|
| `core/dsp/Loudness.kt` | `LoudnessMode` (OFF/TRACK/SMART), `LoudnessSettings` (bornes + `sanitized()`), `OutputSettings`, `OutputSettingsCodec` (payload `sonicsphere.output-state` v1), `LoudnessNormalizer` (EBU R128 / BS.1770, gating, short-term, true peak 4×, protection crêtes, seed). |
| `core/music/ReplayGain.kt` | Lecture des tags ReplayGain (référence −18 LUFS) et R128_TRACK_GAIN (Q7.8, référence −23 LUFS) dans ID3v2 TXXX, commentaires Vorbis/FLAC. |
| `core/navigation/NavigationHistory.kt` | Pile de navigation pure : pas de doublon, retour réel, borne de profondeur, sauvegarde/restauration. |
| `core/music/MusicModel.kt` / `MusicLibrary.kt` | `Track` porte `replayGainGainDb`, `replayGainPeak`, `replayGainReferenceLufs`, `taggedLufs` ; persistance JSON rétro-compatible. |
| `MusicMetadataReader.kt` | Lit au plus 512 Kio du document SAF pour extraire les tags au moment de l'import. |

## 3. Graphe DSP (EngineCore)

Deux chemins cohérents :

1. **Chemin neutre** (normalisation OFF, volume 100 % non mute, A/B loudness match off) :
   graphe historique `effets → master gain → limiteur → crossfade bypass`. Si `bypass` est actif
   après le crossfade, le signal dry est copié bit-exactement et `bypassThroughLimiter = false`.
   C'est ce chemin qui garantit la non-régression bit-exacte v0.5.1/v0.7.1.
2. **Chemin avec étage de sortie** (normalisation active ou volume ≠ 100 %/mute ou loudness
   match) : `effets → master gain → A/B match → mélange dry/wet → normalisation (lissée) →
   volume logiciel (lissé 30 ms) → limiteur final`. La normalisation et le volume s'appliquent
   aussi au signal bypassé : ils restent indépendants des effets, de la spatialisation, de MIX,
   de SMART et de l'égaliseur. `bypassThroughLimiter = true` quand la cible bypass est atteinte.

Un verrou interne (`bypassOutputLatched`) empêche de revenir au chemin rapide sans limiteur
pendant que le bypass reste actif après un passage par l'étage de sortie (évite un saut de
latence de 64 échantillons). `PcmDspStage` n'ajoute son retard d'alignement A/B de 64 frames
que lorsque le moteur n'applique pas déjà son limiteur au bypass.

### Analyse de loudness

`LoudnessNormalizer.process()` tourne sur le PCM **dry** (avant effets et gains), sans
allocation ni verrou, uniquement quand le mode n'est pas OFF. Le gain cible est calculé à
partir des blocs 400 ms gated (intégré, ≥ 2 s) ou du short-term 3 s (SMART, ≥ 1 s), avec seed
ReplayGain/R128 ou cache local avant mesure complète.

### Volume et normalisation : ordre

`source → effets/MIX/SMART/EQ → master gain → normalisation → volume logiciel → limiteur →
AudioTrack`. Le volume Android système reste en aval d'AudioTrack et n'est jamais modifié.

## 4. État et persistance (EngineHub)

- `HubState` expose volume, mute, gains réels, mode/cible/intensité/transition/protection,
  niveau mesuré, source (`metadata`, `cache`, `measured`), réduction du limiteur, clipping et
  `bypassThroughLimiter`.
- `loadSettings()`/`saveSettings()` persistent `OutputSettings` dans `sonic_sphere_prefs`
  (`output_state_v1`, `sonicsphere.output-state` v1). Restauration sans lecture automatique.
- Cache de mesure par piste dans `SharedPreferences("sonic_sphere_loudness")` :
  `lufs_<trackId>` / `peak_<trackId>`, écrit au plus toutes les 10 s après ≥ 5 blocs (2 s).
- Seed piste dans `tick()` : tags du morceau → cache → aucune donnée (mesure progressive).
- Les méthodes publiques (`setVolumePercent`, `stepVolume`, `setVolumeMuted`,
  `setLoudnessMode`, `setLoudnessSettings`, `setVisualizerActive`, …) passent par le thread de
  contrôle ; aucun redémarrage de lecture.

## 5. Visualisations

- `EngineCore.visualizerActive` (volatile) : quand l'écran qui dessine n'est pas visible,
  la FFT, le spectre et la waveform ne sont pas calculés sur le thread audio.
- `PlasmaScreen` active le flag seulement pour `home`, `modes`, `visualizer`, `widget` visibles ;
  `LegacyAppRoot` sur les écrans Visualiseur et Accueil (SonicCoreView) ; `false` à la sortie.
- Les changements de mode et de seed de normalisation ne forcent jamais le gain : tout passe
  par le lissage par échantillon ; l'étage de sortie reste actif tant que le gain revient à
  l'unité (pas de saut en bypass).
- Les canvas HTML ne contiennent plus de boucles `requestAnimationFrame` synthétiques : seul
  `bridge.js` dessine, à partir des trames réelles `applyAudio` (spectre + waveform), sans
  jamais tracer une waveform périmée en pause.
- `VisualFrame` réutilise ses tampons (zéros, temps d'animation, nœuds神经网络 préalloués) ;
  les buffers audio sont vidés en pause pour ne jamais afficher de données périmées.

## 6. Navigation

- HTML : chaque page possède un lien réel `<a href="settings.html" aria-label="Settings">`
  (y compris le widget) ; `bridge.js` gère aussi le clic avant le garde `if (!S) return`, le
  bouton retour de Settings via `data-sonic-back` → `SonicBridge.back()`, et toutes les
  navigations via `SonicBridge.nav()`.
- `SonicAppRoot` (HTML) et `LegacyAppRoot` (Compose) utilisent `NavigationHistory` : une seule
  occurrence par écran, retour vers l'écran précédent, bouton Retour Android, restauration
  après recréation (`rememberSaveable`), bouton Paramètres dans la barre supérieure Compose.

## 7. Fichiers touchés

Nouveaux : `Loudness.kt`, `ReplayGain.kt`, `NavigationHistory.kt`, 6 fichiers de tests.
Modifiés : `EngineCore.kt`, `EngineHub.kt`, `PcmDspStage.kt`, `MusicModel.kt`, `MusicLibrary.kt`,
`MusicMetadataReader.kt`, `HomeScreen.kt`, `SettingsScreen.kt`, `VisualizerScreen.kt`,
`SonicCore.kt`, `SonicAppRoot.kt`, `PlasmaScreen.kt`, `bridge.js`, `home.html`, `modes.html`,
`presets.html`, `studio.html`, `visualizer.html`, `settings.html`, `widget.html`,
`app/build.gradle.kts`, README/CHANGELOG/docs.
