# Rapport de test — Sonic Sphere v0.28.0-alpha01 « AUDIBLE SPATIALIZATION BREAKTHROUGH »

**Date :** 29 décembre 2026 (UTC) · **Commit de code :** `5247900279fe5afd0b40b2557197ebcc04481e8d` · **Version :** `0.28.0-alpha01` (versionCode 35).
**Résumé :** 657 tests JVM, 92 suites, **0 échec, 0 ignoré** ; build Release OK ; APK vérifié. **Aucune écoute humaine, aucun Pixel 6a / Android 16, aucun test instrumenté, aucun émulateur, UI non vue.** « Hikaru Nara » et « I Really Want to Stay at Your House » **non testés** (indisponibles).

## 1. Tests JVM

Commande : `./gradlew --no-daemon testDebugUnitTest` (en ligne, sans `--offline`) → **`BUILD SUCCESSFUL in 10m 31s`**, `EXIT=0`.

| Mesure | v0.27.0-alpha01 | **v0.28.0-alpha01** | Écart |
|---|---|---|---|
| Tests exécutés | 639 | **657** | **+18** |
| Suites | 89 | **92** | +3 |
| Échecs | 0 | **0** | — |
| Erreurs | 0 | **0** | — |
| Ignorés | 0 | **0** | — |

Sources : 92 fichiers `app/build/test-results/testDebugUnitTest/TEST-*.xml` (attributs `tests`, `failures`, `errors`, `skipped` additionnés).

### Nouvelles suites v0.28 (18 tests)

| Suite | Tests | Échecs | Durée | Rôle |
|---|---|---|---|---|
| `V028StageTest` | 7 | 0 | 2,97 s | étage seul (48 kHz) : passthrough bit-exact, neutralité après changement de mode, crossovers LR4, basses coupées seulement, side boost, séparation des bandes, intégration `EngineCore` (télémétrie, active) |
| `V028BenchQcTest` | 10 | 0 | 0,50 s | **contrôle du banc livré** : existence et en-têtes des 5 CSV et des 25 WAV, tailles `44 + 1 440 000` / `44 + 1 536 000` octets, 48 kHz / 2 canaux / 16 bits, pairs de niveau égalisé, bornes de sécurité SMART (crête, TP estimé, saut, corrélation, silences ajoutés, sub, low, body, voix, écart inter-modes), supériorité CINEMATIC > DIRECTOR (azimut, ITD, 18/20 et 20/20), plages DREAMSCAPE, mouvements (span, croisements de zéro), largeur d'intensité, crêtes du mode voix |
| `V028AbComparisonTest` | 1 | 0 | 275,37 s | **banc A/B 48 kHz** : 20 matériaux × 11 configurations, 25 WAV, 5 CSV, mesures de performance |
| **Total v0.28** | **18** | **0** | | |

### Suites antérieures (conservées, toutes vertes)

- v0.27 : `V027StageTest` 6/6 (3,64 s), `V027BenchQcTest` 8/8 (0,25 s), `V027AbComparisonTest` 1/1 (100,59 s) — l'étage v0.27 reste intact et fonctionnel (`enableSpatialV027`), désactivé dans l'application.
- v0.25–v0.26, v0.23–v0.24, `V021UiContractTest` 7/7 (0,03 s), `V018*`, `V010*`, `V080DspSignalTest`, etc. : aucune régression (0 échec sur les 92 suites).

### Effets de bord du banc, traités

Le banc v0.28 (comme ceux de v0.27) réécrit les dossiers `docs/measurements/v021` à `v027` pendant `testDebugUnitTest`. Après la suite complète, **`docs/measurements/v023` à `v027` ont été restaurés** par `git checkout -- docs/measurements/v023 … v027` (aucune modification suivie dans `git status`). Le dossier `docs/measurements/v028` réécrit par la suite complète donne un résultat d'analyse **identique** à celui du banc #7 (diff vide hors chronométrage de performance, qui varie sur VM partagée).

## 2. Banc A/B 48 kHz (v0.28)

- **Rendus :** 20 matériaux (12 profils synthétiques : `voice_band`, `voice_solo`, `piano_solo`, `orchestra_crescendo`, `epic_orchestra`, `dynamic_transitions`, `electro_dance`, `electronic_dense`, `drums_perc`, `heavy_bass`, `wide_stereo_electronic`, `wide_decay_stereo` ; 8 extraits réels libres v0.21 : Chopin Nocturne Op.72 n°1, Chopin Nocturne op.32 n°1, Beethoven Symphonie n°5 ×2, Choral Compline, Monroeville Music Center 01 A001, Under The Spell ×2) × **11 configurations** (original, 3D, 4D, 8D, 16D, Dolby Atmos→`IMMERSIVE_360`, 360→`SPATIAL_360`, Reverb Room, DIRECTOR, CINEMATIC, DREAMSCAPE) = **220 rendus**.
- **Fichiers livrés** dans `docs/measurements/v028/` : `ab_summary_v028.csv` (220 lignes × 73 colonnes), `ab_modes_v028.csv` (340 lignes), `motion_v028.csv` (9 504 lignes), `ab_intensity_v028.csv` (96 lignes), `performance_v028.csv` (220 lignes), `README.md`, `wav/` (25 fichiers : 22 clips de 7,5 s et 3 paires de 8,0 s, PCM 48 kHz stéréo 16 bits, 1 440 044 / 1 536 044 octets), plus `scripts/analysis_v028.py`.
- **Vérifications automatiques** (`V028BenchQcTest`, 10/10) : aucune sortie SMART au-dessus de −0,26 dBFS de crête ; TP estimé max −0,05 dBTP ; saut max 1,94 ; corrélation SMART ≥ −0,12 ; aucun silence ajouté (course nulle ≤ source + 3,4 ms) ; sub 20–100 Hz ∈ [−1,2 ; +0,0] dB ; low ∈ [−1,5 ; +0,2] dB ; corps ∈ [−1,6 ; +1,5] dB ; voix ∈ [−1,35 ; +1,6] dB ; basses jamais demandées en boost (`max_bass_req` = 0,000) ; écart inter-modes ≤ 0,75 dB ; 25 WAV conformes ; demi-paires de niveau égalisé à ±0,04 dB.
- **Performance** (VM JVM partagée, 2 025 blocs de 256 par matériau et par mode) : DIRECTOR 165,3 µs/bloc (35,5× temps réel, min 16,7×), CINEMATIC 178,2 µs/bloc (38,2×, min 6,8× sur un pic isolé), DREAMSCAPE 149,7 µs/bloc (38,0×, min 20,0×) ; références 4D 135,1, 8D 173,9 µs/bloc. Chiffres non transposables tels quels sur téléphone.

## 3. Build Release et APK

Commande : `./gradlew --no-daemon assembleRelease` → **`BUILD SUCCESSFUL in 58s`**, `EXIT=0` (123 tâches, 14 exécutées).

| Champ | Valeur |
|---|---|
| Fichier | `app/build/outputs/apk/release/app-release.apk` (copie : `release_assets_v0.28/SonicSphere.apk`) |
| Taille | **144 934 877 octets** |
| SHA-256 | `5d738d74c9b978550f74fee7428a584f7f4b571b808aa7781bacd50fdfe5cfd1` |
| Sidecar | `SonicSphere.apk.sha256` (82 octets, même empreinte) |
| `aapt2 dump badging` | `package: name='com.sonicsphere' versionCode='35' versionName='0.28.0-alpha01'` ; `sdkVersion:'29'` ; `targetSdkVersion:'35'` ; `native-code: 'arm64-v8a'` ; `application-label:'Sonic Sphere'` |
| `apksigner verify` (v34.0.0) | `Verifies` ; v2 true, v1/v3/v3.1/v4 false ; 1 signataire ; `CN=Sonic Sphere, OU=Android Release, O=Sonic Sphere, C=FR` ; certificat SHA-256 `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7` (même clé que les versions précédentes) |
| Contenu dex | `classes.dex`, `classes2.dex`, `classes3.dex` ; `MusicSpatialStageV028` (5 occurrences, `classes2.dex`), `SmartSpatialDirectorV028` (3), `AudioQualityGuardianV028` (3) |
| Bibliothèques natives | `libandroidx.graphics.path.so`, `libonnxruntime.so`, `libonnxruntime4j_jni.so`, `libtensorflowlite_jni.so` |

La copie `release_assets_v0.28/SonicSphere.apk` (ignorée par Git, `*.apk`) est l'asset téléversé dans la pré-release ; le SHA-256 est vérifié après téléversement (digest GitHub) et le contrôle `scripts/check_readme_release.py --apk-file …` est exécuté après publication.

## 4. Documentation livrée

- Audit : [AUDIT_V028.md](AUDIT_V028.md) (anciens presets, chaîne v0.27, 10 causes, décisions).
- Mesures : [DSP_DIAGNOSTICS_V028.md](DSP_DIAGNOSTICS_V028.md), [SPATIAL_ENGINE_COMPARISON_V028.md](SPATIAL_ENGINE_COMPARISON_V028.md), [AB_COMPARISONS_V028.md](AB_COMPARISONS_V028.md), [measurements/v028/README.md](measurements/v028/README.md).
- Architecture et modes : [SMART_ARCHITECTURE_V028.md](SMART_ARCHITECTURE_V028.md), [DIRECTOR_V028.md](DIRECTOR_V028.md), [CINEMATIC_V028.md](CINEMATIC_V028.md), [DREAMSCAPE_V028.md](DREAMSCAPE_V028.md), [VOICE_SPATIALIZATION_V028.md](VOICE_SPATIALIZATION_V028.md), [BASS_PROCESSING_V028.md](BASS_PROCESSING_V028.md).
- Release : [RELEASE_NOTES_V028.md](RELEASE_NOTES_V028.md), [releases/v0.28.0-alpha01.md](releases/v0.28.0-alpha01.md), [PIXEL6A_VALIDATION_V028.md](PIXEL6A_VALIDATION_V028.md), ce rapport.

## 5. Ce qui n'a PAS été fait (et ne peut pas l'être ici)

| Élément | État | Conséquence |
|---|---|---|
| **Écoute humaine** (casque, haut-parleurs, téléphone) | **non faite** | les 6 critères d'acceptation ne sont **pas déclarés validés** ; seules les mesures numériques sont fournies |
| Pixel 6a / Android 16 | **non testé** (aucun appareil) | protocole et grille : [PIXEL6A_VALIDATION_V028.md](PIXEL6A_VALIDATION_V028.md) |
| Tests instrumentés Android / émulateur | **non lancés** | aucune vérification de l'application elle-même en v0.28 (ni UI, ni lecture réelle, ni Service) |
| Interface (UI) | **non modifiée, non vue** | le panneau SMART continue d'afficher les champs v0.27 (la télémétrie v0.28 est exposée dans `EngineHub` : `v028*`, export JSON `smartV028*`) |
| `lintDebug` | **non relancé** | aucun contrôle lint v0.28 ; seuls le build Release et les tests JVM |
| « Hikaru Nara », « I Really Want to Stay at Your House » | **non testés** (fichiers indisponibles, non téléchargés) | aucun résultat ne les concerne |
| Mesures temps réel (latence, CPU, batterie, thermique) | **non faites** | µs/bloc mesurés en JVM sur VM partagée uniquement |
| HRTF mesurée, séparation de sources | **non** (pas d'instrument) | ITD/ILD fixes ; DREAMSCAPE ne sépare pas les sources |
| « Dolby Atmos » | moteur absent du dépôt | le banc mappe « Dolby Atmos » sur `IMMERSIVE_360` (`atmos_360`), « 360 » sur `SPATIAL_360` |
| PR GitHub | **refusée** (HTTP 403, jeton sans `pull_requests: write`) | merge `--no-ff` sur `main` (voir [releases/v0.28.0-alpha01.md](releases/v0.28.0-alpha01.md)) |
| Validation niveau 3 (séparation, scènes, objets) | non traitée | hors périmètre v0.28 |

## 6. Reproductibilité

```bash
export JAVA_HOME=$HOME/tools/jdk17 ANDROID_HOME=$HOME/tools/android-sdk PATH=$HOME/tools/jdk17/bin:$PATH
./gradlew --no-daemon testDebugUnitTest        # ~10 min 30 s ; écrit docs/measurements/v021…v027 (à restaurer) et v028
git checkout -- docs/measurements/v023 docs/measurements/v024 docs/measurements/v025 docs/measurements/v026 docs/measurements/v027
python3 scripts/analysis_v028.py               # réimprime tous les chiffres cités dans les documents
./gradlew --no-daemon assembleRelease          # ~1 min (incrémental) à ~3 min
sha256sum app/build/outputs/apk/release/app-release.apk
```

`V028BenchQcTest` échoue si un seul seuil documenté n'est plus respecté par les CSV/WAV livrés.
