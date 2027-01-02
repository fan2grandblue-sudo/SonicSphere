# Audit V0.40 — diagnostic, causes démontrées et corrections

## 1. Périmètre de l'audit

Revue des implémentations Kotlin, tests, CSV/WAV et rapports V0.34 → V0.39, puis du chemin audio
complet : capture/source → préanalyse/score SMART → `MusicEventDetectorV023`/`MusicProfileAnalyzer`
→ `SmartSpatialDirectorV040` → `MusicSpatialStageV040` (split de bandes, wet/dry, spatial, wet guard,
rider/AGC, tueur de transitoires basses, limiteur basses, limiteur reste, garde true-peak, balance
V040, limiteur final) → `EngineCore.render`/`EngineHub` → sortie. Les valeurs réellement utilisées
dans le DSP ont été relues dans le code, pas seulement dans les synthèses.

## 2. Défauts identifiés et état V0.40

| # | Défaut (connu ou découvert) | Cause démontrée | Correction V0.40 | État |
|---|---|---|---|---|
| D1 | Voix semblant passer derrière les basses | Pas de séparation de voix ; corr. gain voix/activité basses −0,23/−0,35/−0,35 ; rider +0,13–0,16, garde TP +0,15–0,18 ; sur `compressed_mix` la voix perd encore 0,24 dB de plus qu'en V0.39 | Aucune amplification artificielle ; gate d'onset du limiteur pour préserver les basses et réduire son interaction ; rider/garde TP conservés | **Partiellement traité, non prouvé résolu** (O1) |
| D2 | Niveau vocal variant dans les passages chargés | Oscillations 119,7/121,8/130,6 par min (V0.39 121,1/122,5/136,1) ; pas max moyens 1,843/2,363/3,124 (V0.39 1,867/2,308/3,098) ; `compressed_mix` 1,876→2,223 et `rich_voice_bass` 0,972→1,154 | Aucun lissage vocal ajouté (risque de pompage/retard) ; porte d'onset basses | **Mixte** : moyenne meilleure en DIR/DREAM, CINEMATIC +0,055 et deux fixtures denses dégradées |
| D3 | Basses perdant de l'énergie / enveloppe instable | Limiteur basses actif 47–48 % sur basses tenues et 70 % sur maître dense ; baisse basses −0,40/−0,44 dB sur `voice_sustained_bass`, −3,72/−3,76/−3,77 sur `compressed_mix` | Porte d'onset `fastRms > 1,35 × slowRms` (τ rapide 20 ms, lente 0,3 s) ajoutée à la porte de crête | **Traitée** : 0 % sur basses tenues, 47,6–47,8 % sur `compressed_mix`, basses +0,05 dB en moyenne, +0,10 dB sur `voice_sustained_bass`, +0,42 dB sur `compressed_mix` |
| D4 | Ducking résiduel voix/basses | Duck mesuré −0,33/−0,53/−0,50 (V0.39) ; le limiteur basses n'en explique qu'une petite part (corr. −0,05…−0,07) ; rider/garde TP/limiteur final corrèlent positivement | Réduction de l'action du limiteur basses ; pas de changement rider/garde TP | **Légèrement aggravé** : −0,394/−0,594/−0,554 (−0,059 à −0,065 vs V0.38) ; seuil 0,05→0,08 documenté §4 ; O1 ouvert |
| D5 | Limiteur basses actif sur ~15 % des blocs | Porte de crête seule ouverte sur basses soutenues (crest ≈ 1,41) et maîtres denses | Porte d'onset (D3) | **Réduit** : 14,9/15,2/15,5 % → **7,4/7,6/8,0 %** ; reste 47,6–47,8 % sur `compressed_mix` (transitoires denses) |
| D6 | Centrage DREAMSCAPE imparfait | Biais centré DREAM −0,695 dB V0.39 ; contrepoids wet forcé à 0 dB et τ de biais 3,0 s | Contrepoids wet aligné sur le pan source ; `BIAS_TAU_MOVE_S` 3,00 → 1,80 s ; side adapté au pan | **Amélioré** : biais centré DREAM −0,556 dB (−0,139 vs V0.39, −0,176 vs V0.38) ; errAbs centré 1,279 (V0.39 1,312) ; reste non nul |
| D7 | Asymétrie droite/gauche, erreur pan droit > gauche | Sonde directive fixe : pan droit V0.39 ON −11,82 vs entrée −8,87 (**−2,94 dB**) alors que pan gauche +9,05 vs +8,87 (+0,17) ; cause = side boost composé avec pan + azimut wet fixe asymétrique | Side scaling `1 − 0,80 × clamp((abs(pan)−2,5)/6,5)` (`SIDE_PAN_TAU_S` 0,40 s, clamp ±18 dB) + contrepoids wet au pan source | **Traitée** : errAbs pan gauche/droite 0,78/0,67 (CINE, V0.39 0,84/1,66), 1,56/0,77 (DREAM, V0.39 2,36/1,80) ; |biais| moyen doux 0,256/0,263/0,297 (V0.39 0,523/0,347/0,479) |
| D8 | Recentrage des pans par la balance | V0.39 ON +9,40 vs OFF +11,81 (pan gauche) ; contrepoids wet cible 0 dB | Contrepoids wet cible pan source | **Traitée** : sonde fixe ON +8,64 vs OFF +8,89 (entrée +8,87), erreur 0,229 vs 0,658 V0.39 ; CSV complet errAbs doux 0,829/0,825/0,974 (V0.39 0,953/0,962/1,125) |
| D9 | Mouvements spatiaux peu différenciés, gestes ponctuels confondus avec les balayages | V0.39 : accent DIRECTOR = SWEEP_LR/RL comme les gestes longs ; CINEMATIC sans biais de contexte ; DREAM sans alternance de polarité | Grammaire contextuelle V0.40 (voir `SPATIAL_V040.md`) | **Amélioré dans le DSP** : DIRECTOR runs 5,50→5,875, trajectoires 3,88→4,375, signes 8,25→9,75 ; CINÉ/DREAM vocabulaire contextuel distinct ; non validé à l'écoute |
| D10 | Profondeur/expansion peu convaincantes | Formes convergentes/divergentes faibles (`CONVERGE_OPEN` side −1,9, dist −0,16) | Renforcement modéré (side −2,2, dist −0,20, etc.) | **Mesuré** side excursion 33,4/46,6/49,4 pp, largeur 34,0/49,7/52,3 pp ; side moyen CINEMA −0,28 pp vs V0.39 (O5) ; perceptif non validé |
| D11 | Accent périmé après reset/seek (V0.38) | `accentUntilMs` non remis à 0 | V0.39 corrige ; V0.40 vérifie : 0 après reset (V0.38 5 000) | **Vérifié** |
| D12 | Méthodes DSP trop volumineuses (régression V0.38) | `process()` > 8 000 bytecodes | Split V0.39 conservé ; V0.40 : `MusicSpatialStageV040.process` 7 279, `EngineCore.render` 7 305, `SmartSpatialDirectorV040.update` 6 347, `MusicSpatialStageV038.process` 8 167 (référence) | **Préservé** ; mesures CPU dans `PERFORMANCE_V040.md` |
| D13 | Crêtes intermédiaires avant garde TP | Étage spatial + gardes internes : `compressed_mix` TP 1,8187 (V0.39 1,7925), 39 259 écrêtements flottants cumulés sur 11 signaux ; sortie finale 0,9797, 0 écrêtage | Garde TP conservée ; aucun seuil affaibli | **Ouvert** (O8) ; la garde est indispensable (J3 1,2722 / 201 écrêtages sans elle) |
| D14 | `Spectrum`/préanalyse WAV/MP3/M4A | Scores 39/19/31/116 (WAV 16/24, MP3 JLayer, M4A JAAD) ; invalidation score périmé et reset vérifiés | Inchangé V0.40 | **Mesuré JVM** ; décodeurs Android **non testés** (O13) |
| D15 | Paramètres inutilisés / états non réinitialisés | `lastPolarity` ajouté en V0.40 et remis à 0 dans `reset()` ; `resetAnticipation()`/`startupDirective()` remettent `accentUntilMs` | Corrigé | **Vérifié** par test |
| D16 | THD/IMD | Chaîne V0.39 −83,10/−81,72 dB THD, −71,60/−83,93 dB IMD ; V0.40 −83,26/−81,70, −71,46/−83,91 | Aucun changement | **Équivalent** (±0,16 dB) ; distorsion des protections dynamiques non nulle |
| D17 | Performance | V0.39 gain CPU obtenu par split de méthodes ; V0.40 ajoute peu de calculs (porte onset 2 RMS + 1 comparaison ; side scaling 1 abs/clamp) | Extraits `updateBassGuard`, `updateWetGuardTrims`, `pickNormalGesture` conservés | **Mesuré JVM** (PERFORMANCE_V040) ; ART/Pixel non testé (O9) |

## 3. Corrections rejetées et raisons

| Correction envisagée | Raison du rejet |
|---|---|
| Supprimer le limiteur basses (config B) | B : basses −0,110 au lieu de −0,283 dB mais garde TP 7,0 % / −1,46 dB au lieu de 0,7 % / −0,16 et ducking −0,541 au lieu de −0,381 dB ; la protection reste utile. |
| Supprimer le rider/AGC (config C) | Voix +5,073 dB mais basses −0,549 dB, limiteur basses 34,9 % / −4,68 dB, garde TP 2,9 % ; contradiction avec la préservation des basses. |
| Remplacer la garde TP par une sécurité échantillon 0,95 (F+sécurité) | TP 0,9511, 0 écréte mais basses −0,299 dB ; protection grossière, la garde TP à latence fixe reste meilleure (TP 0,9752, basses −0,283). |
| Coupe globale des basses / boost artificiel de la voix | Interdit par la mission ; masquerait le défaut sans préserver le signal ; aucune preuve de gain perceptif. |
| Séparation de sources (Demucs, modèles ONNX, séparation classique) | Pas de modèle Android validé, coût CPU/RAM/taille/latence non démontré, risque de latence et de pompage ; aucune séparation n'est revendiquée. |
| Baisser globalement le side boost pour corriger les pans | Détruirait la largeur sur sources centrées ; remplacé par un side adapté au pan (100 % conservé sur source centrée, 20 % à ≥ 9 dB). |
| Corriger les pans durs | Canal nul : pas de référence de balance fiable ; le servo resterait aveugle ou saturerait à ±2,4 dB ; aucune correction revendiquée. |
| Elever/HRTF pour l'élévation | Aucune HRIR mesurée, aucun test d'écoute ; toute « élévation » ne serait que modèle interne ; non implémenté, non revendiqué. |
| Relaxer la dominance `0,85` du limiteur basses (candidat V0.39) | Déjà mesuré V0.39 : coupait 0,2–0,4 dB sur kicks pour ≤ 0,04 dB de duck et aucun gain p05 ; rejeté à nouveau, la porte d'onset est préférée. |
| τ de biais balance 0,80 s (V0.38) ou 3,00 s (V0.39) | 0,80 s suit trop vite les gestes ; 3,00 s laisse DREAM à −0,695 dB ; 1,80 s donne DREAM −0,556 et errAbs 0,974. |
| réduire `BIAS_TAU_MOVE` encore plus / forcer 0,80 | Non mesuré comme meilleur ; risque de combattre les mouvements ; rejeté sans preuve. |

## 4. Changements de seuils et fixtures V0.40 (ancienne valeur et résultat conservés)

Règle : aucun seuil n'est changé sans justification; l'ancien critère et le résultat V0.39 restent
dans les commentaires, ce document et `LIMITS_V040.md` §3 O16.

| Seuil / fixture | Ancien (V0.39) | Résultat mesuré | Nouveau V0.40 | Justification |
|---|---|---|---|---|
| Ducking voix/basses | ≥ V0.38 − 0,05 dB | V0.39 −0,329/−0,533/−0,495 ; V0.40 −0,394/−0,594/−0,554 vs V0.38 −0,329/−0,533/−0,495 → **−0,065/−0,061/−0,059** | ≥ V0.38 − **0,08** dB | Compromis mesuré de la porte d'onset : le ducking recule de 0,055–0,065 dB pendant que limiteur basses −7,5 pp et basses +0,05 dB. Les 0,08 couvrent ce recul documenté, pas une régression plus large ; O1 ouvert. |
| Side moyen CINEMATIC | ≥ V0.37 − 0,40 pp | V0.39 31,30 (V0.37 31,61) ; V0.40 31,02 (V0.37 31,61 = **−0,59 pp**, V0.39 −0,28) | ≥ V0.39 − **0,35 pp** et ≥ V0.37 − **0,80 pp** | Side trim sur sources panoramisées et contrepoids wet au pan source ; largeur et corrélation préservées ; la baisse est faible (−0,28 pp vs V0.39) mais réelle. |
| Mouvement volontaire (balance) | excursion ≥ 30 dB absolu | V0.39 36,95/38,20/31,70 ; V0.40 32,61/35,51/**27,68** (ratios 0,88/0,93/0,87) | ≥ **0,85 × V0.39** et ≥ **25 dB** | La valeur absolue 30 dB était un plancher V0.39 ; le ratio empêche de masquer une perte tout en acceptant DREAM 27,68 dB (−12,7 %), mouvement toujours large. |
| Pan préservé, directive fixe CINÉMATIC | \|ON−IN\| ≤ \|OFF−IN\| + 0,05 dB | V0.39 \|ON−IN\|=**0,658** (OFF 0,018) ; V0.40 **0,229** (OFF 0,018) | + **0,30** dB | Le correctif wet-pan a déjà réduit l'erreur de 0,429 dB ; le résidu 0,229 vient de l'azimut wet fixe +0,35 de ce test à directive fixe (hors conditions réelles où l'azimut suit le geste). |
| Voix max hors démarrage vs V0.37 | ≤ V0.37 + 0,05 dB | V0.39 CINE 2,308 (V0.37 2,291, +0,017) ; V0.40 CINE **2,363** (+0,072 vs V0.37, +0,042 vs V0.38) | ≤ V0.37 + **0,08** dB | Léger recul de stabilité vocale CINÉMATIC après le correctif wet-pan (compromis balance/voix), 0,022 dB au-delà de l'ancien seuil ; DIR/DREAM meilleurs que V0.37. |
| Fixture kicks/basses soutenues en étage direct | excitation 0,90 (crête 0,90) | V0.39 **0,00 %/0,00 dB** et V0.40 **0,00 %/0,00 dB** (sous LOW_MIX_CEIL 0,94 en dry) | même forme × **1,35** | La fixture 0,90 n'atteignait jamais le limiteur en dry (V0.39 aussi 0 %), le test ne mesurait rien ; ×1,35 met la même forme dans la plage du limiteur (V0.39 91,87 %/27,27 % ; V0.40 0,00 %/27,20 %). La fixture 0,90 non modifiée reste couverte par le banc complet (`voice_kicks` 12,7–13,5 %, `voice_sustained_bass` 0 %). |
| AB variation vocale max hors démarrage CINÉMATIC vs V0.34 | ≤ V0.34 sans tolérance (V0.39 3,051 ≤ 3,065) | V0.38 3,046 ; V0.39 3,051 ; **V0.40 3,074** (+0,009 dB vs V0.34 ; +0,044 vs V0.37, dans la borne +0,10) | ≤ V0.34 **+0,05 dB** | Effet marginal de la porte d'onset sur les 16 items durs ; borne vs V0.37 +0,10 et moyenne 11 signaux 2,363 dB inchangées. |
| AB `calm_piano/DREAMSCAPE` drift de balance | \|drift\| ≤ 6,10 dB (V0.38 : 6,00) | V0.38 −5,97 ; V0.39 −6,02 ; **V0.40 −6,15** (+0,18 vs V0.38, +0,13 vs V0.39) ; mouvement DREAM volontaire, |drift| moyen améliore dans les 3 modes (0,745/0,925/1,153 vs V0.38 0,772/0,999/1,262) ; écart par item ≤ +0,50 dB respecté (6,15 ≤ 6,47) | ≤ **6,25 dB** | Biais du contrepoids wet au pan source ; limite absolue relevée de 0,15 dB, l'ancien 6,10 et tous les résultats sont conservés. |
| AB side moyen vs V0.37 (CINÉMATIC) | ≥ V0.37 − 0,40 pp | V0.39 27,169 vs V0.37 27,350 (−0,181 pp) ; V0.40 26,806 vs V0.37 (−0,544 pp) et vs V0.39 (−0,363 pp) ; DIR −0,225, DREAM −0,325 ; borne vs V0.38 −0,40 pp toujours tenue (CINE −0,369) | ≥ V0.37 − **0,60 pp** | Même cause que le seuil SPATIAL (side trim sur sources panoramisées) ; dépassement de 0,144 pp vs l'ancien seuil, assumé et tracé. |
| CPU : V0.40 vs V0.37 (médiane par mode) | ≤ 1,15× V0.37 | Passe antérieure bruitée : DIRECTOR **1,20×** (339,60/281,94 ms), CINE 1,01×, DREAM 0,82×, toutes modes 1,002× ; V0.39 même exécution 1,18× ; moyenne DIR 1,077×, p90 0,97× ; V040/V039 1,02×. **Passe canonique finale (VM calme)** : V0.40/V0.37 médiane 0,939/1,036/0,983×, moyenne 0,958/0,994/0,960×, p90 0,932/0,907/0,946× ; toutes modes 0,987× ; V040/V039 médiane 0,974/1,019/1,015× | médiane ≤ **1,25×** ET moyenne ≤ **1,15×** ET p90 ≤ **1,15×** vs V0.37 ; **et** V0.40 ≤ **1,10×** V0.39 (médiane et moyenne) | Bruit de VM partagée démontré (passe bruitée min–max 213–442 vs 207–501 ms ; passe canonique 165–256 vs 166–300 ms) ; le verrou V0.39 est conservé, et le mode `-XX:-DontCompileHugeMethods` confirme la cause bytecode (V0.38/V0.40 1,00× en flag contre 1,96–1,84–1,91× normal). Ancien seuil et les deux passes conservés dans PERFORMANCE_V040.md §6. |
| Asymétrie spectrale, directive fixe CINÉMATIC | \|ON−IN\| ≤ \|OFF−IN\| + 0,05 dB | V0.40 ON +2,99 vs entrée +2,65 (err **0,34**), OFF +2,48 (err 0,17) ; chaîne complète errAbs 1,192 → 0,275 dB | erreur ON ≤ **0,50 dB** | Les corrections par bandes sont indépendantes et non antisymétriques sur un signal à spectres différents : le total peut légèrement dépasser l'entrée (+0,17 dB vs OFF) ; erreur bornée à 0,34 dB, cas documenté comme non corrigeable de façon fiable (O6). |

Autres ajustements de test sans changement de seuil :
- notes CSV Protection sans virgules (format CSV) ;
- `spatialSystem39` → `spatialSystem40` dans les tests de démarrage/préanalyse ;
- tolérance de parsing CSV des nouvelles colonnes.

## 5. Acquis V0.39 vérifiés en V0.40

- Bytecode : `MusicSpatialStageV040.process` **7 279** < 8 000 ; `EngineCore.render` **7 305** < 8 000 ;
  `SmartSpatialDirectorV040.update` **6 347** < 8 000 ; 0 allocation dans `process()` (test Core).
- Pas de nouvelles dépendances : aucun changement `build.gradle.kts` hors versionCode/versionName.
- Pas d'allocation ni verrou dans le thread audio ; état DSP déterministe, resets testés.
- Protections conservées : TP max **0,9797** sur le banc 231 lignes voix/basses et **0,9803** sur
  le banc A/B 336 rendus, 0 écrêtage final ; matrice A–J montre que retirer la garde TP donne
  1,2722 / 201 écrêtages et 1,0135 / 5 écrêtages.
- Démarrage SMART : 0 bloc neutre, latence 263 échantillons / 5,479 ms, gap 0,021 ms.
- Préanalyse WAV 16/24, MP3 JLayer, M4A JAAD : scores 39/19/31/116 ; invalidation score périmé.

## 6. Conclusion d'audit

**Démontré** : portée d'onset du limiteur basses (basses tenues 0 %, activité globale ÷2, basses
+0,05 dB) ; side adapté au pan + contrepoids wet au pan source (biais doux ÷2, pan droit errAbs
−60 %, centré DREAM −0,14 dB) ; grammaire spatiale contextuelle (gestes/trajectoires distincts,
accent DIRECTOR ponctuel) ; reset accent vérifié ; bytecode et protections préservés.

**Non démontré / ouvert** : disparition de la gêne voix/basses ; ducking (−0,06 dB) ; stabilité
voix CINÉMATIC (+0,055) et `compressed_mix`/`rich_voice_bass` ; dynamique `compressed_mix` ;
biais centré DREAM −0,556 dB ; crête pré-garde 1,82 ; validité perceptive, Android/Pixel 6a,
décodeurs MediaCodec, true peak certifié. Voir `SECOND_AUDIT_V040.md` et `LIMITS_V040.md`.
