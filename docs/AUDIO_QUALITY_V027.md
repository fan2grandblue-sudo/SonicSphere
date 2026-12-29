# Qualité audio et protections v0.27 — protéger sans neutraliser

**Date :** 29 décembre 2026 (UTC) · Code : `AudioQualityGuardianV027.kt`, `MusicSpatialStageV027.kt` · Données : [measurements/v027/](measurements/v027/README.md).

## 1. Rôle et seuils du gardien (`AudioQualityGuardianV027`)

Évalué à chaque tick de contrôle (50 ms) à partir de la télémétrie lissée (τ 0,35 s pour side/corrélation/RMS états, 0,4 s pour ΔRMS/Δ basses/Δ corps, 1,5 s pour la dérive d'équilibre). Seuils **relatifs à la source** quand une référence source existe (entrée), sinon seuils absolus.

| Protection | Seuil | Type | Effet | Neutralise ? |
|---|---|---|---|---|
| Signal non fini / NaN | `!finite` | veto dur → **neutre 650 ms** | sortie = musique d'origine | oui (arrêt) |
| **Clipping** | `outPeak > 0,999 && outPeak > inPeak + 0,002` (v0.27 : **relatif à la source**) | veto dur | neutre | oui |
| True-peak estimé (Hermite ×4) | > +1,5 dBTP | veto dur | neutre | oui |
| Largeur (side %) | souple `max(22 %, src+6)` ; dur **`max(40 %, src+12)`** (v0.26 : 26 %) | souple (3 ticks → neutre 450 ms) / dur (veto) | neutre temporaire | oui si dur ; souple seule sur largeur → **trim adaptatif ×0,82/350 ms** |
| Corrélation | souple `min(0,15, src−0,12)` ; dur `min(−0,10, src−0,25)` | souple / dur | idem | idem |
| Dérive d'équilibre L/R | souple 4,0 dB ; dur 6,5 dB, **seulement si \|az\| ≤ 0,12** (les deux azimuts) | souple / dur | idem | une dérive due au mouvement n'est pas une faute |
| ΔRMS vs source | > 1,8 dB (dur) | veto dur | neutre | oui |
| Δ basses (< 180 Hz) | > 1,8 dB (dur) | veto dur | neutre | oui |
| Δ corps (180–1400 Hz) | > 2,8 dB (dur) | veto dur | neutre | oui |
| Saut d'échantillon | > 1,8 (dur) | veto dur | neutre | oui |
| Excès de crête signalé par l'étage | `PEAK_EXCESS_GUARD = 1,60` | drapeau souple | compte dans les 3 ticks | non seul |
| Veto dur | maintien **650 ms** ; sortie neutre 450 ms après 3 ticks souples | — | — | — |

**Nouveautés v0.27 par rapport à v0.26** :
1. `SIDE_HARD_PCT` 30 → **40** (et marge source +12) : les anciens modes atteignent +26–29 pt de side sans casser, le gardien ne doit plus bloquer un élargissement musical.
2. **Clipping relatif** : un master à 0 dBFS non touché par l'étage n'est plus signalé comme défaut ; seul un dépassement **au-dessus de la source** compte (`outPeak > inPeak + 0,002`).
3. Le message de veto est explicite (« crête de sortie %.3f FS au-dessus de la source »).
4. Inchangés : TP +1,5 dBTP, ΔRMS/Δ basses 1,8 dB, Δ corps 2,8 dB, saut 1,8, dérive 4,0/6,5 (si \|az\| ≤ 0,12), 3 ticks souples → neutre 450 ms, veto 650 ms, trim largeur adaptatif.

## 2. Étages de protection dans `MusicSpatialStageV027` (avant le gardien)

| Étage | Règle | Effet |
|---|---|---|
| Mixage | `dry + orbitMix + wideMix ≤ 1` (dry = 1 − orbite − largeur, planché 0) | pas de somme > 1 ; wet réverbéré ajouté modérément (`ReverbUnit`, wet en dB) |
| Rider RMS | compare RMS(entrée HP8) et RMS(rest) → gain 0,75–1,30 (τ 0,5 s) sur la **couche spatiale seule** | niveau constant sans toucher aux basses |
| Peak trim | **bisection** (`mixPeak(g)` = max \|low + g·rest\| échantillon par échantillon) → plus grand `g ∈ [0,35 ; 1]` tel que crête ≤ `OUT_CEILING = 0,985` | garde la scène au maximum possible ; plancher 0,35 |
| Garde dure | si `lowPeak < 0,978`, borne la sortie à `HARD_CEILING = 0,998` | sécurité ultime ; **désactivée** sur les masters déjà à 0 dBFS (sinon elle écraserait la scène) |
| Limiteur final `EngineCore` | look-ahead 0,97 (64 échantillons), inchangé, en aval | crête de sortie ≤ −0,26 dBFS sur tout le banc |
| Lissages | paramètres τ 0,15 s ; gains τ 0,15 s ; télémétrie τ 0,35/0,4/1,5 s | pas de clic, pas de zipper |

Pourquoi la bisection : l'ancien trim (v0.26, et première version v0.27) réduisait **tout** le gain dès que la crête approchait 0,999, ce qui, sur un master à 0 dBFS (`wide_stereo_electronic`), descendait à 0,74–0,84 et rendait les 3 modes identiques (résidu dir|cin −30 dB, veto 10,6 %). La bisection ne réduit que ce qui dépasse réellement, avec un plancher, et le clipping relatif évite le cercle vicieux.

## 3. Résultats mesurés (154 rendus = 14 matériaux × 11 configs)

| Indicateur | Anciens modes (7) | SMART v0.27 (3) |
|---|---|---|
| Crête de sortie max | −0,26 dBFS | **−0,26 dBFS** |
| True-peak estimé max | +0,56 dBTP (`original` 0,56 ; modes ≤ +0,14 `reverb_room`) | **+0,11 dBTP** |
| Saut max d'échantillon | 1,25–1,88 | 1,81–1,94 (origine 1,74) |
| Silence numérique (zero-run) | 202–544 ms | 477–478 ms (origine 544) |
| Non fini | 0 | 0 |
| Corrélation de sortie min | −0,23 | **+0,02** |
| ΔRMS max | −5,82…+2,49 | **−1,11…+1,12 dB** |
| Ticks de veto (moyenne par matériau) | — | 0,97 % (DIRECTOR), 0,91 % (CINEMATIC), 0,89 % (DREAMSCAPE) |
| Veto max par matériau | — | 5,3 % (`electronic_dense` DIRECTOR/CINEMATIC), 5,9 % (DREAMSCAPE) |
| Activité (non neutre) min-max | — | 86,9–98,9 % |
| Blocs neutres (sur ~789 blocs de 5 ms) | — | 6–60 |
| Trim de crête < 1 | — | 3 matériaux à 0 dBFS : `electronic_dense`, `wide_stereo_electronic`, `wide_decay_stereo` (min 0,35) |

- **Aucun clipping** : crête max −0,26 dBFS partout (le limiteur final agit) ; gardien sans veto de clipping sur tout le banc.
- **Compatibilité mono raisonnable** : sur `narrow_mono`, ΔRMS −0,44 (DIRECTOR), −0,54 (CINEMATIC), −0,22 (DREAMSCAPE) ; la largeur créée est celle de la scène (Δ width +222…+226 dB, side 36 % max en télémétrie), corrélation ≥ 0,6 ; le mono replié (L+R)/2 garde le centre (panneau à puissance constante) sans annulation.
- **Pas de déséquilibre involontaire** : dérive d'équilibre surveillée (seuils 4,0/6,5 dB) ; les seuls balayages mesurés (6,0–9,4 dB) sont ceux du matériau ou du mouvement voulu (CINÉMATIQUE/DREAMSCAPE).
- **Ce que le gardien a neutralisé** : pics de veto sur `electronic_dense` (5,3–5,9 %, master saturé, côté déjà élevé) et `orchestra_crescendo` (0,4–3,2 %) ; le reste est marginal (≤ 2,1 %). Aucun mode n'est jamais resté neutre durablement (≥ 86,9 % actif).

## 4. Limites

- True-peak **estimé** (Hermite ×4), pas une mesure ITU BS.1770 ; pas de mesure de crête inter-échantillons sur appareil.
- Le gardien travaille sur des ticks de 50 ms et une télémétrie lissée : un défaut très bref (< 5 ms) hors crête peut passer, le limiteur final reste le filet.
- Aucune écoute des clics/claquements, saturation ou dureté : les indicateurs (saut, zero-run, crête, TP) sont des **substituts**, pas une preuve auditive.
- La corrélation min +0,02 (DIRECTOR sur un matériau large) est faible : c'est une image large, pas une annulation (ΔRMS tenu).
