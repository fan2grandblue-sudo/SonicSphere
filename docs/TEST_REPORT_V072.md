# Sonic Sphere v0.7.2-alpha01 — Rapport de tests

Date : 26/12/2026 · base `v0.7.1-alpha01` · `versionCode 11` · `versionName 0.7.2-alpha01`.
Statuts : **VERIFIED** (exécuté et confirmé), **NOT VERIFIED** (non exécuté), **BLOCKED**.

## 1. Synthèse

| Contrôle | Commande | Résultat | Statut |
|---|---|---|---|
| Tests unitaires JVM | `./gradlew :app:testDebugUnitTest` | **346 tests, 0 échec, 0 erreur, 0 ignoré, 40 suites** | VERIFIED |
| Lint Android | `./gradlew :app:lintDebug` | 0 erreur, 14 avertissements (mêmes familles qu'en v0.7.1) | VERIFIED |
| APK debug | `:app:assembleDebug` | BUILD SUCCESSFUL, 36 763 408 octets | VERIFIED |
| APK release | `:app:assembleRelease` | BUILD SUCCESSFUL, 27 438 809 octets, signé v2, zipalign OK, non debuggable, versionCode 11 / 0.7.2-alpha01 | VERIFIED |
| Signature | `apksigner verify --print-certs` | v2 true, 1 signataire `CN=Sonic Sphere`, RSA 4096 | VERIFIED |
| Manifeste / permissions | `aapt dump badging` | `com.sonicsphere`, versionCode 11, versionName 0.7.2-alpha01, minSdk 29, target 35 ; aucune nouvelle permission | VERIFIED |
| Tests instrumentés | — | `app/src/androidTest` absent | N/A |
| Émulateur | — | non utilisé dans cette session | NOT VERIFIED |
| Appareil physique (Pixel 6a) | — | aucun appareil disponible | NOT VERIFIED |
| Écoute réelle | — | pas de sortie audio | NOT VERIFIED |
| Audio externe (Musicolet) | — | impossible sans API privilégiée | BLOCKED |

Deuxième passe : après revue du code, les transitions mode/seed, la visibilité FFT de
l'accueil Compose, les sliders HTML en direct et la waveform en pause ont été corrigés ;
2 tests ajoutés (LoudnessNormalizationTest 13→14, NavigationAssetsTest 5→6), puis les 346
tests ont été relancés avec succès, ainsi que lint et les builds debug/release (APK final
27 438 809 o, SHA-256 `f5529122…9320`).

Remarque : la commande groupée `testDebugUnitTest lintDebug assembleDebug assembleRelease` a
dépassé la limite de 295 s de l'outil ; les mêmes tâches ont été relancées séparément et ont
toutes réussi (`testDebugUnitTest` 16 s à jour, `lintDebug` 1 min 24 s, `assembleDebug
assembleRelease` 24 s).

## 2. Tests unitaires : 346 tests / 40 suites

Base v0.7.1 : 296 tests / 34 suites, tous conservés sans modification ni affaiblissement.
Ajout : **50 tests / 6 suites**.

| Nouvelle suite | Tests | Objet |
|---|---|---|
| `LoudnessNormalizationTest` | 14 | Écart de niveau 20 dB, gating silence, true peak inter-échantillon, OFF, TRACK (boost/cut), protection crêtes, SMART, intensité/cible, données invalides, seed métadonnées→mesure, buffers vides, codec `output-state`, application moteur lissée sans clipping, **changement de mode OFF→TRACK et changement de seed en cours de lecture sans saut de gain** |
| `VolumeControlTest` | 9 | −6 dB à 50 %, +3,52 dB à 150 %, 0 %, mute/unmute, anti-clipping > 100 %, lissage sans clic, indépendance EQ/modes, chemin neutre bit-exact, composition normalisation+volume |
| `NavigationHistoryTest` | 9 | Paramètres depuis chaque page + retour, Accueil, racine, non-doublon, pile imbriquée, restauration, entrées corrompues, profondeur/reset, écrans legacy |
| `ReplayGainTest` | 6 | ReplayGain gain+peak, R128 Q7.8, tags invalides/peak seul, ID3v2 TXXX, Vorbis/FLAC, persistance `Track`/`MusicLibrary` |
| `VisualizationDataTest` | 6 | Spectre/waveform réels, silence, `visualizerActive=false`, bypass avec volume/normalisation, sources spatiales, 6 clés + JSON d'état |
| `NavigationAssetsTest` | 6 | Lien Settings réel sur 7 pages, retour historique, scripts synthétiques supprimés, 6 styles + waveform + état vide + plus de gel bypass, panneau volume/normalisation, **sliders réactifs en direct + pas de waveform périmée en pause** |

Suites existantes (34, 296 tests) : toutes vertes, non modifiées. Deux régressions ont été
détectées puis corrigées pendant le développement (clic au basculement bypass lié à l'ordre du
limiteur, saut de latence au retour du bypass) ; `EngineCoreTest` et `V051RegressionTest`
passent avec le code final.

## 3. Non-régression v0.7.1 (VERIFIED JVM)

- Bypass bit-exact (EngineCore + PcmDspStage) : `EngineCoreTest`, `DspValidationTest`,
  `RealMusicDspTest`, `V051RegressionTest` verts. `PcmDspStage` n'ajoute son retard de 64 frames
  que si le moteur ne fait pas déjà passer le bypass par son limiteur.
- DSP/spatial/MIX/SMART : les 296 tests d'origine passent inchangés (THD, crêtes, NaN, MIX,
  SMART, profils, Head Tracking, bibliothèque, Media3 logique).
- Aucun test supprimé, aucune assertion relâchée.

## 4. Couverture des demandes

- Normalisation : niveaux différents, analyse, gain, crêtes, seed/absence de métadonnées,
  données invalides, mode SMART, persistance. Transitions : le test
  `engineModeToggleAndSeedChangeAreSmoothedMidPlayback` active TRACK avec seed +6 dB puis change
  de seed (−4 dB) **pendant** un rendu déjà établi et vérifie qu'aucun bloc ne saute (premier
  bloc < 1 dB, pas de saut > 0,6 dB entre blocs, convergence). La transition Media3 réelle entre
  deux fichiers consécutifs n'est pas testée sur appareil → NOT VERIFIED.
- Volume : augmentation, diminution, mute, > 100 %, anti-clipping, lissage, persistance
  (codec), synchronisation des interfaces (champs `HubState` + JSON pont vérifiés en JVM ;
  rendu réel non vu).
- Navigation : tests de pile et d'assets ; comportement tactile WebView/Compose non exécuté.
- Visualisations : données disponibles, silence, coupure/reprise moteur (reset/clear via flag et
  buffers), changement de visualisation (6 clés), pas de fuite mesurée (allocations retirées,
  pas de profiling mémoire) ; synchronisation avec le moteur (mêmes buffers lock-free).

## 5. Limites de validation

Aucun test instrumenté, aucun émulateur, aucun appareil : le rendu graphique, les interactions
réelles, la latence audio, le CPU, la mémoire et la batterie sur Pixel 6a restent **NOT
VERIFIED**. Utiliser `PIXEL6A_VALIDATION_CHECKLIST.md`.
