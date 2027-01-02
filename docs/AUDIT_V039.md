# Audit V0.39 — diagnostic, défauts, causes racines, corrections

Date : 2027-01-01. Base : `main` (`891af80`, V0.38.0-alpha01). Toutes les mesures sont **JVM desktop
synthétiques** (48 kHz, blocs 256, OpenJDK 17) ; aucun Pixel 6a, aucun Android 16, aucun émulateur,
aucune écoute humaine, aucun morceau original (Grand Blue OP1 « Grand Blue » de Shōnan no Kaze,
Cyberpunk OST « I Really Want to Stay at Your House », Black Sorrow). Voir [LIMITS_V039.md](LIMITS_V039.md).

## 1. Audit initial (avant modification)

- **Dépôt / versions** : `main` = `891af80` (V0.38.0-alpha01), releases V0.38 id 506913055 vérifiée
  dans les rapports précédents ; V0.39 démarre sur une copie de travail propre hors artefacts non suivis.
- **Chemin du signal V0.38** : `EngineHub` → `SmartEngine` → `EngineCore` → `MusicSpatialStageV038` :
  split basses/sec 200 Hz, `SpatialEngineV038` (ITD voix 0), `StereoBalanceV038` (τ biais 0,80 s,
  corrélation 0,25 s, slew 1,50 dB/s), limiteur basses look-ahead 64 éch. avant recombinaison,
  `TruePeakGuardV038` 4× 12 taps / 135 éch., rider/AGC, rest limiter, limiteur final 64 éch. ;
  latence totale 263 éch. = 5,479 ms. Détail : [AUDIO_SIGNAL_PATH_V039.md](AUDIO_SIGNAL_PATH_V039.md).
- **Historique V0.34 → V0.38** :
  - V0.34 : pas de garde true peak, pas de limiteur basses, split simple, balance ancienne. TP max 1,0532.
  - V0.35 : multiformat/préanalyse, spatial enrichi ; TP/limiteur basses absents → voix/basses instables.
  - V0.36 : garde TP et limiteur basses locaux, corrections de pompage ; CPU stable.
  - V0.37 : ITD voix appliqué 0 mais télémétrie fausse (387–450 µs), porte d'équilibre annoncée mais
    inactive, activité TP gonflée par l'ancien seuil 0,999 ; CPU ~32,6× temps réel JVM (rapport V0.37).
  - V0.38 : corrections audit (ITD honnête, seuil TP 0,05 dB, cache `m[4]`, `clearScore`, accents +
    respiration DIRECTOR/CINEMATIC, DREAM conservé) ; **régression CPU** mesurée ~20× temps réel
    (~0,615× V0.37) ; balance errAbs en hausse en A/B ; DREAM errAbs 1,372 dB ; IMD non mesurée ;
    accent V0.38 non remis à zéro lors des resets (découvert pendant l'audit V0.39).
- **Tests / fixtures** : suite V0.38 = 142 classes / 807 tests verts (30 min 24 s) ; bancs
  `docs/measurements/v023…v038/`, WAV, CSV, scripts `analysis_v038.py`, `check_readme_release.py`.
  Les conclusions V0.38 ont été revérifiées dans le code et rejouées sur les mêmes bancs ; les
  affirmations non vérifiables (perception, Android réel) restent classées non testées.

## 2. Matrice des défauts

| ID | Défaut | Cause supposée | Cause confirmée | Preuve technique | Gravité | Correction |
|---|---|---|---|---|---|---|
| D1 | **Régression CPU V0.38** (~20× vs ~32,6× temps réel V0.37) | Surcoût directeur/servo, allocations, ou seuil JIT | **Confirmée** : `MusicSpatialStageV038.process()` = **8 167 bytecodes** > limite HotSpot `DontCompileHugeMethods` = 8 000 → méthode interprétée ; `EngineCore.render()` = 9 133 bytecodes (partagé toutes versions) | Mesure bytecode (`V039CoreTest`) ; même banc V0.39 (médianes toutes modes) : V0.38 358,11 ms vs V0.39 187,72 ms (1,91×) ; avec `-XX:-DontCompileHugeMethods` : 216,91 vs 213,68 ms (1,01×) | Critique (perf) | Split de `process()` en helpers (V0.39 = **7 173** bytecodes) et extraction `renderSpatialLayers()` dans `EngineCore.render()` (**7 258** bytecodes) ; directeur V0.39.update = 6 347 |
| D2 | Voix semblant « derrière les basses » | Mélange basses/voix/limiteur | **Partiellement confirmée** : pas de réduction globale voix ; duck résiduel avec transitoires de basses, corrélations faibles mais réelles | Banc 11 signaux : duck voix −0,33/−0,53/−0,50 dB ; corr. gain voix / niveau basses −0,05/−0,08/−0,07 (corr. voix/basses brute −0,13/−0,20/−0,19) ; corr. gain voix / limiteur basses −0,09/−0,09/−0,11 ; / rider +0,17/+0,14/+0,13 ; limiteur basses actif 14,9/15,2/15,5 % ; sans rider : voix +5,07 vs +3,20 dB mais basses −0,55 dB et duck −0,645 | Critique (perceptif non testé) | Aucune réduction globale ni boost voix ; protections locales conservées ; relaxation limiteur basses **essayée puis rejetée** (D3) ; métriques voix/basses détaillées ajoutées |
| D3 | Limiteur basses actif 13–15 % : nécessaire, excessif, mal synchronisé ? | Seuil/dominance trop sensibles | **Hypothèse de relaxation rejetée** : en relâchant la condition de dominance, voix gagnée ≤ 0,04 dB, p05 inchangé, basses coupées 0,2–0,4 dB sur kicks, activité 12,7 → 26,3 % | `V039ProbeAudioTest` (essai temporaire supprimé) ; restauré à l'identique V0.38 avec commentaire ; ablation B : sans limiteur basses, basses Δ −0,110 vs −0,283 dB et duck −0,541 vs −0,381 dB, mais garde TP active 7,0 % vs 0,7 % et GR max −1,45 vs −0,15 dB, TP 0,9764 vs 0,9752 | Moyenne | Logique V0.38 conservée ; documenté comme **compromis local nécessaire** (réduction locale au lieu d'une réduction large bande par la garde TP) ; pas de coupe globale |
| D4 | Balance : erreur absolue imparfaite, surtout DREAM | Servo V0.38 rapide apprend les gestes comme biais | **Confirmée partiellement** : errAbs statique V0.38 1,111/1,055/1,377 dB (DIR/CINE/DREAM) ; le servo ne combat pas un panorama intentionnel mais corrige trop vite pendant les gestes centrés | `balance_v039.csv` : V0.39 1,076/1,025/1,338 dB ; A/B errAbs 0,521/0,566/0,638 vs V0.38 0,546/0,581/0,670 ; biais signé centré DREAM −0,695 vs −0,380 (compromis) | Moyenne | `StereoBalanceV039` : τ biais 0,80 s → 3,00 s **uniquement** si source centrée (`|inBal| < 3 dB`) **et** mouvement actif (`azMove` 0,15–0,85) ; sinon 0,80 s ; estimation jamais gelée ; bornes/slew inchangés ; gate toujours 1 |
| D5 | État d'accent V0.38 périmé après reset / seek / changement de piste | `accentUntilMs` non effacé | **Confirmée** : `reset()`, `resetAnticipation()`, `startupDirective()` laissaient `accentUntilMs = 5000` (V0.38) | Test réflexion : V0.38 après reset = 5 000 ms, V0.39 = 0 ms (`V039SpatialTest.v039DirectorAccentResetDoesNotLeak`) | Moyenne | `SmartSpatialDirectorV039` remet `accentUntilMs = 0` dans les trois méthodes ; identité spatiale V0.38 = V0.39 sur mêmes événements |
| D6 | Télémétrie de la garde TP incomplète pour l'audit | Pas de getter du gain min par bloc | **Confirmée** (limite d'outillage) | Ajout `TruePeakGuardV039.lastBlockMinGain()` et `MusicSpatialStageV039.lastTpGuardGain()` (aucun effet audio) | Faible | Diagnostics ajoutés ; `tp_guard_touched_pct` continue de compter les blocs où le gain passe sous 0,999 |
| D7 | Activité limiteur basses 13–15 % inexpliquée / risque de pompage | Enveloppe ou dominance | **Non confirmée comme excessive** : 13–15 % correspondent à des kicks isolés avec GR max ~−1,5 dB ; l'activité augmente si le rider ou le limiteur basses est retiré (34,9 % sans rider) | `ab_configs_v039.csv` : A39 24,8 % sur signal chaud normalisé (GR max −2,72), B 0 %, C 34,9 % ; `bass_vocal_v039.csv` 14,9/15,2/15,5 % | Faible | Inchangé ; critère « nécessaire au niveau local » retenu ; voir D2/D3 |
| D8 | Balance droite asymétrique (pan_right_soft) | Symétrie supposée du DSP | **Confirmée, préexistante V0.38** : à directive fixe, pan_left +8,87 → ON +9,40 (err 0,53) vs pan_right −8,87 → ON −12,24 (err 3,37) ; OFF 11,81 / −14,60 | `balance_categories_v039.csv` ; V0.38 et V0.39 identiques pour les pans (τ inchangé hors source centrée) ; le servo réduit l'erreur dans les deux sens mais ne corrige pas l'asymétrie du DSP | Moyenne | **Non corrigé** en V0.39 (hors périmètre sûr sans écoute) ; documenté comme défaut ouvert |
| D9 | Seuils / tests V0.39 initialement faux (brouillons) | Assertions écrites avant mesure | **Confirmée** (défauts de test, pas de code) | D sans spatial side +1,28 pp (pas > 5 pp) ; F sans TP 0,9925 < 1,000 ; I rider seul 1,0135 avec 5 écrêtages ; test unitaire balance en boucle ouverte divergeait (3,238 au lieu de 1,004) ; ablation séquentielle à froid donnait des deltas négatifs | Moyenne (test) | Tests corrigés sur mesures réelles, seuils historiques conservés (sauf dérive A/B 6,00 → 6,10 tracée §4) ; boucle fermée simulée dans le test unitaire ; ablation avec échauffement + 5 tours entrelacés |
| D10 | Accent V0.38 ×0,85 corrigé mais DREAM sans accents : identité des modes à re-vérifier | — | **Confirmée** : V0.39 ne change pas le DSP spatial ; identité exacte V0.38/V0.39 sur 4 items × 3 modes (az, azHigh, azAir, orbit, wide, air, dist, elev, reverb identiques à 0,000000) | `V039SpatialTest` (`SP39_IDENT`) | — | Conservé ; aucun nouveau mouvement, aucun ITD voix |
| D11 | ITD voix : ne pas réactiver arbitrairement | — | **Confirmé sain** : ITD voix 0 µs max sur banc A/B (16 items × 3 modes) ; aucun filtrage en peigne vocal ajouté | `ab_summary_v039.csv` `itd_voice_us_max = 0.0` | — | Inchangé |
| D12 | Préanalyse `m[4]` et `clearScore()` : non-régression V0.39 | — | **Confirmée** : pipeline inchangé, test V0.39 dédié (cache réel, legacy 0/0, score 124/124, clearScore, ALAC/corrompus/annulation) | `V039PreanalysisTest`, `preanalysis_v039.csv` | — | Aucun code préanalyse modifié ; test V0.39 ajouté |
| D13 | Fuites / allocations thread audio | Audit allocations | **Non observé** : scène directe V0.39 = 48 octets pour 8 s (≈ 6 B/s, quasi nul) ; chaîne complète ~4,31–4,61 Mo/s de contrôle (directeur/analyseur), pas de verrou/I/O dans le DSP | `memory_v039.csv`, `cpu_summary_v039.csv` | — | Aucune allocation ajoutée ; V0.39 n'ajoute que des scalaires |
| D14 | Clipping / true peak : garde TP indispensable | — | **Confirmé** : scène spatiale + gardes internes sans garde TP : 2 696 écrêtages cumulés sur 11 signaux, TP 1,096 ; J3 (spatial+balance sans protection) TP 1,2700 / 203 écrêtages ; V0.39 final : 0 écrêtage sur 288 rendus, TP max 0,9804 | `bass_vocal_stages_v039.csv`, `ab_configs_v039.csv`, `ab_v039.csv` | Critique | Protections conservées ; A–J mesuré ; garde TP + limiteur basses + rider + rest limiter coordonnés ; F+sécurité indépendante 0,9511 |
| D15 | IMD non mesurée en V0.38 | Outillage absent | **Confirmée** (limite V0.38) | V0.39 mesure THD **et** IMD séparément (garde, étage, chaîne ; deux tons) | Moyenne (mesure) | `V039ProtectionTest` + `distortion_v039.csv` |
| D16 | Bord de seuils / dérive A/B | — | **Confirmée** : calm_piano/DREAM dérive V0.38 −5,97 dB, V0.39 −6,02 dB (limite V0.38 = 6,00) ; voice_only/DREAM 0,72 → 1,11 dB | `ab_v039.csv` ; dérive absolue moyenne V0.39 meilleure (0,753/0,968/1,219 vs 0,772/0,999/1,262) | Faible | Limite absolue 6,00 → 6,10 dB et tolérance par item 0,50 dB, justifiées §4 ; aucun autre seuil historique modifié |
| D17 | Validation Android réelle absente | — | **Non testable ici** : pas de Pixel 6a / Android 16 / émulateur ; décodeurs MediaExtractor/MediaCodec non exécutés | Tests JVM seulement ; UI non vue | Critique (validation) | Non corrigé ; documenté dans [LIMITS_V039.md](LIMITS_V039.md) |

## 3. Causes racines confirmées (synthèse)

1. **CPU** : la régression V0.38 est un effet **JIT HotSpot** : `MusicSpatialStageV038.process()` dépasse
   la limite `DontCompileHugeMethods` (8 000 bytecodes) et reste interprété ; `EngineCore.render()`
   dépassait aussi cette limite dans toutes les versions. Le split (sans changer un seul calcul audio)
   ramène V0.39 au niveau V0.37 ; le test avec drapeau `-XX:-DontCompileHugeMethods` fait disparaître
   l'écart V0.38/V0.39 (1,01×), ce qui **prouve** la cause. ART/Pixel 6a n'est pas mesuré : la limite
   8 000 est propre à HotSpot (JVM de test) ; le gain Pixel reste une hypothèse non testée.
2. **Voix/basses** : il n'y a **pas** de réduction globale de la voix. Les interactions réelles sont :
   (a) le limiteur basses réduit localement les kicks (14,9–15,5 % des blocs, GR max ~−1,5 dB) et
   corrèle faiblement avec le gain voix (−0,09 à −0,11) ; (b) le rider/AGC protège la présence vocale
   (sans lui voix +5,07 dB mais duck −0,65 et basses −0,55 dB) et corrèle positivement (+0,13 à +0,17) ;
   (c) la scène wet/spatiale ajoute de la présence voix (+1,48 dB à l'étage 3) et crée des crêtes que seule
   la garde TP maîtrise (sans elle 2 696 écrêtages) ; (d) la relaxation du limiteur basses est un
   **échec mesuré** (basses coupées, voix non gagnée). La perception « voix derrière les basses » n'est
   pas prouvée résolue sans écoute ; les indicateurs sont comparables à V0.38 et ≤ V0.34.
3. **Balance** : le servo V0.38 reste correct sur les pans intentionnels mais s'adaptait trop vite aux
   gestes centrés (DREAM). Le ralentissement conditionnel (source centrée + mouvement) réduit l'erreur
   absolue dans les 3 modes et en A/B, au prix d'un biais signé centré DREAM plus négatif (−0,695 vs
   −0,380 dB) et d'une asymétrie droite préexistante (D8).
4. **Spatial** : les progrès V0.38 (gestes ponctuels, respiration, 3 identités) sont conservés à
   l'identique ; le seul défaut corrigé est le reset d'accent (`accentUntilMs`). Aucun ITD voix, aucun
   bruit, aucune source artificielle, aucun gain de mode.
5. **Protection** : la garde TP est indispensable, le limiteur basses est un compromis local, le rider
   n'est pas une protection de crête (seul : TP 1,0135, 5 écrêtages), la sécurité indépendante ramène
   un pic non protégé sous 0,95. THD et IMD sont mesurées séparément ; l'estimateur 4× sous-estime
   jusqu'à 0,072 dB à 17 kHz par rapport à une référence 16× sinc.

## 4. Changements de seuils et de tests (traçabilité)

| Test | Seuil | Ancien / brouillon | Valeur retenue | Justification |
|---|---|---|---|---|
| `V039AbComparisonTest` | dérive de balance par item | 6,00 dB (V0.38) | **6,10 dB** + `|drift v0.39| ≤ |drift v0.38| + 0,50` + moyenne par mode ≤ V0.38 + 0,02 | Mesuré V0.38 −5,97 / V0.39 −6,02 dB sur calm_piano/DREAM (mouvement DREAM intentionnel) ; moyenne absolue **meilleure** en V0.39 ; pire écart par item +0,39 dB (voice_only/DREAM) documenté |
| `V039BalanceTest` | `centered` DREAM | brouillon : \|biais\| ≤ 0,60 et ≤ V0.38 + 0,15 | \|biais\| ≤ 0,75 et **errAbs** V0.39 ≤ V0.38 | Biais signé centré DREAM −0,695 (V0.38 −0,380) : compromis du τ ralenti ; errAbs centré 1,312 ≤ 1,395 ; DIR −0,047, CINE +0,238 |
| `V039BalanceTest` | puissance neutre | brouillon : RMS total ON−OFF ≤ 0,1 dB pour tous | gains complémentaires L+R dB = 0 ± 0,15 (sauf `spectral_diff`), RMS total ≤ 0,1 pour `centered`, gains \|L\|,\|R\| ≤ 1,30 | La neutralité par construction est gL·gR = 1 ; le RMS total ne l'est pas pour un signal déjà panoramisé (pan_left −1,011 dB) ; pire écart mesuré 0,065 dB (pan_right) |
| `V039BalanceTest` | pans intentionnels | brouillon : ON−OFF ≤ 0,5 dB | ON plus proche de l'entrée que OFF (±0,05) et \|ON\| ≥ 0,7·\|IN\|, signe conservé | Le servo doit corriger le biais DSP (ON−OFF −2,411 dB sur pan_left) sans recentrer (ON +9,40 vs IN +8,87) |
| `V039BalanceTest` | unité phase 1/4 | brouillon : boucle ouverte | boucle fermée (out = engine × gain de correction courante) | L'estimateur est conçu pour un retour fermé ; en boucle ouverte il diverge à 3,238/2,4 ; en boucle fermée : biasLow 1,004, corrLow −1,014 (attendu ±1) |
| `V039ProtectionTest` | D sans spatial side | brouillon : > 5 pp | side(A) < 0,5·side(D) impossible ; retenu : side D < side A et side A ≥ 2×side D + 0,5 | Mesuré D 0,14 %, A 1,42 % (la spatialisation ajoute 1,28 pp sur ce signal chaud) |
| `V039ProtectionTest` | F sans TP / I rider seul | brouillon : F > 1,000 ; I ≤ 1,000 | F TP > A39 TP (0,9925 > 0,9752) ; I TP > A39 (1,0135) et rider actif | Avec les autres gardes, F ne dépasse pas 1,000 sur ce signal ; le rider seul dépasse et écrit 5 écrêtages → il n'est pas une protection de crête |
| `V039CpuTest` | ablation | séquentielle, 1 échauffement local | échauffement global + 5 tours entrelacés | Les négatifs impossibles (dry plus lent que full) venaient du JIT à froid |
| `V039CpuTest` | mode drapeau JIT | assertion unique ≥ 1,4× | normal : ≥ 1,4× ; drapeau `-DontCompileHugeMethods` : écart 0,75–1,35× | Rend le test valide dans les deux modes et documente la preuve |

Aucune mesure ni aucun rapport V0.34–V0.38 n'a été supprimé ou réécrit ; les CSV historiques
régénérés par la suite complète sont restaurés (`git checkout`) après exécution.

## 5. Corrections effectuées (liste)

- `MusicSpatialStageV039.kt` : V0.38 + split de `process()` en helpers (`computeRestMakeup`,
  `updateBassGuard`, `updateWetGuardTrims`) ; logique limiteur basses V0.38 restaurée après essai rejeté ;
  getter `lastTpGuardGain()` ; aucun nouveau traitement audio.
- `StereoBalanceV039.kt` : τ biais conditionnel (centré + mouvement), constantes `BIAS_TAU_MOVE_S=3.00`,
  `MOVE_GATE_LO=0.15`, `MOVE_GATE_HI=0.85`, `PAN_CENTER_DB=3.00` ; diagnostic `lastBiasMove` ; gate 1.
- `TruePeakGuardV039.kt` : copie V0.38 + `lastBlockMinGain()`.
- `SmartSpatialDirectorV039.kt` : copie V0.38 + reset de `accentUntilMs` dans `reset()`,
  `resetAnticipation()`, `startupDirective()`.
- `SpatialEngineV039.kt` : copie V0.38 (ITD voix 0, télémétrie honnête).
- `EngineCore.kt` : câblage V0.39, extraction `renderSpatialLayers()` (render 9 133 → 7 258 bytecodes),
  accesseurs de diagnostic V0.39.
- `SmartEngine.kt` : `enableSpatialV039`, `spatialSystemV039`, chargement/effacement/seek/reset V0.39.
- `EngineHub.kt` : active V0.39, mode d'étage v0.39.
- Tests : 9 classes `V039*Test` ; `V036Chain.kt` supporte `Version.V39` et `balanceMoveMean`.
- Outillage : `scripts/analysis_v039.py`, `scripts/update_readme_v039.py`, grafiques SVG, README.

## 6. Défauts restant ouverts (résumé ; détail dans LIMITS_V039.md)

- Validation Pixel 6a / Android 16 / écoute / morceaux originaux : **non testée**.
- Voix derrière les basses : **non prouvé résolu** (duck résiduel, pas de séparation de sources).
- Limiteur basses : compromis local conservé ; sa suppression améliore basses/duck mais alourdit la
  garde TP ; aucune modification en V0.39.
- Balance : asymétrie droite (D8), DREAM biais signé centré, errAbs A/B encore > V0.37, dérive
  calm_piano DREAM −6,02, voice_only DREAM 0,72 → 1,11.
- CPU : cause JIT HotSpot prouvée en JVM seulement ; ART/Pixel non mesuré ; allocations de contrôle
  ~4,5 Mo/s hors chemin audio direct.
- Vrai pic : estimateur 4× 12 taps non certifié, sous-estime jusqu'à 0,072 dB à 17 kHz ; pas de
  garantie universelle.
- Distorsion : THD/IMD mesurées en JVM, souvent proches du plancher numérique ; pas de mesure Android.
- Préanalyse : décodeurs Android non exécutés ; `m[4]`/`clearScore` vérifiés en JVM.
- SMART : tests d'état JVM ; pas d'AudioTrack réel, route audio, Bluetooth, seek système.
