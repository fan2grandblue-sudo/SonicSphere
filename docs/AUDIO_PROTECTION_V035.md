# Protection audio, voix, basses et true peak V0.35

## 1. True peak — `TruePeakGuardV035`

Problème V0.34 : le limiteur de repos (0,92 FS) et le limiteur moteur (0,97 FS) ne bornaient
que les **crêtes d'échantillons** ; un estimateur 4× (sinc fenêtré, 12 taps Blackman, 3 phases)
mesurait jusqu'à **1,0532** sur `fast_percussion` (DIRECTOR) à cause des crêtes inter-échantillons.

Solution V0.35 : garde de true peak placé en **sortie d'étage** (après addition basses + reste,
après le limiteur de repos, avant le limiteur moteur) :

- estimateur identique à la famille de mesure : **4× oversampling, 12 taps, fenêtre Blackman,
  3 phases (1/4, 2/4, 3/4), normalisation DC** ; pour chaque échantillon t, fenêtre `t−4..t+7` ;
- seuil **0,95 FS** (−0,45 dBTP), plancher 0,50, retard d'estimation 7 échantillons ;
- enveloppe de gain à **minimum glissant sur 128 échantillons** de lookahead, attaque
  **0,6 ms**, relâchement **120 ms** avec bande morte 0,7 % ; le gain est **commun aux deux canaux** (aucun effet sur
  la balance) ; latence ajoutée **135 échantillons (2,81 ms à 48 kHz)** ;
- inactif (passthrough, seuls les 135 échantillons de pré-roll sont nuls) quand le true peak
  estimé reste sous 0,95 ; statistiques : blocs actifs %, réduction max dB, dernier pic estimé ;
- aucune allocation, aucun verrou dans `process`.
- V0.35 a d'abord utilisé 64 échantillons / attaque 0,3 ms / relâchement 100 ms : actif ~100 %
  et modulation de gain trop rapide (variations vocales aggravées sur `electronic_dense`).
  Le réglage final 128 / 0,6 ms / 120 ms réduit l'activité et lisse la récupération.

Mesure finale (sortie complète du moteur, 16 items × 4 versions × 3 modes) : voir
`docs/measurements/v035/ab_v035.csv` (`true_peak_est`, `true_peak_guard_active_pct`,
`true_peak_guard_max_red_db`, `max_peak`, `hard_clip`).

| Métrique | DIR V34 | CINE V34 | DREAM V34 | DIR V35 | CINE V35 | DREAM V35 |
|---|---|---|---|---|---|---|
| True peak estimé pire | True peak estimé (max) | 1.0395 | 1.0369 | 1.0412 | 0.9850 | 0.9850 |
| Garde TP actif (%) | Garde true peak actif % | 0.000 | 0.000 | 0.000 | 37.337 | 39.306 |
| Limiteur de repos moyen (dB) | Limiteur repos moy. (dB) | 0.000 | 0.000 | -0.275 | -0.134 | -0.280 |
| GR limiteur moteur max moyen (dB) | GR limiteur max moy. (dB) | 1.605 | 1.761 | 1.331 | 0.016 | 0.016 |

Pire true peak V0.35 : **0,9850** (`brickwall_pop`, DIRECTOR ; V0.34 1,0532 sur `fast_percussion`). Aucun écrêtage, crête max 0,9698 FS sur 192 rendus. Garde actif ~38–41 % (moyenne), 0 % sur les matériaux calmes. Latence 135 éch. compensée dans les métriques de contenu.

Lecture honnête : le niveau de voix est restauré (p05 −0,59 / −0,47 / −0,45 dB ; V0.34 −0,57 / −0,57 / −0,57 ; objectif ≥ V0.34 − 0,08 : atteint) et les oscillations reviennent au niveau V0.34 (126 / 171 / 172 vs 130 / 169 / 181). En revanche la **variation vocale max reste supérieure à V0.34 de +0,44 / +0,43 / +0,26 dB** (2,79 / 3,55 / 3,76 vs 2,34 / 3,12 / 3,50) : l'objectif de réduction n'est **pas atteint**. Les cas `powerful_bass` et `bass_drop_voice` (bande voix quasi vide → ratio instable) et `wide_stereo_electronic` (garde TP 99 %) pèsent le plus ; plusieurs items s'améliorent (`fast_percussion` −0,67 en CINE, `calm_pad` −0,58, `structured_track` −0,44 en DREAM, `hot_bass_voice` −0,37 en DIR).

## 3. Basses

- Le limiteur de basses, le garde de basses et le « bass tamer » transitoire de la V0.33/34
  sont conservés (aucune baisse globale du grave).
- Changement V0.35 : la correction de balance basse bande (`corrLowDb`) est appliquée à
  **tout le bas** — bus basses (`dlLowL/R * balLowL/R`) **et** partie basse du bus reste
  (`loL/loR * glL/glR`) — de sorte que la correction de balance ne crée pas de déséquilibre
  entre basses et bas-médiums et que la boucle de servo soit cohérente.
- Test spécifique : le signal `powerful_bass` et les matériaux `hot_bass_voice`,
  `bass_drop_voice` sont dans le panel A/B ; `delta_bass_db` mesure le niveau de bande
  60–180 Hz sortie − entrée.
- Le garde true peak étant commun aux deux canaux et appliqué après addition, il ne crée
  pas de pompage stéréo ; son relâchement 120 ms et la bande morte évitent les variations rapides.

## 4. Télémétrie V0.35 (`StageTelemetryV035`)

Champs ajoutés par rapport à V0.34 :
`finalBalanceDb`, `inputBalanceDb`, `in/outLowBalDb`, `in/outHighBalDb`, `biasLowDb`,
`biasHighDb`, `corrLowDb`, `corrHighDb`, `finalCorrectionActivePct`, `finalQuietPct`,
`voiceMotionScale`, `voiceLevelAgcDb`, `truePeakGuardActivePct`, `truePeakGuardMaxRedDb`,
`balanceResidualLowDb`, `balanceResidualHighDb`.

## 5. Limites

- Le garde true peak est un estimateur 4× (pas un vrai suréchantillonnage 8×/16× ni un
  compteur certifié BS.1770) ; il borne la mesure de test ≤ 1,000, mais des crêtes très
  brèves au-delà des 3 phases estimées restent théoriquement possibles.
- Le garde ajoute 135 échantillons de latence au chemin SMART (2,81 ms à 48 kHz).
- Aucune écoute n'a été faite : l'absence de pompage et de coloration audible n'est pas
  vérifiée subjectivement ; seules les mesures de gain/niveau le sont.
