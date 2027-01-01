# Chemin du signal audio V0.37

## 1. Chaîne complète (moteur `EngineCore` + étage `MusicSpatialStageV037`)

```
Entrée stéréo (48 kHz, blocs 256)
  └─ couches spatiales utilisateur / réverbe (moteur)
      └─ MusicSpatialStageV037 (si directive V0.37 active, sinon passthrough bit-exact)
          ├─ capture du bypass brut (anneau 512 éch.) pour crossfade d'activation
          ├─ split basses / dry / aigus :
          │     bassHp1→bassHp2 (HIGH?) : filtre passe-bas basses (LP), scène dry (HP)
          │     high/body/voice bandes de mesure
          ├─ scène spatiale : orbit mid/high/air, wide, reverb, dry side (DRY_SIDE_POW 0.96)
          │     + échelles voix V0.37 (corps 0.93, aigus 0.62, air 0.72, orbit 0.98, wide 0.96)
          ├─ wet limits / guards internes (wet, bass, voice AGC)
          ├─ balance wet (StereoBalanceV037) puis composition finale du bus « rest »
          │     (dry + wet + side boost + contre-poids wet)
          ├─ limiteur « rest » à look-ahead 64 éch. (plafond 0,92, crête 1,65)
          ├─ limiteur basses à look-ahead 64 éch. (LOW_MIX_CEIL 0,94, crête 2,00, plancher 0,50)
          ├─ gains finaux bas/haut du servo d'équilibre (StereoBalanceV037)
          ├─ mélange différé basses + rest (retard 64 éch.)
          ├─ TruePeakGuardV037 (look-ahead, plafond d'étage 0,975, retard 135 éch.)
          ├─ crossfade d'activation 30 ms si activation en cours de lecture
          └─ sortie étage
      └─ espace / stéréo / dynamique du moteur
          └─ limiteur final moteur (plafond 0,97, look-ahead 64 éch.)
              └─ sortie audio
```

## 2. Latences

| Bloc | Retard |
|---|---|
| Look-ahead limiteur rest + limiteur basses | 64 échantillons (1,33 ms à 48 kHz) |
| TruePeakGuardV037 (`EST_DELAY 7 + LOOKAHEAD`) | 135 échantillons (2,81 ms) |
| Limiteur final moteur | 64 échantillons (1,33 ms) |
| **Total mesuré** | **263 échantillons = 5,479 ms** |

Vérifié par `V037SmartStartupTest` (`startup_v037.csv`, `startup_midstream_v037.csv`).
V0.36 avait en plus un fondu wet de 9600 échantillons (200 ms) au démarrage, ramené à 1440 (30 ms).

## 3. Étages observables (taps de diagnostic)

`MusicSpatialStageV037` expose des copies de diagnostic par bloc : `copySplitLowTap`,
`copySplitDryTap`, `copySpatialMixTap`, `copyPreTruePeakSnapshot`, `copyLowLimiterGainSnapshot`,
`copyPreLimiterSnapshot`, `copyWetTap`. Ils sont utilisés par `V037BalanceStagesTest` et
`V037PeakGuardTest` pour localiser les modifications d'équilibre, de panoramique et de crête.

## 4. Traitement inactif

Quand la directive V0.37 est inactive ou neutre, l'étage renvoie l'entrée sans modification
(passthrough bit-exact) et publie uniquement la télémétrie neutre. En mode V0.37 inactif,
l'anneau de bypass continue d'enregistrer le flux pour permettre un crossfade sans clic à
l'activation.

## 5. Limites

- Ces mesures sont faites sur JVM desktop avec des signaux synthétiques ; aucune mesure de
  latence réelle AudioTrack / Bluetooth / Pixel 6a n'a été faite.
- Les 5,479 ms n'incluent ni la mémoire tampon Android, ni le pipeline Bluetooth.
