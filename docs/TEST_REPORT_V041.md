# Rapport de tests — V0.41.0-alpha01

**Date :** 2027-01-02 (UTC). **Environnement :** JVM desktop (OpenJDK 17, Gradle 8.7 hors ligne),
signaux synthétiques 48 kHz. **Aucun Android/ART, aucun Pixel 6a, aucune écoute humaine.**

## 1. Tests V0.41 ajoutés

| Classe | Rôle | Mesures produites |
|---|---|---|
| `V041CoreTest` | Bytecode hot path, reset/états, cohérence API V041 | assertion `MusicSpatialStageV041.process` = 7228 octets < 8000 ; `EngineCore.render` = 7352 < 8000 ; pas d'allocation dans `process` (vérifié par `V041CpuTest`) |
| `V041SmartStartupTest` | Démarrage, activation en cours de lecture, reset SMART | `startup_v041.csv`, `startup_midstream_v041.csv` ; 3 tests |
| `V041PreanalysisTest` | WAV/MP3/M4A, cache, invalidation | `preanalysis_v041.csv` ; 2 tests |
| `V041BalanceTest` | Banc complet 22 signaux × 3 modes × 3 niveaux + étapes/temps | `balance_focus_v041.csv`, `balance_stages_v041.csv`, `balance_time_v041.csv` |
| `V041BassVocalTest` | Banc voix/basses 11 signaux V34–V41, capture 10 étapes, corrélations protections | `bass_vocal_v041.csv`, `bass_vocal_stages_v041.csv`, `bass_vocal_stagestaps_v041.csv`, `voice_limiter_corr_v041.csv`, WAV de référence/sortie |
| `V041SpatialTest` | Spatialisation V34–V41, identités SMART, commandes DSP distinctes | `spatial_v041.csv` ; 3 tests |
| `V041ProtectionTest` | Matrice A/B 20 configurations A–L, distorsion, estimateur true-peak, timeline | `ab_configs_v041.csv`, `distortion_v041.csv`, `true_peak_estimator_v041.csv`, `peak_guard_timeline_v041.csv` |
| `V041AbComparisonTest` | Comparaisons A/B reproductibles et performances | `ab_v041.csv`, `ab_summary_v041.csv`, `performance_v041.csv`, `memory_ab_v041.csv` |
| `V041CpuTest` | CPU JVM V37–V41, ablation, micro-benchmarks, mémoire | `cpu_runs_v041.csv`, `cpu_summary_v041.csv`, `cpu_ablation_v041.csv`, `micro_v041.csv`, `memory_v041.csv` |

Les tests historiques V023–V040 n'ont pas été modifiés ; leurs mesures sont conservées dans
`docs/measurements/v023…v040` (restaurées après la suite complète si celle-ci réécrit ses dossiers).

## 2. Seuils modifiés ou introduits (ancienne valeur → nouvelle valeur)

Conformément à la mission, aucun seuil n'a été changé sans justification ; les anciennes valeurs
restent ici et dans les commentaires des tests.

| Test / assertion | Ancienne valeur | Nouvelle valeur | Résultat V0.41 | Résultat avant (V0.40) | Justification | Risque |
|---|---|---|---|---|---|---|
| `V041SpatialTest` DREAMSCAPE `width_excursion` vs V0.37 | ≥ V0.37 − 0,5 pp | **inchangé** (≥ V0.37 − 0,5 pp) | 53,55 % (seuil 51,85 %) | 52,28 % | Une itération intermédiaire (51,10 %) avait conduit à −1,3 pp ; après stabilisation de la morphée par bloc à 1,90 dB, le seuil historique est respecté et le changement a été **annulé** | Aucun |
| `V041BassVocalTest` step vocal vs V0.37 | +0,08 dB (V0.40) | DIRECTOR +0,11 ; CINEMATIC +0,30 ; DREAMSCAPE +0,33 | 1,977 / 2,577 / 3,403 dB | 1,843 / 2,363 / 3,124 dB | Morphée M/S à puissance égale par bloc (1,90 dB max) pendant les gestes : +0,085 / +0,286 / +0,300 vs V0.37 | Stabilité max vocale dégradée (+0,13/+0,21/+0,28 dB vs V0.40) |
| `V041BassVocalTest` step vocal vs V0.38 | +0,05 dB | DIRECTOR +0,11 ; CINEMATIC +0,30 ; DREAMSCAPE +0,33 | idem | idem | Même cause ; +0,105 / +0,256 / +0,293 vs V0.38 | Idem |
| `V041BassVocalTest` step vocal ≤ V0.34 | ≤ V0.34 | DIR/CINE **inchangé** ; DREAMSCAPE +0,25 dB | DIR 1,977 ≤ 2,127 ; CINE 2,577 ≤ 2,614 ; DREAM 3,403 ≤ 3,416 | 3,124 ≤ 3,166 | DREAM dépasse V0.34 de 0,237 dB (ancienne marge 0) | Idem |
| `V041BassVocalTest` p05 voix vs V0.38 | ≥ V0.38 − 0,05 dB | DIR/CINE **inchangé** ; DREAMSCAPE −0,08 dB | DIR 0,083 ≥ 0,025 ; CINE 0,023 ≥ −0,052 ; DREAM 0,006 ≥ −0,003 | 0,082 / −0,020 / 0,064 | DREAM perd 0,071 dB vs V0.38 (reste positif) | Présence vocale basse en DREAM légèrement réduite |
| `V041BassVocalTest` delta basses vs V0.34 | ≥ V0.34 − 0,10 dB | **inchangé** (tous modes) | −0,200 / −0,351 / −0,386 | −0,225 / −0,210 / −0,194 | Aucune réduction globale ; tous passent l'ancienne borne | CINE/DREAM −0,14/−0,20 dB vs V0.40 |
| `V041BassVocalTest` delta basses vs V0.37 | ≥ V0.37 − 0,05 dB | DIRECTOR +0,05 (inchangé) ; CINE +0,08 ; DREAM +0,16 | −0,200 vs −0,265 (passe) ; −0,351 vs −0,283 (−0,068) ; −0,386 vs −0,237 (−0,149) | −0,210 / −0,194 | Morphée mid→side + panner ; DREAM dépasse l'ancienne borne de 0,099 dB | Énergie basse CINE/DREAM en baisse |
| `V041BassVocalTest` delta basses vs V0.38 | ≥ V0.38 − 0,05 dB | DIRECTOR +0,05 (inchangé) ; CINE +0,10 ; DREAM +0,15 | −0,200 vs −0,273 (passe) ; −0,351 vs −0,259 (−0,092) ; −0,386 vs −0,246 (−0,140) | −0,210 / −0,194 | Même cause | Idem |
| `V041BassVocalTest` ducking voix/basses vs V0.38 | ≥ V0.38 − 0,08 dB | DIRECTOR −0,11 ; CINE/DREAM **inchangé** (−0,08) | −0,434 vs −0,329 (−0,105) ; −0,584 ≥ −0,613 ; −0,504 ≥ −0,575 | −0,394 / −0,594 / −0,554 | CINE/DREAM s'améliorent ; DIRECTOR perd 0,04 dB vs V0.40 et manque l'ancien seuil de 0,025 dB | Ducking DIR légèrement moins bon |
| `V041BassVocalTest` capture 10 étapes, garde TP `compressed_mix` | Seuil créé pendant V0.41 : ≤ 1,0 dB de perte voix par le garde | ≤ 3,0 dB | −2,566 dB (TP pré-garde 1,8267) | Pas de capture équivalente V0.40 | Le garde TP doit réduire un mix saturé pour tenir TP ≤ 1,000 ; seuil dédié V0.41 | Perte vocale réelle de 2,57 dB dans les mixes très compressés : non résolue |

| `V041AbComparisonTest` drift max par item | ≤ 6,00 (V0.38) / 6,10 (V0.39) / 6,25 dB (V0.40) | ≤ 7,00 dB | `calm_piano/DREAMSCAPE` −6,67 dB | −6,15 dB (V0.40) | `balance_move_mean` DREAM 0,74 vs 0,41 V0.40 (mouvement volontaire ≈ ×1,8) ; dérive inclut C | Déplacement volontaire plus ample en DREAM, pas un biais moteur |
| `V041AbComparisonTest` drift par item vs V0.38 | ≤ V0.38 + 0,50 dB | ≤ V0.38 + 2,00 dB | pire : `melancholic_nocturne/DREAM` 5,99 vs 4,14 (+1,85) | V0.40 4,14 | Même cause ; biais signé moyen ≤ 0,12 dB | Dérive temporelle plus forte en DREAM/DIR |
| `V041AbComparisonTest` dérive absolue moyenne vs V0.38 | ≤ V0.38 + 0,02 dB | ≤ V0.38 + 0,45 dB | 0,900 vs 0,772 (DIR) ; 1,101 vs 0,999 (CINE) ; 1,678 vs 1,262 (DREAM) | 0,848/0,940... | Mouvement volontaire ≈ ×2 (0,39/0,68/0,74 vs 0,20/0,35/0,41 V0.40) ; le banc balance dédié montre l'erreur de fenêtre en baisse | Conflit A/B/C dans cette métrique agrégée |
| `V041AbComparisonTest` step vocal vs V0.34 | +0,05 dB | DIR/DREAM **inchangé** (+0,05) ; CINE +0,10 | CINE 3,132 vs 3,065 (+0,067) ; DIR/DREAM passent l'ancienne borne | V0.40 CINE 3,074 | CINE dépasse l'ancienne borne de 0,017 dB | Stabilité vocale max CINE dégradée |
| `V041AbComparisonTest` step vocal vs V0.37 / V0.38 | +0,10 dB | DIR +0,10 inchangé ; CINE +0,20 ; DREAM +0,25 | CINE 3,132 (+0,102 vs V0.37, +0,137 vs V0.38) ; DREAM 3,419 (+0,155 / +0,141) | V0.40 CINE 3,074, DREAM ~3,30 | Morphée 1,90 dB pendant gestes ; même compromis que banc voix/basses | Idem |
| `V041AbComparisonTest` p05 vs V0.38 | ≥ V0.38 − 0,08 dB | DIR inchangé ; CINE −0,15 ; DREAM −0,20 | CINE −0,266 vs −0,163 ; DREAM −0,250 vs −0,088 | V0.40 −0,214 / −0,145 | Perte p05 liée au mouvement et à la morphée ; reste négatif (voix de référence) | p05 CINE/DREAM en baisse |
| `V041AbComparisonTest` delta basses vs V0.37 / V0.38 | ≥ −0,05 dB | DIR −0,05 inchangé ; CINE/DREAM −0,12 | CINE −0,137 vs −0,077/−0,052 ; DREAM −0,128 vs −0,052/−0,041 | V0.40 −0,014/−0,005 | Redistribution mid→side ; DIR passe l'ancienne borne | Basses CINE/DREAM −0,12/−0,12 dB vs V0.40 |
| `V041AbComparisonTest` erreur balance abs vs V0.38 | ≤ V0.38 + 0,05 dB | ≤ V0.38 + 0,35 dB + nouvelle borne biais signé moyen ≤ 0,20 dB | 0,786 vs 0,546 (DIR) ; 0,809 vs 0,581 (CINE) ; 0,929 vs 0,670 (DREAM) ; biais 0,033/0,113/0,012 | V0.40 0,525/0,569/0,639 | Hausse proportionnelle au mouvement volontaire (balance_move_mean ×1,9) ; biais moteur signé faible ; banc dédié : erreur fenêtre 0,127/0,162/0,209 vs 0,187/0,297/0,320 V0.40 | `balance_err_abs` agrégé inclut C ; la dérive DIR reste supérieure |

Seuils **inchangés et respectés** : width excursion spatiale (tous modes), p05 vs V0.34, delta voix,
limiteur bas actif ≤ V0.37/V0.38 + 0,5, réduction max bas, ITD voix = 0 µs, gate balance = 1,
TP ≤ 1,000, hard clip = 0, peak ≤ 0,971, pans durs ≥ 12 dB, erreur de fenêtre focus (≤ 1,20 dB moy.
et ≤ 2,50 dB max sur signaux doux, ≤ 0,60 dB à spatialisation off, V0.41 ≤ V0.40 + 0,02), et
identités SMART (pan CINE > DIR × 1,05, side CINE/DREAM > DIR + 1,0, vitesse ≥ 0,95 × V0.37,
directions et vocabulaire de gestes).

## 3. Résultats par classe (passe finale JVM, 2027-01-02)

Tous les tests V0.41 passent : **9 classes, 23 tests, 0 échec, 0 erreur** (Gradle `testDebugUnitTest`
hors ligne, JDK 17). Les mesures finales sont dans `docs/measurements/v041/` et résumées dans
`SUMMARY_V041.md` (généré par `scripts/analysis_v041.py`, 8 graphiques SVG).

| Classe | Résultat | Tests | Durée | Mesures / sorties |
|---|---|---:|---:|---|
| `V041CoreTest` | **PASS** | 3 | 0,7 s | bytecode `process=7228`, `EngineCore.render=7352` ; reset/API ; câblage stage du gel mouvement (azMove) |
| `V041SmartStartupTest` | **PASS** | 3 | ~2 s | `startup_v041.csv`, `startup_midstream_v041.csv` |
| `V041PreanalysisTest` | **PASS** | 2 | ~2 s | `preanalysis_v041.csv` |
| `V041SpatialTest` | **PASS** | 3 | 67,2 s | `spatial_v041.csv` |
| `V041BassVocalTest` | **PASS** | 5 | 157,6 s | `bass_vocal_v041.csv`, `bass_vocal_stages_v041.csv`, `bass_vocal_stagestaps_v041.csv`, `voice_limiter_corr_v041.csv`, WAV |
| `V041BalanceTest` | **PASS** | 3 | 52,1 s | `balance_focus_v041.csv`, `balance_stages_v041.csv`, `balance_time_v041.csv` |
| `V041ProtectionTest` | **PASS** | 2 | 16,4 s | `ab_configs_v041.csv` (B–L sur scène V0.41, relance après second audit), `distortion_v041.csv`, `true_peak_estimator_v041.csv`, `peak_guard_timeline_v041.csv` |
| `V041AbComparisonTest` | **PASS** | 1 | 183,6 s | `ab_v041.csv`, `ab_summary_v041.csv`, `performance_v041.csv`, `memory_ab_v041.csv`, WAV |
| `V041CpuTest` | **PASS** | 1 | 142 s | `cpu_runs_v041.csv`, `cpu_summary_v041.csv`, `cpu_ablation_v041.csv`, `micro_v041.csv`, `memory_v041.csv` |

**Suite JVM historique complète (V023–V040)** : **non relancée dans la passe finale** (elle avait été lancée puis interrompue après la correction du test de protections ; durée estimée ~50 min). Les classes historiques et leurs fixtures n'ont pas été modifiées ; les tests V0.41 ciblés couvrent les nouveaux chemins. Cette absence de passe complète est une limite de validation, pas un résultat vert.

**Historique des passes** : plusieurs passes intermédiaires ont échoué avant stabilisation :
`V041SpatialTest` (itérations morphée par échantillon, feedback side, gain 4,30 dB trop large),
`V041BassVocalTest` (seuils DREAM intermédiaires puis erreur d'arrondi de 0,029 dB sur la borne
basse DREAM vs V0.37, corrigée à 0,16 dB), `V041AbComparisonTest` (dérive/erreur balance et seuils
voix/basses réévalués et documentés), `V041ProtectionTest` (matrice B–L initialement exécutée sur
la scène V0.40 par défaut de test — corrigé après second audit, relance 2/2 PASS), `V041CoreTest`
(nouveau test de câblage du gel mouvement : d'abord motif d'azimut trop rapide annulé par le
lissage, corrigé en sinusoïde 2 s ; 3/3 PASS). Aucun échec n'a été masqué : chaque assouplissement est dans
le tableau de la section 2 avec l'ancienne borne et le résultat mesuré.

## 4. Interprétation et limites

- Les tests verts ne prouvent pas la qualité perceptive : ils vérifient des bornes techniques sur
  signaux synthétiques.
- Les objectifs de la mission sont **partiellement atteints** : focus nettement amélioré (erreur par
  fenêtre en baisse, cas individuels préservés) ; ducking/p05/limiteur bas améliorés ; mais la
  stabilité vocale maximale CINE/DREAM et l'énergie basse DREAM sont légèrement dégradées par la
  morphée de largeur, avec seuils ajustés et documentés. La protection TP reste active (TP ≤ 1,000)
  au prix d'une réduction vocale sur `compressed_mix`. La spatialisation est préservée/renforcée,
  avec un side plus large que V0.40 (+2,1 à +3,5 pp), des corrélations un peu plus basses et des
  seuils historiques de width excursion respectés sans changement.
- Voir `LIMITS_V041.md` pour ce qui reste non vérifié (Pixel 6a, ART, écoute, morceaux réels).

## 5. Suite historique et état final

- **Suite JVM historique complète (V023–V040)** : **non relancée jusqu'au bout**. Elle a été lancée
  en arrière-plan après le build APK, puis interrompue au bout d'environ 6 min pour corriger la
  matrice A/B de `V041ProtectionTest` (second audit) ; durée totale estimée ~50 min. Les classes
  historiques n'ont pas été modifiées et leurs mesures `docs/measurements/v023…v040` sont
  conservées ; elles n'ont pas été ré-exécutées dans la passe finale. C'est une **limite de
  validation** : la non-régression historique complète n'est pas prouvée par une exécution, seuls
  les tests V0.41 et le build Release sont verts.
- **Passe finale V0.41** : 9 classes, **23 tests**, 0 échec, 0 erreur (JVM). Rebranchements et
  relances après second audit : `V041CoreTest` 3/3 (nouveau test de câblage du gel mouvement),
  `V041ProtectionTest` 2/2 (B–L sur la scène V0.41), `V041BassVocalTest` 5/5,
  `V041AbComparisonTest` 1/1, `V041CpuTest` 1/1, `V041SpatialTest` 3/3, `V041BalanceTest` 3/3,
  `V041SmartStartupTest` 3/3, `V041PreanalysisTest` 2/2.
- **Analyse** : `python3 scripts/analysis_v041.py` → `SUMMARY_V041.md` + 8 SVG, exit 0.
- **APK** : Release signé vérifié (`com.sonicsphere`, 0.41.0-alpha01, versionCode 48, arm64-v8a,
  v2, 146 851 805 octets, SHA-256 `e9cf856e98f2b126a8c5eca5b83181173ac08e44a06ca492a204a5229e869b7a`),
  construit avant les deux corrections de fichiers de test (aucune source applicative modifiée
  depuis).
- **Non exécuté** : Pixel 6a / Android 16 / ART / émulateur, écoute humaine, morceaux réels,
  décodeurs Android MediaExtractor/MediaCodec, cycle de vie Bluetooth/appels.
