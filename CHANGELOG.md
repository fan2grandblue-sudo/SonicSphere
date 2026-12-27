# Changelog

Toutes les modifications notables de Sonic Sphere sont documentées dans ce fichier.
Format inspiré de [Keep a Changelog](https://keepachangelog.com/fr/1.1.0/) ; versions selon [SemVer](https://semver.org/lang/fr/).

## [0.16.0-alpha01] - 2026-12-27

Version alpha non publiée (branche `v0.9.0-alpha01`, versionCode 23, commit local non poussé). **Aucune validation sur Pixel 6a / Android 16 physique, aucune écoute réelle.**

### Ajouté — véritable IA musicale locale exécutée dans Android
- Encodeur **CLAP2-M** (`laion/clap2-medium-audioxl-s1B`, Apache-2.0) en ONNX int8 (68 614 608 o) et têtes **emotion42** (`laion/clap2m-music-emotion40-arousal-valence`, CC-BY-4.0) en binaire int8 `SSA1` (3 884 371 o) embarqués dans `assets/models/` (total 72 498 979 o).
- `core/musicai` : `Clap2Frontend` (resample 48k→32k, STFT 1024/320, mel 128 HTK, patches 8×63×16×16), `EmotionHeads` (42 sorties, Kotlin pur), `Clap2EmotionEngine` (ONNX Runtime Android 1.32.0, asset mmapé), `MusicAiAnalyzer` (worker basse priorité, cadence 6/3,5/12 s, cache 20 s, timeout 20 s, annulation par génération, 3 échecs → reset + cooldown 30 s, EMA α 0,45, hystérésis d'humeur, détection de transition, confiance non calibrée explicite).
- `SmartEngine` : ring 10 s, soumission dans `tick`, `SmartDecision.emotion`/`atmospherePlan` ; `EngineHub` : `HubState.musicAi` ; `SmartScreen` : carte « IA musicale locale — CLAP2-M + emotion42 » (prévisualisation).
- Preuves émulateur API 35 : cos embedding Android/PC 0,99990, écart têtes max 0,031–0,035, froid 2,25–2,41 s, chaud médian 0,97–1,35 s, 3/3 tests instrumentés (`Clap2AndroidInferenceTest`).
- Corpus PC : 20 morceaux CC BY 4.0 × 3 fenêtres (60 extraits) ; int8 vs fp32 cos min 0,9939, MAE V/A 0,048, MAE émotions 0,036 ; latence PC médiane 244 ms.

### Ajouté — SMART Artistic Atmosphere liée au modèle (non activée)
- `EmotionAtmosphereBridge` (40 émotions → 7 atmosphères, heuristique bornée ×0,75, cue uniquement issu du modèle) et `AtmosphereConductor` (montée τ 2,5 s, retrait τ 3,0 s, arrêt immédiat silence/clipping/stop, abstention, styles).
- `ArtisticDirector` : hypothèses et modulation bornées ±0,05 à partir de l'analyse réelle ; `appliedToAudio=false` toujours (pas de validation d'écoute).

### Ajouté — prototype expérimental capture/remplacement externe (hors APK Sonic Sphere)
- Modules isolés `capturelab/` et `capturelab-source/` (source `allowAudioPlaybackCapture=true`, `USAGE_MEDIA`) ; MediaProjection + AudioPlaybackCapture → DSP (M/S ×1,35, shelf 160 Hz, limiteur doux) → AudioTrack `USAGE_ALARM`.
- Résultat émulateur API 35 : capture 48 kHz stéréo 0 erreur ; sourdine `STREAM_MUSIC` (API publique, journalisée) sans effet sur la capture (RMS −14,41 → −14,42 dBFS) ; restitution non recapturée ; restauration exacte du volume (index 5→5), y compris après `am force-stop` (journal disque).
- Conclusion : **DÉMONTRÉ en laboratoire sur source autorisée ; PARTIEL pour Sonic Sphere** (sourdine globale, pas de remplacement par application, aucune écoute réelle, YouTube/Musicolet non testés, non intégré).

### Consolidé — SMART Immersive
- Revue des lissages (stereoKeep, HRTF, immersion, reverb, Haas, widener, crossfeed, bass) : aucun correctif DSP nécessaire ; audit thread audio : aucun ajout d'allocation/lock/I/O.
- `V016SmartStabilityTest` (3 tests) : sauts extrêmes (pas max 0,034 FS), silence ↔ burst (crête 0,815, 0 reset limiteur), entrée écrêtée + impulsions (crête 0,97, 0 non-fini).

### Documentation
- `docs/AUDIT_V016.md` (dont clarification : le commit v0.15 `123980f` modifiait bien 4 fichiers existants, contrairement à l'affirmation du rapport v0.15), `AI_MUSIC_V016.md`, `AI_LICENSES_V016.md`, `MODEL_COMPARISON_V016.md`, `EXTERNAL_CAPTURE_PROTOTYPE_V016.md`, `SMART_STABILITY_V016.md`, `ARTISTIC_ATMOSPHERE_V016.md`, `TEST_REPORT_V016.md`, `RELEASE_NOTES_V016.md` ; preuves `docs/evidence/v016/` ; `NOTICE` et `assets/models/NOTICE.txt`.
- `README.md` non modifié (aucune release publiée).

### Build
- 481 tests JVM, 0 échec (+35 vs 446) ; tests instrumentés émulateur 3/3 ; Debug/Release OK ; lint 0 erreur / 19 avertissements.
- Debug : 201 883 697 o, SHA-256 `d90dfbde3814fde8fe6ffceaddf0592dfd3efdaf3ac7732f0de931b21f4bb9f9` ; Release locale signée (non publiée) : 144 072 963 o, SHA-256 `0ee8652e25f8ddf9c6e7e6ebf7894200a9b80304f9104c5e3a14315f098d0ab5`.

### Limites
- Aucun test Pixel 6a / Android 16 physique, aucune écoute, aucune mesure matérielle ARM64 (RAM, énergie, underruns).
- `targetSdk` 35 conservé ; YouTube/Musicolet non testés ; confiance du modèle non calibrée ; plan d'ambiance en prévisualisation uniquement.

## [0.15.0-alpha01] - 2026-12-27

Version non publiée, non validée sur appareil (branche `v0.9.0-alpha01`, versionCode 22).

### Corrigé — SMART Immersive
- Slots spatiaux keyés par (type, occurrence) (`MAX_SPATIAL = 20`, 4 slots par type) : plus de saut lors d'une bascule de type spatial (pas max JVM 0,0897 → 0,0360 FS) ; modes multicouches 4 × 16D préservés.
- Lissage des paramètres : `SpatialUnit.stereoKeep/hrtf` (par échantillon), `Immersive width/air/reflections`, `Reverb room/damping/width/preDelay`, `Haas delay`, `Widener width/bassMono`, `Crossfeed level`, `Bass boost/harmonics`.
- `V015SmartStabilityTest` (5 tests) : churn 2400 blocs (0 swap fade, 0 reset limiteur, 0 silence, pas max 0,0364 FS), entrée 1,15 FS bornée à 0,97 FS, balayage de paramètres, bypass répété.

### Ajouté — IA musicale (étude PC réelle)
- Music2Emo exécuté sur PC (8 extraits de 10 s : 1,02–1,35 s/extrait, RSS max ~1,49 Go) ; export ONNX de la tête Apache-2.0 (4,33 Mo, parité 6,7e-6) versionné dans `training/music2emo/artifacts/` ; MERT CC-BY-NC-4.0 non embarqué (graphe ONNX 236 Mo testé hors dépôt).
- VibeNet évalué (ONNX 18,5 Mo, GPL-3.0-or-later) : non intégré ; comparaison n = 8 documentée.
- **Pas d'intégration Android** : blocage licence MERT + taille + front-end accords/tonalité non porté ; alternatives CLAP2-M/emotion42 (Apache-2.0/CC-BY-4.0) ou bundle MERT importé.

### Ajouté — SMART Artistic Atmosphere (non activé)
- Paquet `core/atmosphere` : styles Director/Cinematic/Dreamscape, `AtmosphereCue`, bibliothèque de 4 textures procédurales Apache-2.0, directeur (hystérésis 12 s, confiance, protection voix, événements bornés), mixer indépendant (crossfade 0,8 s, headroom, arrêt immédiat). 10 tests JVM ; sortie du moteur d'origine bit-à-bit inchangée.

### Documentation
- `docs/AUDIT_V015.md`, `docs/SMART_STABILITY_V015.md` (+ protocole Pixel 6a), `docs/AI_MUSIC_V015.md`, `docs/VIBENET_V015.md`, `docs/AI_LICENSES_V015.md`, `docs/ARTISTIC_ATMOSPHERE_V015.md`, `docs/EXTERNAL_AUDIO_CAPTURE_V015.md`, `docs/TEST_REPORT_V015.md`, `docs/RELEASE_NOTES_V015.md`.

### Build
- 446 tests JVM, 0 échec ; Debug/Release OK ; lint 0 erreur / 15 avertissements ; APK Release 46 663 833 o, SHA-256 `18aad9a0c9e0e8c39dd2829cabbc5524c40da5f223d02f9964919fbbbfa2349c`.

### Limites
- Aucun test Pixel 6a / Android 16, aucune écoute, aucune mesure matérielle. Aucune nouvelle IA embarquée. Aucun remplacement audio externe démontré.

## [0.14.0-alpha01] - 2026-12-27

Version non publiée, non validée sur appareil (branche `v0.9.0-alpha01`, versionCode 21).

### Corrigé — SMART Immersive
- **Coupures/grésillements** : `EngineCore.needsSwapFade` déclenchait un fondu vers zéro (4 ms) + swap + reset du limiteur + 64 échantillons de silence dès qu'un type d'effet ou une couche spatiale changeait. SMART Immersive activant/coupant ses couches artistiques en boucle, chaque adaptation coupait le signal.
- Correction : le fondu de chemin de sortie est réservé à `bypass` / `loudnessMatch`. Les mixes (spatial, immersive, ambisonics, reverb, haas, widener, crossfeed, bass, tone) sont lissés par rampe d'échantillons ; le plan précédent reste traité pendant la décroissance ; les états internes sont conservés ; le limiteur n'est plus réinitialisé.
- Télémetrie : `planSwaps`, `swapFades`, `limiterResets`, `maxBlockNanos`.
- Mesures JVM : 360 → 8D+widener pas max 0,07 → 0,01 FS ; bascules de couches 300 blocs : 0 swap fade, 0 reset limiteur, aucun bloc silencieux.

### Ajouté
- `V014SmartStabilityTest` (2 tests). 431 tests JVM, 0 échec ; assembleDebug/Release + lintDebug OK ; SHA-256 APK Release `28cf03cf678b173ad3369c7f7577be7521b0dadcc3f93ebbfa56d7591e14f74c`.
- Docs : `docs/AUDIT_V014.md`, `docs/SMART_STABILITY_V014.md`, `docs/AI_MUSIC_V014.md`, `docs/EXTERNAL_AUDIO_CAPTURE_V014.md`, `docs/PERFORMANCE_V014.md`, `docs/TEST_REPORT_V014.md`, `docs/RELEASE_NOTES_V014.md`.

### Limites
- Aucune validation Pixel 6a / Android 16, aucune écoute, aucune mesure matérielle.
- Aucune IA d'émotion musicale embarquée ni entraînée.
- Capture externe = copie additive bêta ; aucune modification AppOps/Shizuku livrée.

## [0.13.0-alpha01] - 2026-12-27

Version d'étude non publiée (versionCode 20). Agrégation YAMNet élargie (priors faibles bornés) ; docs v0.13 ; squelette de distillation non exécuté. 429 tests JVM, 0 échec.

## [0.10.0-alpha01] - 2026-12-27

Version sur branche `v0.10.0-alpha01` (non fusionnée dans `main`). APK Release signé localement : `SonicSphere.apk`, 27 756 565 octets, SHA-256 `43ddb3caf3e204a66055cd69052fdec1b6071ef038666215e8e93c112e13d7d4`, versionCode 17. **429 tests JVM, 0 échec** (51 suites, +14) ; lint 0 erreur / 15 avertissements. Validation appareil, écoute réelle et mesures de performance : **non réalisées**. Docs : `docs/AUDIT_INITIAL_V010.md`, `docs/AI_ARCHITECTURE_V010.md`, `docs/AI_LICENSES_V010.md`, `docs/AUDIO_ARCHITECTURE_V010.md`, `docs/AUDIO_REPLACEMENT_V010.md`, `docs/ARTISTIC_DIRECTOR_V010.md`, `docs/PERFORMANCE_V010.md`, `docs/TEST_REPORT_V010.md`, `docs/LISTENING_PROTOCOL_V010.md`, `docs/RELEASE_NOTES_V010.md`, `docs/releases/v0.10.0-alpha01.md`.

### Ajouté — hôte IA local (architecture, aucun modèle embarqué)
- `core/smart/AiAnalysis.kt` : `AiAvailability` (états explicites), `AiHypotheses`, `AiAnalysisHost` (worker daemon unique priorité basse, `submit()` non bloquant avec copie de snapshot, une inférence à la fois, cadence ≤ 1 / 2,5 s ou ≤ 1 / 7 s en économie, cache TTL 4,5 s, `attach` / `reset` / `close`, erreurs contenues).
- `MusicalUnderstandingEngine.estimate` accepte des hypothèses asynchrones filtrées et un libellé de modèle ; fusion additive bornée, softmax tempéré et plafond 0,78 inchangés ; `aiModel` / `estimator` honnêtes ; `SmartEngine` branche l'hôte (aucun appel sans modèle).
- `SmartConfig.aiEnabled` (défaut vrai) et `aiEconomyMode` (défaut faux), persistés par `ProfileCodec` avec valeurs par défaut rétrocompatibles ; interrupteurs dans SMART.
- `AnalysisMetrics.copy()` pour détacher la snapshot du thread audio.

### Modifié — directeur artistique
- **Balanced** : objectif propre (fidélité, naturel, stéréo stable, dynamique préservée) avec formules distinctes d'Immersive ; relief, air, chaleur et mouvement nuls ; espace réduit ; `buildLayers(BALANCED)` inchangé (SPATIAL_3D ≤ 0,12, REVERB ≤ 0,03).
- **Anticipation** : `ArtisticIntent.anticipation` (tendance d'énergie, tension, nouveauté ; BUILD/CLIMAX ×1 ; Voice Anchor ×0,5 ; nul en silence/clipping), ajout borné à profondeur/largeur/diffusion/enveloppement et au paramètre `depth` de `art_space` ; lissée dans `ArtisticState.step`, conservée par `hold()`, remise à 0 par `reset()`.
- UI SMART : ligne « Anticipation de la montée », texte Balanced corrigé, statut IA explicite et réglages IA.

### Modifié — lecteur et interface
- `MusicSheet.kt` / `PlasmaScreen.kt` : bouton « Modes & son » dans le panneau Musique locale → ouvre l'écran Modes (catalogue, couches, réglages audio).
- Version : `versionCode` 16 → **17**, `versionName` `0.10.0-alpha01`. Aucune nouvelle dépendance, aucune nouvelle permission.

### Documentation
- `docs/AUDIT_INITIAL_V010.md`, `docs/AI_ARCHITECTURE_V010.md`, `docs/AI_LICENSES_V010.md`, `docs/AUDIO_ARCHITECTURE_V010.md`, `docs/AUDIO_REPLACEMENT_V010.md` (tableau des solutions, conclusion : pas de remplacement par API publique), `docs/ARTISTIC_DIRECTOR_V010.md`, `docs/PERFORMANCE_V010.md` (aucune mesure appareil), `docs/TEST_REPORT_V010.md`, `docs/LISTENING_PROTOCOL_V010.md`, `docs/RELEASE_NOTES_V010.md`, `docs/releases/v0.10.0-alpha01.md`.

### Limites
- Aucun test sur appareil (Pixel 6a / Android 16), aucun test instrumenté, aucune écoute réelle, aucune mesure CPU/RAM/latence/température/énergie. Aucun modèle IA embarqué : l'analyse reste DSP probabiliste ; l'hôte IA n'est validé qu'avec des modèles factices JVM. Capture externe = copie additive bêta, jamais présentée comme un remplacement.

## [0.9.0-alpha01] - 2026-12-27

Version sur branche `v0.9.0-alpha01` (non fusionnée dans `main`). APK Release signé localement : `SonicSphere.apk`, 27 740 185 octets, SHA-256 `31fd2696d03a2da98ec4d7cb4ad3557c296c303999b558b1887e9ebe40e8ea25`, versionCode 16. **415 tests JVM, 0 échec** (49 suites, +29) ; lint 0 erreur / 15 avertissements. Validation appareil, capture réelle et écoute : **non réalisées**. Docs : `docs/AUDIT_CAPTURE_V090.md`, `docs/CAPTURE_PIPELINE_V090.md`, `docs/AI_RESEARCH_V090.md`, `docs/ARTISTIC_DIRECTOR_V090.md`, `docs/SMART_IMMERSIVE_V090.md`, `docs/DSP_AUDIT_V090.md`, `docs/TEST_REPORT_V090.md`, `docs/LISTENING_PROTOCOL_V090.md`, `docs/RELEASE_NOTES_V090.md`, `docs/releases/v0.9.0-alpha01.md`.

### Corrigé — capture audio externe
- **Consentement MediaProjection** : `resultCode == Activity.RESULT_OK` obligatoire ; `mediaProjectionConsentIntent(mpm)` utilise `MediaProjectionConfig.createConfigForDefaultDisplay()` à partir d'API 34.
- **Service de capture** : plus de secours silencieux `mediaPlayback` pour `ACTION_START_CAPTURE` ; le service refuse explicitement et l'exception exacte remonte à `EngineHub` (`lastForegroundError`, `onCaptureServiceRefused`).
- **Callback `MediaProjection`** enregistré avant la configuration et `AudioRecord` ; arrêt de projection → interruption propre.
- **Focus audio** : aucune demande ni abandon de focus en `EXTERNAL_CAPTURE`, pertes de focus ignorées, lecture sans focus en capture — Sonic Sphere ne met plus en pause l'application source qu'il capture.
- **Arrêt de capture** : arrête la lecture (plus de relance de la démo).
- **Silence vs traitement** : `CaptureStage.DSP_SILENT` distinct de `DSP_PROCESSING` ; `isDspReallyActive()` n'accepte que `DSP_PROCESSING`.

### Ajouté — diagnostic et observabilité de la capture
- `core/audio/CaptureDiagnostics.kt` : 9 étapes (`CaptureStep`), états `OK/WAITING/WARNING/FAILED`, 12 verdicts (`CaptureVerdict`), horodatages de fraîcheur (1,5 s ; 2 s sortie), conseils, `PlaybackMonitor` anonyme (`AudioManager.activePlaybackConfigurations`, sans permission), `CaptureJournal` (anneau mémoire 160 lignes, sans audio, jamais persisté).
- `audio/PlaybackMonitor.kt` ; `EngineHub` : `captureDiagInput()`, `captureDiagnostics()`, `captureLog()`, télémétrie étendue (`nonSilentFrames`, `firstFrameAtMs`, `lastNonSilentAtMs`, `recording`, `lastError`), horodatages de rendu DSP et d'écriture de sortie.
- UI Appareils, Outils → Capture externe, Diagnostic : verdict, 9 étapes, lecteurs anonymes, journal, rapport copiable.

### Ajouté — direction artistique et SMART Immersive
- `core/smart/ArtisticDirector.kt` : `MusicalUnderstandingEngine` (7 atmosphères, softmax tempéré + plancher 30 %, confiance ≤ 0,78, incertitude par entropie), `MusicalUnderstanding`, `AiMusicModel` (point d'extension désactivé), `ArtisticDirector.compose` / `buildLayers` (9 couches `art_*` sous plafonds), `ArtisticState` (lissage 0,12/s Immersive, 0,05/s Balanced, `dt ≤ 0,25 s`, zone morte, hystérésis, `hold()` sur analyse invalide, silence → 0, clipping → × 0,35 et mouvement 0, Voice Anchor).
- `SmartEngine` : `SmartDecision.artistic` ; `AutomationStack.artisticPlan` ; `EngineHub` : SMART Immersive = plan artistique continu, SMART Balanced = plan v0.8 discret conservé ; `artisticSignature`.
- UI SMART (carte Direction artistique), JSON Plasma (`smartAtmosphere`, `smartAtmosphereConfidence`, `smartUncertainty`, `smartArtisticActive`, `smartArtisticHeld`, `smartArtisticLayers`, `smartArtisticReason`, `smartAiAvailable`, `smartEstimator`), `bridge.js`.

### Modifié — catalogue et presets
- `ProfileStore.REMOVED_TECHNICAL_PRESET_IDS` : suppression des profils intégrés `mode_binaural`, `mode_ambisonics`, `mode_instrumental`, `mode_bass`, `mode_crossfeed`, `mode_equalizer`, `mode_treble`, `mode_compressor`, `mode_loudness` → 42 profils intégrés. Les 24 modes du catalogue (dont Instrumental), les presets spatiaux et les profils utilisateur sont conservés.
- Version : `versionCode` 15 → **16**, `versionName` `0.9.0-alpha01`. Aucune nouvelle dépendance, aucune nouvelle permission.

### Tests
- Nouveaux : `V090CaptureDiagnosticsTest` (11), `V090ArtisticDirectorTest` (14 dont audits DSP), `V090PresetCatalogTest` (4) ; `ProfilesTest` (42 profils, presets supprimés absents), `V0731StabilizationTest` (`DSP_SILENT`).

### Limites
- Capture réelle sur Pixel 6a / Android 16 (YouTube, Musicolet, navigateur, jeu), PCM réel, overlay, Display, WebView, latence/CPU/RAM/température/énergie : **non vérifiés**.
- Écoute comparative : **non réalisée**. Aucun modèle IA embarqué : estimation DSP probabiliste locale uniquement. Voir `docs/TEST_REPORT_V090.md` et `docs/LISTENING_PROTOCOL_V090.md`.

## [0.8.0-alpha01] - 2026-12-27

Version sur branche `v0.8.0-alpha01` (non fusionnée dans `main`). APK Release signé localement : `SonicSphere.apk`, 27 608 937 octets, SHA-256 `fd74b8aa16170c8df7250d239fffbc92e655f9864f1ef5e1c5f7ca43e040eda7`, versionCode 15. **386 tests JVM, 0 échec** (46 suites, +20) ; lint 0 erreur / 15 avertissements. Validation appareil et écoute réelle : **non réalisées**. Docs : `docs/AUDIT_V080.md`, `docs/ARCHITECTURE_V080.md`, `docs/MODES_V080.md`, `docs/SMART_DIRECTOR_V080.md`, `docs/OPEN_SOURCE_RESEARCH_V080.md`, `docs/TEST_REPORT_V080.md`, `docs/LISTENING_PROTOCOL_V080.md`, `docs/CAPTURE_OVERLAY_V080.md`, `docs/RELEASE_NOTES_V080.md`, `docs/releases/v0.8.0-alpha01.md`.

### Ajouté
- **Catalogue** : modes **Music (#15)** et **Instrumental (#17)** → 32 modes statiques réels + 2 modes Intelligence (#23 SMART Balanced, #24 SMART Immersive) ; `ModeMeta` (famille, n° guide 1–22, cas d'usage, gestion de la voix, comportement dynamique) ; familles du guide dans l'UI ; 10 outils complémentaires conservés.
- **SMART Music Director** (`core/smart/MusicMemory.kt`, `SmartEngine.kt`) : mesures enrichies (rolloff, flatness, sub/présence/air, corrélation, side/mid, percussivité, onset rate, plage dynamique, ZCR), mémoire temporelle 3 fenêtres (720 entrées ≈ 30,7 s), structure estimée (intro, couplet, refrain, pont, break, montée, climax, conclusion ; maintien 1,4 s / 0,7 s break ; historique 16 segments), trajectoire (tendance, tension, nouveauté), élément dominant, deux personnalités distinctes et reproductibles, « savoir ne rien faire » (`intervene=false`), clipping ≤ 0,40 et environnement fermé. `evaluate()` et hystérésis v0.7.4 conservés.
- **Ambiance Immersive** : couche `smart_ambience` (REVERB, mix ≤ 8 %) dans `AutomationStack.smartPlan(envAmbience=…)`, transmise par `EngineHub` et incluse dans la signature de plan ; 0 % en Balanced.
- **Persistance** : `SmartConfig.personality` (défaut BALANCED ; anciennes données sans clé → BALANCED).
- **Presets** : `updateProfileFromCurrent` (« Mettre à jour »), `resetProfile` (« Réinitialiser » sur les réglages du mode), `profilesSummary` dans l'état JSON, actions JS et panneau **Comparer deux configurations** ; presets système protégés.
- **Overlay** : `overlayStarting` (« DÉMARRAGE… »), `EngineHub.onOverlayServiceState(running, detail)` appelé par `OverlayService` après affichage réel ou en cas de refus/permission/Android 16 ; « ACTIF » seulement après confirmation ; carte Overlay et textes mis à jour.
- **Interface** : page Modes groupée par familles + cartes #23/#24, panneau Automatisation (choix de personnalité, section estimée, élément, intervention ou non), écran SMART Compose (personnalité, section + confiance, élément dominant, tendance, tension, nouveauté, « aucune nouvelle intervention »).
- **Tests** : `V080SmartDirectorTest` (6), `V080DspSignalTest` (11), `V080ModeCatalogueTest` (3) ; compteurs 32 modes / 51 profils.

### Modifié
- `ModeSpec` : getters `family`, `guideNumber`, `useCases`, `voiceHandling`, `dynamicBehavior` délégués à `ModeMeta` ; `ProfileCodec` persiste `personality` ; `PlasmaControl` gère `smartPersonality`, `updatePreset`, `resetPreset` et `personalityFor`.
- `README.md` : bloc « Dernière version publiée » synchronisé sur `v0.8.0-alpha01`, nouveautés, statuts, limites, documentation.

### Limites
- Écoute réelle, rendu WebView, overlay sur appareil, capture externe réelle, latence/CPU/RAM/batterie, tests instrumentés : **non vérifiés** (aucun appareil). Voir `docs/TEST_REPORT_V080.md`.
- Aucune dépendance open source ajoutée (13 projets étudiés, `docs/OPEN_SOURCE_RESEARCH_V080.md`).

## [0.7.4-alpha01] - 2026-12-27

Version sur branche `v0.7.4-alpha01` (non fusionnée dans `main`). APK Release signé localement : `SonicSphere.apk`, 27 524 705 octets, SHA-256 `137002dfb7989f9b66f2f9fa4fb39b19c01104f7a60c6c9ec165f9c6d2dd5ecd`, versionCode 14. **366 tests JVM, 0 échec** ; lint 0 erreur / 15 avertissements. Validation appareil et écoute réelle : **non réalisées**. Docs : `docs/AUDIT_V074.md`, `docs/RELEASE_NOTES_V074.md`, `docs/TEST_REPORT_V074.md`, `docs/OPEN_SOURCE_RESEARCH_V074.md`, `docs/releases/v0.7.4-alpha01.md`.

### Corrigé
- **Spatialisation 3D/4D/8D/16D/360/BINAURAL** : `SpatialUnit` réécrit — pan à puissance constante borné + lit constant (l'oreille opposée garde ≥ ~28 % du centre, plus de canal muet à ±90°), side original conservé à 70–75 % et non filtré, distance `1/(1+0,5·d)` (≤ −4,5 dB), air 18 → 7,5 kHz, ombre 18 → 6 kHz, ITD ≤ 0,45 ms, lissage par blocs. `EngineCore` lit `stereoKeep` pour SPATIAL_3D et BINAURAL (suppression du ×0,35). Immersive 360 : réflexions précoces découplées L/R sans copie anti-phase du mid.
- **Modes retunés** : 3D = placement statique (`focus 0,25`, aucun mouvement) ; 4D/8D/16D mixes et rayons rééquilibrés, réverbérations 10 % / 8 % / 6 %, crossfeed discret ; HORIZON adouci ; textes `howItWorks`/`limits` mis à jour.
- **SMART** : hold 1,5 s / dwell 6 s (défauts 1,2 s / 4,5 s) ; le silence maintient le profil, gèle le mouvement et baisse l'intensité (au lieu de revenir au neutre) ; intensité lissée ≤ 0,08/tick ; `stableForMs` et `recentSwitches` ajoutés ; raison silence corrigée.
- **Visualiseurs** : `PlasmaControl.visualKey` accepte les clés `sonic_core` / `spectrum` / `orbital` (Harmonic Plasma, Radial Spectrum, Sonar Rings réparés).
- **Presets** : renommage inline, duplication, suppression confirmée, création nommée via la page HTML ; presets système `ap_*` protégés et listés séparément ; `EngineHub` met à jour `activeProfileName`/`activeProfileId` et republie l'état.
- **Overlay** : service de premier plan `specialUse` (permission + sous-type + notification), vérification `Settings.canDrawOverlays` avant démarrage et ouverture de `ACTION_MANAGE_OVERLAY_PERMISSION`, carte Overlay dans Paramètres, `stopService`/`stopForeground` à la désactivation.
- **Accueil** : suppression des jauges/valeurs factices et du panneau SPATIAL MATRIX ; carte « Contrôle du son » vers Studio ; volume compact seulement sur Home.

### Ajouté
- Page Modes : catalogue des 30 modes réels groupé par catégorie (description, fonctionnement, limites), activation réelle (`modeId`), panneau Automatisation SMART/MIX, intensité globale 0–150 %.
- Panneau « Contrôle du son » dans Studio (volume, basses, clarté, spatialisation, intensité).
- JSON d'état : `modes`, `builtInPresets`, `masterIntensity`, `automation`, `overlayEnabled`, `overlayPermitted`, `description` des presets.
- `V074RegressionTest` (5 tests : oreille jamais muette, plafond/niveau, clés visualiseurs + `modeIdFor`, SMART silence, lissage intensité).
- `docs/OPEN_SOURCE_RESEARCH_V074.md` (13 projets, licences, activité, Android) ; aucune dépendance ajoutée.

### Documentation
- README resynchronisé sur la dernière release publiée (`v0.7.4-alpha01`) : bloc « Dernière version publiée » (date UTC, versionCode, lien APK, SHA-256, taille, release GitHub, notes), statuts et limites mis à jour. Règle permanente de maintenance README / liens de téléchargement : `docs/RELEASE_MAINTENANCE.md` (référencée dans `CONTRIBUTING.md` et `docs/BUILD_AND_INSTALL.md`). Contrôle automatique : `scripts/check_readme_release.py` et workflow `README Release Check` (`.github/workflows/readme-release-check.yml`).

### Limites
- Écoute réelle, rendu WebView, overlay sur appareil, capture externe réelle, latence/CPU : **non vérifiés** (aucun appareil). Voir `docs/TEST_REPORT_V074.md`.
- HRTF-lite paramétrique uniquement ; pas de HRTF mesurée ni de décodage/certification Dolby Atmos (le profil « Atmos-inspired » reste non certifié).

## [0.7.3.1-alpha01] - 2026-12-26

Version de stabilisation sur branche `v0.7.3.1-alpha01`. APK Release signé localement : `SonicSphere.apk`, 27 520 773 octets, SHA-256 `044a6595a0dc077f69e1ed113f0e9c8af56c59e9809e5916f6e87983146ebe3a`, versionCode 13. **361 tests JVM, 0 échec** ; lint 0 erreur / 14 avertissements. Validation appareil : non réalisée.

### Corrigé
- Voice Anchor : source de vérité unique (`decorate()`) sur tous les chemins de décision SMART (analyse invalide, première décision, verrou, profil identique, candidat, changement accepté/différé).
- Capture externe : machine à états réelle (session ouverte / PCM reçu / silence / DSP actif / aucun flux / erreur) ; télémétrie RMS, crête, overruns, occupation du ring, trames consommées, horodatages. « DSP actif » exige une consommation réelle par le moteur.
- Dynamic Environment : cibles lissées profondeur/largeur/diffusion pilotant une couche `SPATIAL_3D` discrète (`smart_dynamic_env`), atténuées sous Voice Anchor.
- Visualisations : envoi audio 15 Hz → ~30 Hz, horodatages `sentAtMs`/`recvAtMs`.
- Tests spatiaux renforcés (360° mono/stéréo/voix/basses/dense, HORIZON, AMBIENT, FOCUS).

## [0.7.3-alpha01] - 2026-12-26

Version préliminaire sur branche `v0.7.3-alpha01` (non fusionnée dans `main`). APK **Release signé localement** : `SonicSphere.apk`, 27 487 961 octets, SHA-256 `b14b94949da9442e748a960eb47b0bffb86dc8c119071dd4e0506ddae201ac13`, versionCode 12. **352 tests JVM, 0 échec** ; lint 0 erreur / 14 avertissements. Validation appareil : **non réalisée**. Notes : `docs/RELEASE_NOTES_V073.md` · `docs/releases/v0.7.3-alpha01.md`.

### Ajouté
- **Audio externe** : `CaptureTelemetry` (trames, underruns, latence estimée), écran **Compatibilité audio externe** (état réel, motif, diagnostic, règle stricte DSP actif uniquement si capture active et sélectionnée ; app source non identifiable, jamais inventée).
- **HORIZON** (30e mode) : distance/absorption dans l'air, réverbération sombre discrète, diffusion Haas, sans mouvement.
- **SMART** : Voice Anchor (stabilité vocale, gel du mouvement, blocage des profils en mouvement), Dynamic Environment, explicabilité (`previousProfile`, `lastChangeReason`, `voiceConfidence`).
- **Analyseur musical** : BPM/confiance, RMS, crête, énergie, dynamique, densité spectrale, Voice Anchor, Dynamic Environment, mode, preset, normalisation, limiteur, bypass, spectre 48 bandes, dernière décision SMART.
- **Documentation** : 14 documents V0.7.3 + notes de release.

### Corrigé
- **Saturation 360°** : compensation de gain des composantes latérales/air/réflexions dans `ImmersiveUnit`, centre intact, largeur/aigus/lift/réverbration/crossfeed réduits ; élargissement stéréo conservé.
- **AMBIENT** refondu sans orbite permanente ni réverbération excessive ; **FOCUS** refondu en approche mid/side (centre préservé, pas de séparation revendiquée).
- Politique de plafond clarifiée (crête 0,97 ; true peak estimé 0,975 ; bypass bit-exact).

### Non inclus
- Réduction de la latence des visualisations (audit seulement), presets à champs dédiés, égaliseur 5/15 bandes avec préamplification, transitions paramétrables, comparaison A/B dédiée, validation Pixel 6a.

## [0.7.2-alpha01] - 2026-12-26

**MISSION « AUDIO ENHANCEMENT — LOUDNESS NORMALIZATION — VOLUME CONTROL — UI FIXES ».** APK **Release signé** : `SonicSphere.apk`, 27 438 809 octets, SHA-256 `f5529122547effef54a0abecce18ddbe4d8f57e571727920e6eefc195ae89320` (fichier `SonicSphere.apk.sha256` joint ; build Release local signé des mêmes sources que la branche/tag `v0.7.2-alpha01`, les secrets de signature n'étant pas configurés dans GitHub Actions), versionCode 11. **346 tests JVM réussis, 0 échec, 0 ignoré** (40 suites ; +50) ; lint 0 erreur (14 avertissements). Validation physique : **non réalisée** (checklist Pixel 6a livrée). Rapport : `docs/PRODUCT_AUDIT_V072.md` · notes : `docs/releases/v0.7.2-alpha01.md`.

### Ajouté

- **Normalisation de loudness** (`core/dsp/Loudness.kt`) : modes OFF / TRACK / SMART, mesure EBU R128 / BS.1770 (K-weighting, blocs 400 ms gated −70 LUFS / −10 LU, short-term 3 s), true peak estimé 4×, cible −16 LUFS (−24…−12), intensité, transition 100…5000 ms, protection des crêtes (plafond 0,97), boost max 12 dB / cut max 18 dB. Pas de mode ALBUM (limite SAF documentée). Seeds ReplayGain / R128 (`core/music/ReplayGain.kt` + `MusicMetadataReader`), cache local `sonic_sphere_loudness`, mesure progressive. Codec `OutputSettingsCodec` (`sonicsphere.output-state` v1).
- **Volume logiciel indépendant** : 0…150 % en amplitude linéaire (150 % = +3,52 dB), −/+/curseur/mute, lissage 30 ms, limiteur final après gain, persistance avec restauration sans lecture automatique, synchronisation accueil HTML, Paramètres HTML, accueil Compose et Paramètres Compose.
- **Navigation réelle** : `core/navigation/NavigationHistory.kt` (pile sans doublon, retour précédent, Retour Android, sauvegarde d'état) en HTML et en Compose ; `SonicBridge.back()` ; bouton Paramètres dans la barre supérieure Compose.
- **Visualisations** : Waveform PCM et Neural Field en HTML (6 styles), réaction au flux en bypass, waveform réelle dans les trames audio, états vides, buffers vidés en pause, tampons neuronaux préalloués, `EngineCore.visualizerActive` pour sauter FFT/waveform hors écran.
- **Documentation** : 8 documents v0.7.2 + notes de release ; README/CHANGELOG actualisés.

### Corrigé

- **Bouton Paramètres mort** sur Modes/Studio/Presets/Visualiseur/Widget : liens `<a href="settings.html">` réels et gestion du pont avant le garde `if (!S) return;`.
- **Retour** : flèche Settings → écran précédent (et non plus toujours l'accueil) ; Retour Android dépile la pile réelle.
- **Visualisations synthétiques** : scripts `requestAnimationFrame` supprimés de `home`, `modes`, `visualizer`, `widget` ; animations gelées en bypass corrigées ; données périmées en pause Compose corrigées ; allocations Neural/Orbital supprimées.
- **Transitions de normalisation** : plus aucun saut de gain au changement de mode (OFF↔TRACK/SMART) ni au changement de seed en cours de lecture ; lissage par échantillon conservé jusqu'à l'unité (étage de sortie maintenu pendant la descente, y compris en bypass).
- **Visualisations** : l'accueil Compose (SonicCoreView) garde FFT/waveform actives (`visualizerActive` inclut HOME) ; le curseur HTML de volume répond en direct (`input` + `change`) et ne bloque plus la synchronisation externe ; aucune waveform périmée n'est redessinée en pause.
- **Bypass** : chemin neutre historique conservé bit-exact ; `PcmDspStage` n'ajoute pas un second retard de 64 frames quand le limiteur traite déjà le bypass ; verrou anti-saut de latence.

### Tests

- `LoudnessNormalizationTest` 14, `VolumeControlTest` 9, `NavigationHistoryTest` 9, `ReplayGainTest` 6, `VisualizationDataTest` 6, `NavigationAssetsTest` 6 ; les 296 tests v0.7.1 restent verts (346 au total, 40 suites).

## [0.7.1-alpha01] - 2026-12-26

**MISSION « CONSOLIDATION — STABILITÉ — VALIDATION AUDIO RÉELLE ».** APK **Release signé** : `SonicSphere.apk`, 27 358 209 octets, SHA-256 `4ea1bcaa0c97a4b9153566c5b625dd8cbc00869bfd4d393b68898c4a4e20770d` (fichier `SonicSphere.apk.sha256` joint ; build Release signé local des mêmes sources que le tag `v0.7.1-alpha01`, les secrets de signature n'étant pas configurés dans GitHub Actions), versionCode 10. **296 tests JVM réussis, 0 échec, 0 ignoré** (34 suites) ; lint 0 erreur (14 avertissements). Validation physique : **non réalisée** (protocole livré). Rapport : `docs/PRODUCT_AUDIT_V071.md` · notes : `docs/releases/v0.7.1-alpha01.md`.

### Corrigé

- **P0 — perte de l'automation au changement de mode spatial** : `EngineHub.selectMode` remettait `automation = NONE` (widget, overlay, Modes) et arrêtait donc MIX/SMART. Nouveau helper pur `core/engine/SpatialSelection.kt` (`State`, `select`, `cycle`, `startAutomation`, `stopAutomation`, `restore`, `normalizeAutomation`) ; `selectMode` et `setCustomLayers` ne modifient que le mode de base ; signature MIX = `"MIX"`, signature SMART = décision SMART → aucune recompilation du moteur ni redémarrage de transition sous MIX/SMART.
- **P0 — persistance MIX incomplète** : nouvel état runtime `sonicsphere.automation-state` v1 (`AutomationRuntimeState(sceneIndex, paused, locked)`) dans `ProfileCodec` ; écrit sur changement réel (scène stable, pause, verrou) ; MIX redémarre sur la scène persistée avec pause/verrou restaurés ; aucune lecture audio relancée automatiquement.
- **P0 — profil verrouillé SMART** : `lockSmart(true, null)` résout le profil réellement appliqué (`smartDecision?.profile ?: smart.current().profile`) et le persiste dans `smart_config` (format v1 inchangé) ; la décision de contenu est recalculée après redémarrage.
- **UI sous automation** : surbrillance des puces overlay et de la liste Modes sur `activeMode` ; textes `ow_overlay_mode_automation` / `ow_widget_mode_automation` (« SMART · base 8D ») ; bannière Modes indiquant que MIX/SMART continue.
- **README** : hash v0.6 affiché par erreur sous la version 0.7.0, corrigé.

### Validation

- `DspValidationTest` (10) : bypass bit-exact (≤ 4 blocs), gain master, +12 dB peak 0,970, faible niveau, THD ≤ 0,088 %, bruit blanc, impulsion, basses/mono, transitoires, réponse 3D, perf JVM 0,03–0,15 ms/bloc.
- `SpatialValidationTest` (6) : modes distincts (0,021–0,127), largeur/balance, centre, mono, transitions (saut 0,0219), stabilité.
- `SpatialSelectionTest` (9), `AutomationPersistenceTest` (9).
- HRTF : Steam Audio, libmysofa, libspatialaudio, Resonance Audio évalués ; aucune dépendance ajoutée.
- `versionCode` 9 → **10**, `versionName` **`0.7.1-alpha01`**.

### Non vérifié / bloqué

- Pas d'écoute réelle, pas de Pixel 6a / casque / Bluetooth / appel réel ; protocole dans `docs/AUDIO_DEVICE_COMPATIBILITY_V071.md` §6.
- Émulateur non relancé pour v0.7.1 ; rendu overlay/widget/Modes non revu visuellement.
- Audio externe (Musicolet) : **BLOCKED**. MIX sans contrôle sur les pages HTML.

## [0.7.0-alpha01] - 2026-12-26

**MISSION « SOUND OPEN SOURCE — DÉVELOPPEMENT COMPLET V0.7 » — PERSISTANCE DE L'AUTOMATION, CONTRÔLES RAPIDES WIDGET/OVERLAY, DOCUMENTATION.** APK **Release signé** : `SonicSphere.apk`, SHA-256 `1a7a218927c2b99cb315d528ec1433bfacadc6270583c7b87390b57b2d79cc16`, versionCode 9. **262 tests JVM réussis, 0 échec, 0 ignoré** (30 suites) ; lint 0 erreur (14 avertissements). Smoke test émulateur OK. Rapport : `docs/PRODUCT_AUDIT_V07.md` · notes : `docs/releases/v0.7.0-alpha01.md`.

- Persistance du mode automation (NONE/MIX/SMART) + redémarrage des moteurs MIX/SMART dans `init()`.
- Widget 4×2 : cycle de mode spatial + intensité +/−.
- Overlay : puces de mode spatial (3D/4D/8D/16D/360).
- `QuickControls` (pur, testable) + `QuickControlsTest` (3).
- Documentation v0.7 complète (audit, architecture, moteur audio, SMART, MIX, compatibilité Android, rapport de tests).
- `EngineHub.kt`, `OverlayService.kt`, `SonicWidgetProvider.kt`, `widget_wide.xml`, `overlay_widget_strings.xml`, `QuickControls.kt`.

## [0.6.0-alpha01] - 2026-12-26

**MISSION « PRODUCT COMPLETION » — CORRECTIONS FONCTIONNELLES P0/P1, AUDIT COMPLET ET VALIDATION.** APK **Release signé** : `SonicSphere.apk`, `27 339 117` octets, SHA-256 `f285900bb85a58d3ea1a3384513462e7bc1f0ad424d18a65f7bb1a62ad2ec5c3` (fichier `SonicSphere.apk.sha256` joint), versionCode 8. **259 tests JVM réussis, 0 échec, 0 ignoré** (29 suites) ; lint 0 erreur (14 avertissements, 5 informations). Validation sur émulateur Android 15 sans sortie audio (installation neuve + mise à jour depuis v0.5.1.1) ; **aucun appareil physique ni écoute réelle : non vérifiés**. Rapport complet : `docs/PRODUCT_AUDIT_V06.md` · notes : `docs/releases/v0.6.0-alpha01.md`.

### Corrigé

- **A/B ignoré en SMART et MIX (P0)** : `EngineHub` passait un bypass codé en dur à `false` (`compileParams(..., false, ...)`, `stateBypass = false`) dans les branches MIX et SMART. Le bouton A/B changeait d'apparence sans changer l'audio (constaté en direct sur la v0.5.1.1 : la pastille Studio restait « B · TRAITÉ »). Nouveau `core/engine/AutomationStack.kt` (pur Kotlin : `Plan`, `withQuickLayers`, `freezeMotion`, `scaleForIntensity`, `mixPlan`, `smartPlan`) ; `EngineHub` compile `plan.engineLayers` avec `plan.bypass` et pose `stateBypass = plan.bypass`. Vérifié sur émulateur (APK Release, SMART actif) : `B · TRAITÉ` (`48 KHZ · LIVE`) ⇄ `A · ORIGINAL` (`48 KHZ · BYPASS`).
- **Couches rapides Bass/Clarity/Space ignorées en SMART et MIX** : ajoutées au plan réel par `AutomationStack.withQuickLayers`, mises à l'échelle par l'intensité SMART. Vérifié JVM (+ émulateur : `LOW END +2.0 dB`, `SPACE 20%` sous SMART).
- **Reset SMART non sûr pour le thread audio** : `PcmDspStage.configure()/reset()` appelaient `SmartEngine.reset()` (décision, candidat, minuterie et historique modifiés depuis le thread audio à chaque seek/changement de piste). `SignalAnalyzer.reset()` ne pose plus qu'un drapeau `@Volatile resetRequested` + `published.valid = false` ; les buffers sont vidés au début d'`analyze()` ; `SmartEngine.resetAnalysis()` ne réinitialise que la fenêtre d'analyse.
- **Titres SMART/MIX mensongers** : `PlasmaScreen.buildPlasmaStateJson` envoie le profil réellement appliqué par SMART (`SMART · <profil>`) ou `MIX · <scène>`, et `presetLabel` = `SMART` / `MIX`.
- **Premier lancement sans point d'entrée musique** : la barre musique de l'accueil était masquée bibliothèque vide (et le tutoriel n'existe que dans l'ancien écran Compose). `bridge.js` affiche désormais toujours la barre : « Importer de la musique — Appuyer pour importer ».
- **Bouton Paramètres mort** sur Modes / Studio / Presets / Visualiseur (`<button aria-label="Settings">` sans action) : `bridge.js` intercepte le clic et navigue vers `settings.html` via `SonicBridge.nav` — aucune page HTML modifiée.
- **Lecture après la fin de la file** : Media3 conserve `playWhenReady = true` à `STATE_ENDED` ; `togglePlay`, `musicPlayPause`, `togglePlayPause` appelaient `pause()` au lieu de relancer. Nouveau `MusicSnapshot.isActive` ; `play()` après `STATE_ENDED` repart du premier morceau (`seekTo(0, 0)`) ; `musicPreparing` exclut l'état terminé. Vérifié sur émulateur (APK Release) : après « Wide Stereo » → `STOPPED`, un appui sur Lecture (mini-lecteur ou widget 4×2) → `PLAYING` sur « Acoustic Sketch » (1/9).
- **Play principal** : `requestPlay()` reprend la musique locale quand `musicPreferred` est vrai (dernière source choisie), sinon le générateur de démo.
- **Statut du widget** : « En lecture · <titre> » avec le titre réellement lu (`ow_widget_status_playing_music`, `ow_widget_music_fallback`) au lieu d'une mention de démo.

### Ajouté

- `AutomationStackTest` (6 tests), `MusicSnapshotTest` (6 tests), `SmartEngineTest` (+2 : reset audio-thread, concurrence analyse/reset).
- `docs/PRODUCT_AUDIT_V06.md` (audit complet, plan, OSS, fichiers, résultats, limites, validations matérielles restantes, installation, changements HTML recommandés), `docs/releases/v0.6.0-alpha01.md`.

### Modifié

- `versionCode` 7 → **8**, `versionName` `0.5.1.1-alpha01` → **`0.6.0-alpha01`**.
- `EngineHub.kt`, `SmartEngine.kt`, `PcmDspStage.kt`, `MusicController.kt`, `PlasmaScreen.kt`, `SonicWidgetProvider.kt`, `overlay_widget_strings.xml`, `bridge.js` ; `README.md`, `docs/FEATURE_AUDIT.md`, `docs/SESSION_HANDOFF.md`, `docs/MUSIC_PLAYER.md`, `docs/TESTING.md` (encarts v0.6.0).
- Aucune page HTML modifiée, aucune Activity/WebView/fenêtre ajoutée, aucune dépendance ni permission changée (Media3 1.9.5 conservé).

### Validation

- **Vérifié** : 259 tests JVM (0 échec, 0 ignoré, 29 suites) ; lint 0 erreur (14 avertissements, 5 informations) ; `assembleDebug` + `assembleRelease` ; APK v2, zipalign, versionCode 8, non debuggable. Émulateur Android 15 (APK Release) : installation neuve (barre d'import visible, import SAF 9 morceaux + 2 rejetés avec message, lecture `44100 Hz · 2 canaux · PCM 16 bits`, répétition/aléa, 8D/360, SMART, A/B sous SMART, Paramètres depuis Modes/Studio, arrière-plan, MediaSession pause/play, redémarrage, fichier supprimé, widget 4×2 statut/Pause/Play/relance, file terminée → Lecture relance, 0 crash / 0 ANR) et mise à jour depuis v0.5.1.1-alpha01. Session debug : couches rapides sous SMART, arrière-plan, pause/play MediaSession, redémarrage avec reprise de la musique locale, fichier supprimé (1 ANR observé sur l'APK debug sous charge Gradle + automatisation adb, non reproduit sur l'APK Release).
- **Non vérifié** : écoute réelle (émulateur sans audio) ; mesures Pixel 6a (CPU, batterie, latence, underruns, thermique) ; casque/Bluetooth ; appels réels ; écran verrouillé réel ; overlay ; MIX lancé/arrêté de bout en bout sur l'APK Release ; widget 2×1 sur le lanceur.

## [0.5.1.1-alpha01] - 2026-12-26

**CORRECTION DES MÉTADONNÉES DE RELEASE & AUDIT DE COMPATIBILITÉ MEDIA3 1.9.5.** APK **Release signé** : `SonicSphere.apk`, `27 337 949` octets, SHA-256 `38894bfa236d4e7bc64611dd66a31f7d1076ab1b6946efd8cac0cd393bfefcb9` (fichier `SonicSphere.apk.sha256` joint). **245 tests JVM réussis, 0 échec, 0 ignoré** (27 suites, inchangées) ; lint 0 erreur (14 avertissements). Validation sur émulateur Android 15 sans sortie audio ; **aucun Pixel 6a physique : écoute réelle et mesures matérielles non vérifiées**. Voir `docs/releases/v0.5.1.1-alpha01.md` et `docs/MEDIA3_OSS_AUDIT_V051.md`.

### Modifié

- **Media3 1.9.3 → 1.9.5** (Apache-2.0) : `androidx.media3:media3-exoplayer` et `androidx.media3:media3-session` passent ensemble en 1.9.5. Audit des artefacts officiels : `minCompileSdk=35`, `minAndroidGradlePluginVersion=1.0.0`, désucrage désactivé, dépendances identiques à 1.9.3 (kotlin-stdlib 2.0.20, core 1.8.0, collection 1.2.0, annotation 1.6.0, exifinterface 1.3.6, media 1.7.0), aucun changement d'API. Notes : 1.9.4 = correctif GL `GL_DRAW_BUFFER`/`GL_READ_BUFFER` des effets ; 1.9.5 = horodatage `AudioTrack` lors d'une transition de piste en lecture offload consécutive (Sonic Sphere n'utilise pas l'offload). Aucun code source, aucune page HTML, aucune architecture DSP modifiés ; aucune migration nécessaire. 1.10+ toujours exclu (`compileSdk 36` requis) ; 1.11.x non utilisé.
- `versionCode` 6 → **7**, `versionName` `0.5.1-alpha01` → **`0.5.1.1-alpha01`** ; `NOTICE` (Media3 1.9.5), `docs/MEDIA3_OSS_AUDIT_V051.md`, `docs/MUSIC_PLAYER.md`, `README.md`, `docs/releases/v0.5.1.1-alpha01.md`.

### Corrigé

- **Métadonnées GitHub** : la release `v0.5.1-alpha01` (id 498455187) passe de `prerelease=false` à **`prerelease=true`** par édition de métadonnées (nom, tag `560963be`, description et assets — APK `27 337 949` octets, SHA-256 `f9000f17df4c8c1d584bc1470e8543321663d5afc40b8487e1a843887b8271da` — conservés ; release non supprimée ni recréée). `v0.5.0-alpha01` inchangée.
- **Audit Media3** : `docs/MEDIA3_OSS_AUDIT_V051.md` affirmait à tort que 1.9.3 était la dernière stable compatible ; 1.9.4 et 1.9.5 ont été ajoutées, la décision corrigée en 1.9.5.
- **Conséquence** : la « dernière release » GitHub (hors pré-release) redevient `v0.5.0-alpha01` ; les liens de téléchargement du README pointent désormais sur le tag explicite `v0.5.1.1-alpha01`.

### Ajouté

- Nouvelle release **`v0.5.1.1-alpha01`** (pré-release) avec nouvel APK Release signé (v2, zipalign, non debuggable), branche `v0.5.1.1-alpha01` créée depuis `560963be`, `main` avancé au même commit. L'APK v0.5.1 d'origine n'est jamais écrasé.

### Validation

- **Vérifié** : 245 tests JVM (0 échec, 0 ignoré, 27 suites) ; lint 0 erreur (14 avertissements) ; `assembleDebug` + `assembleRelease` ; APK v2, zipalign, versionCode 7 ; émulateur Android 15 (APK Release en mise à jour de v0.5.1) : import SAF M4A/OGG/FLAC/MP3, décodeurs AAC/FLAC/MP3/Vorbis (`c2.android.*`), WAV, MP3 CC0 3:30 « 44 100 Hz · 2 canaux · PCM 16 bits », seek 0:38 → 2:44, pause/reprise (MediaSession + notification), avance de file 1/5 → 5/5, répétition non/fichier/morceau, aléa (3/5 → 2/5, non séquentiel), arrière-plan + écran éteint (PLAYING), notification pause/play/suivant, appel entrant simulé (PAUSED puis reprise), fichier supprimé → piste suivante sans crash (`ERROR_CODE_IO_FILE_NOT_FOUND`), A/B « B · TRAITÉ » ↔ « A · ORIGINAL » + « A/B égalisé » (⚖), 360 → 8D et Spatial Widener en lecture, SMART sur PCM réel, 0 crash / 0 ANR.
- **Non vérifié** : écoute réelle (émulateur sans audio) ; mesures Pixel 6a (CPU, batterie, latence, underruns, thermique) ; casque/Bluetooth et débranchement ; appels réels ; écran verrouillé réel ; correctif offload 1.9.5 (offload non utilisé).

## [0.5.1-alpha01] - 2026-12-26

**VALIDATION AUDIO SUR APPAREIL RÉEL, QUALITÉ DSP ET STABILISATION.** APK **Release signé** : `SonicSphere.apk`, `27 337 949` octets, SHA-256 `f9000f17df4c8c1d584bc1470e8543321663d5afc40b8487e1a843887b8271da`. **245 tests JVM réussis, 0 échec, 0 ignoré** (27 suites) ; lint 0 erreur (14 avertissements). Validation sur émulateur Android 15 sans sortie audio ; **aucun Pixel 6a physique : écoute réelle et mesures matérielles non vérifiées**. Voir `docs/releases/v0.5.1-alpha01.md`, `docs/DSP_MUSIC_VALIDATION_V051.md`, `docs/MEDIA3_OSS_AUDIT_V051.md`.

### Ajouté

- **Récupération d'erreur de lecture** (`PlaybackErrorPolicy`, `MusicController`) : un fichier supprimé/illisible ou une erreur de décodeur n'arrête plus la file ; le morceau en échec est mémorisé et la lecture continue sur le morceau suivant non défaillant (sans boucle infinie ; arrêt propre si tout échoue ; toute action explicite de l'utilisateur réinitialise). Vérifié sur émulateur : MP3 supprimé → message, erreur `ERROR_CODE_IO_FILE_NOT_FOUND`, lecture du morceau suivant.
- **Fondu de changement de plan DSP** (`EngineCore`) : 4 ms de fondu sortant, application du nouveau plan à zéro, remise à zéro de l'avance du limiteur (64 trames), 4 ms de fondu entrant ; aucun clic aux changements de mode / bypass / A/B. Pas maximal sur sinusoïde : 0,01–0,02 FS contre 0,07–0,19 FS sans fondu. Sans allocation sur le thread audio.
- Tests de régression `V051RegressionTest` (7) : session 120 s, 40 cycles reset/seek/format, flush pause-reprise, A/B rapides + égalisé, fondu de plan, empilement DSP extrême + limiteur, confiance SMART. `PlaybackErrorPolicyTest` (7).

### Modifié

- **Media3 1.5.1 → 1.9.3** (Apache-2.0, dernière stable compatible `compileSdk 35` ; 1.10+ exigent `compileSdk 36`) : index/seek MP3, `AudioProcessor` conscient du seek, correctifs session/notification et récupération d'erreur ; migrations `onFlush(StreamMetadata)` et `setEnableAudioOutputPlaybackParameters(false)` ; aucune dépendance supplémentaire.
- **SMART** : la confiance de tempo est réduite (×0,35) pour une voix seule sans énergie basse ; voix 180,07 BPM → 0,25 et acoustique 179,90 → 0,34 (BPM masqué) ; électronique 128,02 / 0,74 et basses 100,02 / 0,74 inchangés.
- **A/B** : le chemin ORIGINAL transmet désormais `abLoudnessMatch` (A/B égalisé conservé en A) ; A bit-exact aligné 64 trames, un seul flux, bascule en fondu court.
- `NOTICE`, `docs/MUSIC_PLAYER.md`, `README.md` mis à jour.

### Validation

- **Vérifié** : 245 tests JVM ; lint 0 erreur ; APK Release signé v2, zipalign OK ; émulateur Android 15 : import SAF du MP3 de référence CC0 (3:30, métadonnées + pochette, `c2.android.mp3.decoder`, 44 100 Hz → DSP 48 kHz), lecture, seek, pause/reprise, avance de file, fin de file, A/B (Studio ORIGINAL ↔ TRAITÉ, A/B égalisé), 8D→360 en lecture, lecture en arrière-plan, écran éteint, notification, touches média, appel entrant simulé (pause sur perte de focus, reprise), fichier supprimé → piste suivante, SMART sur PCM réel, 0 crash.
- **Non vérifié** : 15 tests d'écoute sur appareil physique (émulateur sans audio) ; piste YouTube fournie (anti-robot + droits tiers, non utilisée) ; mesures Pixel 6a (CPU, batterie, latence, underruns, thermique, WebView) ; casque/Bluetooth et débranchement ; appels réels ; écran verrouillé réel. Détail : `docs/releases/v0.5.1-alpha01.md`.

### Limites

- Pas de Pixel 6a physique : les mesures de performance et l'écoute réelle restent en attente ; les chiffres émulateur (CPU ≈ 48–71 % d'un cœur, RSS ≈ 267 Mo) ne sont pas représentatifs.
- L'illustration de la notification (URI `file://` du stockage privé) n'est pas lisible par SystemUI (journal ENOENT) ; la pochette s'affiche dans l'application (problème cosmétique préexistant).
- SMART : ambiguïté d'octave réduite (BPM masqué) sans être résolue ; traitement des applications tierces toujours non supporté.

## [0.5.0-alpha01] - 2026-12-26

**REAL MUSIC PLAYBACK, DSP QUALITY AND PERFORMANCE.** APK **Release signé** : `SonicSphere.apk`, `27 124 937` octets, SHA-256 `79b49781a320d2c1597c3a54415045363f3ed995e80eda491a7c8288de20d03f`. **231 tests JVM réussis, 0 échec, 0 ignoré** ; lint 0 erreur (14 avertissements). Voir `docs/releases/v0.5.0-alpha01.md`, `docs/MUSIC_PLAYER.md`, `docs/DSP_MUSIC_VALIDATION_V05.md` et `docs/OPEN_SOURCE_RESEARCH_V05.md`.

### Ajouté

- **Lecteur de musique local** (`core/music`, `music`, `ui/MusicSheet.kt`) : import multi-fichiers SAF **sans copie** (URI + permission persistable), métadonnées réelles et pochettes, bibliothèque (tri Titre/Artiste/Album/Durée/Récents/Ajoutés, recherche), file d'attente (ajouter/retirer/vider), play/pause/précédent/suivant/seek/progression, répétition (non/fichier/morceau), aléa, suppression, persistance JSON de la bibliothèque et de la session. Panneau Compose dans la fenêtre existante + mini-lecteur injecté sur `home.html` ; aucune nouvelle page HTML/activité.
- **Chaîne audio réelle** : Media3 ExoPlayer 1.5.1 + Media3 Session 1.5.1 (Apache-2.0, seule nouvelle dépendance) → `DspAudioProcessor` (`BaseAudioProcessor`) → `PcmDspStage` (rééchantillonnage sinc 48 taps vers 48 kHz stéréo, analyse SMART pré-DSP) → `EngineCore` → PCM 16 bits 48 kHz stéréo. Tous les effets existants restent appliqués à la musique.
- **Lecture en arrière-plan** : `MusicService` (`MediaSessionService`, service de premier plan `mediaPlayback`, permission `WAKE_LOCK`), notification média (canal `sonic_music`, id 4102, actions précédent/lecture-pause/suivant), MediaSession, focus audio, pause au débranchement casque/Bluetooth, demande `POST_NOTIFICATIONS`.
- **A/B fiable** : A = PCM décodé bit-exact retardé de 64 trames (alignement sur l'avance du limiteur de B), un seul flux, bascule en fondu court ; **mode séparé « A/B égalisé »** (RMS apparié, correction `sqrt` du ratio de puissances, écart ≤ 0,27 dB).
- **SMART sur PCM réel** : analyse du PCM décodé (FFT 10 bandes, flux, onsets interpolés au sous-hop, tempo raffiné par cohérence de phase, silence/faible/écrêtage, confiance) ; BPM affiché seulement si confiance ≥ 0,60 ; réglages manuels non écrasés.
- **Performance** : WebView 30 FPS en lecture / 8 au repos / 0 en arrière-plan, `applyState` dédupliqué, `applyAudio` ≤ 15 Hz, dessin sans `shadowBlur`, qualité adaptative ; chemin audio sans allocation.
- **Tests** : 32 nouveaux tests (`RealMusicDspTest` 9, `MusicDspPipelineTest` 8, `MusicLibraryTest` 9, `PlaybackQueueTest` 6) + 7 pistes WAV originales de test (CC0, `tools/gen_test_music.py`) ; rapport de mesures généré par les tests.
- **Docs** : `docs/MUSIC_PLAYER.md`, `docs/DSP_MUSIC_VALIDATION_V05.md`, `docs/OPEN_SOURCE_RESEARCH_V05.md`, `docs/releases/v0.5.0-alpha01.md`, captures `docs/screenshots/v05_*.png` ; `NOTICE` mis à jour (Media3 Apache-2.0, pistes de test CC0).

### Corrigé

- Loudness-match A/B : gain = racine carrée du ratio de puissances (avant : ratio de puissances, sur-atténuation).
- SMART : tempo raffiné par interpolation parabolique du pic de flux et cohérence de phase (128,02 BPM mesuré au lieu de valeurs instables) ; orchestral sans pulsation masqué (confiance 0,27).
- Libellé du format : « 2 canaux » (pluriel correct).
- Lint Media3 : annotations `@OptIn(UnstableApi::class)` (0 erreur).

### Limites

- Pas d'appareil physique (Pixel 6a) : latence, écoute au casque, batterie réelle, boutons casque/Bluetooth, écran verrouillé et interruptions ne sont pas mesurés ; émulateur sans sortie audio.
- Traitement de Musicolet / audio système : toujours non supporté par les API publiques Android.
- SMART : ambiguïté d'octave possible (acoustique 179,90 au lieu de 90), rythme syllabique d'une voix vu comme tempo.

## [0.4.0-alpha01] - 2026-12-26

**Interface HTML Plasma intégrée + audit moteur audio.** APK **Release signé** : `SonicSphere.apk`, `21 031 070` octets, SHA-256 `801babfdccc7735cd6662e7d56f9b848ef8c67064e525f2965f33dfb18d8c1bd`. **199 tests JVM réussis, 0 échec** ; lint 0 erreur (11 avertissements). Voir `docs/releases/v0.4.0-alpha01.md` et `docs/PLASMA_INTERFACE.md`.

### Ajouté

- **7 pages HTML fournies** intégrées telles quelles dans **un seul WebView** (une seule activité, une seule fenêtre) : `home.html`, `modes.html`, `studio.html`, `presets.html`, `visualizer.html`, `settings.html`, `widget.html` ; sources verbatim dans `docs/plasma-html-source/`. Tailwind et les polices sont vendorisés (fonctionnement hors-ligne, aucune permission `INTERNET`).
- **Pont `bridge.js` + `PlasmaBridge`** : état réel poussé par `window.Sonic.applyState`, mesures réelles (~15 Hz : spectre 48 bandes, RMS, peak, onset) par `window.Sonic.applyAudio` ; canvas pilotés par le signal réel ; valeurs codées en dur (124 BPM, 60 FPS, +6 dB, 78 %, 92 %, cartes fictives) remplacées par l'état du moteur.
- **Mappings réels** : Power → lecture + bypass ; 3D/4D/8D/16D/360 → modes réels ; Bass/Clarity/Space → couches DSP réelles ; PRESET → 4 profils audio réels ; SMART → start/stop ; EQ 5 bandes → EQ 10 bandes ; Sub-Harmonic Bass, Vocal Clarity, Spatial Widener, Tube Warmth (tilt EQ chaud) ; A/B → bypass ; presets réels ; CUSTOM SAVED reconstruit depuis les profils ; visualiseur → 4 rendus + `setDefaultVisualizer` ; langue/thème/couleurs/bascules persistés.
- **Tiroir « Outils Sonic Sphere »** (appui long sur le logo) : lecture, widget HTML, et accès aux écrans Compose v0.3 dans la même fenêtre.
- **Moteur** : analyseur de flux toujours actif en lecture (tempo/onsets réels pour tous les modes) ; `HubState` enrichi ; `setQuickTone`, `applyStudioUi`, `adjustStudioEq`, `toggleStudioDsp`, `setUiPref`, `applyPresetById`, `cycleHomePreset`, `savePresetQuick` ; détection casque Bluetooth optionnelle → `HEADPHONE_ADAPT`.
- **Recherche OSS** `docs/OPEN_SOURCE_RESEARCH_V04.md` : Eigentone GPL-3.0 = étude seule ; fxdsp = `kdrag0n/fxdsp` MIT ; MWEngine MIT ; aucune nouvelle dépendance.
- **Tests** : `DspProofTest` (8 tests mesurés : EQ, basses, clarté, tilt chaud, widener, bypass bit-à-bit, non-clipping + silence, 5 modes spatiaux distincts + mouvement 8D) et `PlasmaControlTest` (6 tests : modes, profils, visuels, navigation, EQ, pas de débordement).

### Corrigé / amélioré

- Plus de BPM ni de « BEAT SYNC ACTIVE » inventés : l'en-tête affiche `STANDBY`, `LIVE`, `BEAT SYNC` ou `BYPASS` et le BPM seulement si la confiance du tempo est suffisante.
- Le wavelet du visualiseur affiche le FPS réellement mesuré.
- L'appui long du logo est détecté dans la page (le bouton retour des Paramètres n'est plus masqué).

### Limites

- Aucun appareil physique : Musicolet, casques Bluetooth, latence/CPU réels non testés ; AudioPlaybackCapture = copie uniquement ; pas d'effet système global ni d'effet sur la session d'une app tierce.

## [0.3.0-alpha01] - 2026-12-25

**Expansion majeure.** APK **Release signé** (schéma v2) : `SonicSphere.apk`, `19 379 414` octets, SHA-256 `6da7daa11141f749f8c1418a534eb050962c9e533bb23c980a0c8f51066ef9cf`. 185 tests JVM réussis, 0 échec. Voir `docs/releases/v0.3.0-alpha01.md` et le rapport final.

### Ajouté

- **Sonic Core** : écran d'accueil recentré sur une sphère noire liquide réactive au flux réel (spectre 48 bandes, basses, médiums, aigus, niveau de sortie, sources spatiales), flare au changement de mode/profil, mode détaillé / léger / désactivé, adaptation automatique si une image dépasse ~42 ms.
- **6 visualiseurs** : Sonic Core, Waveform (forme d'onde réelle décimée publiée par `EngineCore.copyWaveform`), Spectrum, Particle Field, Orbital, Neural ; sélection, visualiseur par défaut, mode de rendu.
- **Navigation 7 onglets** : Accueil, Modes, Studio, Préréglages, Appareils, Visualiseur, Paramètres ; écrans secondaires MIX, SMART, Diagnostic, Découvrir, Guide.
- **Studio** (`core/studio/StudioPreset.kt`, `StudioScreen`) : EQ graphique 10 bandes ±9 dB avec 7 préréglages et réinitialisation, Bass Engine (Boost / Enhancement / Adaptive, intensité, profondeur, harmoniques), Clarté (Voix, Dialogues), comparaison A/B persistante, sauvegarde en profil.
- **10 profils audio** (`ap_music` … `ap_neutral`) : Music, Cinema, Gaming, Podcast, Classical, Electronic, Rock, Acoustic, Night, Neutral.
- **Head Tracking** (`core/spatial/HeadTracking.kt`, `audio/SensorHeadTracker.kt`, écran Appareils) : processeur JVM testé (zone morte, sensibilité 0,3–2,5×, lissage 90 ms, bornes ±75°/±35°, recentrage, wrap ±180°), source Android par vecteur de rotation (rotation monde yaw/pitch, repli sans magnétomètre), capteur actif seulement pendant la lecture, application au moteur (`setHeadPose` : azimut des sources spatiales, élévation, rotation Ambisonics). Méthodes caméra et périphérique natif listées **indisponibles**.
- **Aide intégrée** : `core/help/HelpContent.kt` (14 fiches à 7 champs, 5 étapes de découverte), écrans Découvrir et Guide, tutoriel de première utilisation rejouable.
- **Personnalisation** : 4 thèmes d'accent dynamiques (`AccentTheme`), visualiseur par défaut, réinitialisation des paramètres (profils et empreintes A/B conservés).
- **Documentation** : `docs/OPEN_SOURCE_RESEARCH.md`, `docs/releases/v0.3.0-alpha01.md`, README refondu.

### Corrigé / amélioré

- `EngineCore` : export sans allocation d'une forme d'onde décimée (256 points, ~800 Hz) et pose d'orientation appliquée sans recompiler le plan ; le bypass vrai reste inchangé.
- Overlay : vérifié sur émulateur Android 15 (panneau, Pause, MIX, SMART, ✕, glissement, position mémorisée, masquage 1 min, retour dans l'app, 75 s en arrière-plan). **Corrigé** : le retrait de la permission « Afficher par-dessus les autres applications » pendant l'utilisation ferme maintenant proprement l'overlay et remet le réglage à l'arrêt (écoute de l'AppOp `SYSTEM_ALERT_WINDOW`) ; le bouton retour système ramène à l'Accueil depuis les écrans secondaires et les autres onglets.
- **Correctifs d'audit (26/12/2026)** : session Studio possédée et sauvegardée automatiquement par `EngineHub` (`studio_state`) — l'onglet Studio et l'application retrouvent les mêmes réglages (plus de désynchronisation avec le mode CUSTOM) ; la comparaison A/B mémorise et restaure aussi l'état Bypass (« Original (Bypass) », « Comparaison X (original) ») ; la tuile « Guide » de l'Accueil ouvre le Guide (et non Découvrir) ; fiche overlay du Guide corrigée (service non-foreground et limite associée) ; mode économie d'énergie reformulé ; intelligibilité des dialogues affichée en % (valeur 0–1 du moteur) ; réinitialisation des paramètres : le Studio revient aussi à Plat 0,0 tandis que profils et empreintes A/B sont conservés ; visualiseurs : plus aucune allocation de sous-tableau par image (`bandAvg`).
- Docs : affirmations de tests alignées sur les vérifications réelles ; ajout des captures Particle Field, Orbital, Neural (`docs/screenshots/v0.3/47` à `49`).
- Tests : 185 tests (dont `HeadTrackingTest`, `StudioPresetTest`, `HelpContentTest`, `EngineCoreV03Test`), incluant l'aller-retour d'encodage de la session Studio et le rejet des données invalides.

### Limites

- Suivi de tête natif et caméra non implémentés ; aucun traitement audio système global ; pas de validation sur téléphone physique ; accès rapide aux modes récents et historique des profils non implémentés (Phase 4 partielle).

## [0.2.0-alpha01] - 2026-12-25

**Alpha non validée sur appareil.** APK **Release signé** (schéma v2, non debuggable) : `SonicSphere.apk`, 19 084 498 octets, SHA-256 `5ac3b14622dfe032fc5a3ed9544d3ffb873ba5f09eb0c30e918ddd29e3eaf968`. **150 tests JVM exécutés, 148 réussis, 0 échec, 0 ignoré** ; lint 0 erreur (11 avertissements en local) ; `assembleDebug` et `assembleRelease` OK. Aucun test sur téléphone ou émulateur Android : le test physique d'installation et de lancement reste à faire. Détails : `docs/FEATURE_AUDIT.md`, `docs/releases/v0.2.0-alpha01.md`.

### Ajouté

- **Préréglages intégrés** : section « Préréglages intégrés » sur l'Accueil (Concert, Cinéma, Gaming, Focus) ; nouveau mode **Gaming** (`GAMING` : BINAURAL 75 %, TREBLE_DETAIL 50 %, COMPRESSOR 45 %, CROSSFEED 20 %, sans réverbération) ; test dédié `fourBuiltInPresetsCarryRealDspLayers`.
- **Basses adaptatives** : processeur `AdaptiveBass` (shelf 90 Hz piloté par la part d'énergie sous 120 Hz, +9 dB max, attaque 0,4 s, relâchement 0,8 s, seuil de silence), couche `ADAPTIVE_BASS` (`maxBoost`, `target`), mode **Adaptive Bass** ; tests `AdaptiveBassTest`, `AdaptiveBassEngineTest`.
- **Auto EQ** : `core/dsp/AutoEq.kt` (correction bornée ±3,5 dB par rapport à la tendance lissée du spectre, moyenne neutre), mesure de 10 bandes d'octave dans `SignalAnalyzer` (`AnalysisMetrics.bandShareDb`), bouton « Lancer Auto EQ » dans SMART et rapport dans `HubState.autoEqReport` (applique une couche Graphic EQ en mode CUSTOM) ; test `AutoEqTest`.
- **Profils casques** : 5 profils intégrés génériques (`hp_neutral`, `hp_inear`, `hp_overear`, `hp_anc`, `hp_earbuds`), filtre et badge « Casque » dans Profils ; non supprimables, duplicables.
- **Gestion des profils** : bouton « Modifier » (charge le profil dans l'éditeur de couches Modes), remplacement d'un profil personnel lors de « Enregistrer l'état actuel », export de tous les profils personnels, import d'un profil seul ou d'un export complet (`importProfilesJson`, `exportAllProfiles`).
- **Persistance étendue** : couches CUSTOM (enregistrées à chaque édition), configuration MIX et configuration SMART encodées en JSON versionné (`ProfileCodec.encodeLayers/encodeMix/encodeSmart`) et restaurées au démarrage.
- **Distribution** : configuration de signature de release dans `app/build.gradle.kts` (variables `RELEASE_KEYSTORE_FILE`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` ou `keystore.properties` ignoré ; repli non signé), version `0.2.0-alpha01` (versionCode 2), workflow `Android CI` étendu à `assembleRelease` et à l'artefact d'APK release, nouveau workflow `Android Release` (tag `v*` → build signé → release GitHub avec `SonicSphere.apk`), README avec téléchargement en tête (lien stable `/releases/latest/download/SonicSphere.apk`, badge de version, installation), `docs/FEATURE_AUDIT.md`, notes de release.

### Corrigé

- Persistance : les couches CUSTOM, la configuration MIX et la configuration SMART étaient perdues au redémarrage ; elles sont maintenant enregistrées et restaurées. Les couches CUSTOM modifiées dans l'onglet Modes (« Appliquer le profil personnalisé », « Copier en CUSTOM ») sont désormais enregistrées immédiatement (`setCustomLayers` → `saveSettings`), comme l'était déjà l'application d'un profil.
- Import de profils : un export complet est reconnu par le champ JSON `format` (et non plus par une recherche de texte) ; un profil unique dont le nom ou la description contient `sonicsphere.profile-store` n'est plus mal routé.
- Workflow `Android Release` : un déclenchement manuel (`workflow_dispatch`) construit désormais le tag demandé (`ref: inputs.tag || github.ref`) au lieu de la branche du dispatch.
- Code mort retiré : `EngineHub.addCustomLayer` (aucun appelant).
- Profils : le nom du profil actif s'affiche après « Enregistrer l'état actuel » (`activeProfileId`/`activeProfileName` mis à jour) ; l'onglet Modes sélectionne CUSTOM quand un profil CUSTOM est appliqué depuis Profils.
- Le catalogue compte désormais 29 modes et 22 types de couches ; tests et documentation mis à jour.

### Connu / non validé

- Aucun lancement sur appareil ou émulateur Android : interface, audio réel, service, overlay, widgets, capture externe non validés à l'exécution ; test physique d'installation et de lancement restant à faire.
- Suivi de tête absent (limité par Android et le matériel : aucune API standard, matériel + SDK propriétaire requis), non simulé.
- Auto EQ : équilibre le spectre joué, pas une calibration de casque mesurée. Profils casques : génériques par catégorie, Android ne donne pas le modèle.
- Signature : clé de release locale non versionnée ; workflow `Android Release` non exécuté (secrets de signature GitHub non configurés).
- APK release non minifié (R8 désactivé) : 19,1 Mo.
- Capture externe toujours en bêta ; pas de traitement audio système global ; aucune affiliation ni certification Dolby.

## [0.1.0-alpha01] - 2026-12-25

**Alpha non validée sur appareil.** Compile et testée en JVM : **135 tests unitaires, 135 réussis, 0 échec, 0 ignoré** ; lint 0 erreur (11 avertissements en local, 12 sur le runner CI) ; APK debug généré (voir `docs/SESSION_HANDOFF.md` pour les résultats d'exécution réels et le chemin de l'APK) ; aucun test sur téléphone ou émulateur Android n'a été réalisé. Numéro conservé : la revue de stabilisation n'ajoute aucune fonctionnalité (corrections et simplifications seulement). **Publiée le 25/12/2026** : dépôt GitHub public, CI verte et pré-release de test (voir la section Publication ci-dessous).

### Ajouté

- **Moteur DSP Kotlin** (`core/dsp`, `core/spatial`, `core/engine`) : filtres biquad RBJ, EQ graphique 10 bandes, tone stack 8 biquads, Bass Enhancement (shelf 90 Hz + harmoniques), compresseur à knee doux, limiteur à préécoute 64 échantillons, Loudness Balance borné, Adaptive Dynamics, réverbe 8 combs / 4 allpass, Haas, crossfeed casque, élargisseur mid/side avec graves mono et protection de corrélation.
- **Spatial** : panneur binaural « HRTF-lite » (ITD ≤ 0,68 ms, ombre de tête, absorption dans l'air, élévation), trajectoires 4D/8D/16D, Ambisonics du premier ordre (W/X/Y, ACN/SN3D, rotation, décodage binaural ou stéréo), profil Immersive 360 (Atmos-inspired, non certifié Dolby).
- **21 types de couches** combinables librement, **27 modes statiques** (Original/Bypass, 3D, 4D, 8D, 16D, Immersive 360, Binaural, Ambisonics, EQ, Bass, Treble, Vocal, Dialogue, Compressor, Limiter, Loudness, Crossfeed, Widening, Reverb, Concert, Cinema, Ambient, Focus, Night, Headphone Adapt, Adaptive, Custom).
- **Détecteur de conflits** : 11 familles de règles (cumul spatial, doublons, réverbe forte, risque de phase/mono, compression cumulée, gain cumulé, risque de saturation des basses, conflit Ambisonics, trajectoires concurrentes) avec corrections proposées à la demande.
- **MIX** : moteur d'automatisation par scènes (4 scènes par défaut), 4 tempos, courbes de transition, intensités min/max, imprévisibilité, transitions autorisées/interdites, pause, verrouillage, retour manuel, historique.
- **SMART** : analyseur local (FFT 4096, hop 2048) publiant RMS, crête, dynamique, bandes, centroïde, flux, transitoires, tempo estimé, silence, modulation syllabique, heuristique de voix, clipping, signal faible ; moteur de décision pondéré avec hystérésis, anti-oscillation, confiance, explications, verrouillage et catégories désactivables.
- **Profils** : format JSON versionné v1 (migration v0), validation stricte (bornes, types, tailles), favoris, création, duplication, renommage, suppression (profils intégrés protégés), import/export.
- **Couche Android** : `EngineHub` (état `StateFlow`, thread de contrôle 20 Hz, thread audio), `AudioService` (service de premier plan `mediaPlayback|mediaProjection`, notification avec actions), sources internes (synthé de démo 120 BPM, sinusoïde de test, WAV PCM/flottant avec rééchantillonnage), surveillance des sorties (`AudioDeviceCallback`), capture externe `AudioPlaybackCapture` (bêta), focus audio.
- **Overlay flottant** : permission `SYSTEM_ALERT_WINDOW`, bulle compacte / panneau étendu, position et repli mémorisés, bypass, MIX/SMART, favoris, intensité globale, ouverture de l'application.
- **Widgets** : compact (`SonicWidgetProvider`) et étendu (`SonicWidgetWideProvider`) en `RemoteViews`, actions directes, rafraîchissement différé et limité.
- **Interface Compose** : 8 écrans (Accueil, Modes, MIX, SMART, Profils, Visuel, Réglages, Diagnostic), thème graphite/bleu électrique/violet/cyan, visualiseur Canvas relié au moteur.
- **Documentation** : README, architecture, moteur DSP, spatial, MIX, SMART, compatibilité Android, overlay/widget, tests, build, audit open source, feuille de route, passation de session.
- **CI** : workflow GitHub Actions (tests, lint, APK debug, artefact, liste des dépendances).
- **Scripts** : `scripts/create_github_repo.sh`, `scripts/push_to_github.sh`, `scripts/build_and_test.sh`.

### Corrigé (revue de code du 25/12/2026)

- **Couche Android (jamais exécutée)** : risques de crash retirés — `startForegroundService()` toujours suivi de `startForeground()` ou `stopSelf()` (consentement de capture manquant, action inconnue, refus de `startForeground()`), démarrage des services de capture et d'overlay protégé par `try/catch`, erreur de `EngineCore.render()` traitée sur le thread audio, import WAV borné en mémoire (48 Mo et 6 M trames décodées, ≈ 125 s à 48 kHz) pour éviter les `OutOfMemoryError`, `ExternalCapture` ne mélange plus deux sessions, historiques MIX/SMART lus par l'UI sous verrou (risque de `ConcurrentModificationException`), état `overlayEnabled` synchronisé (démarrage, échec, fermeture, destruction), `scheduleAtFixedRate` remplacé par `scheduleWithFixedDelay`.
- **Cohérence d'état** : la source WAV et l'overlay ne sont plus restaurés silencieusement après un redémarrage du processus ; quitter la capture externe ou charger un WAV arrête la capture ; la décision SMART est effacée quand SMART s'arrête ; MIX et SMART repartent de la configuration réellement portée par le hub (`mixConfig`/`smartConfig` dans `HubState`) ; un profil appliqué n'affiche plus deux messages ; le visualiseur ne tourne plus en pause, en bypass ni hors écran.

### Simplifié (revue de code du 25/12/2026)

- `EngineHub` : code mort retiré (`lastMixSig`, `lastDecision`, `lastAnalyzerRms`, `lastTransientSeen`, `wavSource`, `wavData`, `KEY_STATE`, `shutdown()`, `clearMessage()`, `isSpatialDemo`), `play()`/`pausePlayback()`/`togglePlay()` factorisés, branche dupliquée de `applyProfile()` fusionnée, rafraîchissement des widgets limité aux vrais changements d'état, `onServiceDestroyed()` ne bloque plus le thread principal, `automation` en `@Volatile` (lu par le thread audio).
- `AudioService` : `ensureForeground()` simplifié, `onTaskRemoved` vide retiré, tests de version inutiles retirés (minSdk 29), canal de notification sans condition de version.
- Écrans Compose : visualiseur limité à l'écran visible et à la lecture réelle, Diagnostic sans double boucle de rafraîchissement, historique MIX/SMART en une seule boucle, `LayerEditor` sans paramètre `editable` constant, icônes AutoMirrored (0 avertissement de compilation).
- Overlay, capture, ressources : préférence d'opacité morte retirée, double sauvegarde de position retirée, `ExternalCapture.describeAvailability` en double retiré, 4 couleurs et 1 chaîne inutilisées retirées.

### Publication (25/12/2026)

- Dépôt GitHub public : [fan2grandblue-sudo/SonicSphere](https://github.com/fan2grandblue-sudo/SonicSphere) (branche par défaut `main`, licence Apache-2.0).
- CI `Android CI` exécutée sur `main` et **verte** : run [`51848391495`](https://github.com/fan2grandblue-sudo/SonicSphere/actions/runs/51848391495) (commit `bccc8df`, 135 tests / 135 réussis, lint 0 erreur / 12 avertissements, APK debug en artefact). Premier essai en échec sur `android-actions/setup-android@v3` (acceptation des licences SDK) ; corrigé en utilisant le `sdkmanager` préinstallé du runner (`ci: installe le SDK Android avec le sdkmanager du runner`).
- Tag annoté `v0.1.0-alpha01` et [pré-release](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.1.0-alpha01) (`prerelease = true`) : APK debug de test [`sonic-sphere-0.1.0-alpha01-debug-test.apk`](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/v0.1.0-alpha01/sonic-sphere-0.1.0-alpha01-debug-test.apk), 25 426 489 octets, SHA-256 `d6de8ae702cbacd46a87ea6eae68af07c78d45d21b04b95f4e4a71c5e14bdee3`, non destiné à la distribution finale.

### Connu / non validé

- Aucune exécution sur appareil Android réel ni émulateur : audio, service, overlay, widgets et écrans ne sont pas validés à l'exécution, y compris après la revue de code (corrections compilées et testées en JVM seulement).
- Latence, consommation CPU et mémoire réelles sur téléphone non mesurées.
- La capture externe reste expérimentale : écho/retard possibles avec le son original, applications sources non capturables, DRM non vérifié.
- Publication GitHub faite le 25/12/2026 : dépôt public, CI verte, tag et pré-release de test avec l'APK debug (voir la section Publication ci-dessus et `docs/SESSION_HANDOFF.md`). La release finale reste conditionnée à la validation sur appareil.
- Pas de jeu HRTF mesuré (SOFA) : modèle binaural générique.
