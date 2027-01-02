# Notes de version V0.39.0-alpha01

**Date :** 2027-01-01 · **Type :** pré-release de test · **Base :** V0.38.0-alpha01 (`891af80`) ·
**Branche :** `v0.39.0-alpha01` · **Statut :** **non validée sur Pixel 6a, Android 16 ni à l'écoute.**

## Résumé

V0.39 est une version corrective et diagnostique. Elle explique et corrige la régression CPU V0.38,
documente les interactions voix/basses sans ajouter de réduction globale, améliore la balance stéréo
sans recentrer les panoramas intentionnels, conserve la spatialisation V0.38 (un seul correctif de
cycle de vie) et mesure séparément THD, IMD et true peak (avec leurs limites). Aucun nouveau
traitement, aucun son ajouté, aucune dépendance.

## Corrections

1. **CPU V0.38** : `MusicSpatialStageV038.process()` = 8 167 bytecodes > 8 000 (limite HotSpot
   `DontCompileHugeMethods`) → méthode interprétée ; `EngineCore.render()` = 9 133 bytecodes.
   V0.39 : `process()` = 7 173, `render()` = 7 258 ; aucun calcul audio changé. JVM même banc :
   V0.37 194,06 ms / V0.38 358,11 ms / V0.39 187,72 ms (médianes toutes modes, 1,91× vs V0.38). Avec
   `-XX:-DontCompileHugeMethods` : V0.38 216,91 / V0.39 213,68 ms (1,01×) → cause prouvée en JVM.
2. **Balance** : `StereoBalanceV039` — τ biais 0,80 s → 3,00 s seulement si source centrée et mouvement
   actif ; erreur absolue statique 1,076/1,025/1,338 dB (V0.38 1,111/1,055/1,377) ; A/B 0,521/0,566/0,638
   (V0.38 0,546/0,581/0,670) ; pans préservés (gauche +8,87 → ON +9,40 vs OFF +11,81) ; compromis
   documentés (DREAM centré signé −0,695, asymétrie pan droite préexistante, errAbs > V0.37).
3. **Accent spatial** : `SmartSpatialDirectorV039` remet `accentUntilMs = 0` dans reset,
   resetAnticipation, startupDirective (V0.38 gardait 5 000 ms).
4. **Diagnostics** : `TruePeakGuardV039.lastBlockMinGain()`, `MusicSpatialStageV039.lastTpGuardGain()`,
   `balanceMoveMean` ; aucun effet audio.
5. **Outillage / tests** : ablation CPU entrelacée, test unitaire balance en boucle fermée, CSV spatiaux
   v038 + v039, THD/IMD séparées, estimateur 4× comparé à 16× sinc, 9 classes de tests V0.39.

## Non modifié (vérifié)

- Voix/basses : `MusicSpatialStageV039` garde le DSP V0.38 ; la relaxation du limiteur basses a été
  **essayée puis rejetée** (voix gagnée ≤ 0,04 dB, basses −0,2 à −0,4 dB sur kicks, activité doublée) ;
  voix hors démarrage 1,867/2,308/3,098 dB, basses Δ −0,274/−0,261/−0,250 dB, limiteur basses
  14,9/15,2/15,5 %, 0 écrêtage sur 288 rendus, TP max 0,9804.
- Spatialisation : identité V0.38 = V0.39 (0,000000) sur 4 items × 3 modes ; gestes/pan/side conservés ;
  ITD voix 0 µs.
- Préanalyse : `m[4]`, `clearScore()` vérifiés ; décodeurs Android non exécutés.
- SMART : démarrage premier bloc actif, 0 neutre, latence 263 éch. = 5,479 ms.

## Limites principales

Aucun morceau original, aucune écoute, aucun Pixel 6a / Android 16 / émulateur ; voix/basses non
prouvée résolue ; balance partielle ; cause CPU prouvée en JVM seulement (ART non mesuré) ; true peak
4× non certifié (sous-estimation ≤ 0,072 dB à 17 kHz) ; THD/IMD JVM souvent au plancher numérique.
Voir [LIMITS_V039.md](LIMITS_V039.md).
