# Rapport de test et de vérification — Sonic Sphere V0.7.4-alpha01

Date : 27 décembre 2026. Environnement : machine d'agent (JDK 17, Android SDK build-tools
35.0.0, Gradle 8.7, mode `--offline`). **Aucun appareil Android, émulateur ni sortie audio réel
n'est disponible.** Les tests JVM mesurent des signaux synthétiques et des propriétés de code :
ils ne remplacent **jamais** une validation audio réelle.

## Résultats de build et de contrôle

| Contrôle | Commande | Résultat | Statut |
|---|---|---|---|
| Tests unitaires JVM | `./gradlew testDebugUnitTest --offline` | **366 tests, 0 échec** (dont 5 nouveaux `V074RegressionTest`) | VÉRIFIÉ (JVM) |
| Lint Android | `./gradlew lintDebug --offline` | **0 erreur, 15 avertissements** (tailles de texte des widgets, etc.) | VÉRIFIÉ |
| Build Debug | `./gradlew assembleDebug --offline` | OK — `app-debug.apk` **35 552 343 octets** | VÉRIFIÉ |
| Build Release | `./gradlew assembleRelease --offline` | OK — `app-release.apk` **27 524 705 octets** | VÉRIFIÉ |
| Signature Release | `apksigner verify --verbose --print-certs` | **Verifies**, schéma v2 = true ; CN=Sonic Sphere, OU=Android Release, O=Sonic Sphere, C=FR ; SHA-256 certificat `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7` | VÉRIFIÉ |
| Alignement | `zipalign -c 4` | OK | VÉRIFIÉ |
| Métadonnées APK | `aapt2 dump badging` | `com.sonicsphere`, versionCode **14**, versionName **0.7.4-alpha01**, targetSdk 35 | VÉRIFIÉ |
| SHA-256 APK | `sha256sum` | `137002dfb7989f9b66f2f9fa4fb39b19c01104f7a60c6c9ec165f9c6d2dd5ecd` | VÉRIFIÉ |
| Syntaxe JS | `node --check app/src/main/assets/plasma/bridge.js` | OK | VÉRIFIÉ |

## Mesures JVM V0.7.4 (`V074RegressionTest` + suites existantes)

- **Aucune oreille ne disparaît** (programme stéréo réel, 9 s, fenêtres de 100 ms, pires valeurs) :

  | Mode | RMS min oreille faible | Ratio pire oreille / oreille forte |
  |---|---|---|
  | SPATIAL_3D | 0,253 | 0,996 |
  | MOTION_4D | 0,103 | 0,374 |
  | ORBIT_8D | 0,089 | 0,321 |
  | MULTILAYER_16D | 0,187 | 0,721 |
  | IMMERSIVE_360 | 0,137 | 0,970 |
  | BINAURAL | 0,226 | 0,916 |
  | HORIZON | 0,193 | 0,858 |

  Seuils du test : RMS min > 0,07 et ratio > 0,15. Avant correction, le pan non borné donnait
  un gain **nul** sur un canal à ±90° (preuve : `Spatial.kt` HEAD l. 150-156).
- **Plafond / niveau** (entrée saturée ×2,2) : crête 0,970 pour 3D, 4D, 8D, 16D ; 0,779 pour 360 ;
  aucun NaN ; RMS 0,307–0,531.
- **SMART** : signal saturé → première décision `NIGHT`, intensité 0,40, `clippingWarning=true` ;
  silence ensuite → profil **NIGHT maintenu**, `freezeMotion=true`, intensité 0,35, aucun nouvel
  événement de switch ; lissage d'intensité : pas maximal mesuré **0,074** par tick (seuil 0,081).
- **Clés visualiseurs** : `plasma/bars/rings` et `sonic_core/spectrum/orbital` résolus vers les
  mêmes clés moteur ; `modeIdFor("SPATIAL_3D")`, `ORBIT_8D`, `MULTILAYER_16D` OK, inconnu → null.
- Suites existantes toujours vertes : `SpatialTest`, `SpatialValidationTest`,
  `ModeDistinctnessTest`, `SmartEngineTest`, `V0731StabilizationTest`, `AutomationStackTest`,
  `ModeCatalogTest`, `RealMusicDspTest` (7 pistes réelles × 5 modes spatiaux), `V073FeaturesTest`,
  `PlasmaControlTest`, `NavigationAssetsTest`, etc.

## Statuts par volet de la mission

| Volet | Ce qui est fait | Ce qui est vérifié | Statut |
|---|---|---|---|
| 1. Principes | Pas de fonction factice ajoutée, limites documentées | Revue de code | RESPECTÉ |
| 2. Audit | `docs/AUDIT_V074.md` : état Git, matrice, historique (`1af2510` pour les défauts spatiaux, `1eb0c82` pour le mapping visu) | Git + lecture du code | VÉRIFIÉ |
| 3.1 Accueil | Home épuré, carte Contrôle du son, volume compact, valeurs factices supprimées | `node --check`, tests d'assets JVM | PARTIELLEMENT VÉRIFIÉ (rendu WebView non vu) |
| 3.2 Modes | Catalogue 30 modes groupé, description/fonctionnement/limites, activation réelle, intensité, panneau Automatisation SMART/MIX | Compilation, JSON, tests JVM | PARTIELLEMENT VÉRIFIÉ (rendu non vu) |
| 3.3 Presets | Création nommée, renommage, duplication, suppression confirmée, presets système protégés, persistance | Compilation, `ProfileStore` testé, logique `EngineHub` | PARTIELLEMENT VÉRIFIÉ (persistance disque réelle non testée) |
| 3.4 Contrôle du son | Panneau Studio cohérent, normalisation/limiteur dans Paramètres | Compilation | PARTIELLEMENT VÉRIFIÉ |
| 4. Moteur audio | `SpatialUnit` réécrit, `ImmersiveUnit` découplé, modes retunés, `EngineCore` corrigé | Mesures JVM ci-dessus | **JVM ONLY** — écoute réelle **NON VÉRIFIÉE** |
| 5. SMART | Hystérésis renforcée, silence sans retour au neutre, lissage, `stableForMs`/`recentSwitches`, Voice Anchor honnête | `SmartEngineTest`, `V0731`, `V074` | **JVM ONLY** — corrélation musicale réelle **NON VÉRIFIÉE** |
| 6. Modes attendus | 3D, 4D, 8D, 16D, Immersive 360 (Atmos-inspired, non certifié, disclaimer), Binaural, FOA, HRTF-lite (paramètre), 16D Layer (4 couches réelles), MIX, SMART | Catalogue `Modes.spec` + tests | FONCTIONNEL JVM ; HRTF mesurée non intégrée (documenté) |
| 7. Visualisations | Mapping `sonic_core`/`spectrum`/`orbital` corrigé, 6 styles réels sur PCM/FFT | Test JVM mapping + `node --check` | **PARTIELLEMENT VÉRIFIÉ** — rendu WebView réel **NON VÉRIFIÉ** |
| 8. Overlay | Service premier plan `specialUse`, notification, vérification permission + ouverture réglages, carte Paramètres | Compilation, lint, manifeste | **NON VÉRIFIÉ** sur appareil (aucun appareil) |
| 9. Open source | 13 projets évalués (licences, activité, Android) | Recherche web du 27/12/2026 | VÉRIFIÉ (documenté) ; aucune dépendance intégrée |
| 10. Capture externe | Audit `read()`/ring stéréo, zéro-remplissage ; limites documentées | Lecture de code + tests de capture existants | **PARTIELLEMENT VÉRIFIÉ** — capture réelle (Musicolet, streaming) **NON VÉRIFIÉE / BLOCKED** |
| Release | Branche `v0.7.4-alpha01`, APK signé, prérelease, docs | Vérifications ci-dessus | VÉRIFIÉ (hors validation appareil) |

## Ce qui n'a PAS été validé (honnêtement)

- **Écoute réelle** des modes 3D/4D/8D/16D/360/BINAURAL : NON VÉRIFIÉE. Les mesures montrent
  qu'aucun canal ne disparaît, que le plafond est respecté et que les modes diffèrent, mais ne
  prouvent pas un rendu agréable sur haut-parleurs/casque.
- **Rendu réel des pages HTML/WebView** (accueil, modes, presets, studio, settings, visualiseurs) :
  NON VÉRIFIÉ visuellement. Les tests JVM vérifient l'existence des liens/assets et le mapping.
- **Overlay sur Pixel 6a** (permission, service premier plan, surcouche au-dessus d'autres apps,
  rotation) : NON VÉRIFIÉ.
- **Capture audio externe réelle** (AudioPlaybackCapture, consentement, apps tierces, DRM/opt-out) :
  NON VÉRIFIÉE ; dépend de l'app source.
- **Latence, CPU, RAM, consommation** sur appareil : NON VÉRIFIÉS.
- **HRTF mesurée / Dolby Atmos réel** : non fournis ; seul un profil « Atmos-inspired » non
  certifié et une HRTF-lite paramétrique existent.
- **Réponse A/B à l'écoute** (corrélation, crêtes, true peak mesurés au micro) : seuls les
  indicateurs numériques du moteur et les tests JVM existent.

## Fichiers modifiés / ajoutés (hors docs)

- `core/spatial/Spatial.kt` (SpatialUnit, ImmersiveUnit ; AmbisonicsUnit inchangé sur le fond)
- `core/engine/EngineCore.kt`, `core/engine/Model.kt` (stereoKeep, specs, placement 3D)
- `core/modes/Modes.kt` (paramètres et textes 3D/4D/8D/16D/360/BINAURAL/HORIZON)
- `core/smart/SmartEngine.kt` (hystérésis, silence, lissage, observabilité)
- `service/EngineHub.kt` (overlay FGS + permission, presets CRUD, profil actif)
- `overlay/OverlayService.kt`, `AndroidManifest.xml` (service premier plan specialUse)
- `ui/PlasmaScreen.kt` (visualKey, modeIdFor, kinds bridge, JSON modes/presets/overlay/intensité)
- `assets/plasma/bridge.js`, `assets/plasma/home.html` (accueil, modes, presets, studio, settings)
- `app/build.gradle.kts` (versionCode 14, versionName 0.7.4-alpha01)
- `app/src/test/.../V074RegressionTest.kt` (nouveau)
- Docs : `AUDIT_V074.md`, `OPEN_SOURCE_RESEARCH_V074.md`, `RELEASE_NOTES_V074.md`,
  `TEST_REPORT_V074.md`, `releases/v0.7.4-alpha01.md`, `README.md`, `CHANGELOG.md`.

## Note sur la mission

Le texte de mission reçu s'arrête au milieu de la section 10 (« CAPTURE AUDIO EXTERNE — Vérifie :
- AudioPlaybackCapture. »). Les sections suivantes probables (release, rapport, critères
  d'acceptation) n'étaient pas présentes ; le format des versions v0.7.3/v0.7.3.1 a été suivi.
