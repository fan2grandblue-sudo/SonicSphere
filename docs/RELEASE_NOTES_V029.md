# Notes de version — Sonic Sphere v0.29.0-alpha01 « AUDIO STABILITY, MUSICAL INTELLIGENCE & ARTISTIC DIRECTION »

**Date :** 29 décembre 2026 (UTC) · **Type :** pré-release de test (pas une release stable) · **versionCode :** 36 · **versionName :** `0.29.0-alpha01` · **Branche :** `v0.29.0-alpha01`.
**Point de départ :** `main` `5f2c80f` (v0.28.0-alpha01). **Aucune écoute humaine**, **aucun test Pixel 6a / Android 16**, **UI non vue**. Les morceaux commerciaux cités dans la mission (« Hikaru Nara », « Black Sorrow », « Cyberpunk OST ») ne sont pas disponibles et **n'ont pas été testés**.

## 1. Stabilité audio — le problème et ce qui change

En v0.28, sur les morceaux à basses lourdes, **quatre mécanismes** pouvaient produire craquements, micro-coupures et alternances voix/basses (les basses n'étaient pas boostées : elles déclenchaient les protections) :

1. **Trim de crête global `outTrim`** appliqué à tout le mix à chaque kick (voix et basses), avec bisection de plafond sautée sur les masters chauds (`lowPeak ≥ 0,978`) ;
2. **Gardien = veto → neutre 450 ms** (+ réverbération à −60 dB instantanée), jusqu'à 57,6 % du temps sur `calm_piano`, 52,8 % sur `melancholic_nocturne` ;
3. **Contrôle de clip absolu** sur la sortie d'étage, qui déclenchait le gardien sur les masters 0 dBFS ;
4. **Reverb Room** : `ReverbUnit` réinitialisée quand ses paramètres changeaient en pleine musique, et wet coupé en ~150 ms au neutre (queue après pause : −50 dBFS puis silence numérique à 1,1 s).

**v0.29 (`MusicSpatialStageV029`, `AudioQualityGuardianV029`)** :

- **plus de plafond dur, plus de bisection, plus de trim global, plus de `guardScale`** : sortie d'étage en flottant propre → **limiteur look-ahead obligatoire** d'`EngineCore` (plafond 0,97 inchangé) ;
- **`restTrim`** : nouveau trim de crête de la **couche spatiale seule** (après auto-level RMS), plafond 1,12, plage 0,40–1, attaque τ 10 ms / relâche τ 400 ms — **les basses ne sont jamais touchées** ;
- **rider RMS** 0,80–1,30 (τ 0,40 s), **`restMakeup`** 0,3–3,0 (τ 0,12 s) ;
- **plus jamais de neutre** tant qu'une directive est active ; gardien = **`trimTarget` 0,45–1,0** progressif par drapeaux (largeur, dérive, RMS, corps, basses, coupure) ; urgence seulement si sortie non finie ou crête > 2,5 FS ;
- **Reverb Room stable** : paramètres appliqués uniquement depuis le silence ; **wet tenu** pendant une pause (décroissance naturelle de la queue) ; reset seulement quand la queue est éteinte ; montée 150 ms / descente 1,0 s ;
- **passthrough bit-exact** à l'arrêt (directive nulle) ; 0 allocation ; stéréo en place ; aucun son ajouté.

### Résultats mesurés (JVM 48 kHz, 11 matériaux × v028/v029)

| Indicateur | v0.28 | v0.29 |
|---|---|---|
| Écrêtage dur | 0 | 0 |
| Ticks neutres max | 40,0 % | **0,8 %** |
| Veto gardien max | 57,6 % | **0,0 %** |
| Coupures de réverbération | 2 | **0** |
| Queue après pause 0,5–0,85 s / 1,1–1,6 s / 2,5–3,0 s | −50,0 / −240 / −240 dBFS | **−41,6 / −54,9 / −79,7 dBFS** |
| Panneau basses lourdes : pas max voix | 1,69 dB | **1,20 dB** |
| Panneau basses lourdes : oscillations voix/min | 121,7 | **55,0** |
| Panneau basses lourdes : Δ dynamique | −0,87 dB | **−0,67 dB** |
| Panneau basses lourdes : voix p05 | +0,20 dB | +0,18 dB |
| Panneau basses lourdes : Δ sub | −0,77 dB | −0,89 dB |
| Tous matériaux : Δ dynamique moyen | −0,63 dB | −0,75 dB |
| Réduction limiteur max | 0,25 dB | 5,23 dB (`electronic_dense`) |

**WAV avant/après** : 6 paires dans `docs/measurements/v029/wav/` (`before_after_*_{v028,v029}.wav`). Détails : [AUDIO_STABILITY_V029.md](AUDIO_STABILITY_V029.md).

## 2. Intelligence musicale à 3 niveaux (`MusicIntelligenceV029`)

- **Niveau A — temps réel (actif)** : classifieur heuristique de sections (INTRO, VERSE, BUILD, CHORUS, BREAK, DROP, CLIMAX, INSTRUMENTAL, UNKNOWN, SILENCE ; softmax T = 0,18, hystérésis 1,2 s, DROP 0,25 s, BREAK 0,3 s), transitions (VOICE_IN, DROP, BREAK, RELEASE, BUILD_UP, CLIMAX_ENTRY, LAYER_CHANGE ; maintien 0,7 s), énergie, densité, voix, tension, tendance ; silence seulement < −68 dBFS pendant 600 ms. Sur le morceau synthétique à structure connue (36 s) : intro, refrain et break reconnus, 7 changements de section, 9 onsets de transition ; break reconnu avec ~2 s de retard ; libellés verse/build approximatifs. Extraits réels (8 s) : usable ≥ 97 %, pas de sur-déclenchement.
- **Niveau B — open source hors ligne** : **audit seul**, aucun modèle embarqué ([OPEN_SOURCE_MUSIC_AI_V029.md](OPEN_SOURCE_MUSIC_AI_V029.md) ; licences à revérifier, recherche web indisponible). Candidats légers permissifs : Silero VAD (MIT), basic-pitch (Apache-2.0) ; structure = All-In-One / Essentia (probablement CC BY-NC-SA, lourds) ; pas de bibliothèque de détection de drop clé en main.
- **Niveau C — enrichissement Internet** : **non activé**, aucune requête réseau. Politique `ExternalKnowledgePolicyV029` + 5 tests : jamais de recherche continue (seuil d'identification 0,90), jamais bloquant (fonction pure), sources fiables avec URL/date ≤ 30 j/confiance ≥ 0,70, biais borné ≤ 0,10, jamais contre l'audio certain, jamais une règle spatiale, 100 % hors ligne possible. Détails : [MUSIC_INTELLIGENCE_V029.md](MUSIC_INTELLIGENCE_V029.md).

## 3. Spatial Score (`SSSCORE 1`)

Format texte versionné, léger, avec **checksum FNV-1a 64** : en-tête `SSSCORE 1`, `track`, `duration_ms`, `source`, `confidence`, `events` (lignes `atMs type value confidence sourceId provenance`), `checksum`. Aller-retour vérifié, toute altération rejetée, exemple 16 s / 12 événements dans `docs/measurements/v029/score_example.ssscore`. **`SpatialScoreAnalyzerV029.analyzeOffline` fonctionne et est testé mais n'est pas branché sur le lecteur de l'application** (pas d'export UI, pas de consommation par le directeur). Détails : [SPATIAL_SCORE_V029.md](SPATIAL_SCORE_V029.md).

## 4. Direction artistique — gestes expressifs (`SmartSpatialDirectorV029`)

- **10 gestes** : HOLD, SWEEP_LR, SWEEP_RL, ARC, CONVERGE, DIVERGE, DEPTH (voyage de profondeur), ORIENTATION, SPIRAL (cercle), FIGURE8 (huit) ; forme avec début/fin, fondu 350 ms, fin de geste vers HOLD.
- **Par style** : **DIRECTOR** naturel/équilibré (6–11 s, amplitude 0,78, balayages + tenue) ; **CINEMATIC** ample/mis en scène (3,5–7 s, amplitude 1,0, convergences/divergences/orientation) ; **DREAMSCAPE** libre/organique (4–9 s, huit/spirale/profondeur/arc + sous-ensemble calme), **Reverb Room stable** jamais coupée par un geste.
- **Synchronisation** : gestes prioritaires sur transitions/sections (DROP, BREAK, BUILD_UP, RELEASE, CLIMAX_ENTRY, VOICE_IN), cooldown 1,8 s **et** `nowMs − gStartMs ≥ 1 200 ms` ; pas de rotation mécanique permanente.
- **Mesuré (10 matériaux)** : DIRECTOR / CINEMATIC / DREAMSCAPE : side boost 2,25 / 3,33 / 3,71 dB ; Δ side +2,59 / +4,00 / +4,62 pt ; |az| max moyen 0,148 / 0,518 / 0,658 ; réverb. moy. −14,5 / −12,5 / −10,9 dB ; gestes 4,1 / 4,8 / 3,7 changements par 12 s (durée moy. 4,5 / 3,1 / 4,4 s) ; sur 36 s : 7 / 8 / 5 changements, 4 / 5 / 4 types. Détails : [ARTISTIC_DIRECTION_V029.md](ARTISTIC_DIRECTION_V029.md), [AB_COMPARISONS_V029.md](AB_COMPARISONS_V029.md).

## 5. Conservé et intégration

- Fichiers V025, V026, V027, V028 **intacts** ; nouveaux fichiers V029 seulement ; `EngineCore.setMusicSpatialV029` / `musicSpatialTelemetryV029()` (priorité d29 → d28 → d27 → d26), `SmartEngine(enableSpatialV029 = true)`, `EngineHub` (directive + télémétrie + drapeaux). UI inchangée (panneau SMART v0.27).
- Bibliothèque 59 sons / 20 moteurs, détecteur v0.23, directeur de scènes v0.24, lecteur interne : inchangés.

## 6. Validation

- **Tests JVM** : `V029StageTest` 9, `V029StabilityTest` 2, `V029IntelligenceTest` 5, `V029BenchQcTest` 4, `V029AbComparisonTest` 1 (+21 tests / +5 suites) ; suite complète : **678 tests, 0 échec, 0 ignoré** (97 suites) — voir [TEST_REPORT_V029.md](TEST_REPORT_V029.md).
- **Banc** : 70 lignes `ab_summary_v029.csv`, 22 lignes `stability_v029.csv`, 70 lignes `modes_v029.csv`, 1 690 lignes de timeline de gestes, 23 WAV, 44 Mo dans `docs/measurements/v029/`.
- **Performance JVM desktop** : 34,6 / 35,4 / 37,3× temps réel (v0.28 : 35,5 / 38,1 / 37,1×), pire matériau 22,9×.
- **APK Release signé** : voir [fiche de release](releases/v0.29.0-alpha01.md).

## 7. Limites (honnêtes)

1. **Aucune écoute humaine** : les craquements et l'alternance voix/basses décrits par l'utilisateur ne sont pas confirmés corrigés à l'oreille ; les 6 critères d'acceptation ne sont **pas** déclarés validés.
2. **Morceaux commerciaux non testés** : « Hikaru Nara » (Your Lie in April OP1), « Black Sorrow », « Cyberpunk OST » non disponibles.
3. **Dynamique** : Δ moyen un peu plus négatif qu'en v0.28 (−0,75 vs −0,63 dB) ; le limiteur travaille plus (jusqu'à 5,2 dB sur `electronic_dense`, 3,4 sur `brickwall_pop`) ; la voix baisse de −1,38 dB sur `electronic_dense` (p05 −4,13).
4. **Voix/basses** : couplage résiduel un peu plus fort sur le panneau chaud (corr −0,47 vs −0,38), dû au limiteur sur crêtes coïncidentes.
5. **Trim du gardien** jusqu'à 94 % sur `calm_piano` et 78–80 % sur `melancholic_nocturne` : scène réduite (mais plus de neutre ni de veto).
6. **Intelligence heuristique** : libellés approximatifs, retards ~2 s ; niveau B non intégré ; niveau C non activé (aucun test réseau).
7. **Spatial Score** non branché sur le lecteur de l'application.
8. **Aucun test Pixel 6a / Android 16**, aucun émulateur, aucun test instrumenté, **UI non vue**, `lintDebug` non relancé ; performance mesurée sur JVM de bureau uniquement.
9. **Audit open source** établi sans recherche web (outils indisponibles) : licences et tailles **à vérifier**.
10. APK construit localement (secrets de signature absents de GitHub Actions).
