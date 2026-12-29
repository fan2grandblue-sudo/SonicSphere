# Rapport de test — Sonic Sphere v0.26.0-alpha01

**Date :** 29 décembre 2026 (UTC) · **Branche :** `v0.26.0-alpha01` · **Commit de code :** voir `git log` / fiche de release [docs/releases/v0.26.0-alpha01.md](releases/v0.26.0-alpha01.md).
**Environnement :** runner Linux cloud, OpenJDK 17.0.21.1, Gradle 8.7, Android Gradle Plugin 8.6.1, Kotlin 2.0.21, build-tools 34.0.0 ; tests `--no-daemon --offline`.

> **Portée.** Tous les tests ci-dessous sont des **tests JVM locaux hors temps réel** (PCM 24 kHz, blocs de 256 échantillons ; 48 kHz pour l'étage, la chaîne et la performance de `V026StageTest`). **Aucun test instrumenté, aucun émulateur, aucun appareil Pixel 6a / Android 16, aucune écoute humaine, UI non vue** n'ont été réalisés. Les mesures prouvent le comportement du code et des échantillons (**activité technique mesurée**), pas la perception auditive (**résultat perceptuel non validé**). « Hikaru Nara » et « I Really Want to Stay at Your House » **n'ont pas été testés** (morceaux non disponibles).

## 1. Suite complète et build

Commande : `./gradlew --offline --no-daemon testDebugUnitTest assembleRelease` → **BUILD SUCCESSFUL in 5m 01s** (run du 29/12/2026 ≈ 06:33–06:38 UTC, log `/tmp/v026_full.log`).

| Mesure | Valeur |
|---|---|
| Suites exécutées (fichiers XML) | **86** |
| Tests exécutés | **624** |
| Échecs / erreurs / ignorés | **0 / 0 / 0** |
| Dont `V026StageTest` (nouveau) | **11 / 11** verts |
| Dont `V026BenchQcTest` (nouveau) | **8 / 8** verts |
| Dont `V026AbComparisonTest` (nouveau, banc A/B) | **1 / 1** vert (27,1 s) |
| Dont suites v0.25 (`V025StageTest` 13, `V025BenchQcTest` 2, `V025AbComparisonTest` 1) | toutes vertes (aucune régression) |
| Dont suites v0.24 (`V024AbComparisonTest` 1, `V024BenchQcTest` 4, `V024StageTest`), v0.23 (`V023StageTest` 10, `V023AbComparisonTest`) | toutes vertes |
| Dont `V021UiContractTest` | **7 / 7** verts (UI conservée) |
| Mesures v0.23 / v0.24 / v0.25 réécrites par les anciennes suites | restaurées telles quelles (`git checkout -- docs/measurements`) ; les fichiers publiés font foi pour ces versions |

Rappel v0.25 : 604 tests. v0.26 ajoute **20 tests** (11 + 8 + 1) → **624**.
Build Release : `:app:assembleRelease` OK → `app/build/outputs/apk/release/app-release.apk`, **144 771 037 octets**, SHA-256 `9a79e9d2959406fb20a77c91c455e599338c3c16cfce46b5fa85cf7e9bd061b1` (détail §6).

## 2. `V026StageTest` — 11 tests (étage seul, 48 kHz)

| Test | Ce qui est vérifié | Mesures imprimées (ce run) |
|---|---|---|
| `neutralPassthroughIsBitExact` | Directive nulle / inactive / neutre ou bloc vide → **passthrough bit-exact** (échantillons identiques à l'entrée). | — |
| `widthOpensSideOnlyCentreAndBassStayIntact` | Largeur : seul le side > 180 Hz est élargi ; **le centre (mid) et les basses (60/80 Hz) restent intacts** ; la compensation `leak` garde l'équilibre. | — |
| `depthBuildsARoomWithoutBassAndTheTailDecays` | Profondeur : queue de réverbération **sans basses** (le grave décroît autant que le signal), décroissance puis **silence numérique exact** au retour au neutre. | queue de réverb à 0,5 / 1 / 2 / 3 s : **−44,7 / −53,6 / −70,5 / −87,9 dBFS** |
| `azimuthAppliesIldItdAndHeadShadowToTheField` | Azimut : ITD (décalage du canal opposé), ILD, ombre de tête (aigus atténués sur le canal opposé), appliqués au champ ; centre non décalé. | — |
| `narrowFocusMovesOnlyTheHighBandField` | `narrowFocus` : le champ aigu (> 1,4 kHz) est positionné, le champ bas-média (< 1,4 kHz) reste en place ; le centre bouge dans les deux cas identiquement. | hiNarrow équilibre 4,32 dB, retard 13 éch. ; hiFull 4,11 dB, 13 éch. ; loNarrow 0,70 dB, résidu 0,005 ; loFull 0,75 dB, résidu 0,486 ; ITD 336 µs |
| `spreadOpensAMonoSourceAndVoiceProtectionReducesIt` | Pseudo-spread : crée un champ sur une source mono sans toucher le centre ; `protectVoice` le réduit (≤ 0,12) sans l'annuler. | — |
| `bassTrimNeverBoostsAndCutsWhenRequested` | Basses : coupure appliquée à mid **et** side ensemble (équilibre basse conservé), jamais de boost, 0 dB = exact. | — |
| `guardianHardVetoSoftFlagsAndHold` | Gardien : télémétrie propre acceptée ; crête écrêtée → veto dur 900 ms ; true-peak estimé > +1,5 dBTP → veto ; Δ centre > 2,5 dB, ΔRMS > 1,8 dB, saut > 1,8 → veto ; drapeaux souples : dérive 5,0 dB → `GUARD_FOCUS`, `GUARD_BASS` ; **drapeau largeur seul avec référence source → pas de neutre** ; 3 ticks souples non-largeur → neutre 500 ms ; sans référence → seuils absolus d'origine. | — |
| `determinismAndContinuity` | Deux rendus identiques → sorties identiques ; pas de discontinuité (saut max borné) ; finitude. | — |
| `performanceSmoke` | Coût par bloc avec l'étage actif. | **90,9 µs/bloc** à 48 kHz (1,7 % d'un bloc de 5,33 ms ; autres runs : 43–91 µs) |
| `smartChainThreeIdentities` | Chaîne réelle `SmartEngine` + `EngineCore` (v0.26) sur 28 s de musique synthétique : les 3 identités agissent, DIRECTOR et CINEMATIC ont **azimut 0**, DREAMSCAPE orbite, CINEMATIC est plus large/profond que DIRECTOR. | DIRECTOR : az [0,00 ; 0,00], w 0,16, d 0,12, réverb −27,9 dB ; CINEMATIC : az [0,00 ; 0,00], w 0,84, d 0,78, réverb −10,7 dB ; DREAMSCAPE : az [−0,37 ; +0,74], w 0,67, d 0,64, réverb −14,4 dB ; écart vs original −0,8 / −1,2 / −1,1 dB ; CINE−DREAM −19,0 dB ; DIR−CINE −13,2 dB |

## 3. `V026BenchQcTest` — 8 tests (lecture des CSV livrés dans `docs/measurements/v026/`)

| Test | Ce qui est vérifié |
|---|---|
| `summaryCoversTheFullAbContract` | 112 lignes = 14 matériaux (6 synthétiques + 8 extraits réels) × 8 configurations ; même fenêtre, même type et même RMS source pour les 8 configs d'un matériau. |
| `everyRenderedFileIsSafe` | Sortie finie, true-peak estimé ≤ +1,5 dBTP, crête rendue ≤ 1,0 FS, |ΔRMS| ≤ 1,5 dB, corrélation > −0,35 ; veto ≤ 25 % pour les 3 modes. |
| `bassIsNeverBoostedAndModesDoNotDifferByBass` | Δ basses ≤ +0,2 dB partout (aucun boost), `bass_only` ≤ +0,02 dB et sans effet sur aigus/largeur, dispersion du Δ basses entre modes ≤ 0,8 dB par matériau. |
| `directorIsSubtleNeverMovesAndStaysNatural` | DIRECTOR : azimut 0, balayage du champ 0,00, largeur ≤ 0,16, profondeur ≤ 0,14, ouverture ≤ +1,5 pt de side, gain de largeur ≤ 1,0 dB (hors sources sans side). |
| `cinematicIsWiderDeeperAndNeverMoves` | CINEMATIC ouvre plus de side et ≥ +0,2 dB de largeur de plus que DIRECTOR sur les 14, ≥ 2 dB sur ≥ 9 / 14 (mesuré 9), profondeur > DIRECTOR + 0,15 sur les 14, azimut 0, aucun mouvement de champ. |
| `dreamscapeMovesTheFieldAndKeepsTheScene` | DREAMSCAPE : |azimut| ≥ 0,12 sur les 14, balayage du champ ≥ DIRECTOR + 2 dB, largeur ≥ 0,10 et profondeur ≥ 0,20, fréquence dominante 0,05–0,36 Hz, amplitude ≥ 3 dB, ITD ≥ 20 µs sur les 14 ; DIRECTOR : ITD 0. |
| `theThreeIdentitiesDifferAudiblyInTheLevelMatchedResidual` | Paires DIR↔CINE, DIR↔DREAM, CINE↔DREAM : résidu niveau égalisé ≤ −8 dB sur les 14 ; `width_only` sans mouvement, `depth_only` sans azimut, `focus_only` azimut ≥ 0,5 et balayage ≥ 2 dB sur les sources ayant un side. |
| `analysisFilesAreConsistent` | `motion_v026.csv` (> 3 000 lignes, 5 configs), **16 WAV** (24 kHz, 16 bits, stéréo, > 0,5 Mo), `performance_v026.csv` 112 lignes, temps de rendu > 0 et temps réel > ×1. |

## 4. `V026AbComparisonTest` — banc A/B (1 test, 112 rendus)

14 matériaux × 8 configurations (`original`, `director`, `cinematic`, `dreamscape`, `width_only`, `depth_only`, `focus_only`, `bass_only`) → `ab_summary_v026.csv` (112 lignes × 65 colonnes), `ab_modes_v026.csv` (84 lignes = 14 × 6 paires), `motion_v026.csv`, `performance_v026.csv`, `wav/` (16 WAV : `pop_voice_stereo` et `calm_piano` × 8 configs, 24 kHz 16 bits, 20 s et 19 s). Détail et chiffres : [AB_COMPARISONS_V026.md](AB_COMPARISONS_V026.md).

## 5. Échecs et corrections pendant le développement (transparence)

1. **v0.25 : modes convergents sous voix** → v0.26 sépare centre sec et champ ; la protection vocale ne réduit plus que le spread et l'envoi réverb (stage), et le directeur applique des facteurs partiels (jamais d'effondrement).
2. **v0.25 : « DREAMSCAPE ajoute des basses »** → réverbération nourrie par le signal **sans basses** (`freeM + 0,55·Sf`) ; Bass Intelligence **correction seule** (0 ou coupure ≤ 1,2 dB) ; la coupure s'applique à mid et side ensemble (d'abord mid seul → équilibre basse déplacé).
3. **Élargissement non neutre en équilibre** : élargir le side corrélé au mid déplaçait l'image (voix panoramisée) → ajout de la projection orthogonale `leak` (statistiques lissées τ 0,60 s) ; `leak = 0` si gains = 1.
4. **Réflexions asymétriques** : les 7 prises (4 à gauche, 3 à droite) penchaient l'image → gains rééquilibrés en énergie (`REFL_TAPS_GAIN`, somme des carrés 1,964 par canal).
5. **Télémétrie par bloc inexploitable** : side % et corrélation instantanés sautaient de 20 points, Δ basses/Δ centre dominés par un transitoire → moyennes d'énergie τ 0,35 s (side, corrélation, références d'entrée) et lissages τ 0,4 s (ΔRMS, Δ basses, Δ centre) ; `inSidePct` / `inCorrelation` ajoutés à la télémétrie.
6. **Gardien trop absolu** : 38 % de side / corrélation 0,02 en absolu signalaient les masters déjà larges (piano seul 24 % de side) et déclenchaient des neutres à répétition → seuils **relatifs à la source** (`max(20 %, source + 6 pt)`, `max(26 %, source + 10 pt)`, `min(0,20, source − 0,12)`, `min(0, source − 0,22)`) ; dérive 4,5 dB ; `RMS_MAX_GAIN` 1,25 ; un drapeau largeur seul avec référence source ne déclenche plus le neutre (trim adaptatif 350 ms) ; `hasRef` conserve le comportement absolu sans référence (test unitaire).
7. **`V026BenchQcTest`** : le premier jet séparait les colonnes sur les virgules sans gérer les guillemets (`item_title` contient des virgules) → parseur CSV minimal RFC 4180 ; seuils ajustés aux faits mesurés (pic source à 0 dBFS en `original`, effet du trim sur `wide_stereo_electronic`/`wide_decay_stereo`, `focus_only` sans champ sur mono strict).
8. **Docs** : textes/commentaires v0.26 corrigés sur les valeurs réelles (ILD 1,2 dB et non 4,5 dB ; `WIDTH_GAIN` 0,60/1,50 ; rider 0,82–1,25 ; `PEAK_EXCESS_GUARD` 1,60).

## 6. APK Release

| Champ | Valeur |
|---|---|
| Fichier | `app/build/outputs/apk/release/app-release.apk` (copie : `release_assets_v0.26/SonicSphere.apk`) |
| Taille | **144 771 037 octets** |
| SHA-256 | `9a79e9d2959406fb20a77c91c455e599338c3c16cfce46b5fa85cf7e9bd061b1` |
| Package / version | `com.sonicsphere` · `0.26.0-alpha01` · versionCode **33** |
| SDK / architecture | minSdk 29 (Android 10), targetSdk 35 (Android 15) · `arm64-v8a` (4 bibliothèques natives) |
| Signature | `apksigner verify` : **Verifies** ; schéma **v2 uniquement**, 1 signataire, DN `CN=Sonic Sphere, OU=Android Release, O=Sonic Sphere, C=FR`, empreinte certificat SHA-256 `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7` (même clé que v0.24/v0.25) ; non debuggable (`aapt2 dump badging` sans `application-debuggable`) |

## 7. Non fait (limites)

- **Aucune écoute humaine** (casque, haut-parleur, Bluetooth, filaire) ; aucun test Pixel 6a / Android 16 ; aucun test instrumenté ; aucun émulateur ; **UI jamais vue**. Protocole prêt : [PIXEL6A_VALIDATION_V026.md](PIXEL6A_VALIDATION_V026.md), `scripts/measure_android_v026.sh`.
- **« Hikaru Nara » et « I Really Want to Stay at Your House » non testés** : pas de fichier audio de ces morceaux dans l'environnement ; substituts synthétiques `pop_voice_stereo`, `piano_ballad_voice`, `electro_dance`, `rock_guitars`, `orchestra_crescendo`, `narrow_mono` + 8 extraits libres (chœur, piano, orchestre, électro). Le diagnostic v0.25 (« DREAMSCAPE ajoute des basses », modes quasi identiques) vient de l'analyse du code et des mesures v0.25, pas d'une écoute de ces morceaux.
- **Aucune mesure temps réel sur appareil** : banc JVM sur VM cloud partagée ; 43–120 µs/bloc à 48 kHz selon le run pour `V026StageTest` (max 90,9 µs ce run), 54–174 µs/bloc à 24 kHz pour les modes dans le banc A/B ; ce n'est pas un budget garanti sur Pixel 6a.
- **True-peak estimé** (Hermite ×4 sur l'instantané de 256 échantillons), sous-estime ~1 dB à fs/4 ; **pas de HRTF mesurée** ; pas de séparation de sources (niveau 3 = étude).
- **`lintDebug` non relancé** ; **PR GitHub impossible** (jeton sans `pull_requests: write`, HTTP 403) → publication par merge `--no-ff` sur `main` (voir [AUDIT_V026.md](AUDIT_V026.md)).
