# Architecture

## 1. Vue d'ensemble

Sonic Sphere est une application Android **mono-module** (`:app`) avec une séparation nette entre :

1. **Le noyau métier en Kotlin pur** (`com.sonicsphere.core.*`) : aucune dépendance à `android.*`, testable sur la JVM.
2. **La couche Android** (`audio`, `service`, `overlay`, `widget`, `ui`) : entrées/sorties audio, service de premier plan, interface, overlay et widgets.

```
┌────────────────────────────── UI Compose (ui/) ─────────────────────────────┐
│ Accueil · Modes · MIX · SMART · Profils · Visuel · Réglages · Diagnostic     │
└───────────────┬──────────────────────────────────────────────▲──────────────┘
                │ intents (EngineHub)                          │ state: StateFlow<HubState> (20 Hz)
┌───────────────▼──────────────────────────────────────────────┴──────────────┐
│  OverlayService (overlay/)             SonicWidgetProvider (widget/)         │
└───────────────┬──────────────────────────────────────────────▲──────────────┘
┌───────────────▼──────────────────────────────────────────────┴──────────────┐
│                         EngineHub (service/)                                 │
│  thread de contrôle (50 ms) : MIX / SMART / mode statique → EngineParams     │
│  profils · préférences · route de sortie · capture · focus audio             │
└───────┬───────────────────────────────────────┬──────────────────────────────┘
        │ EngineCore.setParams(EngineParams)     │ AudioService (FGS mediaPlayback|mediaProjection)
┌───────▼──────────────────────────────┐  ┌─────▼───────────────────────────────────┐
│  EngineCore (core/engine)            │  │ PlaybackThread (service/, 48 kHz, 256)  │
│  CompiledPlan → unités DSP préallouées│◄─┤ source → SMART.analyze → render → write │
└───────┬──────────────────────────────┘  └─────────────────────────────────────────┘
        │
┌───────▼──────────────────────────────────────────────────────────────────────┐
│ core/dsp      Biquad, EqBank, Compressor, Limiter, Loudness, Adaptive,        │
│               ReverbUnit, Widener, CrossfeedUnit, BassEnhancer, HaasUnit      │
│ core/spatial  SpatialUnit (HRTF-lite), OrbitTrajectory, AmbisonicsUnit,       │
│               ImmersiveUnit                                                   │
└───────────────────────────────────────────────────────────────────────────────┘
```

## 2. Pourquoi une seule application et du Kotlin pur pour le DSP ?

Le cahier des charges proposait une dizaine de modules Gradle et évoquait C++/NDK si les mesures le justifient. Choix retenu et justification :

- **Kotlin pour le DSP** : les opérations par échantillon (produits/accumulations flottants, biquads, combos) sont compilées vers du bytecode ART efficace ; le coût de la frontière JNI et la chaîne de build NDK/CMake/Oboe (NDK ≈ 1 Go, ABI multiples, CMake) n'étaient pas justifiés dans un environnement à 2 cœurs / 4 Go de RAM, sans appareil de mesure. Aucun chiffre de latence native n'aurait pu être validé. Le chemin audio utilise `AudioTrack` en mode flux avec demande de performance basse latence (API Android officielle).
- **Aucun code tiers copié** : chaque algorithme est réécrit en Kotlin à partir de descriptions publiques (RBJ, Freeverb, etc.), ce qui élimine les risques de licence et de compatibilité NDK. Voir `docs/OPEN_SOURCE_AUDIT.md`.
- **Un seul module Gradle** : les paquets `core.*` jouent le rôle de modules logiques avec des frontières strictes (aucun import `android.*` ni `org.json` hors `core/profiles`). Cela réduit les temps de build et la complexité sans surdécoupage prématuré. Une extraction en modules `:core` séparés reste possible plus tard.
- **Persistance** : préférences via `SharedPreferences` et profils sérialisés en JSON (codec maison validé, `org.json`) plutôt que Room/DataStore. Il n'y a ni base relationnelle ni requêtes : l'ajout de Room ou DataStore n'apporterait rien pour deux clés JSON et quelques réglages.
- **Widgets** : `RemoteViews` + `AppWidgetProvider` (API stable, aucun rendu Compose à distance). Glance n'a pas été retenu pour éviter une dépendance supplémentaire et le débogage d'un rendu distant.

## 3. Frontières et responsabilités

### `core.dsp` (Kotlin pur)

| Classe | Rôle | Temps réel |
|---|---|---|
| `DspMath`, `SmoothParam`, `OnePole` | utilitaires, lissage, filtre 1er ordre | oui |
| `Biquad`, `FilterType` | biquad DF-II transposé (LP, HP, BP, notch, peak, shelves, allpass) | oui |
| `EqBank` | EQ graphique 10 bandes (31 Hz–16 kHz), ±12 dB | oui |
| `Compressor` | compresseur stéréo lié, knee doux, attaque/relâchement | oui |
| `Limiter` | limiteur à préécoute 64 échantillons, plafond garanti | oui |
| `LoudnessBalance`, `AdaptiveDynamics` | régulation lente bornée, dynamique adaptative | oui |
| `ReverbUnit` | réverbe 8 combs + 4 allpass par canal, pré-délai | oui |
| `Widener`, `CrossfeedUnit`, `BassEnhancer`, `HaasUnit` | stéréo, crossfeed, basses, envoi Haas | oui |
| `Fft` | FFT radix-2 préallouée (spectre, analyseur) | oui |

### `core.spatial` (Kotlin pur)

`SpatialUnit` (panneur binaural « HRTF-lite »), `OrbitTrajectory` (fonctions pures de trajectoire), `AmbisonicsUnit` (FOA W/X/Y), `ImmersiveUnit` (3 bandes + réflexions précoces). Détail : `docs/SPATIAL_AUDIO.md`.

### `core.engine`

- `Model.kt` : `EffectType` (22 types), `EffectCategory`, `LayerConfig`, `ParamSpec`, `EffectSpecs` (bornes, valeurs par défaut, assainissement), `EngineParams`, `AutomationMode`, `OutputRoute`.
- `EngineCore.kt` : comporte **toutes** les unités préallouées. `setParams()` compile un `CompiledPlan` immuable (thread de contrôle, allocations autorisées) ; `render()` applique le plan au début du bloc suivant et traite l'audio sans allocation.
- `Conflicts.kt` : `ConflictDetector.analyze(layers)` et `applyFix(layers, conflict)`.

### `core.modes`

`ModeId` (29 modes), `ModeSpec`, `Modes.all` (catalogue complet), `Modes.paramsFor(mode, intensité, customLayers, route)`, `Modes.adaptForRoute()` pour `HEADPHONE_ADAPT`.

### `core.mix` et `core.smart`

Automates déterministes, testables avec horloge injectée. Voir `docs/MIX_MODE.md` et `docs/SMART_MODE.md`.

### `core.profiles`

`Profile`, `ProfileCodec` (encode/décode/valide/migre), `ProfileStore` (profils intégrés + démos + utilisateur, favoris, import/export), `ProfilePersistence` (interface implémentée par Android avec `SharedPreferences`).

### `audio` (Android)

- `SignalSource` : `DemoSynthSource` (morceau procédural 120 BPM), `TestToneSource` (sinusoïde), `WavLoader`/`WavSource` (WAV PCM 8/16/24/32 bits et flottant 32 bits, mono→stéréo, rééchantillonnage linéaire vers 48 kHz). L'import Android est borné à 48 Mo et 6 M trames décodées (≈ 125 s à 48 kHz) pour éviter les pics mémoire.
- `DeviceMonitor` : `AudioManager.getDevices(GET_DEVICES_OUTPUTS)` + `AudioDeviceCallback`, classification en `SPEAKER`, `WIRED`, `BLUETOOTH`, `USB`, `UNKNOWN`, libellé à partir des informations réellement exposées par Android.
- `ExternalCapture` : `AudioRecord` + `AudioPlaybackCaptureConfiguration` (bêta), anneau de 2 s, thread de lecture, statuts `CaptureStatus`.

### `service` (Android)

- `EngineHub` : singleton initialisé par `SonicApp`. État de contrôle muté uniquement sur le thread `sonic-control` ; le tick est planifié avec `scheduleWithFixedDelay` (pas de rattrapage massif après mise en cache du processus). Publie `state: StateFlow<HubState>` (20 Hz, 5 Hz en mode économie), `profiles: StateFlow<List<Profile>>`. `HubState` porte aussi les configurations MIX/SMART courantes (`mixConfig`, `smartConfig`). Les historiques MIX et SMART sont lus par l'UI sous verrou, car le thread de contrôle les écrit. Expose `engine.telemetry`, `copySpectrum()`, `copySources()` pour le visualiseur.
- `PlaybackThread` (interne à `EngineHub`) : priorité `THREAD_PRIORITY_URGENT_AUDIO`, boucle source → `smart.analyze` (entrée pré-DSP, seulement en mode SMART) → `engine.render` → `AudioTrack.write` (blocage). Format : PCM flottant 32 bits si disponible, sinon PCM 16 bits. `AudioAttributes` : `USAGE_MEDIA`, `CONTENT_TYPE_MUSIC`, `CAPTURE_POLICY_BY_NONE` (le traitement n'est jamais recapturé par lui-même). Demande `PERFORMANCE_MODE_LOW_LATENCY` si l'option est active. En cas d'erreur d'écriture, la piste est recréée.
- `AudioService` : service de premier plan. `START` → type `mediaPlayback`. `START_CAPTURE` → passe d'abord en premier plan avec `mediaPlayback|mediaProjection`, puis appelle `EngineHub.onCaptureServiceReady()` qui crée le `MediaProjection` (ordre imposé par Android 14+). Notification avec actions Pause/Lecture, Bypass, Arrêter. Si `startForeground()` est refusé, le service revient au type `mediaPlayback` seul quand c'était possible, sinon il s'arrête (`stopSelf()`) et prévient le hub : `startForegroundService()` n'est jamais laissé sans `startForeground()` ni arrêt.

### `overlay`, `widget`, `ui`

Voir `docs/OVERLAY_AND_WIDGET.md`. Les écrans Compose lisent `EngineHub.state` via `collectAsStateWithLifecycle()` et appellent les méthodes publiques du hub.

## 4. Flux de données d'un changement de mode

1. L'UI appelle `EngineHub.selectMode(id)` → exécuté sur le thread de contrôle.
2. Au tick suivant (≤ 50 ms), le hub calcule les couches effectives (`Modes.adaptForRoute`), la signature, et si elle a changé : `EngineHub.compileParams()` → `EngineCore.setParams(EngineParams)`.
3. `EngineCore.setParams` compile un `CompiledPlan` (nouvelles listes/objets, hors thread audio).
4. Au début du bloc audio suivant, `render()` applique le plan : réglages des biquads, seuils, mixes cibles. Les changements de gain/limiteur sont lissés (gain maître 30 ms, bypass 4 ms) ; les mixes spatiaux sont appliqués par le fondu sec/mouillé du plan ; les paramètres de trajectoire sont lus à chaque sous-bloc de 64 échantillons.
5. `EngineHub.tick()` publie `HubState` ; l'UI, l'overlay et les widgets se mettent à jour.

## 5. Threads et temps réel

| Thread | Rôle | Règles |
|---|---|---|
| Thread principal Android | UI, cycle de vie, consentement `MediaProjection` | aucune opération bloquante |
| `sonic-control` (ScheduledExecutor, 50 ms) | état de contrôle, MIX/SMART, compilation des plans, publication d'état, I/O WAV ponctuelles | seule à muter l'état de contrôle |
| `sonic-playback` | lecture source, `EngineCore.render`, écriture `AudioTrack` | aucune allocation, aucun verrou, aucune I/O |
| Thread de capture (`ExternalCapture`) | lecture `AudioRecord` → anneau | écriture dans un anneau préalloué |
| `SonicSmart` analyse | `SignalAnalyzer.analyze()` est appelé depuis `sonic-playback` | buffers préalloués, publication par double tampon `@Volatile` |

### Garanties temps réel du rendu

- Tous les buffers de travail (`dryL/R`, `workL/R`, `spInL/R`, `accL/R`, `unitL/R`, `wetL/R`, `tmpL/R`, `spectRing`, FFT) sont alloués au constructeur de `EngineCore`.
- `render()` ne crée aucun objet : le plan est compilé en amont ; les paramètres sont des `Float`/`Boolean` lus dans des champs, jamais de `Map` parcourue dans le rendu.
- Aucun verrou : les paramètres du plan sont appliqués entre deux blocs, sur le même thread.
- Les entrées non finies (`NaN`, `Infini`) sont remplacées par 0 ; les sorties sont bornées.
- Le limiteur de sécurité est **toujours** actif hors bypass (plafond entre 0,5 et 0,98) ; un écrêtage de sécurité final garantit `|sortie| ≤ plafond`.
- Le bypass est un vrai court-circuit : après un fondu de 4 ms, le graphe n'est plus exécuté et la sortie est la copie exacte de l'entrée.
- `reset()` remet tous les états internes à zéro (à appeler au redémarrage du flux ou changement de périphérique).

### Limites connues

- Le changement de périphérique de sortie est détecté par `DeviceMonitor` (ajout/retrait) et par la recréation de la piste en cas d'erreur d'écriture ; il n'y a pas encore de reconfiguration planifiée par `AudioRouting` sur le thread de contrôle (à valider sur appareil).
- `SignalAnalyzer.analyze()` et `SmartEngine.reset()` peuvent s'exécuter concurrencent sur deux threads ; les structures sont des primitives `@Volatile` et des tableaux à double tampon, sans corruption possible, mais la réinitialisation pendant l'analyse n'est pas atomique (impacte au pire une fenêtre d'analyse).
- L'interface et le hub ne sont liés que par le singleton `EngineHub` ; si le processus est tué, l'état de lecture est perdu (les profils et réglages persistent ; l'état actif de l'overlay et la source WAV ne sont pas restaurés).
- Aucune mesure CPU/latence sur téléphone n'a été effectuée. Le pourcentage CPU affiché est `temps moyen de render() / durée du bloc audio`, mesuré par `System.nanoTime()`.

## 6. Sécurité et confidentialité

- Aucune permission `INTERNET` dans `AndroidManifest.xml`.
- Permissions déclarées : `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `FOREGROUND_SERVICE_MEDIA_PROJECTION`, `POST_NOTIFICATIONS`, `RECORD_AUDIO`, `SYSTEM_ALERT_WINDOW`. Toutes sont expliquées dans l'interface au moment utile.
- `allowBackup="false"` : pas de sauvegarde cloud automatique des profils.
- L'import de profil n'évalue aucun code (voir `docs/SMART_MODE.md` non applicable ; voir `core/profiles/Profiles.kt`).

## 7. Évolutivité

- **Desktop** : le noyau `core.*` est du Kotlin/JVM pur ; seuls `audio`, `service`, `overlay`, `widget`, `ui` sont Android. Un client desktop pourrait réutiliser `core.*` et brancher un autre backend audio.
- **HRTF mesuré** : `SpatialUnit` est isolé ; un remplaçant à convolution (SOFA/MIT KEMAR) peut implémenter le même contrat `process(...)`.
- **Modules Gradle séparés** : extraction possible sans changer les paquets.
