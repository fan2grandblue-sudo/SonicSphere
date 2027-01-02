# Chemin complet du signal audio V0.39

Entrée 48 kHz stéréo, blocs 256 (5,33 ms). Les étages V0.39 marqués **★** sont nouveaux ou modifiés
par rapport à V0.38 ; tous les autres sont identiques.

## 1. Chaîne

1. **Source / capture** : `AudioPlaybackCapture` ou source interne ; PCM stéréo. Sources externes non
   fichier : temps réel uniquement.
2. **Prélecture / préanalyse** (hors thread audio) : `PreanalysisPipelineV035` → timeline + score ;
   cache `SpatialScoreCacheV035` ; lecture dans `SmartSpatialSystemV039` (★ système actif) ; ne lit
   jamais d'échantillons futurs.
3. **Contrôle SMART** (`SmartEngine.tick`, hors audio) : analyse musicale → `SmartSpatialSystemV039`
   → `SpatialDirectiveV035` (style, azimut, largeur, profondeur, composants, protection voix) ;
   `EngineHub` pousse la directive vers `EngineCore.setMusicSpatialV039` (★).
4. **`EngineCore.render()`** (7 258 bytecodes ★) : plan de rendu, `renderSpatialLayers()` (★ extraction
   sans changement de calcul) appelle l'étage actif **`MusicSpatialStageV039`** (★) ; aucun autre étage
   V0.xxx spatial n'est actif (`enableSpatialVxxx = false`).
5. **`MusicSpatialStageV039.process()`** (7 173 bytecodes ★, DSP V0.38 conservé) :
   - **Split 200 Hz** : bande basse (basses) / bande médium-aiguë (reste) par filtres IIR.
   - **Spatialisation** (`SpatialEngineV039` ★, identique V0.38) : ITD voix **0 µs** assumé,
     panoramique voix 40 ms, couches wet/ambiance (`BinauralExpansionUnitV039`), largeur/profondeur,
     réverbération Room pilotée. `ITD_GAIN_VOICE = 0`.
   - **Basses** : traitement de la bande basse ; **limiteur basses** look-ahead 64 éch. avant
     recombinaison, plafond 0,94, porte 2,00, plancher 0,50, enveloppe 1/50 ms, dominance V0.38
     (`|l| > 0,85·|r|`) conservée. → **ramene les kicks locaux** (actif 14,9–15,5 % sur 11 signaux).
   - **Recombinaison** basses + reste.
   - **Rider/AGC** : stabilise la présence voix (variation hors démarrage ~1,87/2,31/3,10 dB).
   - **Rest limiter** : look-ahead 64 éch.
   - **`TruePeakGuardV039`** (★ getter diagnostic) : estimateur 4× 12 taps, look-ahead 128+7 = 135 éch.,
     attaque 0,6 ms, relâchement 15 ms, plancher 0,50, plafond d'étage 0,975 ; seuil actif ≥ 0,05 dB.
   - **`StereoBalanceV039`** (★) : servo always-on, gate 1, τ corrélation 0,25 s, slew 1,50 dB/s,
     bornes ±2,4 dB, gains complémentaires par bande ; τ biais **0,80 s → 3,00 s** si source centrée
     (`|inBal| < 3 dB`) **et** `azMove` actif (0,15–0,85), sinon 0,80 s ; n'agit que sur un biais
     moteur, pas sur le pan intentionnel.
   - **Fades** : démarrage 10 ms (dry) / 30 ms (wet), arrêt propre.
   - **Latence de l'étage** : 263 échantillons = 5,479 ms (inchangée).
6. **Limiteur final moteur** look-ahead 64 + sécurité de sortie (plafond 0,97 côté moteur).
7. **Sortie `AudioTrack`** (couche Android ; non testée sur appareil ici).

## 2. Points de mesure et responsabilités

| Étage | Mesure / preuve V0.39 | Effet sur voix/basses |
|---|---|---|
| Source | 11 signaux + 16 items | référence |
| Bandes/dry | `bass_vocal_stages_v039.csv` : Δ voix −0,487 dB, Δ basses −0,436 dB | séparation imparfaite (filtres 200 Hz) |
| Spatial + gardes internes | Δ voix **+1,481** dB, TP 1,096, **2 696 écrêtages** cumulés | ajoute présence voix mais crée les crêtes |
| Après garde TP | Δ voix +1,237, Δ basses −0,195, TP 0,945, 0 écrêtage | nécessaire après spatialisation |
| Chaîne finale | Δ voix +1,432, Δ basses −0,261, TP 0,967 (moyenne), 0 écrêtage | protections coordonnées |
| Sortie A/B | TP max 0,9804, 0 écrêtage sur 288 rendus | V0.34 1,0532 |

## 3. Ce qui n'est pas dans la chaîne

- Aucun modèle de séparation de sources, aucun décodeur externe, aucun ajout de bruit/texture/son.
- Aucun ITD vocal, aucun élargissement artificiel par phase.
- Aucune réduction globale des basses ni boost voix.
- Aucune dépendance applicative ajoutée ; aucune permission Internet.

## Fichiers

`EngineCore.kt`, `MusicSpatialStageV039.kt`, `SpatialEngineV039.kt`, `TruePeakGuardV039.kt`,
`StereoBalanceV039.kt`, `SmartSpatialDirectorV039.kt`, `SmartEngine.kt`, `EngineHub.kt`.
