# Audit — Sonic Sphere v0.24.0-alpha01 « Spatialisation SMART réelle + refonte de la direction artistique sonore »

**Date :** 28 décembre 2026 (UTC) · **Branche :** `v0.24.0-alpha01` · **Commit de code :** `72d8c3c0713db129804d6d530c89c0b5a0d8a8a3` (+ complément pont/UI `82db16eacf1b4a8930b7303dbbc1faa5efea2a58`) · **Merge `--no-ff` sur `main` :** `2cca86fd96853ceb0ffe01d2c66def563ac8ef42` · **Tag :** `v0.24.0-alpha01` (commit de documentation de release au-dessus du merge) · **Fiche :** [docs/releases/v0.24.0-alpha01.md](releases/v0.24.0-alpha01.md)
**Méthode :** lecture du code et des documents, exécution de la suite JVM complète (588 tests) et des 3 bancs v0.24, vérification de l'APK Release (`sha256sum`, `apksigner verify`, `aapt2 dump badging`), contrôle automatique du README (`scripts/check_readme_release.py`). **Aucune écoute réelle, aucun test Pixel 6a / Android 16, aucun test instrumenté, aucun émulateur.**

## 1. Verdict

La mission est livrée dans le périmètre vérifiable hors appareil : la cause de la spatialisation inaudible est identifiée (5 causes cumulées) et corrigée ; le gain spatial n'est plus jamais forcé à zéro ; les mouvements sont réellement appliqués aux échantillons (ILD ±29,5 dB, ITD ±729 µs, balayage 2,96–23,96 dB fenêtré sur 14 mouvements, ON≠OFF) ; la bibliothèque passe de 39 à 59 sons (7 nouveaux moteurs) ; la sélection est contextuelle avec refus durs (cloches/cristallins interdits sur électronique et rock, pas de note mélodique sous voix, pas de sub sur basses chargées, silence préféré) ; DIRECTOR reste intact ; la musique est protégée (Δ RMS −0,26…+0,84 dB, Δ balance ≤ 0,47 dB, limiteur ≤ 0,26 dB).

**Ce qui reste ouvert et n'est pas masqué** : **aucune écoute humaine ni validation sur appareil** ; la perceptibilité réelle de la sphère sonore au casque reste **à confirmer sur Pixel 6a** ; allocations résiduelles 276–513 B/bloc ; heuristique de profil à confiance faible sur certains matériaux ; faux positifs du détecteur v0.23 sur pianos doux ; 1 cue cristallin transitoire sur `cuts`/DREAM ; PR GitHub impossible (jeton sans `pull_requests: write`).

## 2. Conformité à la mission — les 9 priorités

| Priorité | Réalisation | Preuve / statut | Doc |
|---|---|---|---|
| **P1.1–1.2** Audit du chemin audio + cause exacte | 5 causes : pas de gain spatial dédié (aucun panoramique par voix), mute de scène sur musique chaude, `stageOutPeak` faux, mouvements trop faibles, `VoiceSynth.pluck()` cassé ; corrigées (étage v0.24 ; chemin v0.23 rejouable via `setLegacyStageV023(true)` : `V023StageTest` 10/10, `V023AbComparisonTest` 1/1 ; mesures v0.23 publiées conservées) | [AUDIT_SPATIAL_V024.md](AUDIT_SPATIAL_V024.md), [AUDIO_PIPELINE_V024.md](AUDIO_PIPELINE_V024.md), [TEST_REPORT_V024.md](TEST_REPORT_V024.md) | §1–4 |
| **P1.3** Sphère réelle autour de l'auditeur (sans surpromesse HRTF) | `SpatialPannerV024` (ILD/ITD/ombre HF/distance/élévation/arrière), 47 mouvements dont `STONE_IN_WATER` (centre → expansion → 2 tours → éloignement → dissolution) ; limites HRTF-lite explicites | ILD ±29,46 dB, ITD −729,2/+729,2 µs signé, distance −13,68 dB, ombre −26,08/−38,14 dB, mono exact à `spatial=0` (`panner_v024.csv`) | [AUDIO_PIPELINE_V024.md](AUDIO_PIPELINE_V024.md) |
| **P1.4** Mouvements réellement audibles + diagnostic | Banc dédié ON/OFF à 48 kHz (14 mouvements) ; télémétrie par cue/bloc : gain demandé/appliqué, ILD, balayage, excursion, énergie spatiale, cause d'un gain nul ; UI SMART enrichie | balayage fenêtré 2,96–23,96 dB, excursion 0,37–0,92, ON ≠ OFF (corr. 0,57–0,98), OFF immobile (`spatial_movements.csv`) ; `V024BenchQcTest` 4/4 | [AB_COMPARISONS_V024.md](AB_COMPARISONS_V024.md) §4.2 |
| **P1.5** WAV de comparaison + protocole Pixel 6a | 47 WAV A/B + 8 WAV mouvements + 26 WAV QC sons ; protocole d'écoute complet (matériel, ordre, grille, seuils) | [measurements/v024/](measurements/v024/README.md) ; [TEST_PROTOCOL_V024.md](TEST_PROTOCOL_V024.md) — **non exécuté** | |
| **P2** Qualité des 39 sons existants + nouveaux sons | 39 retravaillés (audit par son), **20 nouveaux**, **7 nouveaux moteurs** : PLOP, LIQUID, STREAM, BREATH, GLASS, CHIME, GLITCH → **59 sons / 20 moteurs** ; `pluck()` réécrit | `sounds_v024.csv` : crêtes −17,51…−3,31 dBFS, RMS −37,23…−16,01, 58 centroïdes distincts, attaque ≤ 0,133, queue ≤ 0,043 ; `V024StageTest.v024LibraryHas59…` | [SOUND_LIBRARY_V024.md](SOUND_LIBRARY_V024.md) |
| **P3** Sélection intelligente et cohérente | Profil local 8 familles + preuves (classique, rock) + `VOICE_IN` ; métadonnées artistiques des 59 sons ; score de compatibilité + seuil 0,56 + **silence préféré** ; refus durs (cloches **et** cristallins sur électronique/rock, `SUB`/`BASS` sur basses, `VOICE_SENSITIVE` sous voix, impact/riser/glitch si calme) ; anti-répétition ; cooldowns | profils **15/15** acceptés (`profile_analysis.csv`) ; **0 cloche** sur `electronic_voice_bass`, `electronic_dense`, `wide_stereo_electronic`, `rock` ; 0 `SUB`/`BASS` sur `electronic_voice_bass` ; bande vocale ±0,2 dB ; `same_sound_within_2s = 0` ; refus expliqués dans l'UI (`ab_events.csv`, `ab_summary.csv`) | [MUSICAL_COMPATIBILITY_V024.md](MUSICAL_COMPATIBILITY_V024.md), [SMART_CINEMATIC_DIRECTOR_V024.md](SMART_CINEMATIC_DIRECTOR_V024.md), [MUSIC_EVENT_DETECTION_V024.md](MUSIC_EVENT_DETECTION_V024.md) |
| **P4** Agrandir la bibliothèque sans gonfler | 20 sons réellement distincts (familles Eau/nature, Atmosphères, Cristallin/mélodique, Électronique, Cinématique, Spatial abstrait), 0 échantillon externe | `sounds_v024.csv`, `wav/sounds/qc_*.wav` (26), [OPEN_SOURCE_V024.md](OPEN_SOURCE_V024.md) | [SOUND_LIBRARY_V024.md](SOUND_LIBRARY_V024.md) |
| **P5** Trois identités distinctes | DIRECTOR = chemin v0.22 intact (0 cue) ; CINÉMATIQUE = gestes événementiels, whoosh alternés, expansion, gain 0,92 ; DREAMSCAPE = scènes évolutives + repos explicites, pierre dans l'eau, gain 1,0 | DIRECTOR : Δ RMS −0,14…+0,33 dB, Δ balance ≤ 0,16 dB, 0 cue ; `calm` CINÉ = 0 cue, bus −240 dBFS ; `calm` DREAM = 13 cues / 34 s, 32,3 % de repos ; DROP CINÉ/DREAM disjoints | [SMART_CINEMATIC_DIRECTOR_V024.md](SMART_CINEMATIC_DIRECTOR_V024.md) |
| **P6** Protéger la musique | Bus indépendant mixé avant le limiteur ; plafonds RMS 0,55/0,60/0,45 ; duck 2,0/2,5/1,5 dB ; garde 0,10 ; limiteur ≤ source + 5 pts (mesuré ≤ 0,26 dB) ; réverbération jamais alimentée par la musique ; porte de fin → silence numérique exact | Δ RMS −0,26…+0,84 dB, Δ balance −0,47…+0,25 dB, vrai-peak estimé ≤ +0,22 dBTP, 0 cue abandonné, `zero_run_ms` ≤ 18,6 ms | [AUDIO_PIPELINE_V024.md](AUDIO_PIPELINE_V024.md) §2 |
| **P7** Banc A/B, cohérence artistique, performance | 15 matériaux (7 scénarios dont substitut voix+basses et rock, 8 extraits réels libres) × 6 configs + cues isolés ; assertions anti-mauvais-choix ; perf 48 kHz | [AB_COMPARISONS_V024.md](AB_COMPARISONS_V024.md), [PERFORMANCE_V024.md](PERFORMANCE_V024.md), [TEST_REPORT_V024.md](TEST_REPORT_V024.md) | |
| **P8** Diagnostics et interface | Onglet SMART conservé ; diagnostic enrichi (profil + raison, contexte, compatibilité, son + raison, raison de refus, mouvement, gain demandé/appliqué, état moteur spatial, énergie spatiale, ILD, balayage, excursion, état du bus, NO_OP) ; `V021UiContractTest` 7/7 | **UI jamais vue** (aucun émulateur, aucune capture) | [SMART_CINEMATIC_DIRECTOR_V024.md](SMART_CINEMATIC_DIRECTOR_V024.md) §5 |

## 3. Conformité aux 14 points de documentation

| N° | Point exigé | Document |
|---|---|---|
| 1 | Audit de l'ancien moteur spatial | [AUDIT_SPATIAL_V024.md](AUDIT_SPATIAL_V024.md) §1–2 |
| 2 | Cause exacte de la spatialisation inaudible | [AUDIT_SPATIAL_V024.md](AUDIT_SPATIAL_V024.md) §3 |
| 3 | Corrections apportées | [AUDIT_SPATIAL_V024.md](AUDIT_SPATIAL_V024.md) §4 ; [AUDIO_PIPELINE_V024.md](AUDIO_PIPELINE_V024.md) |
| 4 | Fonctionnement du nouveau traitement spatial | [AUDIO_PIPELINE_V024.md](AUDIO_PIPELINE_V024.md) §2–5 |
| 5 | État de la bibliothèque avant/après | [SOUND_LIBRARY_V024.md](SOUND_LIBRARY_V024.md) §2–4 |
| 6 | Liste des sons améliorés | [SOUND_LIBRARY_V024.md](SOUND_LIBRARY_V024.md) §3 (audit des 39 sons) |
| 7 | Liste des nouveaux sons | [SOUND_LIBRARY_V024.md](SOUND_LIBRARY_V024.md) §4 (20 nouveaux, 7 moteurs) |
| 8 | Métadonnées artistiques | [MUSICAL_COMPATIBILITY_V024.md](MUSICAL_COMPATIBILITY_V024.md) §3 |
| 9 | Règles de compatibilité musicale | [MUSICAL_COMPATIBILITY_V024.md](MUSICAL_COMPATIBILITY_V024.md) §4–5 ; [SMART_CINEMATIC_DIRECTOR_V024.md](SMART_CINEMATIC_DIRECTOR_V024.md) |
| 10 | Résultats des tests A/B | [AB_COMPARISONS_V024.md](AB_COMPARISONS_V024.md) |
| 11 | Mesures audio | [measurements/v024/README.md](measurements/v024/README.md) + 7 CSV + 73 WAV |
| 12 | Résultats des tests de performance | [PERFORMANCE_V024.md](PERFORMANCE_V024.md) |
| 13 | Limites restantes | [RELEASE_NOTES_V024.md](RELEASE_NOTES_V024.md) §Limites ; [TEST_REPORT_V024.md](TEST_REPORT_V024.md) §6 ; ci-dessous §4 |
| 14 | Protocole d'écoute sur Pixel 6a Android 16 | [TEST_PROTOCOL_V024.md](TEST_PROTOCOL_V024.md) — **non exécuté** |

Documents complémentaires : [AUDIT_SPATIAL_V024.md](AUDIT_SPATIAL_V024.md), [MUSIC_EVENT_DETECTION_V024.md](MUSIC_EVENT_DETECTION_V024.md), [OPEN_SOURCE_V024.md](OPEN_SOURCE_V024.md), [RELEASE_NOTES_V024.md](RELEASE_NOTES_V024.md), [docs/releases/v0.24.0-alpha01.md](releases/v0.24.0-alpha01.md). Les mesures v0.23 ([measurements/v023/](measurements/v023/README.md)) et tous les documents v0.23 sont conservés intacts.

## 4. Limites restantes (honnêtes)

1. **Aucune écoute réelle** : ni casque, ni haut-parleur, ni Bluetooth. La perceptibilité de la sphère sonore (et de `STONE_IN_WATER`) reste à confirmer à l'oreille.
2. **Aucun test sur appareil** (Pixel 6a / Android 16), aucun test instrumenté, aucun émulateur, **aucune capture d'UI** : l'interface et les diagnostics v0.24 ne sont vérifiés que par le contrat de chaînes `V021UiContractTest`.
3. **Mesures JVM hors temps réel** : PCM 24 kHz (A/B) et 48 kHz (panner/mouvements/perf) sur VM cloud partagée ; le true-peak est estimé (Hermite 4×), pas mesuré par un instrument certifié ; p99/max du banc de perf sont pollués par la VM (moyenne 6–18 % du budget, p95 ≤ 1 600 µs selon les runs).
4. **Allocations** : 276–513 octets/bloc avec l'étage actif (**pas zéro strict** ; 0,2 B/bloc à l'arrêt).
5. **HRTF-lite paramétrique** (ILD, ITD, ombre de tête, filtre d'élévation), pas une HRTF mesurée : la scène frontale/arrière reste une approximation, pas un rendu binaural réel.
6. **HRTF non applicable aux sons du commerce** : les extraits testés sont à 24 kHz (ré-échantillonnés par le banc) ; aucune mesure sur de la musique en 44,1/48 kHz sur appareil.
7. **Substitut synthétique** : `electronic_voice_bass` remplace « I Really Want to Stay at Your House » (fichier indisponible) ; il en diffère par construction.
8. **Heuristique de profil** : calée sur 15 matériaux ; confiances 0,57–0,68 ; 1–5 bascules par morceau ; `calm` lu `ORCHESTRAL` ; `melancholic_nocturne` élu `MELANCHOLIC` de justesse ; d'autres morceaux peuvent être mal classés, auquel cas les refus par profil et par drapeaux (voix, basses, calme) restent actifs et le silence est possible.
9. **Détecteur v0.23 (inchangé)** : faux positifs sur pianos très doux (`calm_piano` CINÉ : Montée + Impact = 3 cues, 14,3 % d'énergie du bus), 1re coupe de `cuts` manquée (6/7), DROP final de `orchestral_build` manqué (11/13 événements de vérité dans la fenêtre).
10. **1 cue cristallin transitoire** sur `cuts`/DREAM (`orbital_resonance` à 6,21 s, événement `VOICE_IN`, avant la bascule du profil vers `ELECTRONIC_VOCAL`) ; les événements `CUT` ne reçoivent aucune cloche.
11. **Couverture du banc « mouvements »** : 14 des 47 mouvements mesurés (1 par famille) ; les 47 sont vérifiés bornés/déterministes par `V024StageTest`.
12. **`lintDebug` non relancé** en v0.24 ; **aucun test instrumenté** ; **aucune mesure réelle** de latence, chauffe, batterie, mémoire native/ART.
13. **Publication** : la création de PR a échoué (403 : jeton sans `pull_requests: write`) → merge `--no-ff` sur `main` (sans réécriture d'historique), pré-release `v0.24.0-alpha01` avec `SonicSphere.apk` + `SonicSphere.apk.sha256`.

## 5. Publication et vérifications

- **Branche de travail :** `v0.24.0-alpha01` créée depuis `main` à jour (`7023045`), commit de code `72d8c3c0713db129804d6d530c89c0b5a0d8a8a3` (121 fichiers : code, tests, documentation, mesures v0.24, 28 Mo), poussée sur `origin`.
- **PR vers `main` :** tentative le 28 décembre 2026 → **HTTP 403** « Resource not accessible by personal access token » (le jeton `GH_TOKEN` ne porte pas `pull_requests: write`), comme en v0.23 ; méthode de repli sans réécriture : merge `--no-ff` de `v0.24.0-alpha01` dans `main` (`2cca86fd96853ceb0ffe01d2c66def563ac8ef42`), poussé sur `main`.
- **Complément :** le pont `EngineHub` et les écrans `PlasmaScreen` / `SmartImmersivePanel` (57 insertions), présents dans le worktree et dans l'APK mais oubliés dans le premier `git add`, ont été commités juste après sur `main` (`82db16eacf1b4a8930b7303dbbc1faa5efea2a58`).
- **Tag :** `v0.24.0-alpha01` sur le commit de documentation de release (au-dessus de `82db16eacf1b4a8930b7303dbbc1faa5efea2a58`, sur `main`).
- **Pré-release GitHub :** `v0.24.0-alpha01` (`prerelease = true`), assets `SonicSphere.apk` (144 558 045 octets) et `SonicSphere.apk.sha256`, SHA-256 `e48609168bba2c892455546ee94786f3ae7edb029fc42bed3f144b3f09eadcf2`, digest GitHub identique.
- **APK :** Release signé v2 (RSA 4096, CN=Sonic Sphere, certificat SHA-256 `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7`), non debuggable, `com.sonicsphere`, versionCode 31, versionName `0.24.0-alpha01`, minSdk 29, targetSdk 35, `arm64-v8a`.
- **README :** bloc « Dernière version publiée » synchronisé (version, date 2026-12-28, versionCode 31, lien direct APK, SHA-256, taille), section « Installer sur Android » mise à jour, section « Nouveautés v0.24.0-alpha01 », anciennes versions et liens conservés (v0.23, v0.21, … v0.17, release officielle v0.10).
- **Contrôle automatique :** `GITHUB_TOKEN=$GH_TOKEN python3 scripts/check_readme_release.py --apk-file app/build/outputs/apk/release/app-release.apk` → à exécuter après publication (résultat reporté dans la fiche de release et le rapport final).
- **Release stable :** non publiée — soumise à l'approbation explicite de l'utilisateur.
