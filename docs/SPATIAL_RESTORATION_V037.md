# Restauration spatiale V0.37

## 1. Ce qui avait été perdu en V0.36

- Élargissement dry ramené à un cœur neutre, wet side à 1.00 sans contrepartie suffisante.
- Voix à ITD 0 (protection) et panoramique voix lissé sur 65 ms : la voix restait au centre,
  les mouvements étaient mous.
- Mouvement voix réduit jusqu'à −32 % ; gestes de base plus discrets (baseSide 3.4 / 6.6 / 6.4 dB
  dans les commentaires d'origine, scène de base basse).
- Résultat : part side V0.36 18,6 / 24,7 / 25,5 % (DIR / CINE / DREAM) contre 19,4 / 26,2 / 26,8
  en V0.35 ; excursion panoramique 6,27 / 7,83 / 7,30 contre 6,88 / 7,96 / 7,64.

## 2. Corrections V0.37

| Paramètre | DIRECTOR | CINEMATIC | DREAMSCAPE |
|---|---|---|---|
| `baseOrbit` | 0,675 | 0,96 | 0,90 |
| `baseSide` (dB) | 4,1 | 8,6 | 8,10 |
| `baseWide` | 0,47 | 0,58 | 0,52 |
| `baseAirMix` | 0,10 | 0,32 | 0,24 |
| `gScale` (gestes) | 0,78 | 1,26 | 1,12 |
| `DRY_SIDE_POW` (étage) | 0,96 (commun) | 0,96 | 0,96 |
| `WET_SIDE_COMP_V037` | 1,00 (commun) | 1,00 | 1,00 |

- Voix : échelles `VOICE_BODY_SCALE=0.93`, `VOICE_HIGH_SCALE=0.62`, `VOICE_AIR_SCALE=0.72`,
  `VOICE_ORBIT_SCALE=0.98`, `VOICE_WIDE_SCALE=0.96`, `VOICE_MOTION_MAX_REDUCTION=0.30`.
- `SpatialEngineV037` : `ITD_GAIN_VOICE=0.0`, `PAN_TAU_VOICE_S=0.040` (40 ms).
- Le panoramique dry suit la scène (`effDist` couplé à l'azimut à 0,22 au lieu de 0,35) pour
  éviter que la distance n'écrase les mouvements.

## 3. Résultats mesurés (banc A/B, 16 items × 3 modes)

| Indicateur (moyenne mode) | V0.35 | V0.36 | **V0.37** | Variation vs V0.35 |
|---|---|---|---|---|
| Excursion panoramique DIR (dB) | 6,876 | 6,268 | **6,823** | −0,8 % |
| Excursion panoramique CINE (dB) | 7,959 | 7,831 | **8,281** | +4,0 % |
| Excursion panoramique DREAM (dB) | 7,635 | 7,301 | **7,818** | +2,4 % |
| Part side DIR (%) | 19,35 | 18,56 | **19,82** | +0,47 pp |
| Part side CINE (%) | 26,23 | 24,69 | **27,35** | +1,12 pp |
| Part side DREAM (%) | 26,76 | 25,47 | **28,24** | +1,49 pp |
| Azimut |abs| DIR | 0,2114 | 0,2114 | **0,2398** | +13,4 % |
| Azimut |abs| CINE | 0,4307 | 0,4308 | **0,4407** | +2,3 % |
| Azimut |abs| DREAM | 0,4316 | 0,4316 | **0,4393** | +1,8 % |
| Corrélation intercanale DIR / CINE / DREAM | 0,615 / 0,475 / 0,465 | 0,628 / 0,505 / 0,489 | **0,604 / 0,453 / 0,436** | plus large |

- Banc équilibre (10 signaux × 3 modes) : excursion panoramique moyenne V0.37
  **12,40 / 13,61 / 13,69 dB** contre V0.36 11,85 / 13,46 / 13,68 et V0.35 13,18 / 14,37 / 13,78.
  Le mouvement stéréo reste ≥ V0.36 − 0,50 dB (34,28 / 36,06 / 33,91 dB).
- Tous les signaux : crête vraie ≤ 1,0, aucun hard clip.

## 4. Limites

- DIRECTOR reste 0,8 % sous V0.35 en excursion panoramique (6,823 vs 6,876) : compromis assumé
  pour contenir le biais centré (0,570 dB contre 0,556 en V0.35).
- Sur les pans durs (gauche/droite quasi purs), l'ambiance wet remplit le canal opposé : la
  balance de sortie passe de ~160 dB d'entrée à ~16–21 dB (identique V0.36 à ±1,5 dB). La
  latéralisation forte et son signe sont conservés, pas le rapport dB absolu.
- Bancs synthétiques uniquement ; aucune écoute réelle des morceaux cités.
