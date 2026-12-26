# Audit fonctionnel — Sonic Sphere 0.2.0-alpha01 (25/12/2026)

> **Mise à jour 26/12/2026 — v0.6.0-alpha01 (mission « product completion »)** : ce document décrit
> l'audit historique v0.2. L'audit complet et à jour (classement par fonctionnalité, écarts P0/P1/P2,
> corrections, limites, validation) se trouve dans **[docs/PRODUCT_AUDIT_V06.md](PRODUCT_AUDIT_V06.md)**.
> Résumé v0.6.0 : A/B et couches rapides (Bass/Clarity/Space) désormais appliqués aussi en SMART et
> MIX (`AutomationStack`) ; reset SMART sûr pour le thread audio (`resetAnalysis`) ; libellés
> SMART/MIX réels dans l'interface Plasma ; barre musique toujours visible sur l'accueil (état vide
> « Importer de la musique ») ; bouton Paramètres des pages Modes/Studio/Presets/Visualiseur routé
> vers `settings.html` par `bridge.js` (aucune page HTML modifiée) ; après la fin de la file,
> Lecture relance depuis le premier morceau (`MusicSnapshot.isActive`) ; statut du widget avec le
> titre réellement lu ; version `0.6.0-alpha01` (versionCode 8) ; 259 tests JVM / 29 suites,
> 0 échec ; lint 0 erreur (14 avertissements). Écoute réelle et appareil physique : **non vérifiés**.


Objectif : vérifier chaque fonctionnalité demandée contre le code réel, corriger les oublis réalisables sans casser l'architecture existante, produire un APK Release installable et le publier sur GitHub.

Méthode : lecture du code (`core/`, `service/`, `overlay/`, `widget/`, `ui/`), exécution des tests JVM, `lintDebug`, `assembleDebug`, `assembleRelease`, inspection statique de l'APK (`aapt`, `apksigner`, `zipalign`, `sha256sum`). **Aucun appareil ni émulateur Android n'était disponible** : toute fonction Android n'est donc pas validée à l'exécution.

Statuts : **FONCTIONNELLE (JVM)** = code présent, relié au moteur et couvert par des tests automatisés exécutés ; **PARTIELLE** ; **VISUELLE SEULEMENT** ; **ABSENTE** ; **LIMITÉE PAR ANDROID / LE MATÉRIEL** ; **NON VALIDÉE SUR APPAREIL** (s'applique à toute l'interface et aux composants Android).

## 1. Audit des fonctionnalités demandées

| Fonctionnalité | Avant cet audit | Preuve / constat | Après cet audit |
|---|---|---|---|
| 3D (SPATIAL_3D) | FONCTIONNELLE (JVM) | `SpatialUnit` (pan + ITD + ombre de tête + crossfeed) ; `ModeDistinctnessTest` | Inchangée, non validée sur appareil |
| 4D (ORBIT_4D) | FONCTIONNELLE (JVM) | Trajectoire orbitale lente ; variance de balance L/R mesurée > 3D | Inchangée |
| 8D (ORBIT_8D) | FONCTIONNELLE (JVM) | Orbite 0,18 Hz, réverbération, synchro rythmique facultative | Inchangée |
| 16D (LAYER_16D) | FONCTIONNELLE (JVM) | 4 couches spatiales indépendantes ; distinctivité 8D/16D mesurée | Inchangé |
| Immersive inspiré Atmos | FONCTIONNELLE (JVM) | `ImmersiveUnit` 3 bandes + réflexions ; disclaimer non certifié Dolby testé | Inchangé, **aucune revendication Dolby** |
| Intensité de chaque effet | FONCTIONNELLE (JVM) | `mix` 0–100 % par couche, gain −12…+12 dB, intensité globale 0–150 %, testée (`paramsFor`, `EngineCoreTest`) | Inchangée |
| Transitions progressives entre effets | FONCTIONNELLE (JVM) | Lissage des paramètres (`SmoothParam`, `smoothingCoeff`), crossfades de scènes MIX (`MixEngineTest`), fondu de bypass ~4 ms (`EngineCoreTest`) | Inchangée |
| Combiner plusieurs effets | FONCTIONNELLE (JVM) | Mode CUSTOM + scènes MIX : jusqu'à 4 couches spatiales parallèles + chaînes tonale/espace/stéréo/dynamique ; `ConflictDetector` signale les cumuls | Inchangée |
| **Préréglage Concert** | FONCTIONNELLE (JVM) | Mode `CONCERT` : SPATIAL_3D, REVERB, STEREO_WIDENING, VOCAL_CLARITY ; profil intégré | Accès direct ajouté sur l'Accueil + test dédié |
| **Préréglage Cinéma** | FONCTIONNELLE (JVM) | Mode `CINEMA` : SPATIAL_3D, IMMERSIVE, DIALOGUE, COMPRESSOR, REVERB | Accès direct ajouté + test dédié |
| **Préréglage Gaming** | **ABSENTE** | Aucun mode ni profil « Gaming » | **AJOUTÉE** : mode `GAMING` (BINAURAL 75 %, TREBLE_DETAIL 50 %, COMPRESSOR 45 %, CROSSFEED 20 %, sans réverbération), profil intégré, accès Accueil, test dédié |
| **Préréglage Focus** | FONCTIONNELLE (JVM) | Mode `FOCUS` : VOCAL_CLARITY, COMPRESSOR, CROSSFEED, aucune modulation | Accès direct ajouté + test dédié |
| Créer un profil personnalisé | FONCTIONNELLE (JVM) | Profils : « Enregistrer l'état actuel » ; Modes : « Enregistrer en profil » | Inchangé |
| Modifier un profil | **PARTIELLE** | Seule la création d'un nouveau profil était proposée ; aucun moyen de mettre à jour un profil existant depuis l'interface | **AMÉLIORÉE** : bouton « Modifier » sur les profils personnels (charge le profil dans l'éditeur Modes) + option « Mettre à jour/Remplacer » dans « Enregistrer l'état actuel » |
| Renommer un profil | FONCTIONNELLE (JVM) | `ProfileStore.rename` + dialogue ; testé | Inchangé |
| Supprimer avec confirmation | FONCTIONNELLE (JVM) | Dialogue de confirmation ; profils intégrés protégés (`delete` renvoie false) | Inchangé |
| Sauvegarder les paramètres | FONCTIONNELLE (JVM) | `saveAsProfile`, bornes validées, testé | Inchangé |
| Restaurer un profil | FONCTIONNELLE (JVM) | `applyProfile` (couches, intensité, gain, MIX/SMART du profil) | Corrigé : le nom du profil actif s'affiche ; Modes suit un profil CUSTOM appliqué |
| Exporter / importer | FONCTIONNELLE (JVM) | Export/import d'un profil (JSON v1, migration v0, validation) | **COMPLÉTÉ** : export de tous les profils personnels + import d'un profil seul ou d'un export complet ; routage par le champ JSON `format` (corrigé en revue finale) |
| Conserver les réglages après fermeture/redémarrage | **PARTIELLE** | Profils persistés, mais les couches CUSTOM, la config MIX et la config SMART étaient perdues au redémarrage | **CORRIGÉ** : persistance JSON des couches CUSTOM (enregistrées à chaque édition : `setCustomLayers`, application de profil, copie, Auto EQ), de `MixConfig` et de `SmartConfig` (codec testé) ; redémarrage réel non testable sans appareil |
| **MIX** | FONCTIONNELLE (JVM) | `MixEngine` : scènes, tempo, imprévisibilité, transitions progressives (linéaire, puissance constante, S), anti-oscillation (durée minimale, verrouillage, pause, retour manuel) ; `MixEngineTest` | Inchangé ; config désormais persistée |
| **SMART** | FONCTIONNELLE (JVM) | `SignalAnalyzer` + `SmartEngine` : mesures, règles pondérées, explication (« reason »), confiance, hystérésis, anti-oscillation (durée de maintien, bonus après 3 bascules), verrouillage ; `SmartScreen` affiche décision et mesures ; `SmartEngineTest` | Inchangé ; config persistée ; mesures 10 bandes ajoutées pour Auto EQ |
| **Auto EQ** | **ABSENTE** | Aucun algorithme ni interface | **AJOUTÉE** : `AutoEq` (correction bornée ±3,5 dB par rapport à la tendance lissée du spectre) + mesure 10 bandes dans `SignalAnalyzer` + bouton « Lancer Auto EQ » dans SMART qui écrit une couche Graphic EQ en mode CUSTOM ; tests `AutoEqTest` ; UI non validée sur appareil |
| **Profils de casques** | **ABSENTS** | Seul le mode générique `HEADPHONE_ADAPT` (selon le type de sortie) existait | **AJOUTÉS** : 5 profils intégrés génériques (`hp_neutral`, `hp_inear`, `hp_overear`, `hp_anc`, `hp_earbuds`), filtre « Casques » ; Android ne donne pas le modèle : profils de catégorie, pas courbes mesurées |
| **Basses adaptatives** | **ABSENTES** | Renfort de basses fixe (`BASS_ENHANCE`) et Adaptive Audio (gain large bande) uniquement | **AJOUTÉES** : processeur `AdaptiveBass` (shelf 90 Hz piloté par la part d'énergie < 120 Hz, +9 dB max, 0,4 s / 0,8 s), couche `ADAPTIVE_BASS`, mode « Adaptive Bass » ; tests processeur + moteur |
| Suivi de tête (head tracking) | **LIMITÉ PAR ANDROID / LE MATÉRIEL** | Aucune API Android standard n'expose l'orientation d'un casque à suivi de tête (matériel + SDK propriétaire requis) ; aucun capteur du téléphone ne mesure la tête de l'auditeur | Non simulé, documenté honnêtement (README, limites) |
| Visualiseur audio 3D | PARTIELLE, non validée sur appareil | `VisualizerScreen` : Canvas 2D avec sphère, positions réelles des sources (`LayerVis`), spectre FFT du moteur | Inchangé |
| Comparaison A/B original / traité | FONCTIONNELLE (JVM) | Bypass vrai (`EngineCoreTest`) avec fondu court ; bouton Accueil/Diagnostic, notification, overlay, widgets | Inchangé |
| Widget Android | Implémenté, non validé sur appareil | 2 widgets `RemoteViews` (compact 2×1, étendu 4×2), actions | Inchangé |
| Commandes flottantes | Implémenté, non validé sur appareil | `OverlayService` (bulle + panneau, permission `SYSTEM_ALERT_WINDOW`) | Inchangé |

## 2. Corrections et ajouts (Phase 2)

- **Préréglages** : ajout du mode `GAMING` (`core/modes/Modes.kt`) ; les quatre préréglages Concert, Cinéma, Gaming, Focus sont accessibles en un toucher sur l'Accueil (`ui/HomeScreen.kt`) et couverts par `ModeCatalogTest.fourBuiltInPresetsCarryRealDspLayers` et les tests de distinctivité.
- **Basses adaptatives** : `core/dsp/Dynamics.kt` (`AdaptiveBass`), `core/engine/Model.kt` (`ADAPTIVE_BASS` + paramètres `maxBoost`, `target`), `core/engine/EngineCore.kt` (compilation + étage tonal), `core/modes/Modes.kt` (mode `ADAPTIVE_BASS`), `core/engine/Conflicts.kt` (type singleton).
- **Auto EQ** : `core/dsp/AutoEq.kt`, `core/smart/SmartEngine.kt` (`AnalysisMetrics.bandShareDb`, mesure des 10 bandes d'octave), `service/EngineHub.kt` (`runAutoEq`, `finishAutoEq`, analyse du signal avant DSP), `ui/SmartScreen.kt` (carte Auto EQ + rapport).
- **Profils casques** : `core/profiles/ProfileStore.kt` (`headphoneProfiles()`), `ui/ProfilesScreen.kt` (filtre et badge « Casque »).
- **Profils** : `ui/ProfilesScreen.kt` (« Modifier », remplacement d'un profil, export complet, import complet), `service/EngineHub.kt` (`exportAllProfiles`, `importProfilesJson`), `ui/ModesScreen.kt` (suivi d'un profil CUSTOM appliqué).
- **Persistance** : `core/profiles/Profiles.kt` (`encodeLayers/decodeLayers`, `encodeMix/decodeMixStored`, `encodeSmart/decodeSmartStored`), `service/EngineHub.kt` (`loadSettings`/`saveSettings` : couches CUSTOM, config MIX, config SMART ; `setCustomLayers`, `applyProfile`, `saveCurrentProfile` et `finishAutoEq` appellent `saveSettings`).
- **Distribution** : `app/build.gradle.kts` (version `0.2.0-alpha01` / versionCode 2, configuration de signature de release depuis `keystore.properties` ignoré ou variables d'environnement), `.github/workflows/android-ci.yml` (APK release + artefact), `.github/workflows/android-release.yml` (release signée sur tag), README, notes de version.
- **Revue finale (auditeur, une passe)** : `setCustomLayers` enregistre immédiatement les couches CUSTOM (`saveSettings`) ; `importProfilesJson` reconnaît un export complet par le champ JSON `format` ; `android-release.yml` construit le tag demandé en `workflow_dispatch` (`ref: inputs.tag || github.ref`) ; code mort `addCustomLayer` supprimé. **APK release reconstruit** après ces correctifs (même version, même clé) : 19 084 498 octets, SHA-256 `5ac3b146…f968`, 148 tests et lint re-exécutés. Remarques de structure laissées en dette technique : taille d'`EngineHub`, liste des préréglages de l'Accueil dupliquée depuis `Modes.all`.

## 3. Validation (Phase 5)

| Vérification | Résultat |
|---|---|
| `./gradlew testDebugUnitTest` | **148 tests, 148 réussis, 0 échec, 0 ignoré** (15 classes, 6,2 s) ; ré-exécutés après la revue finale |
| `./gradlew lintDebug` | **0 erreur**, 11 avertissements, 3 informations (rapport HTML/XML) |
| `./gradlew assembleDebug` | OK — `app-debug.apk`, 25 475 641 octets |
| `./gradlew assembleRelease` (avec clé locale) | OK — `app-release.apk` signé, 19 084 498 octets (reconstruit après la revue finale) |
| `assembleRelease` sans clé | Préparé (repli non signé) ; vérifié par la CI sans secrets |
| Nom / taille | `SonicSphere.apk` (asset de release) / 19 084 498 octets |
| Package / version | `com.sonicsphere`, versionName `0.2.0-alpha01`, versionCode 2 |
| Activité de lancement | `com.sonicsphere.ui.MainActivity` (`MAIN` + `LAUNCHER`), label « Sonic Sphere », icône `@drawable/ic_launcher` |
| Compatibilité | minSdk 29 (Android 10), targetSdk 35 (Android 15), compileSdk 35 |
| Permissions | `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `FOREGROUND_SERVICE_MEDIA_PROJECTION`, `POST_NOTIFICATIONS`, `RECORD_AUDIO`, `SYSTEM_ALERT_WINDOW` — aucune permission réseau |
| Signature | Schéma APK v2 vérifié (`apksigner verify`), RSA 4096, `CN=Sonic Sphere, OU=Android Release, O=Sonic Sphere, C=FR`, empreinte certificat SHA-256 `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7` |
| `zipalign` | OK (alignement 4 octets) |
| Drapeau `debuggable` | Absent du manifeste de release (non debuggable) |
| SHA-256 APK | `5ac3b14622dfe032fc5a3ed9544d3ffb873ba5f09eb0c30e918ddd29e3eaf968` |
| Installation et lancement réels | **NON EFFECTUÉS** — aucun appareil ni émulateur Android disponible ; test physique restant à faire |
| CI `Android CI` | Tests, lint, APK debug, APK release et artefacts exécutés sur GitHub (onglet Actions ; dernier run vert sur le commit de tête de `main`) |
| Release GitHub | `v0.2.0-alpha01` avec `SonicSphere.apk` et `SonicSphere.apk.sha256` (assets remplacés par l'APK reconstruit, digest GitHub `sha256:5ac3b146…f968`) ; lien stable `/releases/latest/download/SonicSphere.apk` vérifié après remplacement (302 → 200, hash identique) |
| Téléchargement depuis le README | Lien en tête du README → URL stable → APK téléchargé et SHA-256 comparé |

## 4. Limites restantes

- **Aucun test sur téléphone ou émulateur** : démarrage, audio réel, service, overlay, widgets, captation, interface ne sont pas validés à l'exécution ; le test physique d'installation et de lancement reste à faire.
- **Suivi de tête** : impossible avec les API Android standard ; nécessite un matériel et un SDK propriétaire.
- **HRTF** : modèle générique « HRTF-lite », pas de jeu de mesures SOFA.
- **Auto EQ** : équilibre le spectre du signal joué (correction bornée ±3,5 dB) ; ce n'est pas une calibration de casque mesurée et il ne crée pas de fréquences absentes.
- **Profils casques** : génériques par catégorie ; Android ne communique pas le modèle exact du casque.
- **Signature** : la clé de release est locale et non versionnée. Pour publier des mises à jour automatiques, ajouter les 4 secrets GitHub (`RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`) ; le workflow `Android Release` n'a donc pas pu être exécuté dans cet environnement. Sans la même clé, une mise à jour exige une désinstallation préalable.
- **APK release non minifié** (R8 désactivé) : 19,1 Mo.
- **Capture externe** : bêta, écho/latence possibles, applications non capturables, pas de traitement système global.
- **Avertissements** : lint 11 avertissements en local (non bloquants ; le runner CI peut en ajouter un, `OldTargetApi`) ; Node.js 20 déprécié pour certaines actions CI.
- **Dolby** : aucune affiliation ni certification ; « Immersive 360 (Atmos-inspired) » ne décode pas Dolby Atmos.

## 5. Mise à jour 0.3.0-alpha01 — audit et validation (25/12/2026 ; correctifs et re-validation le 26/12/2026)

Les constats ci-dessus décrivent l'audit 0.2.0-alpha01 (conservé pour l'historique). Pour 0.3.0-alpha01 :

| Fonctionnalité v0.3 | Statut réel | Preuve |
|---|---|---|
| Sonic Core + 5 autres visualiseurs (Waveform, Spectrum, Particle Field, Orbital, Neural) | **TESTÉE SUR ÉMULATEUR** (6 rendus vus, données réelles) | `SonicCoreView` alimenté par `EngineCore` (spectre 48 bandes, `copyWaveform`, sources) ; captures `37_home_playing`, `38_visualizer_waveform`, `39_visualizer_spectrum`, `47_visualizer_particles`, `48_visualizer_orbital`, `49_visualizer_neural` ; JVM : `EngineCoreV03Test` (forme d'onde sans allocation, `setHeadPose`) ; plus d'allocation de sous-tableau par image (`bandAvg`) ; fluidité téléphone non mesurée |
| Studio : EQ graphique 10 bandes, Bass Engine, Clarté, A/B, sauvegarde | **TESTÉE JVM + ÉMULATEUR** | `StudioPresetTest` (dont encodage/décodage de session) ; sur émulateur : préréglage Basses affiché, « Appliquer au moteur » → mode CUSTOM + couche Graphic EQ, A/B « Mémoriser A » → « Écouter A » ; **après correctif d'audit** : bandes toujours présentes après changement d'onglet et après fermeture forcée + relance ; A/B avec Bypass : « Écouter B » restaure « Bypass actif » et « Comparaison B (original) » ; réinitialisation → Studio « Plat » 0,0 |
| 10 profils audio (Music…Neutral) | **TESTÉE JVM** | `ProfilesTest` (48 profils, formules DSP, `audioProfiles`) ; liste dans Préréglages sur émulateur |
| Head Tracking : activation, méthode, sensibilité, recentrage, compatibilité | **TESTÉE SUR ÉMULATEUR (approximation capteurs)** | `HeadTrackingTest` (zone morte, lissage, bornes, recentrage, wrap, méthodes) ; émulateur : Rotation Vector actif 50 Hz, lacet +1,7°/tangage −24,8° après injection capteurs, recentrage 0,0°, capteur arrêté en pause |
| Head Tracking natif / caméra | **NON RÉALISABLE ICI** | Aucun protocole standard ni API Android ; listés « Indisponible » dans Appareils, caméra jamais ouverte |
| Découvrir, Guide 14 fiches, tutoriel | **TESTÉE JVM + ÉMULATEUR (écrans ouverts)** | `HelpContentTest` (14 fiches, 7 champs) ; Guide ouvert depuis la tuile « Guide » de l'Accueil, Découvrir et Diagnostic ouverts depuis Paramètres, tutoriel au premier lancement ; contenu des 14 fiches non relu fiche par fiche à l'écran |
| Accents, visualiseur par défaut, réinitialisation, éco énergie | **TESTÉE SUR ÉMULATEUR** (accent Cyan puis retour ; réinitialisation) / JVM | `SettingsScreen`, `AccentTheme` ; capture `36_settings_cyan` ; après correctif : réinitialisation → Studio Plat 0,0, A/B conservés |
| MIX / SMART (écrans, combinaisons, explications) | **TESTÉE JVM + ÉMULATEUR (automatisation réelle)** | `MixEngineTest`, `SmartEngineTest`, `EngineCoreV03Test` ; émulateur : SMART lancé pendant la lecture → « Décision en cours : 4D Motion », « Contenu estimé : Musique rythmée », confiance 90 %, intensité 75 %, ≈117 BPM (confiance 94 %) ; Accueil « SMART · 4D Motion » ; écran MIX ouvert (règles, tempo, transitions) |
| Modes (catalogue, application) | **TESTÉE JVM + ÉMULATEUR** | Catalogue à 29 modes (`Modes`), DSP par `EngineCoreV03Test` ; émulateur : « Binaural / Headphone 3D » → « Appliquer ce mode » → Accueil « Binaural / Headphone 3D », 2 couches |
| Diagnostic | **TESTÉ SUR ÉMULATEUR** | Valeurs réelles affichées : API 35, 48 000 Hz, bloc 256, PCM flottant 32 bits, service et lecture actifs, 151 965 blocs, CPU 1,8 %, 0,096 ms/bloc, source Démo synthé, route Haut-parleur intégré |
| Overlay flottant | **TESTÉ SUR ÉMULATEUR (Android 15)** | 18 scénarios couverts (voir §12.3 de `SESSION_HANDOFF.md`), dont retrait de permission → fermeture propre |
| Retour système | **CORRIGÉ ET TESTÉ SUR ÉMULATEUR** | `BackHandler` dans `SonicAppRoot` : retour à l'Accueil depuis les écrans secondaires/onglets |
| Accès rapide aux modes récents / historique des profils | **NON IMPLÉMENTÉ** | Phase 4 partielle : absents de cette version |
| APK Release signé | **CONSTRUIT ET VÉRIFIÉ** | 19 379 414 octets, SHA-256 `6da7daa11141f749f8c1418a534eb050962c9e533bb23c980a0c8f51066ef9cf`, v2, zipalign, `aapt` OK ; installation et lancement sur émulateur |
| Téléchargement public | **VÉRIFIÉ APRÈS PUBLICATION** | Lien README → `/releases/latest/download/SonicSphere.apk` → téléchargement anonyme, SHA-256 identique, installation/lancement (voir release et rapport final) |

### Limites v0.3

- Aucun test sur téléphone physique (audio au casque, routes Bluetooth/filaire, appels, latence, batterie, widgets, capture externe).
- Suivi de tête natif/caméra non implémenté ; mode capteurs = approximation honnête de l'orientation de l'appareil.
- Overlay : service non-foreground ; survit en arrière-plan tant que `AudioService` est au premier plan ; si le moteur est arrêté, Android peut arrêter le service en arrière-plan.
- Pas de prétraitement audio système global ; EQ graphique seulement (pas paramétrique à Q libres) ; profils casques génériques.
- Accès rapide aux modes récents et historique des profils non implémentés (Phase 4 partielle).
