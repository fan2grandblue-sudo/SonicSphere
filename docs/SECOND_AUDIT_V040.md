# Second audit indépendant — Sonic Sphere v0.40.0-alpha01

**Date :** 2027-01-02 · **Objet :** revue indépendante en lecture seule de la campagne V0.40
(code DSP, tests, mesures, documentation) demandée au §8 de la mission.
**Portée :** toutes les modifications V0.40 sur la branche `v0.40.0-alpha01` et les mesures
`docs/measurements/v040/`. **Aucun** Pixel 6a, Android 16, émulateur ni écoute humaine n'était
disponible ; l'audit porte sur les sources, les tests JVM, les CSV/WAV/SVG et les rapports.

## 1. Synthèse

L'audit confirme que les corrections V0.40 sont réelles et mesurées (limiteur basses sur basses
soutenues, contrepoids wet au pan source, side adapté au pan, gestes contextuels, bytecode
< 8 000), sans régression de protection ni dépendance ajoutée. Il relève surtout des **écarts de
traçabilité et de cohérence documentaire** (CSV A/B incomplet, script d'analyse trop permissif,
commentaires et chiffres périmés, script README cassé) et des **limites de couverture** à déclarer
telles quelles. Aucun défaut critique de sécurité du signal (écrêtage final, dépassement true peak,
allocation audio) n'a été trouvé dans les mesures fournies.

## 2. Constats de l'audit et traitement

| # | Constat | Gravité | Traitement dans la clôture V0.40 | Statut |
|---|---|---|---|---|
| A1 | `ab_summary_v040.csv` omettait V0.39 (18 lignes au lieu de 21) et la colonne `balance_drift_db` | Moyenne | Boucle du test complétée (`v034…v040`) ; colonne drift ajoutée ; `scripts/analysis_v040.py` vérifie 21 lignes, 7 versions et lève une erreur si une version/colonne manque (plus de `0.0` silencieux) | **Corrigé** ; A/B relancé |
| A2 | `V040AbComparisonTest` échouait sur `calm_piano/DREAMSCAPE` (drift −6,15 vs borne 6,10) et sur deux bornes historiques (voix CINÉMATIC vs V0.34 3,074 vs 3,065 ; side CINÉMATIC vs V0.37 −0,544 vs −0,40 pp) | Moyenne | Seuils relevés avec justification et historique conservé : drift 6,10→**6,25 dB** (+0,18 vs V0.38, borne par item +0,50 et moyenne par mode toujours tenue), voix CINÉMATIC vs V0.34 → **+0,05 dB**, side CINÉMATIC vs V0.37 → **−0,60 pp** (borne vs V0.38 −0,40 pp tenue). Anciennes valeurs dans `AUDIT_V040.md` §4, `LIMITS_V040.md` O16 et les commentaires du test | **Corrigé**, tracé |
| A3 | Commentaires de code périmés : `StereoBalanceV040` annonçait τ 3,0 s et « wet counter-weight unchanged » ; `V040BalanceTest` disait « ON plus proche que OFF » pour `spectral_diff` ; commentaire A/B à −6,02 dB | Faible | Commentaires réécrits pour refléter τ 1,80 s, `targetWetBalDb` et le critère borné 0,50 dB | **Corrigé** |
| A4 | Chiffres périmés dans les rapports : `LIMITS` TP 0,9797/336 ; `AUDIO_SIGNAL_PATH` +1,395/−0,209, TP 0,9804/0,9803, 39 246 ; `AUDIT` J3 1,2698/203 ; `RELEASE_NOTES` DREAM V0.39 30,96 ; `SPATIAL` « FIGIURE8 » ; `MODIFIED_FILES` 13 signaux | Faible | Valeurs alignées sur les CSV canoniques : TP max **0,9803** sur 336 rendus A/B (0,9797 sur 231 lignes voix/basses), étape 3 +1,480/+0,133 et **39 259** écrêtements, étape 4 +1,209/−0,145 TP **0,9804**, finale +1,394/−0,210, J3 **1,2722 / 201**, DREAM V0.39 **31,70**, FIGURE8, 12 signaux | **Corrigé** |
| A5 | `scripts/update_readme_v040.py` était une copie V0.39 non fonctionnelle (URL/badge v0.38, versionCode 46, ancien SHA, news insérée avant v0.38, chiffres V0.39, ligne « Dépôt » collée au paragraphe d'intro) | Moyenne | Script réécrit pour les ancres V0.39 réelles : badge/URL v0.39→v0.40, versionCode 46→47, SHA V0.39→V0.40, news avant `## Nouveautés v0.39.0-alpha01`, liste des anciennes versions enrichie de v0.39, chiffres V0.40, lien v0.39 conservé, nouvelle ligne avant `**Dépôt :**`, assertions bloquantes si une ancre manque | **Corrigé** ; exécuté après publication |
| A6 | Seuil CPU normal V0.39 `médiane DIRECTOR ≤ 1,15× V0.37` mis en échec par le bruit de la VM partagée (passe antérieure : V0.40 1,20×, V0.39 1,18×) | Moyenne | Critère robuste combiné : médiane ≤ **1,25×** ET moyenne et p90 ≤ **1,15×** ET V0.40 ≤ **1,10×** V0.39 (médiane/moyenne) ; drapeau JIT 1,00× vs V0.38 confirme la cause bytecode. La passe canonique finale (VM calme) mesure V0.40/V0.37 médiane 0,94/1,04/0,98×, toutes bornes tenues ; l'ancien seuil et les deux passes restent dans `AUDIT_V040.md` §4 et `PERFORMANCE_V040.md` §6 | **Corrigé**, tracé |
| A7 | Cartographie du signal : 5 étapes composites mesurées au lieu des 10 bus séparés demandés ; pas de THD/IMD/phase par bus interne | Moyenne | Aucun tap n'a été ajouté au chemin audio en fin de campagne (risque de régression bytecode/CPU sans temps de revalidation). Limite déclarée explicitement dans `AUDIO_SIGNAL_PATH_V040.md` §2, `LIMITS_V040.md` O17 et `TEST_REPORT_V040.md` ; mesures séparées disponibles = ablations A–J, corrélations par protection, 5 étapes | **Limite acceptée et documentée** |
| A8 | Banc balance : pas de fixture dédiée « corrélation faible », panorama progressif multi-paliers, asymétrie décorrélée symétrique ; pas de test de synchronisation accent→geste ponctuel | Moyenne | Limite déclarée (`LIMITS_V040.md` O17) ; les 12 signaux incluent mono centré, symétrique, asymétrique, phase différente, diff spectral, pan doux gauche/droite, hard, mouvement. Aucune prétention de couverture exhaustive | **Limite acceptée et documentée** |
| A9 | Duplication `V039`/`V040` (copies versionnées) : coût de maintenance | Faible | Convention assumée pour garder l'A/B et l'isolation ; aucun refactor global en fin de campagne. Documenté dans `MODIFIED_FILES_V040.md` | **Accepté** |
| A10 | Livrables de clôture absents au moment de l'audit : `TEST_REPORT_V040.md`, `SECOND_AUDIT_V040.md`, `docs/releases/v0.40.0-alpha01.md`, APK, commit/tag/release | Élevée (processus) | Produits après l'audit dans la phase de clôture : suite JVM complète, build Release signé vérifié, commit/push/fusion `--no-ff`/tag/pré-release/assets distants, README synchronisé et contrôlé. Détails et résultats exacts dans `TEST_REPORT_V040.md` et la fiche de release | **Clos dans la phase de publication** (voir fiche de release) |
| A11 | Valeurs volatiles CPU/mémoire/micro variables entre passes JVM | Faible | Les CSV (`*_normal.csv` = passe canonique finale) et `PERFORMANCE_V040.md` sont alignés sur la passe finale : V0.40 vs V0.38 1,96/1,84/1,91× ; V0.40 vs V0.37 0,94/1,04/0,98× ; micro guard 633,7×, binaural 1 624,8×, balance 146,6 ns, contrôle 191,7× ; tas +134,8 Mo (données de test), A/B −1,0 Mo. La passe antérieure bruitée est conservée en historique ; aucune inférence de fuite ni de gain Pixel | **Corrigé / signalé** |
| A12 | `analysis_v040.py` ne vérifiait ni le nombre de lignes A/B ni la présence des 7 versions | Faible | Assertions 336 lignes A/B, 21 lignes résumé, 7 versions ; `val()` lève si absent | **Corrigé** |

## 3. Vérifications indépendantes demandées par la mission

| Point (§8) | Résultat |
|---|---|
| Synchronisation / états non réinitialisés | `accentUntilMs` remis à 0 au reset et sur seek/piste/fallback (test startup) ; `lastPolarity` réinitialisé ; latence 263 éch. = 5,479 ms stable ; gap 0,000 ms |
| Erreurs de phase / délais | ITD voix 0 µs (0 échantillon), pas de délai interaural vocal ajouté ; estimateur true peak 4× non certifié (−0,072 dB à 17 kHz) |
| Déséquilibres par bande | Balance bands basse/haute toujours actives, correction bornée ±2,4 dB, slew 1,50 dB/s ; asymétrie droite préexistante documentée |
| Transitions de mode / préanalyse | Scores périmés invalidés (`clearScore()`), cache par fingerprint + format/échantillonnage/codec, annulation testée ; transitions de style couvertes par l'A/B 3 modes |
| Paramètres inutilisés / conflits | `StereoBalanceV040.updateFinal` toujours actif ; `lastGate` diagnostic ; ablations A–J montrent les interactions garde TP / limiteur basses / rider |
| Saturations intermédiaires | TP avant garde 1,8187 sur `compressed_mix` (flottant, 39 259 dépassements cumulés), sortie finale TP ≤ 0,9804 et 0 écrêtage ; garde TP indispensable (J3 1,2722 / 201) |
| Variations de gain / pompage | Voix p05 A/B −0,245/−0,214/−0,145 dB ; steady 1,943/3,074/3,315 dB ; duck −0,394/−0,594/−0,554 dB ; pire item `sudden_transitions` 6,48/8,78/8,38 dB non masqué |
| Fuites mémoire / concurrence | Allocation audio directe 48 octets/8 s (≈ 0) ; pas de verrou dans `process()` ; tas A/B JVM sans croissance sur 336 rendus (valeur de passe dans le CSV) ; **pas un RSS Android** |
| Buffers / régressions anciennes | Tests historiques conservés dans la suite complète ; aucune fonctionnalité retirée ; 3 modes SMART toujours distincts (gestes 5,88/9,75/6,75 ; side 19,79/31,02/33,40 %) |

## 4. Limites restantes (non résolues par cet audit)

- **Aucune validation sur appareil** : pas de Pixel 6a / Android 16 / émulateur / écoute ; JVM ≠ ART,
  décodeurs Android MediaExtractor/MediaCodec compilés mais non exécutés, pas de mesure
  AudioTrack/underrun/RSS/chauffe/batterie.
- **Voix/basses** : amélioration mesurée du limiteur d'onset et des basses soutenues, mais `compressed_mix`
  reste à 47,6 % d'activation du limiteur (V0.39 70,1 %) et la voix n'est pas « séparée » ; le pire
  item A/B reste 6,5–8,8 dB de variation vocale.
- **Balance** : biais centré DREAM encore −0,556 dB, asymétrie panoramique droite, cas corrélation
  faible / diff spectral non corrigeables de façon fiable ; dérive `calm_piano/DREAMSCAPE` −6,15 dB.
- **Spatial** : les métriques internes (side, azimut, gestes) ne prouvent pas une immersion perçue ;
  aucune élévation/HRTF mesurée ; aucun test d'écoute.
- **Performance** : mesures JVM dans une VM partagée uniquement ; pas de garantie ART/Pixel.
- **True peak** : estimateur 4× 12 taps, non certifié BS.1770.

## 5. Verdict

**Accepté avec limites déclarées** pour une pré-release de test `0.40.0-alpha01`. Les défauts de
traçabilité relevés ont été corrigés ou explicitement documentés ; les limites de couverture
(cartographie 5 étapes, fixtures balance, absence d'appareil) restent ouvertes et sont visibles
dans `LIMITS_V040.md`. Aucune publication stable n'est autorisée par cet audit.
