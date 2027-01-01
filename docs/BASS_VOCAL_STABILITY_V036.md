# Stabilité basses / voix V0.36

## Banc d'essai contrôlé (11 signaux synthétiques)

`V036BassVocalTest` génère 11 signaux à vérité terrain : `voice_only`, `bass_only`, `voice_bass_sync`,
`voice_kicks`, `voice_sustained_bass`, `strong_bass_transients`, `electronic_drop`, `fast_transition`,
`compressed_mix`, `dynamic_mix`, `rich_voice_bass`. Chacun est rendu en v034/v035/v036 × 3 modes
(99 lignes : `docs/measurements/v036/bass_vocal_v036.csv`), plus une ventilation en 5 étages
(`bass_vocal_stages_v036.csv`, 55 lignes) et des WAV `docs/measurements/v036/wav/bv_*` + `stage_*`.

**Limite** : ces signaux ne sont pas Grand Blue OP1 ni l'OST Cyberpunk (absents du dépôt). Ils reproduisent
les mécanismes (kicks, basses tenues, drops, voix 400–3000 Hz) mais ne prouvent pas une correction sur les
morceaux originaux.

## Métrique voix

- `voice_step_max_db` (historique) : maximum de |Δ niveau bande voix 400–3000 Hz lissé| sur tout le rendu.
- `voice_step_max_steady_db` (V0.36, calculé **identiquement** pour v034/v035/v036) : même mesure après
  exclusion de la première seconde (fade de démarrage 960/9600 éch. + latence d'alignement). Seuil
  d'acceptation : ≤ V0.34 dans les 3 modes. Les deux valeurs sont rapportées.

## Résultats banc basses/voix (moyennes 11 signaux)

| Mode | Voix stable hors démarrage V0.34 | V0.35 | **V0.36** | Brut V0.34 | V0.35 | **V0.36** | Δ basses V0.34 | **V0.36** | TP max V0.36 |
|---|---|---|---|---|---|---|---|---|---|
| DIRECTOR | 2,127 | 2,070 | **1,927** | 2,224 | 2,734 | 2,498 | −0,278 | **−0,175** | 0,9693 |
| CINEMATIC | 2,614 | 2,560 | **2,208** | 2,676 | 3,189 | 2,738 | −0,383 | **−0,207** | 0,9693 |
| DREAMSCAPE | 3,166 | 3,209 | **3,158** | 3,179 | 3,763 | 3,529 | −0,351 | **−0,163** | 0,9693 |

- Voix ≤ V0.34 dans les 3 modes (hors démarrage) ; brut ≤ V0.34 + 0,36 dB (DREAM limite connue).
- Basses : Δ moyen −0,16 à −0,21 dB en V0.36 contre −0,28 à −0,38 dB en V0.34 → **moins de perte de basses**,
  pas de réduction globale.
- 0 hard clip, crête ≤ 0,971, true-peak ≤ 1,000 (max 0,9693), valeurs finies : vérifié par le test et
  `scripts/analysis_v036.py`.

## Ciblage par signal (V0.36, extraits CSV)

Le CSV donne par signal/mode : `voice_step_raw_db`, `voice_step_steady_db`, `voice_p05_db`, `voice_p95_db`,
`voice_osc_per_min`, `voice_bass_corr`, `delta_sub_db`, `delta_body_db`, `delta_voice_db`, `delta_bass_db`,
`delta_high_db`, `true_peak_est`, `rest_lim_mean_db`, `bass_guard_min_db`, `true_peak_guard_active_pct`,
`voice_agc_min_db/max_db`, `pan_excursion_db`, `side_out_pct`. Les cas `voice_kicks`, `voice_sustained_bass`,
`electronic_drop`, `strong_bass_transients` et `compressed_mix` sont les plus discriminants : ce sont ceux où
la libération longue V0.35 produisait les plus grands écarts voix.

## Ventilation 5 étages (55 lignes, moyenne des 11 signaux)

| Étage | Δ voix (dB) | Δ basses (dB) | Voix step stable (dB) | TP max |
|---|---|---|---|---|
| 1_source | 0,000 | 0,000 | 0,000 | 0,9800 |
| 2_bandes_dry | −0,545 | −0,439 | 2,136 | 0,9565 |
| 3_spatial_et_gardes_internes | 1,488 | 0,135 | 2,584 | 1,8132 |
| 4_apres_true_peak_guard | 1,172 | −0,191 | 2,885 | 0,9562 |
| 5_finale_chaine | 1,331 | −0,207 | 2,208 | 0,9693 |

Lecture : la scène spatiale + gardes internes peut produire des pics pré-garde élevés (1,81), que
`TruePeakGuardV036` ramène sous 1,0 (0,9562) ; le passage au garde réduit la voix de ~0,3 dB mais sans
pompage long, et la chaîne finale conserve le gain vocal (+1,33 dB vs source) et les basses (−0,21 dB).
Les WAV `stage_*` permettent d'écouter chaque étage séparément.

## Comparaison A/B 16 matériaux × 3 modes (`ab_v036.csv`, 144 rendus)

| Mode | Voix stable V0.34 | V0.35 | **V0.36** | Voix brute V0.34 | V0.35 | **V0.36** | Δ voix V0.36 | Δ basses V0.34 | **V0.36** |
|---|---|---|---|---|---|---|---|---|---|
| DIRECTOR | 2,231 | 2,180 | **1,966** | 2,343 | 2,786 | 2,501 | 1,241 | −0,216 | **−0,064** |
| CINEMATIC | 3,065 | 3,027 | **2,853** | 3,123 | 3,552 | 3,304 | 1,644 | −0,214 | **−0,021** |
| DREAMSCAPE | 3,396 | 3,314 | **3,197** | 3,502 | 3,758 | 3,544 | 1,749 | −0,216 | **−0,014** |

- Objectif voix hors démarrage ≤ V0.34 : **atteint** (marges −0,265 / −0,212 / −0,199 dB).
- Voix brute : ≤ V0.34 + 0,5 dB dans les 3 modes (DIR +0,16 ; CINE +0,18 ; DREAM +0,04) ; le p05 vocal
  s'améliore fortement (−0,332 / −0,261 / −0,225 dB vs −0,566 / −0,566 / −0,571 en V0.34).
- Basses : Δ moyen −0,01 à −0,06 dB (V0.34 : −0,216 ; V0.35 : −0,18 à −0,21) → énergie basse préservée.
- True-peak max 0,985 ≤ 1,000 dans les 3 modes (V0.34 : 1,0532 / 1,0398 / 1,0412).
- Corrélation voix/basses et activation des gardes détaillées dans le CSV et
  [AB_COMPARISONS_V036.md](AB_COMPARISONS_V036.md).

## Limites honnêtes

- DREAMSCAPE reste le mode le plus fluctuant (3,158 dB sur le banc ciblé ; 3,197 dB sur l'A/B 16 matériaux),
  avec une marge faible vs V0.34 (0,008 dB sur le banc 11 signaux).
- La baisse de side de 0,8 à 1,6 pp par rapport à V0.35 (voir SPATIALIZATION_V036.md) est un compromis assumé
  pour préserver la voix ; aucun réglage testé ne satisfaisait simultanément les deux sans dégrader la balance.
- Aucun test sur les morceaux réels, aucune écoute humaine, aucun Pixel 6a.
