# RAPPORT DE TEST ET DE MESURE — V0.15.0-alpha01

Distinction des résultats : **PC** (VM cloud Linux, 4 vCPU, Python 3.12), **JVM** (tests unitaires Android sur la même VM), **émulateur** (non utilisé), **appareil physique Pixel 6a / Android 16** (**aucun test réalisé**), **écoute humaine** (**aucune**).

## 1. Build et tests (JVM)

Commande : `./gradlew testDebugUnitTest assembleDebug assembleRelease lintDebug` → **BUILD SUCCESSFUL**.

| Élément | Résultat |
|---|---|
| Tests unitaires JVM | **446 tests, 0 échec, 0 erreur, 0 ignoré** (54 suites ; +15 vs v0.14 : 5 `V015SmartStabilityTest`, 10 `AtmosphereArchitectureTest`) |
| `assembleDebug` | OK — `app-debug.apk` 54 734 432 o |
| `assembleRelease` | OK — `app-release.apk` **46 663 833 o** (260 fichiers) ; +16 384 o vs v0.14 |
| SHA-256 APK Release | `18aad9a0c9e0e8c39dd2829cabbc5524c40da5f223d02f9964919fbbbfa2349c` |
| `lintDebug` | 0 erreur, **15 avertissements**, 5 informations |
| SDK | compileSdk/targetSdk 35, minSdk 29 ; aucune nouvelle dépendance, aucune nouvelle permission |
| Ressources APK | `yamnet.tflite` 4 126 810 o + cartes + plasma ; **aucun** fichier MERT / Music2Emo / échantillon d'ambiance (vérifié par `unzip -l`) |

Tests de non-régression v0.15 :
- `V015SmartStabilityTest` (5) : bascule de type spatial (crossfade), 2400 blocs de changements extrêmes, entrée forte 1,15 FS + 10 couches, balayage de paramètres, bascule bypass rapide.
- `AtmosphereArchitectureTest` (10) : bibliothèque/licences, budgets de styles, refus de deviner, protection voix, hystérésis, événements, crossfade + arrêt immédiat, headroom, mono/déterminisme, indépendance bit-à-bit du moteur.
- `TelemetryAndSourcesTest` et `RealMusicDspTest` (modes multicouches 4 × 16D) : passent après avoir keyé les slots par (type, occurrence).

## 2. SMART Immersive (JVM, 48 kHz, blocs 512 = 10,667 ms)

| Scénario | v0.14 (avant correctif v0.15) | v0.15 |
|---|---|---|
| Bascule ORBIT_8D ↔ SPATIAL_3D, pas max | 0,0897 FS | **0,0360 FS** (pente naturelle du signal ≈ 0,036) |
| 2400 blocs, plan changé chaque bloc, 5 types spatiaux + reverb/haas/widener/crossfeed/bass/tone, pas max | 0,0738 FS | **0,0364 FS** |
| Blocs silencieux / swapFades / limiterResets (churn) | 0 / 0 / 0 | 0 / 0 / 0 |
| Temps de rendu par bloc (VM partagée) | p50 0,202 ms · p99 0,409 ms · max 5,27 ms | p50 0,13–0,53 ms · p99 0,33–1,74 ms · max 1,18–7,63 ms (2 exécutions) |
| Balayage de paramètres, pas max | 0,0428 FS | 0,0451 FS |
| Entrée 1,15 FS, 10 couches, +6 dB : pic sortie | 0,97 FS | 0,97 FS, 0 non-fini, 0 reset |
| Bypass répété : swapFades / limiterResets | 20 / 20 | 20 / 20, pas max 0,0362 FS |

Détail : `docs/SMART_STABILITY_V015.md`. **Aucune mesure d'underrun, CPU, RAM, énergie sur appareil ; pas de validation Pixel 6a.**

## 3. Music2Emo (PC)

- Inférence réelle exécutée sur 8 extraits de 10 s (commit amont `c5f7984`, torch 2.3.1+cpu) : 1,02–1,35 s/extrait (2,28 s au premier), chargement 5,27–5,82 s, RSS après chargement 563–842 Mo, pic 1 225–1 487 Mo. Résultats valence/arousal/humeurs : `docs/AI_MUSIC_V015.md`.
- Export ONNX vérifié : tête **4 328 431 o** (parité 6,7e-6 / 2,4e-6 ; 0,178 ms/appel PC) versionnée dans `training/music2emo/artifacts/` ; MERT **235 857 289 o** (parité 1,31e-6 ; 0,53 s / 10 s) non versionné (CC-BY-NC). MERT int8 59,4 Mo : cosinus 0,827, plus lent → rejeté.
- **Intégration Android : non réalisée** — blocage licence MERT CC-BY-NC-4.0 + taille + front-end accords/tonalité non porté. Alternatives : `docs/AI_MUSIC_V015.md` §5.

## 4. VibeNet (PC)

- ONNX 18 526 438 o, GPL-3.0-or-later ; chargement 1,01 s, 0,02–0,28 s/extrait, RSS ~292–304 Mo. 8 prédictions complètes : `docs/VIBENET_V015.md`.
- Comparaison n = 8 (un morceau) : valence Spearman −0,167 / Pearson −0,432 ; arousal↔énergie Spearman −0,429 / Pearson −0,768. Non généralisable. **Non intégré** (GPL).

## 5. SMART Artistic Atmosphere (JVM)

Architecture + 4 textures procédurales + directeur + mixer de bus : 10 tests, 0 échec. Mesuré en JVM : premier bloc de fondu < 0,01 FS ; pas max < 0,01 FS ; lit ≤ 0,02 FS avec musique à 0,95 FS (somme ≤ 0,97 FS) ; arrêt immédiat → zéros exacts ; sortie du moteur d'origine bit-à-bit identique avec/sans bus. **Non branché sur la lecture ; aucun test appareil ni écoute.**

## 6. Capture externe

Aucun code modifié, aucun test réel (pas d'appareil). Audit API/licences : `docs/EXTERNAL_AUDIO_CAPTURE_V015.md`.

## 7. Non réalisé / non vérifiable sans appareil

- Validation Pixel 6a / Android 16 : écoute, underruns, CPU/RAM/énergie, latence, capture YouTube/Musicolet, compatibilité Android 16 réelle (targetSdk 35).
- Tests instrumentés et émulateur : non exécutés.
- Entraînement/distillation IA : non réalisé (licences NC, pas de dataset commercial libre, 4 vCPU sans GPU).
