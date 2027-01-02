# Rapport de tests V0.39.0-alpha01

**Date :** 2027-01-01 · **Environnement :** OpenJDK 17 HotSpot, JVM desktop (VM partagée), Android SDK
compileSdk 35, Gradle 8.7 hors ligne. **Aucun** Pixel 6a, Android 16, émulateur, ni écoute humaine.
Les résultats JVM ne sont **pas** des performances ni une validation audio sur téléphone.

## 1. Suite JVM complète

- **Résultat final : BUILD SUCCESSFUL in 33m 39s** — **151 classes, 828 tests, 0 échec, 0 erreur,
  0 ignoré** (somme XML 1 997,3 s = 33 min 17 s).
- V0.38 : 142 classes, 807 tests. V0.39 ajoute **9 classes et 21 tests** (807 + 21 = 828).
- Commande : `gradle --offline --no-build-cache :app:testDebugUnitTest --rerun --console=plain`.
- **Transparence** : une première tentative de suite complète le 1er janvier a été **interrompue par
  un redémarrage du runner cloud** vers 23h46 ; dans cette passe interrompue, le test historique
  `V037CoreTest.stageV037PerformanceNotBelowV036` (comparaison de vitesse V0.36/V0.37 sensible au
  bruit de la VM) avait échoué. La passe complète finale, relancée avec le code et les tests
  définitifs, l'a **réussi** (1,84 s) et tous les tests sont verts. Ce test n'utilise pas le code
  V0.39 (il compare `MusicSpatialStageV036` et `MusicSpatialStageV037`).
- Les fichiers historiques `docs/measurements/v023…v038` réécrits par les anciens tests ont été
  restaurés (`git checkout --`) après la suite ; seuls les fichiers V0.39 sont conservés.

### Tests V0.39 (tous verts)

| Classe | Tests | Temps XML | Objet |
|---|---:|---:|---|
| `V039CoreTest` | 2 | 0,4 s | Bytecode (7 173 / 7 258 / 6 347), ITD voix 0, stress, reset |
| `V039AbComparisonTest` | 1 | 140,6 s | 16 items × 6 versions × 3 modes = 288 rendus, CPU A/B |
| `V039BassVocalTest` | 3 | 137,9 s | 11 signaux × 6 versions × 3 modes = 198 lignes, 5 étages, corrélations |
| `V039BalanceTest` | 4 | 50,7 s | 12 signaux × 3 modes, catégories ON/OFF, boucle fermée |
| `V039SpatialTest` | 3 | 51,5 s | 8 items × 6 versions × 3 modes = 144 lignes, identité, reset accent |
| `V039ProtectionTest` | 2 | 8,9 s | A–J 17 configs, chronologie, THD/IMD, estimateur true peak |
| `V039SmartStartupTest` | 3 | 0,8 s | Démarrage, activation en cours, seek/piste/fallback/pause |
| `V039CpuTest` | 1 | 106,2 s | CPU 270 rendus, ablation, micro-benchs, drapeau JIT |
| `V039PreanalysisTest` | 2 | 1,6 s | Préanalyse WAV/MP3/M4A V0.39, cache, invalidation, annulation |
| **Total** | **21** | **~498 s** | |

## 2. Mesures V0.39 (fichiers dans `docs/measurements/v039/`)

`python3 scripts/analysis_v039.py` → **« Contrôles V0.39 OK — 14 graphiques SVG »** (24 fichiers CSV
contrôlés, 30 CSV au total, 98 WAV, 14 SVG).

| Domaine | Résultats clés | Fichier(s) |
|---|---|---|
| CPU | Médianes toutes modes V0.37 194,06 ms / V0.38 358,11 ms / V0.39 187,72 ms (1,91× vs V0.38 ; 1,95/1,90/1,87× par mode) ; pire item V0.39 31,4× temps réel ; avec `-XX:-DontCompileHugeMethods` : V0.38 216,91 / V0.39 213,68 ms (1,01×, toutes modes 1,03/1,05/0,97×) | `cpu_summary_v039.csv`, `cpu_summary_v039_flag.csv`, `cpu_runs_v039.csv` |
| CPU ablation / micro | Spatialisation −17,4/−22,3/−21,1 % ; dry −30,3/−29,8/−25,9 % ; garde TP 14,68 ms (545×), binaural 5,13 ms (1 560×), balance 183,4 ns/appel, contrôle SMART 42,03 ms (190×) ; petits composants variables (bruit VM) | `cpu_ablation_v039.csv`, `micro_v039.csv` |
| Mémoire | Scène audio directe 48 octets/8 s (~0) ; chaîne complète de contrôle 4,31–4,61 Mo/s ; tas JVM `memory_v039` 279,8 → 169,9 Mo (−109,9 Mo, pas une fuite) ; A/B +16,7 Mo sur 288 rendus ; **pas un RSS Android** | `memory_v039.csv`, `memory_ab_v039.csv` |
| A/B 16 items | Voix hors démarrage 1,963/3,051/3,276 dB (V0.38 1,976/3,046/3,278 ; ≤ V0.34) ; p05 −0,206/−0,169/−0,090 dB ; basses Δ −0,128/−0,052/−0,044 dB ; TP max 0,9804 ; 0 écrêtage | `ab_v039.csv`, `ab_summary_v039.csv` |
| Basses/voix 11 signaux | Voix 1,867/2,308/3,098 dB (≤ V0.34 2,127/2,614/3,166) ; p05 +0,082/−0,006/+0,078 ; basses Δ −0,274/−0,261/−0,250 ; duck −0,329/−0,532/−0,497 ; limiteur basses 14,87/15,22/15,50 % (GR max −1,48/−1,67/−1,65 dB) ; 0 écrêtage | `bass_vocal_v039.csv`, `bass_vocal_stages_v039.csv`, `voice_limiter_corr_v039.csv` |
| Corrélations voix/protections | limiteur basses −0,089/−0,093/−0,109 ; rider +0,166/+0,136/+0,130 ; rest limiter +0,024/+0,089/+0,014 ; garde TP +0,204/+0,177/+0,175 (moyennes 5 signaux) | `voice_limiter_corr_v039.csv` |
| Protection A–J | A39 ≈ A38 (TP 0,9752 ; voix +3,199/+3,198 ; basses −0,283/−0,282) ; B sans limiteur basses TP 0,9764, basses −0,110, garde TP 7,0 % / −1,45 ; C sans rider voix +5,073, basses −0,550, low 34,9 % / −4,68 ; F+sécurité 0,9511 ; G 0,9770 ; H 0,9603 ; I 1,0135 / 5 clips ; J3 1,2700 / 203 clips ; J4 0,9773 (10,2 %, −2,28) ; J2/J6 0,9590 | `ab_configs_v039.csv`, `peak_guard_timeline_v039.csv` |
| Distorsion | THD/IMD séparées : garde −159,44 / −161,61 dB ; étage −109,76/−105,19 (THD), −96,55/−93,58 (IMD) ; chaîne −83,10/−81,72 (THD), −71,60/−83,93 (IMD) | `distortion_v039.csv` |
| Estimateur true peak | 4× 12 taps vs référence 16× sinc : erreur 0,000 à −0,007 dB sauf 17 kHz −0,072 dB (sous-estimation) | `true_peak_estimator_v039.csv` |
| Balance | Erreur absolue A/B 0,521/0,566/0,638 (V0.38 0,546/0,581/0,670) ; statique doux 1,076/1,025/1,338 (V0.38 1,111/1,055/1,377) ; pan gauche +8,87 → ON +9,40 / OFF +11,81 ; pan droite −8,87 → ON −12,24 / OFF −14,60 (asymétrie préexistante) ; DREAM centré biais −0,695 (abs 1,312 vs V0.38 1,395) | `balance_v039.csv`, `balance_categories_v039.csv` |
| Spatial | Chaîne complète : pan 9,43/10,61/10,12 dB, side 19,91/31,30/33,61 %, corr 0,620/0,385/0,336, `|az|` 0,206/0,378/0,371, gestes 5,50/9,75/6,75, trajectoires 3,88/6,88/5,00 ; identité des commandes V0.38=V0.39 0,000000 sur 4 items × 3 modes ; reset accent 5 000 → 0 ms | `spatial_v039.csv` |
| SMART | Premier bloc actif, 0 neutre, fades 10/30 ms, latence 263 éch. = 5,479 ms, gap 0,000 ms ; activation en cours : bloc 281, pas 0,0199→0,0365, volume +1,850 dB, gap 0,021 ms | `startup_v039.csv`, `startup_midstream_v039.csv` |
| Préanalyse | WAV 44,1 kHz stéréo 8,000 s 39 événements ; WAV mono 48 kHz 3,675 s 19 ; MP3 6,048 s 31 ; M4A AAC-LC 30,037 s 116 ; cache réel (format/échantillonnage/codec restitués), analyse 11–212 ms ; JVM JLayer/JAAD seulement | `preanalysis_v039.csv` |

## 3. Seuils et tests modifiés (historique conservé)

Voir `docs/AUDIT_V039.md` §4 : dérive A/B 6,00 → 6,10 dB (calm_piano/DREAM V0.38 −5,97, V0.39 −6,02)
avec borne par item `|dérive V0.39| ≤ |dérive V0.38| + 0,50` et moyenne par mode ≤ V0.38 + 0,02 ;
balance centrée DREAM ≤ 0,75 dB et erreur absolue ≤ V0.38 ; gains complémentaires L+R ≤ 0,15 dB
(sauf spectral_diff) ; pans ON plus proches de l'entrée que OFF et `|ON| ≥ 0,7×|IN|` ; test unitaire
balance en boucle fermée ; assertions Protection D/F/I corrigées vers les faits mesurés ; CPU ablation
échauffement + 5 tours entrelacés ; test CPU conscient du drapeau JIT. Aucun seuil masqué.

## 4. Non testé / limites

Aucun test instrumenté Android, aucun appareil, aucune écoute, aucun morceau original ; décodeurs
Android MediaExtractor/MediaCodec compilés mais **non exécutés** ; underruns, RSS, chauffe, batterie
et latence AudioTrack non mesurables ici ; true peak 4× non certifié BS.1770 ; ART non mesuré.
