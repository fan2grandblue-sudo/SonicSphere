# Traitement des basses v0.27 — indépendantes, jamais boostées

**Date :** 29 décembre 2026 (UTC) · Code : `MusicSpatialStageV027.kt`, `SmartSpatialDirectorV027.kt` (Bass Intelligence), `AudioQualityGuardianV027.kt` · Données : [measurements/v027/](measurements/v027/README.md).

## 1. Principe : une voie de basses séparée

```
entrée L/R ──► HP8 180 Hz ──► scene (corps/voix + aigu) ──► moteurs spatiaux + rider RMS + peak trim ──► g·rest
      │
      └──► low = entrée − scene (LP8 180 Hz) ──► gain Bass Intelligence (≤ 0 dB) ──► lowOut ──► lowOut + g·rest
```

- `low = entrée − scène` est **indépendant** : il ne passe ni par `SpatialUnit`, ni par `ImmersiveUnit`, ni par `ReverbUnit`, ni par le rider RMS, ni par le peak trim, ni par un panoramique. Il n'est **jamais lié à la position de la voix**.
- **Bass Intelligence** (commune aux 3 modes, inchangée depuis v0.26) : cible 0 dB, `boostAllowed = false` ; **coupure seule** ≤ 1,2 dB si le grave est jugé chargé (sub ≥ 0,30 ou grave ≥ 0,42 ; relâche < 0,22 / 0,34 ; pas de 0,014/tick). Sur le banc v0.27 : `max_bass_req = 0,00` sur les 14 matériaux × 3 modes (aucun matériau jugé « chargé » au-delà du seuil) ; le test unitaire `V027StageTest` vérifie qu'un signal à basses dominantes reçoit une coupure bornée `[−1,3 ; −0,55] dB` et que la voie basse ne dépend pas du mix spatial.
- **Garde finale** : `lowOut + g·rest` où `g·|rest|` est borné par la bisection `|low| + g·|rest| ≤ 0,985` (plancher `g ≥ 0,35`). La garde dure 0,998 ne s'applique que si `lowPeak < 0,978` (sinon un master à 0 dBFS serait écrasé). Donc la crête de sortie reste **≤ −0,26 dBFS** sur les 154 rendus du banc (tous modes confondus).

## 2. Mesures : les basses ne bougent pas

| Config | Δ low 20–180 Hz (dB) | Δ **sub 20–100 Hz** (dB) | Δ low max par matériau |
|---|---|---|---|
| `original` | 0 | 0 | 0 |
| `3d` | −3,07…+0,57 | −3,56…+1,49 | — |
| `4d` | −3,23…−1,81 | −3,36…−1,51 | — |
| `8d` | −3,33…−1,83 | −3,50…−1,56 | — |
| `16d` | −3,46…−2,22 | −3,59…−1,75 | — |
| `atmos_360` | −5,14…−1,36 | −5,91…−0,50 | — |
| `reverb_room` | −0,76…+1,24 | −1,72…+1,55 | — |
| `binaural` | −2,32…−1,20 | −2,77…−1,03 | — |
| **`director`** | −0,61…+0,71 | **−0,83…+0,02** | moyen −0,27 |
| **`cinematic`** | −0,62…+0,92 | **−0,81…+0,02** | moyen −0,30 |
| **`dreamscape`** | −0,57…+1,06 | **−0,81…+0,02** | moyen −0,28 |

- **Noyau sub-basse 20–100 Hz** (mesure `delta_sub_db`, HP2 20 Hz + 3× LP2 100 Hz) : **jamais au-dessus de +0,02 dB** pour les 3 modes ; l'écart entre modes sur un même matériau est **≤ 0,04 dB** (test `V027BenchQcTest` : `delta_sub_db ≤ +0,10 dB`, spread ≤ 0,35 dB). C'est la preuve que **ni le rider RMS ni le peak trim ne s'appliquent aux basses** : en v0.27, les basses des 3 modes sont identiques à la mesure près, et identiques à une coupure éventuelle près.
- **Zone de raccord 150–180 Hz** : `delta_low_db` (20–180 Hz) monte jusqu'à +1,06 dB (`voice_choir` DREAMSCAPE), +0,92 (`cinematic`), +0,71 (`director`), +0,52 sur `calm_piano`. Cause : le split HP8 180 Hz n'est pas un mur ; la couche corps/voix (+0,2…+1,3 dB selon le matériau, +0,85 sur `voice_choir`) recouvre 150–180 Hz. Ce n'est **pas** un boost de basses : le noyau < 100 Hz baisse (−0,04…−0,83 dB) et le test unitaire sur un signal à basses dominantes borne |Δ low| ≤ 0,3 dB.
- Les anciens modes, eux, baissent les basses de −1,5…−3,6 dB (4D/8D/16D) ou les boostent par la réverbération (+1,55 dB sur `reverb_room`).

## 3. Limites

- Le split à 180 Hz laisse une zone de recouvrement (150–180 Hz) où la voix et les basses se mélangent : c'est assumé (raideur LR4 ×2 = HP8/LP8, pas de trou ni de bosse, mais pas de séparation parfaite).
- Aucune largeur, profondeur ou mouvement n'est donné aux basses : la mission l'autorisait « lorsque cela est pertinent », mais aucun matériau de test n'a permis de valider un gain perceptif ; choix conservateur (centre stable).
- La Bass Intelligence n'a déclenché aucune coupure sur le corpus de test ; elle n'est vérifiée que par test unitaire.
