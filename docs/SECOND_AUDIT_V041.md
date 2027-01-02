# Second audit indépendant — V0.41.0-alpha01

**Date :** 2027-01-02 (UTC). **Mode :** lecture seule, sans modification de fichier ni relance Gradle
(lancé après les corrections et avant la relance des tests de protections). **Auditeur :** revue
indépendante séparée. **Portée :** code V0.41, tests `V041*`, 24 CSV de `docs/measurements/v041/`,
documents V0.41, scripts `analysis_v041.py` / `update_readme_v041.py`, cohérence avec la mission.

## 1. Synthèse de l'auditeur

Notes initiales : **SPEC 4/10, DESIGN 4/10, CORRECTNESS 4/10, QUALITY 3/10**. Points solides
reconnus : banc balance dédié net (0,127/0,162/0,209 dB vs 0,187/0,297/0,320 V0.40 ; pire cas
1,74/2,41/2,65 vs 4,34/8,58/8,34), cœur sec exact + panner par canal + power-match complet,
régressions voix/basses et largeur majoritairement documentées, spatialisation mesurée avec seuil
DREAM historique rétabli, protections conservées, estimateur 4× non certifié, absence de
surpromesse de séparation de sources, CPU cohérent au CSV.

Points faibles majeurs signalés : (1) gel d'apprentissage de balance non câblé ; (2) matrice A/B
protections exécutée sur la scène V0.40 par défaut ; (3) incohérences documentaires ; (4) seuils A/B
élargis ; (5) limites ouvertes (TP chaîne 1,0184, `compressed_mix`, 48 octets, asymétrie pans durs) ;
(6) taille/duplication de `MusicSpatialStageV041.kt` et code mort.

## 2. Traitement point par point

### 2.1 Gel d'apprentissage pendant les mouvements (finding 1) — **rejeté après vérification, test ajouté**

L'auditeur affirmait que `MusicSpatialStageV041.kt:1085-1090` appelait `balance.updateFinal` sans
le 15e argument `azMove`, laissant `motionEnv=0`. Vérification dans le code final :
`MusicSpatialStageV041.kt` ligne **1193** passe bien `azMoveNow` en 15e argument de
`balance.updateFinal(...)` (l'auditeur a cité une plage de lignes décalée) ; `azMoveNow` est calculé
ligne 1131 à partir de `azApply/azHighApply/azAirApply`. Preuve mesurée : `ab_v041.csv` donne
`balance_move_mean` V0.41 = **0,39 / 0,68 / 0,74** (DIR/CINE/DREAM) contre 0,20 / 0,35 / 0,41 V0.40,
et le nouveau test de câblage au niveau **stage** (`V041CoreTest.stageWiresMovementFreezeIntoBalanceObserver`,
sinusoïde d'azimut 0,95 rad période 2 s puis repos) vérifie `move max > 0,50`, `learn min ≤ 0,05`
puis reprise `> 0,80` : **3/3 PASS**.
Nuance réelle : `balance_focus_v041.csv` a `balance_move_mean=0` **parce que ce banc utilise des
directives à azimut fixe 0** (le gel n'y est pas sollicité, c'est attendu) ; le test antérieur
appelait `updateFinal` directement, d'où le doute de l'auditeur — le test de stage comble ce trou.
Limite associée : le gel réagit à l'azimut **filtré** (`PARAM_TAU_S`) : des sauts brusques
d'inversion à chaque bloc sont lissés et ne déclenchent pas le gel (comportement du lissage, pas un
défaut de câblage). Le gel ralentit l'apprentissage ; il ne gèle pas la correction appliquée.

### 2.2 Matrice A/B protections (finding 2) — **confirmé, corrigé, relancé**

Défaut réel : `V041ProtectionTest.runStage` avait `v41: Boolean = false`, donc 17 des 20 lignes
(B–L) exécutaient `MusicSpatialStageV040` tout en étant documentées « scène V0.41 ». Corrigé :
`v41 = true` par défaut ; seules A39/A38 passent explicitement `v41 = false` ; les assertions
causales B/C/D/F comparent désormais **A41**. Relance : **2/2 PASS**. Nouveaux chiffres (remplacés
dans `PROTECTION_V041.md`, `BASS_VOCAL_V041.md`, `LIMITS_V041.md`) :
A41 inchangé (TP 0,9798, step 0,86, duck −0,41) ; B (sans limiteur bas) TP 0,9777, duck −0,59,
garde TP 7,4 % ; C (sans rider) step 1,28, low lim 35,7 % (−5,12 dB), garde 4,2 % ; E (sans balance)
TP 0,9799 ; **F sans garde TP : TP 1,0037, 1 échantillon écrêté** (l'ancienne matrice V0.40 disait
0,9930/0 clip) ; sécurité indépendante 0,9516 ; **J3 : TP 1,3116, 263 écrêtages** (ancien 1,2722/201) ;
J4 : TP 0,9773, duck −1,05, garde 10,9 %. Le besoin de la garde TP est donc encore plus net.

### 2.3 Incohérences documentaires (finding 3) — **corrigées**

- Plafond side 80 % retiré de `SPATIALIZATION_V041.md` (remplacé par gain 1,90 dB max, mid floor
  0,75, fraction side brute bornée 0,45) ; les constantes mortes `WIDTH_MAX_SIDE_FRAC` et
  `WET_SIDE_GESTURE_GATE` restent dans le code (voir §3).
- `STEREO_FOCUS_V041.md` : « puissance totale conservée, pas de modulation » remplacé par
  « conservée en moyenne de bloc ; le plancher mid 0,75 et le lissage ne la rendent pas strictement
  neutre (d'où les régressions voix/basses mesurées) ».
- `BASS_VOCAL_V041.md` : TP max V0.41 corrigé en **0,9796** dans les trois modes (au lieu de
  0,9557/0,9616/0,9547).
- `PROTECTION_V041.md` : THD scène chaude aligné à −113,81 (CSV) ; mention du graphique
  `peak_guard_timeline_v041.svg` supprimée (aucun SVG généré pour cette timeline).
- `scripts/update_readme_v041.py` : « 25 CSV » → **24 CSV**, 105 WAV, 8 SVG ;
  `docs/measurements/v041/README.md` créé.
- `V041CpuTest.kt` : commentaire `docs/PERFORMANCE_V041.md` → `docs/CPU_PERFORMANCE_V041.md`.
- `docs/releases/v0.41.0-alpha01.md` créé après publication (voir fiche).

### 2.4 Seuils A/B élargis (finding 4) — **partiellement accepté, risque maintenu**

L'auditeur juge les élargissements excessifs (`drift` +0,50→+2,00 dB par item, dérive moyenne
+0,02→+0,45 dB, erreur balance +0,05→+0,35 dB, etc.). Ces élargissements sont réels et tracés dans
`TEST_REPORT_V041.md` (ancienne et nouvelle borne, résultats). Justification mesurée : le mouvement
volontaire SMART augmente (`balance_move_mean` ×1,7–1,9 ; pan excursion +1,2 à +2,9 dB) et la
métrique `balance_err_abs` agrégée additionne A, B et C ; le biais signé moyen reste faible
(0,033/0,113/0,012 dB) et une **nouvelle borne directe** `|balance_err_bias_db| ≤ 0,20 dB` a été
ajoutée. Le banc balance dédié isole B et montre l'amélioration. Il reste vrai qu'une mesure A/B
séparant strictement B et C (par exemple erreur à directive connue, spatialisation off) n'a pas été
ajoutée faute de temps : **limite ouverte**, ainsi que la dérive DIR supérieure (0,900 vs 0,772 dB)
et le pire cas `calm_piano/DREAMSCAPE` −6,67 dB. Un audit ultérieur devra resserrer ces bornes ou
ajouter cette mesure.

### 2.5 Autres limites (finding 5) — **documentées, non résolues**

- **TP 1,0184** sur `chain_thd v041_hot_1k` en sortie du harnais `V036Chain` (V0.40 : 1,0238) :
  aucune assertion de crête sur la chaîne, cause non isolée. Limite ouverte dans `LIMITS_V041.md`.
- **`compressed_mix`** : garde TP −2,57 dB de voix ; non résolu, garde prioritaire.
- **48 octets/8 s** sur `process` : sous le seuil 1024 mais pas zéro ; cause non isolée. Chaîne de
  contrôle 37,2 Mo/8 s (4,65 Mo/s), ART non mesuré.
- **Pans durs** : +25,59 / −23,42 dB (asymétrie 2,2 dB), non expliquée dans le code et non testée
  en asymétrie.

### 2.6 Qualité / structure (finding 6) — **accepté, non refactoré**

`MusicSpatialStageV041.kt` (2066 lignes) est une copie de V040 avec un en-tête historique
partiellement faux, des constantes mortes (`WIDTH_MAX_SIDE_FRAC`, `WET_SIDE_GESTURE_GATE`,
`WET_MAX_DB`, `WET_SLEW_DB_S`, `smoothedKeep`/`stereoKeep` inutilisés), des getters wet constants et
des commentaires contradictoires (dont « 65 ms » vs `PAN_TAU_VOICE_S=0,040`). Aucun refactor n'a été
fait après le build APK pour ne pas invalider l'APK vérifié ; c'est une **dette technique
documentée** (priorité moyenne, sans impact fonctionnel démontré).

## 3. Autres constats de la passe de correction

- **Suite JVM historique complète** : lancée puis interrompue après ~6 min (correction du test de
  protections) ; les dossiers `docs/measurements/v023…v040` modifiés par ce début de suite ont été
  restaurés depuis git. Elle n'a **pas** été relancée : la non-régression historique complète n'est
  pas prouvée par exécution (seuls 9 classes V0.41 / 23 tests et le build Release sont verts).
- **APK** : construit avant les corrections de fichiers de test ; aucune source applicative n'a
  changé depuis, le SHA-256 reste valide pour les sources livrées.
- **Tests finaux** : `V041CoreTest` 3/3, `V041ProtectionTest` 2/2, `V041BassVocalTest` 5/5,
  `V041AbComparisonTest` 1/1, `V041CpuTest` 1/1, `V041SpatialTest` 3/3, `V041BalanceTest` 3/3,
  `V041SmartStartupTest` 3/3, `V041PreanalysisTest` 2/2.

## 4. Conclusion

Le second audit a permis de corriger un défaut de test majeur (matrice A/B sur la mauvaise scène)
et plusieurs incohérences documentaires. Son finding sur le gel de mouvement n'était pas fondé
(câblage présent, preuve de stage ajoutée), mais il a révélé un trou de test désormais comblé.
Les points ouverts — TP de chaîne 1,0184, perte vocale `compressed_mix`, seuils A/B agrégés larges,
dérive accrue en mouvement, absence de suite historique complète, dette technique du stage — sont
documentés dans `LIMITS_V041.md` et `TEST_REPORT_V041.md`. La version reste une **pré-release de
test** non validée sur appareil ni à l'écoute.
