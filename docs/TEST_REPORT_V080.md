# Rapport de test et de validation — v0.8.0-alpha01

> Date : 27 décembre 2026. Environnement : machine de l'agent (Linux, JDK 17, Android SDK
> build-tools 35.0.0), **sans appareil physique, sans émulateur, sans sortie audio**.
> Règle : ne jamais présenter un test JVM comme une validation à l'écoute.

## 1. Statuts par niveau

| Niveau | Statut v0.8.0-alpha01 | Détail |
|---|---|---|
| 1. Implémenté | OUI | Catalogue 32 modes + 2 modes Intelligence, directeur SMART (mémoire, structure, 2 personnalités), ambiance Immersive, presets (mise à jour, réinitialisation, comparaison), overlay avec confirmation de service, UI Compose + HTML/JS |
| 2. Compilé | OUI | `compileDebugKotlin`, `compileReleaseKotlin` OK ; `assembleDebug` et `assembleRelease` OK |
| 3. Tests automatisés JVM | OUI | **386 tests, 0 échec, 0 ignoré** (46 suites) dont **20 nouveaux tests V0.8** |
| 4. Tests instrumentés (androidTest) | **NON RÉALISÉ** | Pas d'émulateur ni d'appareil dans l'environnement |
| 5. Tests sur appareil physique (Pixel 6a) | **NON RÉALISÉ** | Aucun appareil connecté |
| 6. Validation réelle à l'écoute | **NON RÉALISÉE** | Aucune sortie audio ; protocole fourni (`LISTENING_PROTOCOL_V080.md`) |
| Lint Android | 0 erreur, 15 avertissements | `lintDebug`, 15 avertissements hérités (tailles de texte, etc.) |
| APK Release signé | CONSTRUIT ET VÉRIFIÉ | 27 608 937 octets ; SHA-256 `fd74b8aa16170c8df7250d239fffbc92e655f9864f1ef5e1c5f7ca43e040eda7` ; `apksigner` v2 OK ; `zipalign -c 4` OK ; versionCode 15 / `0.8.0-alpha01` |
| APK Debug | CONSTRUIT | 35 629 924 octets |
| JavaScript `bridge.js` | Syntaxe vérifiée | `node --check app/src/main/assets/plasma/bridge.js` OK ; rendu WebView réel **non vu** |

## 2. Commandes exécutées et résultats

```bash
export JAVA_HOME=$HOME/tools/jdk17
export PATH=$JAVA_HOME/bin:$HOME/tools/android-sdk/platform-tools:$HOME/tools/android-sdk/build-tools/35.0.0:$PATH
export ANDROID_HOME=$HOME/tools/android-sdk ANDROID_SDK_ROOT=$HOME/tools/android-sdk

./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease --offline
# BUILD SUCCESSFUL
# Tests : 386 tests, 0 échec, 0 ignoré, 46 suites
# Lint  : 0 errors, 15 warnings

node --check app/src/main/assets/plasma/bridge.js   # OK

apksigner verify --verbose app-release.apk           # v2 : true (v1/v3 : false)
zipalign -c 4 app-release.apk                        # OK
aapt2 dump badging app-release.apk                   # com.sonicsphere versionCode=15 versionName=0.8.0-alpha01 targetSdk=35
apksigner verify --print-certs app-release.apk       # certificat 0d06d943… (même clé que v0.7.4)
sha256sum SonicSphere.apk                            # fd74b8aa16170c8df7250d239fffbc92e655f9864f1ef5e1c5f7ca43e040eda7
```

Remarque : un message de démoniaque Gradle (`daemon has terminated unexpectedly on startup
attempt #1`) est apparu puis Gradle a redémarré un démon et le build a réussi (voir journal).
Aucun test n'a été ignoré ou désactivé.

## 3. Nouveaux tests V0.8 (20 tests, 3 classes)

### `core/smart/V080SmartDirectorTest` — 6 tests
| Test | Ce qui est vérifié | Résultat |
|---|---|---|
| `balancedAndImmersiveAreDistinctAndReproducible` | 14 s de climax dense ; 2 exécutions Balanced identiques ; Immersive ≠ Balanced ; plafonds 0,85 / 0,95 ; Balanced sans ambiance ; Immersive ambiance > 0,05 et ≤ 0,86 ; largeur/profondeur supérieures | RÉUSSI |
| `directorKnowsHowToDoNothingOnAStableSignal` | nappe stable 24 s : majorité de ticks tardifs sans intervention, ≤ 1 changement de profil, mémoire prête, fenêtre moyenne remplie, durée ≥ 18 s, valeurs finies | RÉUSSI |
| `musicalScenarioProducesStructureAndTrajectory` | scénario 30 s (couplet → montée → climax → break) : climax et break estimés, ≥ 2 sections, ≤ 8 transitions, confiance, élément dominant, tension, tendance, historique de structure ordonné et fermé | RÉUSSI |
| `directorsStaysCalmOnContrastingSectionsAndHandlesClipping` | Immersive : ≤ 6 changements de profil, ≥ 5,9 s entre changements, espace ouvert en climax puis réduit en break ; entrée 1,4 : clipping signalé, intensité ≤ 0,45, environnement fermé, interventions suspendues | RÉUSSI |
| `availableProfilesAndUnknownContentStayHonest` | état neutre avant analyse, reset vide mémoire/structure, personnalité toujours rapportée, explication après analyse, profils limités aux ensembles autorisés | RÉUSSI |
| `memoryIsBoundedAndFiniteUnderExtremeInput` | NaN / ±Infini / amplitudes ±2 : sortie finie, bornes respectées, mémoire bornée | RÉUSSI |

### `core/engine/V080DspSignalTest` — 11 tests
| Test | Mesures / critères | Résultat |
|---|---|---|
| `bypassIsZeroLatencyAndPhaseExact` | Stereo Reference : erreur < 1e-4 après fondu (2048 frames) ; impulsion à l'index 24 000 → pic à 24 000 (latence 0) ; amplitude conservée ; canal muet sans fuite (< 1e-6) | RÉUSSI |
| `allModesStayFiniteAndBoundedOnHotSignal` | 32 modes, signal > pleine échelle (crête > 1,4) : sorties finies, non muettes, bypass conserve la crête, modes non-bypass ≤ 1,0 et crête réduite de plus de 2 % | RÉUSSI |
| `peakGuardProtectsWithoutColouringQuietMaterial` | Peak Guard : crête ≤ 0,92 et abaissée de plus de 0,1 ; signal calme : gain < 0,5 dB ; canaux corrélés > 0,999 | RÉUSSI |
| `frequencyResponseAndGainOfKeyModes` | 7 modes × 4 fréquences (80, 440, 2 800, 8 000 Hz) : gains bornés ±12 dB ; BASS : basses > médiums + 2 dB ; VOCAL : 2,8 kHz > 440 Hz + 0,8 dB ; MUSIC et INSTRUMENTAL : ±5 dB | RÉUSSI |
| `phaseLatencyAndMonoCentreArePreserved` | centre 440 Hz : corrélation L/R > 0,5, corrélation à latence alignée > 0,8 ; latence impulsion < 5 ms (≤ 256 échantillons) pour MUSIC, INSTRUMENTAL, BASS, SPATIAL_3D ; graves 80 Hz mono (corr > 0,98) pour MUSIC et INSTRUMENTAL | RÉUSSI |
| `stereoWidthAndChannelSeparationAreReal` | source gauche seule : Reference garde le canal droit < 1e-6 ; MUSIC, INSTRUMENTAL, 3D, 8D, 360 alimentent le canal droit (> 1e-3), sans échange de canaux ni copie inversée forte, somme mono en phase (> 0,5) ; stéréo large : corrélation saine | RÉUSSI |
| `newMusicModesProduceDistinctMeasuredOutputs` | écart RMS normalisé vs référence : MUSIC > 0,03, INSTRUMENTAL > 0,03, MUSIC vs INSTRUMENTAL > 0,02 ; INSTRUMENTAL coupe 250 Hz de plus de 0,4 dB | RÉUSSI |
| `silenceAndTransientsAreStableInEveryMode` | 32 modes : silence 1 s → sortie < 1e-4 (pas d'auto-oscillation) ; impulsions 1,5 → sorties finies, ≤ 1,0 (Reference laisse passer 1,5) | RÉUSSI |
| `modeSwitchingIsClickFree` | 220 Hz, Reference → 8D → Reference en blocs 256 : pas maximal < 0,08 (pas de clic), retour à la référence avec erreur de queue < 1e-3 | RÉUSSI |
| `smartPlanAmbienceLayerIsOptionalAndBounded` | `smart_ambience` absente à 0 ; présente à 0,8 (REVERB, mix 0,064 ± 0,002) ; plafond 0,08 ; NaN ignoré ; impulsion à travers le plan → fini, crête ≤ 1,0, queue de réverbération > 1e-5 | RÉUSSI |
| `newModesSupport44100Hz` | MUSIC et INSTRUMENTAL à 44,1 kHz : finis, bornés, non silencieux | RÉUSSI |

### `core/modes/V080ModeCatalogueTest` — 3 tests
| Test | Ce qui est vérifié | Résultat |
|---|---|---|
| `twentyFourSpecifiedModesArePresentAndDocumented` | numéros 1–22 présents et uniques, fiches (cas d'usage, voix, dynamique) non vides, familles correctes, #23/#24 définis avec fiches complètes, `requiredNumbers()` = 1..24, ordre d'affichage par famille puis numéro | RÉUSSI |
| `newMusicModesHaveRealGraphsAndAreNotDuplicates` | MUSIC et INSTRUMENTAL : non bypass, ≥ 3 couches actives, EQ + widening réels (crossfeed + loudness ; compresseur sans réverbération) ; signatures distinctes de tous les autres modes ; noms `Stereo Reference`, `360° Immersive (Atmos-inspired)`, `Peak Guard` | RÉUSSI |
| `smartPersonalityIsParsedAndPersisted` | `SmartPersonality.parse`, `PlasmaControl.personalityFor`, aller-retour JSON des deux personnalités, ancienne configuration sans clé `personality` → `BALANCED` | RÉUSSI |

## 4. Tests existants mis à jour et toujours verts

- Compteurs de catalogue : 30 → **32** modes (`ModeCatalogTest`, `ModeDistinctnessTest`,
  `EngineCoreTest`) ; profils 49 → **51** (`ProfilesTest`).
- Suites de non-régression inchangées et vertes : `SmartEngineTest`,
  `V0731StabilizationTest`, `V074RegressionTest`, `AutomationPersistenceTest`, `RealMusicDspTest`
  (7 pistes musicales synthétiques), `EngineCoreTest`, `ModeDistinctnessTest`,
  `ProfilesTest`, `ModeCatalogTest`.

## 5. Mesures et observations (tests JVM uniquement)

- **Latence** : bypass = 0 échantillon (impulsion) ; modes non-bypass testés < 256 échantillons
  (≈ 5,3 ms à 48 kHz) ; la préécoute du limiteur maître (64 échantillons) explique l'essentiel
  du retard. Latence de sortie réelle (AudioTrack, Bluetooth) : **non mesurée**.
- **Phase** : un signal de centre 440 Hz ressort en phase entre canaux (corrélation > 0,5) et en
  phase avec l'entrée à latence alignée (> 0,8). Un délai de traitement rend la corrélation brute
  non alignée non significative — c'est pourquoi le test aligne le décalage.
- **Largeur stéréo** : une source d'un seul canal alimente réellement le canal opposé dans les
  modes spatiaux et dans MUSIC/INSTRUMENTAL ; la somme mono reste en phase. Pour un élargissement
  mid/side, le petit composant latéral d'une source fortement pannée peut être inversé (mesuré
  jusqu'à corr −0,69 sur INSTRUMENTAL, niveau du canal droit ≈ 0,11 × gauche) : c'est le
  comportement mathématique du mid/side, pas une copie anti-phase du centre.
- **Crêtes** : aucun des 31 modes non-bypass ne dépasse 1,0 sur une entrée à 1,4 de crête ;
  Peak Guard ramène la crête sous 0,92.
- **SMART** : sur le scénario synthétique, Immersive diffère de Balanced (intensité, largeur,
  profondeur, ambiance), les deux sont reproductibles, et le nombre de changements de profil
  reste ≤ 6 en 30 s.

## 6. Non vérifié (honnête)

| Élément | Raison |
|---|---|
| Écoute réelle (timbre, spatialisation perçue, naturel des modes, SMART à l'oreille) | Aucune sortie audio |
| Rendu WebView réel des pages HTML modifiées (Modes groupés, cartes #23/#24, panneau Automatisation, presets, comparaison, carte Overlay) | Pas d'émulateur ni d'appareil |
| Overlay sur appareil (affichage réel, permission Android 16, service de premier plan, notification) | Pas d'appareil ; permission signalée bloquée sur Pixel 6a Android 16 pour une installation hors magasin |
| Capture réelle Spotify / YouTube / lecteurs / jeux / haut-parleurs / Bluetooth / filaire | Pas d'appareil ni d'applications sources |
| Interruptions, changements de périphérique, perte de focus audio, permissions, reprise | Pas d'appareil |
| Latence totale, CPU, RAM, batterie, température, stabilité prolongée sur Pixel 6a | Pas d'appareil |
| Tests instrumentés (`androidTest`) | Non exécutables ici |
| Test de la mise à jour par-dessus v0.7.4 sur appareil | Pas d'appareil |

## 7. Protocole d'écoute

Voir [LISTENING_PROTOCOL_V080.md](LISTENING_PROTOCOL_V080.md) : extraits identiques, niveaux
égalisés, comparaison A/B (original, Stereo Reference, modes spatiaux, Ambient, Music, SMART
Balanced, SMART Immersive), grille de notation et défauts à consigner.
