# Audit v0.27 — « SONIC SPHERE V0.27 — UNIFIED INTELLIGENT SPATIAL ENGINE »

**Date :** 29 décembre 2026 (UTC) · **Branche :** `v0.27.0-alpha01` (depuis `main` `8a1456a`) · **Statut :** pré-release de test.
**Documents liés :** [SPATIAL_ENGINE_COMPARISON_V027.md](SPATIAL_ENGINE_COMPARISON_V027.md) · [SMART_ARCHITECTURE_V027.md](SMART_ARCHITECTURE_V027.md) · [AB_COMPARISONS_V027.md](AB_COMPARISONS_V027.md) · [AUDIO_QUALITY_V027.md](AUDIO_QUALITY_V027.md) · [TEST_REPORT_V027.md](TEST_REPORT_V027.md).

> **Portée.** Cet audit s'appuie sur la lecture du code réellement exécuté (`EngineCore`, `Modes.paramsFor`, `SpatialUnit`, `ImmersiveUnit`, `ReverbUnit`, `MusicSpatialStageV026`, `SmartSpatialDirectorV026`, `AudioQualityGuardianV026`) et sur le banc JVM v0.27 (`V027AbComparisonTest`, 14 matériaux × 11 configurations, mêmes fichiers, même fenêtre, même niveau source). **Aucune écoute humaine n'a été faite** ; « Hikaru Nara » et « I Really Want to Stay at Your House » ne sont pas disponibles et **n'ont pas été testées** ; aucun Pixel 6a / Android 16. Les valeurs v0.26 citées viennent des documents livrés en v0.26.

## 1. Constat de départ (v0.25 / v0.26)

| Constat | Preuve mesurée en v0.26 ([AB_COMPARISONS_V026.md](AB_COMPARISONS_V026.md)) |
|---|---|
| Les modes SMART étaient techniques mais peu perceptibles | DIRECTOR : Δ side **−0,22…+1,06 pt** seulement ; profondeur 0,06–0,14 ; azimut 0 ; CINÉMATIQUE : **azimut 0**, +2,2…+4,5 dB de largeur sur 9/14 seulement ; DREAMSCAPE : ITD 39–239 µs **sur le champ seul** |
| Le centre musical restait intouché | voix, caisse claire et basses = `core` sec, centré, non filtré : la majorité de l'énergie du morceau ne recevait **aucun indice spatial** |
| La voix ne bougeait jamais | protection vocale : largeur ×0,72, profondeur ×0,82, spread ×0,35 → ×0,12, azimut ×0,55 (le champ seul) ; le centre sec restait au centre |
| Les protections pouvaient écraser la scène | `wide_stereo_electronic` et `wide_decay_stereo` (crête source 0 dBFS) : trim de crête de l'étage 0,63–0,79 → ΔRMS −0,8 dB, Δ équilibre +3,4…+3,9 dB ; gardien : seuil latéral `max(20 %, src+6)`, veto 1,6 % ; drapeaux souples → neutre 500 ms |
| Les anciens modes, eux, sont nettement plus perceptibles | 4D / 8D : side jusqu'à **+28,9 pt**, balayage d'équilibre **21–22 dB** (moyenne), corrélation 0,37–0,44 ; mais au prix d'une **baisse de niveau de 1,8 à 4,3 dB** et de basses −3,3…−1,5 dB (voir §3) |

## 2. Audit des anciens modes — ce qui les rend perceptibles

Détail complet (classes, algorithmes, ordre du pipeline, mesures) : [SPATIAL_ENGINE_COMPARISON_V027.md](SPATIAL_ENGINE_COMPARISON_V027.md). Synthèse :

| Config (mode réel) | Chaîne exécutée (`Modes.paramsFor`) | Ce qui se voit / s'entend | Mesuré au banc v0.27 (14 matériaux) |
|---|---|---|---|
| `3d` (`SPATIAL_3D`) | `SpatialUnit` 0,60 (focus 0, statique) + `ImmersiveUnit` 0,65 + `ReverbUnit` 0,10 + `CrossfeedUnit` 0,25 | placement statique, enveloppe, réverb courte | ΔRMS −2,06…+0,47 ; Δ side −2,12…+0,36 pt ; balayage 5,4 dB (= origine 5,2) : **peu perceptible**, comme SMART v0.26 |
| `4d` (`MOTION_4D`) | `SpatialUnit` en orbite (0,11 Hz, rayon 0,70, HRTF 0,55) + `HaasUnit` 0,12 + limiteur 0,97 | rotation lente du **mix entier** | ΔRMS **−4,12…−1,84** ; Δ side jusqu'à **+28,85 pt** ; balayage **21,3 dB** ; corr. 0,44 ; sub −3,36…−1,51 |
| `8d` (`ORBIT_8D`) | `SpatialUnit` en orbite (0,18 Hz, rayon 1,0, HRTF 0,65) + `ReverbUnit` 0,10 + `CrossfeedUnit` 0,15 | rotation plus marquée | ΔRMS **−4,33…−1,75** ; Δ side jusqu'à **+26,63 pt** ; balayage **22,0 dB** ; corr. 0,37 ; sub −3,50…−1,56 |
| `16d` (`MULTILAYER_16D`) | 4 × `SpatialUnit` (0,07/0,13/0,21/0,31 Hz, mix 32/25/18/16 %) + `ReverbUnit` 0,08 | 4 couches en mouvement simultané | ΔRMS **−5,82…−2,44** ; Δ side −3,07…+8,49 ; balayage 13,6 dB ; sub −3,59…−1,75 |
| `atmos_360` (`IMMERSIVE_360`) | `ImmersiveUnit` 1,0 (largeur 0,85, air 0,45, réflexions 0,40 ; 3 bandes, graves < 220 Hz au centre) + `CrossfeedUnit` 0,08 + `ReverbUnit` 0,06 | largeur + air + réflexions, **statique** | ΔRMS −5,50…−0,54 ; Δ side jusqu'à +7,30 pt ; balayage 5,7 dB ; sub −5,91…−0,50 |
| `binaural` (`BINAURAL`) | `SpatialUnit` 1,0 (focus 0, HRTF 1,0, pan centre) + `ReverbUnit` 0,08 | source virtuelle devant, ITD/ombre de tête | ΔRMS −2,98…−1,03 ; Δ side **−7,83…+0,41** (plus étroit) ; balayage 5,0 dB |
| `reverb_room` (`REVERB`) | `ReverbUnit` 0,35 (room 0,72, damping 0,38, prédélai 18 ms) | queue et enveloppement | ΔRMS **−1,01…+2,49** ; Δ voice **+0,11…+2,75 dB** (niveau non maîtrisé sur les voix) ; balayage 6,8 dB |

**Réponse à l'hypothèse « SMART se bride lui-même » : oui, démontré.** Les anciens modes 4D/8D/16D sont perceptibles parce qu'ils appliquent un **geste spatial massif, non compensé** : rotation du mix entier (orbite + ITD + ombre de tête), élargissement du side jusqu'à +26–29 pt, **sans** protection vocale ni gardien, et avec une **baisse de niveau assumée de 2 à 4 dB** (et des basses −1,5…−3,5 dB) comme « profondeur ». La v0.26, elle, cumulait : centre sec intouché, quantités sous le seuil (0,05–0,16), azimut nul en DIRECTOR et CINÉMATIQUE, voix verrouillée au centre sec, gardien à seuils serrés, et trim de crête qui écrasait la scène sur les masters à 0 dBFS. Le résultat était mesurable mais **sous le seuil perceptif**.

## 3. Diagnostic v0.26 → causes réelles retenues

1. **Matière première trop mince** : seul le « champ » (side + mid aigu décorrélé) était spatialisé ; le centre sec (voix, basse, caisse claire, piano) — l'essentiel du message musical — restait au centre exact. → v0.27 spatialise **tout le morceau hors basses** à travers les moteurs existants (`SpatialUnit`, `ImmersiveUnit`, `ReverbUnit`).
2. **Azimut nul dans CINÉMATIQUE** : la v0.26 ne faisait qu'élargir et « respirer » en distance/élévation ; aucune position ne changeait. → v0.27 donne à CINÉMATIQUE un **balancement lent de perspective** (±0,28–0,32 corps/voix, ±0,63–0,75 aigu) et des transitions par moment.
3. **Protection vocale = neutralisation** : la voix restait au centre sec. → v0.27 protège l'intelligibilité sans verrouiller : azimut voix ×0,58 / aigu ×0,85, voix jamais coupée ni mutée.
4. **Gain staging / wet-dry** : la v0.26 ne remplaçait jamais le sec (dry ≥ 0,44) ; le geste restait un ajout sur un signal sec dominant. → v0.27 utilise les moteurs en **remplacement progressif** (`dry = 1 − orbite − largeur`, jusqu'à 0), comme les anciens modes, mais **avec compensation RMS** (`RMS_MIN_GAIN`/`RMS_MAX_GAIN` 0,75–1,30) et **sans baisse de niveau** : le niveau est tenu (|ΔRMS| ≤ 1,12 dB).
5. **Basses** : la v0.26 avait déjà `boostAllowed = false`. → v0.27 conserve Bass Intelligence (coupure seule ≤ 1,2 dB) sur une **voie de basses séparée** (`low = entrée − scène`, HP8 180 Hz) : le rider RMS et le trim de crête ne s'appliquent **qu'à la couche spatiale**. Preuve : noyau sub-basse 20–100 Hz, tous modes : **−0,83…+0,02 dB** (jamais boosté).
6. **Trim de crête qui écrasait la scène** : sur un master à 0 dBFS (`wide_stereo_electronic`), l'ancien trim « crête ≥ 0,999 » (v0.26 : 0,63–0,79 ; première version v0.27 : 0,74–0,84) réduisait toute la scène et rendait les 3 modes identiques (résidu dir|cin −30 dB). → v0.27 : **bisection** du gain spatial (`low + g·rest ≤ 0,985`), plancher `REST_MIN_TRIM = 0,35`, garde dure `0,998` seulement si `lowPeak < 0,978`, et clipping du gardien **relatif à la source**. Résultat : `wide_stereo_electronic` dir|cin **−14,0 dB**, veto 2,1 %.
7. **Gardien** : seuils latéraux durs 30 % → **40 %** (les anciens modes atteignent 26–29 pt sans casser, le gardien ne doit plus bloquer un élargissement musical maîtrisé) ; veto `!finite || (outPeak > 0,999 && outPeak > inPeak + 0,002)` ; drapeaux souples inchangés ; le reste (TP, ΔRMS, basses, corps, saut) conservé.

## 4. Décisions d'architecture v0.27

| Décision | Justification |
|---|---|
| **Un seul étage** `MusicSpatialStageV027` à l'étape 2b d'`EngineCore` (remplace v0.26 s'il est installé) qui pilote les **moteurs existants** : `SpatialUnit` (orbite binaurale du mid corps/voix et de la bande aiguë), `ImmersiveUnit` (largeur/air/réflexions), `ReverbUnit` (sans basses, wet en dB) | Réutiliser les algorithmes qui font la spatialisation perceptible des anciens modes, sans les ajouter en série (un seul passage, pas de moteurs concurrents) |
| **Tout le morceau hors basses** est spatialisé : `low = entrée − scène` (HP8 180 Hz), mid = scène hors aigu, high = HP4 1,4 kHz | La voix et les instruments reçoivent les indices spatiaux (ILD/ITD/ombre de tête) ; les basses restent indépendantes |
| **Deux chemins SpatialUnit** : mid corps/voix (HRTF 0,60, azimut corps) et aigu > 1,4 kHz (HRTF 0,72, azimut aigu) | Changements de perspective sans séparation de sources : le plan avant (aigu) et le corps (voix/instruments) peuvent avoir des trajectoires distinctes |
| **Moteur en remplacement** : `dry = 1 − orbite − largeur` (sec, orbite, largeur, wet ; somme ≤ 1) | Un geste perceptible comme 4D/8D, mais compensé en niveau |
| **Rider RMS et peak trim sur la couche spatiale seule** | Les basses ne sont jamais touchées par la compensation ; pas de « pompage » du grave |
| **Directeur v0.27** : DIRECTOR immobile naturel (orbite 0,42–0,50, largeur 0,42–0,58) ; CINÉMATIQUE (0,68–0,88 / 0,62–0,86, balancement 0,045 Hz, transitions par moment) ; DREAMSCAPE (orbite 0,78–0,90 / 0,56–0,66, deux trajectoires organiques 0,72/0,28, aigu plus rapide, ITD ≤ 0,30 ms) | Trois identités distinctes, audibles après égalisation de niveau (résidus −12,3 / −10,7 / −9,5 dB) |
| **Gardien v0.27** : largeur dure 40 %, clipping relatif, reste inchangé | Protéger sans neutraliser : veto moyen 0,9–1,0 %, max 5,3–5,9 % |
| **Bass Intelligence** inchangée (0 ou coupure ≤ 1,2 dB) | Aucune basse boostée, modes partagent la même basse (écart inter-modes 0,04 dB) |
| **Diagnostics** : demandé / accepté / appliqué / atténué-neutralisé + raison | Ne plus afficher « actif » sur une simple directive calculée |

## 5. Limites déclarées

1. **Pas de HRTF mesurée** : modèle paramétrique (ILD equal-power, ITD ≤ 0,45 ms, ombre de tête one-pole, distance avec absorption de l'air) — pas d'avant/arrière ni d'élévation réelle revendiqués.
2. **Pas de séparation de sources** : le « focus mobile » est une **rotation de plan** (aigu > 1,4 kHz vs corps/voix), pas des instruments isolés. Le niveau 3 du Focus Engine reste à l'étude.
3. **« Dolby Atmos »** : le dépôt ne contient aucun moteur Atmos ni décodage Atmos ; seul `IMMERSIVE_360` (« 360° Immersive (Atmos-inspired) », non certifié Dolby) existe et couvre « Dolby Atmos » et « 360 ».
4. **Perception non prouvée** : les mesures (ITD, ILD, résidus, balayage d'équilibre) **ne sont pas une preuve de perception humaine**. La validation perceptive reste à faire (protocole : [AB_COMPARISONS_V027.md](AB_COMPARISONS_V027.md), [PIXEL6A_VALIDATION_V027.md](PIXEL6A_VALIDATION_V027.md)).
5. **`delta_low_db` (20–180 Hz)** peut monter à +1,06 dB (`voice_choir` DREAMSCAPE) : c'est la zone de raccord 150–180 Hz du split HP8 où la couche corps/voix (+0,2…+1,3 dB) se superpose ; le noyau sub-basse 20–100 Hz est ≤ +0,02 dB et le test unitaire vérifie |Δ low| ≤ 0,3 dB sur un signal à basses dominantes.
6. **Masters à 0 dBFS** : le peak trim plafonne la couche spatiale à ×0,35 (`electronic_dense`, `wide_stereo_electronic`, `wide_decay_stereo`) ; le niveau reste tenu (ΔRMS ≤ 0,33 dB) et la scène demeure active (veto ≤ 5,9 %).
7. **Non fait** : écoute humaine, Pixel 6a / Android 16, tests instrumentés, émulateur, UI non vue, `lintDebug` non relancé, chansons commerciales non testées.
8. **Publication** : PR GitHub attendue en HTTP 403 (jeton sans `pull_requests: write`) → merge `--no-ff` sur `main` comme v0.26.
