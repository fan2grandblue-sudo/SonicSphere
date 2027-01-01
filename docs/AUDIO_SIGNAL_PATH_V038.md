# Chemin complet du signal audio V0.38

Entrée : `AudioPlaybackCapture` / source locale → `EngineHub` → `SmartEngine` → `EngineCore` →
`MusicSpatialStageV038` (traitement par blocs de 256 échantillons, 48 kHz) → sortie `AudioTrack`.
Toutes les étapes sont sans allocation, sans verrou et sans I/O sur le thread audio.

## Chaîne V0.38 (`MusicSpatialStageV038`)

1. **Source** : L/R plein spectre, mesure de crête et d'estimation true-peak.
2. **Séparation de bandes** : filtre basses (≤ 200 Hz) / dry (reste), délai de compensation ; utilisé pour
   le limiteur basses, le bass tamer et la spatialisation différenciée.
3. **Spatialisation** : `SpatialEngineV038` (ambiance reverb/early, side, air, orbit/wide, ITD non-voix,
   pan ; `ITD_GAIN_VOICE=0`), pilotée par `SmartSpatialDirectorV037/V038` (style, sections, gestes,
   accents ponctuels et respiration en DIRECTOR/CINEMATIC).
4. **West/dry mix** : wet spatial + dry, fades 10 ms au démarrage et 30 ms de wet ; crossfade d'activation 30 ms.
5. **Rider / AGC lent** : lissage de niveau musical par blocs.
6. **Limiteur basses à look-ahead 64** (`LOW_MIX_CEIL 0.94`, `LOW_CREST_GATE 2.00`, `LOW_LIMIT_FLOOR 0.50`,
   attaque 1 ms, relâchement 50 ms) appliqué **avant** la recombinaison finale, avec plafond de somme locale
   canal par canal ; pas de réduction globale des basses.
7. **StereoBalanceV038** : servo always-on, biais τ 0,80 s, corrélation τ 0,25 s, slew 1,50 dB/s, borné,
   mise à jour finale liée au pan ; ne combat pas un panorama volontaire.
8. **Rest limiter** (look-ahead 64, SEULEMENT au-dessus du plancher de sécurité) ;
9. **TruePeakGuardV038** : estimation 4× 12 taps, look-ahead 128 + 7 = 135 éch., relâchement 15 ms,
   plafond d'étage 0,975 sous le limiteur moteur 0,97 ; compteur actif ≥ 0,05 dB de réduction (`touched` =
   ancien seuil 0,999).
10. **Limiteur final moteur** (look-ahead 64) puis sécurité de sortie.
11. **Mesures de télémétrie** : crête, true peak, gains, activité, porte d'équilibre, ITD (0 µs).

Latence de chaîne : 64 (limiteur basses) + 135 (garde TP) + 64 (limiteur moteur) = **263 échantillons =
5,479 ms** (identique V0.37).

## Différences V0.34 → V0.38

| Étage | V0.34 | V0.35 | V0.36 | V0.37 | V0.38 |
|---|---|---|---|---|---|
| Garde true-peak | absente | look-ahead 129, relâchement 120 ms | file monotone O(1), relâchement 15 ms | plafond étage 0,975 | même DSP, métrique actif honnête ≥ 0,05 dB |
| Limiteur basses | absent | absent | absent | look-ahead 64 avant recombinaison | enveloppe V0.37 1/50 ms conservée |
| Balance | passive | servo | servo always-on | servo + porte forcée 1 | servo always-on sans porte morte, τ plus court |
| Spatial | V0.34 | V0.35 | V0.36 | gestes étendus | accents ponctuels + respiration (DIR/CINE ; DREAM V0.37) |
| ITD voix | 0 appliqué | 0 appliqué | 0 appliqué | 0 appliqué, télémétrie fausse | 0 appliqué, télémétrie 0 |
| Préanalyse | — | V0.35 | V0.35 | V0.35 | cache méta `m[4]` corrigé, reset `clearScore` |

## Preuves par étage (banc CINEMATIC, moyenne des 11 signaux)

Source : `docs/measurements/v038/bass_vocal_stages_v038.csv` (55 lignes).

| Étage | Δ voix (dB) | Δ basses (dB) | Variation voix hors démarrage (dB) | True peak estimé |
|---|---|---|---|---|
| 1_source | 0,000 | 0,000 | 0,000 | 0,9800 |
| 2_bandes_dry | −0,487 | −0,436 | 2,090 | 0,9809 |
| 3_spatial_et_gardes_internes | +1,481 | +0,054 | 2,603 | 1,7925 |
| 4_apres_true_peak_guard | +1,237 | −0,194 | 2,864 | 0,9802 |
| 5_finale_chaine_v038 | +1,435 | −0,259 | 2,322 | 0,9797 |

Lecture : l'étage 3 (spatial + wet) dépasse 1,79 de true peak estimé : la garde TP est indispensable.
Elle ramène le pic sous 0,98 sans ducking longue durée (relâchement 15 ms) ; la voix finale reste
au-dessus de la source (+1,435 dB) et les basses ne perdent que 0,259 dB. La variation vocale du stade 4
(2,864 dB) reste proche de celle du stade dry (2,090 dB) sans réduction full-band prolongée ; la valeur
finale (2,322 dB) inclut la spatialisation et le rider, pas seulement la garde.

## Traçabilité

- `V038CoreTest`, `V038BassVocalTest`, `V038PeakGuardTest`, `V038AbComparisonTest`.
- WAV par étage et par version dans `docs/measurements/v038/wav/`.
