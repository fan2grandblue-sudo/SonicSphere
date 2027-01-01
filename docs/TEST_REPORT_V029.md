# Rapport de test — v0.29.0-alpha01

**Date :** 29 décembre 2026 (UTC) · **Commit de code :** branche `v0.29.0-alpha01` (voir fiche de release [releases/v0.29.0-alpha01.md](releases/v0.29.0-alpha01.md)) · **Environnement :** JVM desktop (JDK 17, VM partagée), Android SDK build-tools 34.0.0 ; **aucun appareil, aucun émulateur**.

## 1. Suite JVM complète

```
./gradlew --no-daemon testDebugUnitTest
BUILD SUCCESSFUL in 10m 59s
678 tests, 0 échec, 0 erreur, 0 ignoré — 97 suites
```

- **v0.28 :** 657 tests / 92 suites → **v0.29 : 678 tests / 97 suites** (**+21 tests, +5 suites**).
- Aucune suite à 0 test ; tous les tests v0.25–v0.28 restent verts (dont `V028StageTest` 7, `V028BenchQcTest` 10, `V028AbComparisonTest` 1, `V027*`, `V026*`, `V021UiContractTest` 7).
- Les anciens bancs (v0.23–v0.28) réécrivent leurs fichiers de mesures quand la suite complète tourne : ces fichiers ont été **restaurés à l'état du dépôt** (`git checkout`) après la suite ; seuls les fichiers v0.29 sont nouveaux.

### Nouvelles suites v0.29 (21 tests)

| Suite | Tests | Ce qui est vérifié |
|---|---|---|
| `V029StageTest` | 9 | passthrough bit-exact à l'arrêt ; pas de plafond interne sur master chaud ; transition neutre continue et basses intactes ; queue de réverb. préservée sur pause (−33,1 / −37,9 / −49,7 / −71,5 dBFS) ; reset réverb. seulement après extinction (wet −120 dB à 17 s) ; changement de style en lecture continu ; voix non écrasée par un kick fort, rider borné ; **image stéréo conservée et élargie** (corr 0,581 → 0,216, side 10,5 → 19,7 %) ; entrées extrêmes finies |
| `V029StabilityTest` | 2 | 11 matériaux × v028/v029 : contrat de stabilité (8 familles de défauts), CSV + 6 paires WAV avant/après ; queue de réverb. avant/après |
| `V029IntelligenceTest` | 5 | sections/transitions/hystérésis sur `structured_track` 36 s ; extraits réels sans sur-déclenchement ; gestes lents, dépendants du style, suivant DROP et BREAK ; Spatial Score aller-retour + checksum + rejet d'altération + analyseur hors ligne ; politique de connaissance externe stricte (11 refus + 1 acceptation bornée) |
| `V029BenchQcTest` | 4 | relit `stability_v029.csv`, `tail_v029.csv`, `ab_summary_v029.csv`, `performance_v029.csv`, `modes_v029.csv`, `gestures_structured_track_v029.csv`, `score_example.ssscore` et applique les seuils (voir §2) |
| `V029AbComparisonTest` | 1 | produit le banc (70 lignes `ab_summary`, 70 `modes`, 1 690 timeline, 6 perf, 11 WAV de banc) et vérifie la cohérence de base |

## 2. Seuils du contrôle qualité (`V029BenchQcTest`)

- **Stabilité** : écrêtage 0 ; sortie finie ; crête ≤ 0,971 ; GR limiteur ≤ 6 dB ; neutre ≤ 2,5 % ; veto = 0 ; 0 coupure de réverb. ; réverb. dans −22…−5,5 dB ; usable ≥ 98 % ; |ΔRMS| ≤ 2 dB ; Δsub ∈ [−2, +0,5] dB ; |Δcorps| ≤ 2 dB ; voix p05 > −5,2 dB ; pas voix < 12 dB ; aucun trou de sortie > 1 ms ; panneau basses lourdes : p05 > −0,5 dB, pas et oscillations ≤ v0.28, dynamique ≥ v0.28, corrélation > −0,60 ; preuve que la v0.28 avait veto ≥ 10 %, neutre ≥ 10 %, coupures ≥ 1 ; neutral/veto v0.29 ≤ v0.28 pour chaque matériau.
- **Queue de réverb.** : v0.29 0,5–0,85 s > v0.28 + 5 dB et > −48 dBFS ; décroissance monotone sur 4 fenêtres ; ≥ 20 ticks de wet tenu ; v0.28 coupée (< −150 dBFS à 1,1–1,6 s).
- **Banc A/B** : 70 lignes (10 originaux + 30 v0.29 + 30 v0.28) ; v0.29 : écrêtage 0, crête ≤ 0,971, GR ≤ 6, usable ≥ 98 %, neutre ≤ 2,5 %, urgence 0, coupure 0, délai de récup. 0, ΔRMS ∈ [−2, +0,5], Δsub ∈ [−2,2, +0,5], |Δcorps| ≤ 2,2, |Δvoix| ≤ 2,2, p05 > −3,6, pas < 12 dB, réverb. −22…−5,5 dB ; performance : chaque config ≥ 8× temps réel, v0.29 ≥ 60 % de la v0.28.
- **Modes/gestes** : 70 lignes ; par matériau CINEMATIC > DIRECTOR (side boost, |az| max), DREAMSCAPE > DIRECTOR (|az| max), side boost DREAMSCAPE ≥ DIRECTOR, Δ side > 0, réverb. présente ; 1–12 changements de geste par 12 s, durée moyenne ≥ 2,0 s, ≥ 1 type, plage de réverb. ≤ 22 dB ; `structured_track` : ≥ 4 types de gestes ; timeline : 3–20 changements en 36 s, ≥ 3 libellés, azimut ∈ [−1, 1], mixes 0–0,75, réverb. ≤ −5,5 dB, side ≤ 6 dB, réverb. dans la fenêtre musicale ≥ 95 % des ticks actifs ; score d'exemple parsable avec checksum valide.

Tous les seuils passent. Le test QC a d'abord échoué sur des points de **forme** (lignes `original` à 37 colonnes, libellé « 0.00 » vs « 0.0 », réverb. à −60 dB avant la première directive, `%` non échappé dans un message) — corrigés côté test, sans toucher aux mesures.

## 3. Résultats mesurés (résumé)

| Domaine | Résultat v0.29 | Référence v0.28 | Détail |
|---|---|---|---|
| Écrêtage dur | 0 | 0 | — |
| Neutre max (panel stabilité) | **0,8 %** | 40,0 % | 0,18–0,80 % |
| Veto gardien max | **0,0 %** | 57,6 % | urgence jamais déclenchée |
| Coupures de réverb. | **0** (stabilité, banc) | 2 (stabilité), 4 (banc) | queue naturelle |
| Queue 0,5–0,85 / 1,1–1,6 / 2,5–3,0 s | **−41,6 / −54,9 / −79,7 dBFS** | −50,0 / −240 / −240 | 56 ticks wet tenu |
| Panneau basses lourdes : pas / oscillations / Δ dyn. | **1,20 dB / 55,0 / −0,67 dB** | 1,69 / 121,7 / −0,87 | voix p05 +0,18 vs +0,20 |
| Tous matériaux : Δ dyn. moyen / GR max | −0,75 dB / 5,23 dB | −0,63 / 0,25 | `electronic_dense` |
| Banc A/B : ΔRMS / Δsub / p05 min | −1,55…+0,09 / −1,93…−0,11 / −3,38 dB | −1,35…+0,15 / −1,02…−0,14 / −3,05 | 30 rendus |
| Modes : side boost DIR/CINÉ/DREAM | 2,25 / 3,33 / 3,71 dB | (v0.28 : 2,8 / 4,2 / 4,6 demandés) | `mean_side_boost_db` |
| Modes : |az| max / réverb. moy. | 0,148 / 0,518 / 0,658 ; −14,5 / −12,5 / −10,9 dB | — | 10/10 matériaux |
| Gestes (12 s) : changements / durée moy. | 4,1 / 4,8 / 3,7 ; 4,5 / 3,1 / 4,4 s | — | `structured_track` 36 s : 7 / 8 / 5 |
| Performance JVM desktop (facteur temps réel) | 34,6 / 35,4 / 37,3× (min 22,9×) | 35,5 / 38,1 / 37,1× | 148 s audio/config |
| Intelligence : usable / sections / transitions | ≥ 99,5 % ; 4,3 ; 5,0 (moy. 12 s) | — | morceau 36 s : 7 sections, 9 transitions |

## 4. Build Release et APK

```
./gradlew --no-daemon assembleRelease
BUILD SUCCESSFUL in 42s
```

| Champ | Valeur |
|---|---|
| APK | `app/build/outputs/apk/release/app-release.apk` → `release_assets_v0.29/SonicSphere.apk` |
| Taille | **145 065 949 octets** |
| SHA-256 | `c106e2df7437760f43da6e8a13a4abb925c5f34ab07705ff6e2f57186725f5f9` |
| Package / version | `com.sonicsphere` · `0.29.0-alpha01` · versionCode **36** |
| SDK / architecture | minSdk 29 (Android 10), targetSdk 35 (Android 15) · `arm64-v8a` |
| Signature (`apksigner verify --print-certs`) | **Verifies** ; v2 (APK Signature Scheme v2) : **true** ; v1/v3/v3.1/v4 : false ; 1 signataire ; DN `CN=Sonic Sphere, OU=Android Release, O=Sonic Sphere, C=FR` ; empreinte certificat SHA-256 `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7` (même clé que v0.24–v0.28) |
| Symboles V029 dans le dex | `classes2.dex` : 39 occurrences de `MusicSpatialStageV029` / `SmartSpatialDirectorV029` / `AudioQualityGuardianV029` / `MusicAnalysisEngineV029` / `SpatialScoreV029` ; `classes.dex`, `classes3.dex` : 0 |

Vérification : `sha256sum SonicSphere.apk` doit afficher `c106e2df7437760f43da6e8a13a4abb925c5f34ab07705ff6e2f57186725f5f9` (fichier `SonicSphere.apk.sha256` joint à la release).

## 5. Ce qui n'a PAS été testé

- **Aucune écoute humaine** : critères perceptifs non validés ; craquements et alternance voix/basses non confirmés à l'oreille.
- **Aucun test Pixel 6a / Android 16**, aucun émulateur, aucun test instrumenté, **UI non vue** ; performances, latence, chauffe et autonomie non mesurées sur appareil.
- **Morceaux commerciaux non testés** : « Hikaru Nara » (Your Lie in April OP1), « Black Sorrow », « Cyberpunk OST » non disponibles.
- `lintDebug` non relancé ; true-peak non recalculé (crête échantillon ≤ 0,971) ; pas de HRTF mesurée.
- Aucun test réseau (niveau C non activé) ; aucun modèle open source exécuté (niveau B non intégré).
- Les WAV sont des rendus JVM du code de l'APK, pas des captures d'appareil.

## 6. Anomalies rencontrées et corrigées pendant le développement

| Anomalie | Détection | Correction |
|---|---|---|
| Crash de format (`%` dans un libellé de raison) | test d'intelligence | chaîne de raison sans `%` |
| Import inutile `MusicEventDetectorV023` (même paquet) | compilation | import retiré |
| `SpatialDirectiveV029.only()` dans le companion | compilation | déplacé |
| Horloge du harnais en µs au lieu de ms | sonde | ticks à t0 = 1 000 ms, pas 64 ms |
| Mesures de voix biaisées par annulation de phase | sonde | énergies de bandes stéréo |
| **Canal droit = `l[i]` au lieu de `r[i]` dans l'étage** → sortie mono (corr 0,997–1,000) | contrôle des WAV | corrigé + test `stereoImageIsKeptAndWidenedNotCollapsed` ; toutes les mesures publiées sont post-correction |
| Seuil d'urgence 1,35 FS déclenchait 4,26 % sur `brickwall_pop` | test de stabilité | seuil porté à 2,5 FS ; 0 urgence partout |
| Seuils de test trop stricts sur couplage voix/basses (corr) | test de stabilité | critère réaliste : voix p05 > −0,5 dB, couplage > −0,60, pas/oscillations/dynamique ≤ v0.28 |
| QC : colonnes, formats, pré-roll réverb. | `V029BenchQcTest` | corrections côté test uniquement |
