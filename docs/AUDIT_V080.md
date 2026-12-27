# Audit v0.8.0-alpha01 — état initial, écarts et décisions

> Date : 27 décembre 2026. Référence : guide « SONIC SPHERE — REFONTE AUDIO, SMART MUSIC DIRECTOR &
> EXPÉRIENCE UTILISATEUR ». Cet audit décrit l'état **réellement constaté** du dépôt avant la
> mission V0.8, les écarts par rapport au guide, et les décisions prises. Les statuts de validation
> honnêtes sont dans [TEST_REPORT_V080.md](TEST_REPORT_V080.md).

## 1. État initial du dépôt (vérifié)

| Élément | Constat |
|---|---|
| Dépôt | `fan2grandblue-sudo/SonicSphere` (GitHub) |
| Branche par défaut `main` | `94de611` — code applicatif resté en **0.6.0** + documentation README/CHANGELOG/docs synchronisée en v0.7.4 sans fusion du code v0.7.x |
| Dernière release publiée | **v0.7.4-alpha01** (pré-release), tag `942c101`, APK `SonicSphere.apk` 27 524 705 octets, SHA-256 `137002df…`, versionCode 14 |
| Point de départ de la branche V0.8 | `f43146d` (`ci: add permanent README / release synchronization check`), HEAD local de `v0.7.4-alpha01` |
| Branche de travail | `v0.8.0-alpha01` créée depuis `f43146d` ; `main` non modifiée en code |
| Version de référence du code | `0.7.4-alpha01`, versionCode 14 (`app/build.gradle.kts`) |
| Tests JVM au départ | 366 tests, 0 échec, 46 suites après ajout V0.8 (36 suites / 366 tests avant V0.8) |
| Lint au départ | 0 erreur, 15 avertissements |
| Appareil / sortie audio | **aucun** dans l'environnement de travail (pas d'émulateur, pas de Pixel 6a, pas de sortie audio) |

> Rappel du guide : `main` et `v0.7.4-alpha01` ne sont pas identiques. C'est confirmé : `main`
> porte le code 0.6.0 (versionCode 8) et la documentation v0.7.4, tandis que la release
> v0.7.4-alpha01 porte le code 0.7.4 (versionCode 14).

## 2. Architecture existante avant V0.8

- **Application Android** Kotlin + Jetpack Compose (minSdk 29, targetSdk 35, paquet
  `com.sonicsphere`), une Activity principale + écrans Compose, et une **interface HTML/JS dans
  une WebView** (`app/src/main/assets/plasma/` : `home.html`, `modes.html`, `studio.html`,
  `presets.html`, `visualizer.html`, `widget.html`, `settings.html`, `bridge.js`).
- **Moteur audio** : `EngineCore` (graphe DSP flottant, blocs 256 frames, 44,1/48 kHz, 22 types
  d'effets : spatial 3D/4D/8D/16D, immersif 360, binaural, ambisonics, réverbération Freeverb,
  Haas, crossfeed, widening, EQ 10 bandes, basse, aigus, voix, dialogue, compresseur, night,
  limiteur, loudness, adaptatif…), enveloppé par `PcmDspStage` (traitement PCM 16 bits du flux
  Media3/ExoPlayer et du générateur interne) et piloté par `EngineHub` (thread de contrôle,
  `StateFlow<HubState>`, persistance SharedPreferences/profils).
- **Modes** : 30 modes statiques (`Modes.kt`, `ModeId`) répartis en catégories d'affichage
  (CORE, SPATIAL, SPACE, TONE, DYNAMICS, ADAPTIVE), chacun décrit par `ModeSpec` (nom, tagline,
  description, fonctionnement, limites, couches `LayerConfig`).
- **SMART** : `SmartEngine` + `SignalAnalyzer` (RMS, bandes, centroïde, flux, transitoires, tempo,
  voix heuristique, silence, clipping, confiance), machine à hystérésis (maintien 1,5 s, durée
  minimale 6 s, anti-oscillation), Voice Anchor, Dynamic Environment (couche `smart_dynamic_env`),
  profils legacy `SPATIAL_3D, MOTION_4D, ORBIT_8D, IMMERSIVE_360, VOCAL, DIALOGUE, CONCERT, CINEMA,
  NIGHT, BASS, LOUDNESS`.
- **Automatisation** : `AutomationStack` (MIX par scènes et SMART par `smartPlan`), `Profiles.kt`
  (profils, presets `mode_*`, `ap_*`, démos, casques), `ProfileStore`.
- **Capture** : `AudioPlaybackCapture` (API 29+) et `MediaProjection` (API 34+), statuts et
  messages explicatifs ; overlay facultatif `OverlayService` (foreground service `specialUse`).
- **Tests** : 36 suites JVM (Robolectric pour certaines parties Android), dont `SmartEngineTest`,
  `V0731StabilizationTest`, `V074RegressionTest`, `ModeDistinctnessTest`, `EngineCoreTest`,
  `RealMusicDspTest` (7 pistes musicales synthétiques), `ProfilesTest`,
  `AutomationPersistenceTest`.

## 3. Écarts constatés par rapport au guide V0.8

| # | Exigence du guide | Constat dans v0.7.4 | Décision V0.8 |
|---|---|---|---|
| 1 | 24 modes nommés, aucun ne doit disparaître | 30 modes statiques existants ; noms différents pour certains (`Stereo Reference`, `360° Immersive (Atmos-inspired)`, `Peak Guard` déjà renommés en v0.7.4) ; **Music** et **Instrumental** absents ; modes non regroupés par familles du guide | Ajout de **Music (#15)** et **Instrumental (#17)** → **32 modes statiques** ; métadonnées `ModeMeta` (famille, n° guide 1–22, cas d'usage, voix, dynamique) ; familles du guide dans l'UI ; #23/#24 portés par les personnalités SMART |
| 2 | Fiches techniques complètes par mode | `ModeSpec` : objectif, fonctionnement, limites ; pas de cas d'usage / voix / dynamique structurés | Champs `useCases`, `voiceHandling`, `dynamicBehavior` ajoutés à chaque mode ; fiches affichées dans Modes et documentées dans `MODES_V080.md` |
| 3 | SMART = directeur musical multi-niveaux, 2 personnalités | `SmartEngine` = classification d'un instant + hystérésis ; aucune mémoire temporelle, aucune structure, aucune personnalité | `MusicMemory.kt` : mémoire temporelle 3 fenêtres (1,3 s / 8 s / 20,5 s), estimateur de structure (intro, couplet, refrain, pont, break, montée, climax, conclusion), trajectoire (tendance, tension, nouveauté), `SmartDirector` à 2 personnalités, « savoir ne rien faire » explicite (`intervene=false`) |
| 4 | Ambiance pilotée par SMART Immersive | Dynamic Environment = couche `SPATIAL_3D` seulement | Couche `smart_ambience` (REVERB, mix ≤ 8 %) ajoutée par `AutomationStack.smartPlan(envAmbience=…)`, uniquement en Immersive et bornée par la diffusion |
| 5 | Presets : modification, réinitialisation, comparaison | Création, renommage, duplication, suppression uniquement | Actions « Mettre à jour » (écrase avec l'état courant) et « Réinitialiser » (réglages du mode) + panneau **Comparer deux configurations** sur la page Presets ; presets système protégés |
| 6 | Overlay : ne jamais afficher « actif » sans service réel | `overlayEnabled=true` posé dès l'appel `startForegroundService` | État `overlayStarting` (« DÉMARRAGE… ») ; `overlayEnabled` n'est mis à vrai que sur confirmation `onOverlayServiceState(true)` émise par le service après `showOverlay()` ; message explicite en cas de refus (permission ou Android 16) |
| 7 | Accueil épuré | Accueil déjà simplifié en v0.7.4 (orbe Power, mode actif, SMART, transport, visualiseur) | Inchangé sur le fond ; le panneau Modes reçoit les personnalités SMART et l'état du directeur |
| 8 | Tests DSP sur signaux contrôlés | Tests existants (modes, bypass, stabilité, musique réelle synthétique) mais pas de mesures consolidées de phase/latence/séparation pour V0.8 | `V080DspSignalTest` : 11 tests mesurant clipping/crêtes, réponse fréquentielle, gain, phase (corrélation à latence alignée), latence, séparation, corrélation, silences, transitoires, commutation sans clic |
| 9 | Tests SMART (sections, pas de frénésie) | Tests d'hystérésis et de stabilité v0.7.3.1 | `V080SmartDirectorTest` : 6 tests sur scénario couplet → montée → climax → break, personnalités distinctes/reproductibles, « ne rien faire », clipping, entrées extrêmes |
| 10 | Recherche open source et licences | Étude v0.7.4 (13 projets) | Mise à jour ciblée V0.8 (LinkSeg, YAMNet, MOSS-Music, Demucs ONNX, Charon Audio, PANNs, BEATs, Steam Audio, libmysofa, Oboe, Essentia, MWEngine, TarsosDSP) — **aucune dépendance ajoutée** |
| 11 | Capture et Android 16 | Statuts et messages déjà présents | Documentation dédiée `CAPTURE_OVERLAY_V080.md`, messages opt-out conservés, aucune promesse de capture universelle, aucun contournement de la restriction Android 16 |
| 12 | Distinguer Implémenté / Compilé / Tests / Instrumenté / Appareil / Écoute | Rapport v0.7.4 honnête | Statuts maintenus et détaillés dans `TEST_REPORT_V080.md` ; **aucun test instrumenté ni appareil** dans cet environnement |

## 4. Défauts et risques identifiés (et traitement)

| Défaut / risque | Preuve | Traitement |
|---|---|---|
| SMART réactif seulement à l'instant présent | `SmartEngine.evaluate()` (v0.7.4) | Directeur ajouté **autour** de `evaluate()` conservé intact (compatibilité des tests et des décisions de base) |
| Risque de changer d'avis toutes les 1,5 s sur un morceau stable | aucun historique long | Fenêtre de mémoire + section estimée + `intervene=false` si rien de nouveau n'est justifié, en plus de l'hystérésis existante |
| Immersive sans vraie ambiance | `smartPlan` ne gérait que `SPATIAL_3D` | Couche REVERB `smart_ambience` ≤ 8 %, 0 % en Balanced, supprimée sous clipping/silence |
| Overlay annoncé actif trop tôt | `setOverlayEnabled` mettait `overlayEnabled = true` après `startForegroundService` | Confirmation par le service (`onOverlayServiceState`) + état `overlayStarting` |
| Presets système modifiables par mégarde | `duplicate`/`rename`/`delete` protègent déjà `builtIn` | `updateProfileFromCurrent` et `resetProfile` refusent les presets intégrés |
| Ambiguïté « latence » des modes non-bypass | mesure à 440 Hz | Mesurée sur impulsion : préécoute du limiteur maître (64 échantillons) + retards de filtres, < 5 ms ; documentée dans `TEST_REPORT_V080.md` |
| `main` ≠ code de la dernière release | vérifié | Aucune fusion dans `main` ; la branche `v0.8.0-alpha01` reste séparée ; seule la documentation est synchronisée sur `main` selon la règle permanente |

## 5. Conflits architecturaux et juridiques

- **Pas de NDK ni de modèle ML embarqué** : aucun ajout de dépendance lourde n'est justifié pour
  cette alpha ; le DSP Kotlin existant couvre les besoins et reste testable en JVM.
- **Licences** : voir [OPEN_SOURCE_RESEARCH_V080.md](OPEN_SOURCE_RESEARCH_V080.md). Les pistes
  AGPL (Essentia), poids non commerciaux (Demucs) ou trop lourds (MOSS-Music 8B, PANNs) sont
  écartés ; LinkSeg (MIT + poids CC-BY 4.0) et Steam Audio (Apache-2.0) restent des pistes
  futures sous conditions.
- **Android 16 / overlay** : restriction des paramètres sensibles pour les installations hors
  magasin ; aucun contournement tenté ; l'application reste utilisable sans overlay.
- **Capture audio** : dépend des politiques des applications sources ; aucune capture universelle
  promise.

## 6. Plan d'intégration (réalisé)

1. Catalogue : `ModeMeta.kt`, ajout `MUSIC`/`INSTRUMENTAL`, champs de fiche.
2. Analyse : nouvelles mesures dans `SignalAnalyzer` (rolloff, flatness, sub/presence/air,
   corrélation stéréo, side/mid, percussivité, onset rate, plage dynamique, ZCR).
3. Directeur : `MusicMemory.kt` (mémoire, structure, `SmartDirector`), intégration dans
   `SmartEngine.tick()` avec `evaluate()` conservé.
4. Ambiance : `AutomationStack.smartPlan` + `smart_ambience`, `EngineHub` transmet
   `decision.environmentAmbience`.
5. Personnalités : `SmartConfig.personality`, persistance `Profiles.kt`, action
   `smartPersonality` dans `PlasmaControl`/`bridge.js`, écran SMART Compose.
6. Presets : `updateProfileFromCurrent`, `resetProfile`, `profilesSummary` dans l'état JSON,
   actions et panneau de comparaison JS.
7. Overlay : `overlayStarting`, `onOverlayServiceState` dans `EngineHub`/`OverlayService`.
8. Tests : 20 nouveaux tests JVM (3 classes), compteurs de catalogue mis à jour (32 modes,
   51 profils).
9. Documentation, build Release signé, publication et synchronisation README.
