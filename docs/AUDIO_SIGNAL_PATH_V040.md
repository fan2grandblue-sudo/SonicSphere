# Chemin complet du signal audio V0.40

Entrée 48 kHz stéréo, blocs 256 (5,33 ms). Les étages V0.40 marqués **★** sont nouveaux ou modifiés
par rapport à V0.39 ; les autres sont identiques. **Mesures JVM desktop uniquement** ; aucun Pixel 6a,
aucun Android 16, aucune écoute.

## 1. Chaîne

1. **Source / capture** : `AudioPlaybackCapture` ou source interne ; PCM stéréo. Sources externes non
   fichier : temps réel uniquement.
2. **Prélecture / préanalyse** (hors thread audio) : `PreanalysisPipelineV035` → timeline + score ;
   cache `SpatialScoreCacheV035` ; lecture dans `SmartSpatialSystemV040` (★ système actif) ; ne lit
   jamais d'échantillons futurs.
3. **Contrôle SMART** (`SmartEngine.tick`, hors audio) : analyse musicale → `SmartSpatialSystemV040`
   (★) → `SpatialDirectiveV035` (style, azimut, largeur, profondeur, composants, protection voix) ;
   `EngineHub` pousse la directive vers `EngineCore.setMusicSpatialV040` (★).
4. **`EngineCore.render()`** (7 305 bytecodes ★ < 8 000) : plan de rendu, `renderSpatialLayers()`
   appelle l'étage actif **`MusicSpatialStageV040`** (★) ; `enableSpatialV040 = true`, `V039` et
   antérieurs à `false` dans `EngineHub`.
5. **`MusicSpatialStageV040.process()`** (7 279 bytecodes ★ < 8 000, DSP V0.39 + correctifs ciblés) :
   - **Split 180 Hz** : bande basse (basses) / bande médium-aiguë (reste) par filtres IIR flat-sum LR4.
   - **Spatialisation** (`SpatialEngineV040` ★, copie V0.39) : ITD voix **0 µs** assumé,
     panoramique voix 40 ms, couches wet/ambiance, largeur/profondeur, réverbération Room pilotée.
   - **Side adapté au pan source** (★) : estimation lente du pan d'entrée (`SIDE_PAN_TAU_S = 0,40 s`,
     clamp ±18 dB) ; `sidePanScale = 1 − 0,80 × clamp((|pan| − 2,5)/(9,0 − 2,5), 0, 1)` ; le side
     boost wet/dry est réduit jusqu'à 80 % pour un pan ≥ 9 dB, ce qui supprime la majeure partie du
     biais moteur sur les sources déjà panoramisées sans toucher les sources centrées.
   - **Basses** : limiteur basses look-ahead 64 éch. avant recombinaison, plafond 0,94, porte de
     crête 2,00, plancher 0,50, enveloppe 1/50 ms, dominance V0.39 (`|l| > 0,85·|r|`) conservée ;
     **★ porte d'onset** : RMS rapide (τ 0,020 s) > 1,35 × RMS lente (τ 0,300 s) en plus de la porte
     de crête, pour ne plus agir sur les basses soutenues. Premiers ~0,64 s laissés à la garde finale.
   - **Recombinaison** basses + reste.
   - **Rider/AGC** : stabilise la présence voix (variation hors démarrage ~1,84/2,36/3,12 dB).
   - **Rest limiter** : look-ahead 64 éch.
   - **`TruePeakGuardV040`** (★ copie V0.39, seuils inchangés) : estimateur 4× 12 taps, look-ahead
     128+7 = 135 éch., attaque 0,6 ms, relâchement 15 ms, plancher 0,50, plafond d'étage 0,975 ;
     seuil actif ≥ 0,05 dB.
   - **`StereoBalanceV040`** (★) : servo always-on, gate 1, τ corrélation 0,25 s, slew 1,50 dB/s,
     bornes ±2,4 dB, gains complémentaires par bande ; `BIAS_TAU_MOVE_S` 3,00 → **1,80 s** pour les
     sources centrées en mouvement ; **★ contrepoids wet aligné sur le pan d'entrée** (et non forcé
     à 0 dB) pour ne pas recentrer un pan intentionnel.
   - **Fades** : démarrage 10 ms (dry) / 30 ms (wet), arrêt propre ; latence de l'étage 263 éch. =
     5,479 ms (inchangée).
6. **Limiteur final moteur** look-ahead 64 + sécurité de sortie (plafond 0,97 côté moteur).
7. **Sortie `AudioTrack`** (couche Android ; **non testée sur appareil ici**).

## 2. Points de mesure et responsabilités (11 signaux × étages, `bass_vocal_stages_v040.csv`)

| Étage | Mesure V0.40 (moyenne 11 signaux) | Effet sur voix/basses |
|---|---|---|
| 1. Source | référence | — |
| 2. Bandes/dry | Δ voix −0,509 dB, Δ basses −0,396 dB, TP max 0,9809, 0 clip | séparation imparfaite (filtres 180 Hz) |
| 3. Spatial + gardes internes (avant garde TP) | Δ voix **+1,480** dB, Δ basses +0,133 dB, TP max **1,8187** (`compressed_mix`), 39 259 écrêtements cumulés | crêtes flottantes > 1 avant garde TP ; **aucun écrêtage dans le signal final** |
| 4. Après garde TP | Δ voix +1,209 dB, Δ basses −0,145 dB, TP max **0,9804**, 0 clip | garde TP nécessaire et efficace |
| 5. Chaîne finale V0.40 (limiteur moteur inclus) | Δ voix **+1,394** dB, Δ basses **−0,210** dB, TP max **0,9797**, 0 clip | protections coordonnées |
| Sortie A/B 16 items × 3 modes | TP max **0,9803**, 0 écrêtage sur 336 rendus (V0.34 1,0532) | — |

**Constat important** : la crête avant garde TP reste élevée (1,82 sur `compressed_mix`, comme V0.39
1,79) ; elle est ramenée à ≤ 0,9804 par la garde TP et le limiteur final. Ce n'est pas un écrêtage
interne (calcul flottant), mais **une réduction locale forte de la garde TP** sur les maîtres très
compressés ; c'est documenté comme limite dans `PEAK_GUARD_ANALYSIS_V040.md` et `LIMITS_V040.md`.

**Limite de cartographie (honnête)** : les 5 étapes composites ci-dessus regroupent les 10 points
demandés (source, split de bandes, bus basses, bus médiums/voix, bus hautes fréquences, sortie
spatiale, rider, limiteur basses, garde TP, limiteur final). Les bus internes ne sont pas exposés
un par un par le moteur sans modifier le chemin audio : les mesures séparées disponibles sont les
ablations A–J (`ab_configs_v040.csv` : sans limiteur basses, sans rider, sans garde TP, sans
spatial, sans balance, configs seules/combinaisons) et les corrélations par protection
(`voice_limiter_corr_v040.csv`). Aucune mesure THD/IMD/phase par bus interne n'est fournie ; c'est
une limite de la campagne V0.40, signalée dans `LIMITS_V040.md`.

## 3. Ce qui n'est pas dans la chaîne

- Aucun modèle de séparation de sources, aucun décodeur externe, aucun ajout de bruit/texture/son.
- Aucun ITD vocal, aucun élargissement artificiel par phase.
- Aucune réduction globale des basses ni boost voix.
- Aucune dépendance applicative ajoutée ; aucune permission Internet.

## 4. Ce qui n'est pas mesuré

- Sortie `AudioTrack`, Bluetooth, casque, haut-parleur Pixel 6a : **non testé**.
- Perception voix/basses, immersion, élévation : **non validée** (pas d'écoute).
- Décodeurs Android MediaExtractor/MediaCodec : **non exécutés**.

## Fichiers

`EngineCore.kt`, `MusicSpatialStageV040.kt`, `SpatialEngineV040.kt`, `TruePeakGuardV040.kt`,
`StereoBalanceV040.kt`, `SmartSpatialDirectorV040.kt`, `SmartEngine.kt`, `EngineHub.kt`.
