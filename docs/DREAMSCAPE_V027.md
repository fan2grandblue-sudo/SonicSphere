# DREAMSCAPE v0.27 — mobilité, exploration spatiale, focus mobile

**Date :** 29 décembre 2026 (UTC) · Code : `SmartSpatialDirectorV027.kt` (identité `DREAMSCAPE`) · Données : [measurements/v027/](measurements/v027/README.md).

## 1. Intention

DREAMSCAPE fait **évoluer la scène** autour de l'auditeur, sans séparation de sources inventée et sans rotation mécanique :
- **orbite organique** du corps/voix : `az(t) = azMax · (0,72·sin(2π·0,085·t) + 0,28·sin(2π·0,085·φ·t + ψ))` (deux sinusoïdes de fréquences non commensurables → trajectoire non répétitive, vitesses irrégulières) ;
- **deuxième trajectoire** pour la bande aiguë > 1,4 kHz (vitesse liée par le nombre d'or) : le **plan avant** tourne à une vitesse différente du corps/voix = « Focus Rotation » **sans isolation d'instrument** ;
- **voyage en profondeur** (distance), **respiration radiale**, **dérive d'élévation** (0,16) ;
- **voix** : jamais coupée ni verrouillée — azimut corps ×0,58, aigu ×0,85 sous protection vocale (voir [VOICE_SPATIALIZATION_V027.md](VOICE_SPATIALIZATION_V027.md)).

## 2. Directives (mesurées sur les 14 matériaux)

| Paramètre | Valeur |
|---|---|
| `orbitMix` | 0,47–0,88 (0,88 sur pop/électro/piano/rock/mono/électro large) |
| `wideMix` | 0,38–0,62 |
| Sec résiduel `dry` | **0,00** (0,24 pour `calm_piano` seulement) |
| Azimut corps (cap 0,80 ; voix ×0,58) | **0,24–0,72 appliqué** (min `calm_piano` 0,24 ; max 0,72) |
| Azimut aigu (cap 0,95 ; voix ×0,85) | **0,10–0,92 appliqué** (min `calm_piano` 0,10 ; max 0,92) |
| ITD corps (max 196 µs mesuré) | ±43…±191 µs selon le matériau (min-max absolus 64–196) |
| ITD aigu (max **299 µs** mesuré) | ±15…±296 µs (calme 32 µs ; titres énergiques ~296–299 µs) |
| Distance / élévation | 0,37–0,55 / 0,16 |
| Réverb | −30,1…−8,6 dB (+2,9 dB de wet `ReverbUnit`), sans basses |
| Largeur Immersive / air / réflexions | selon moment (jusqu'à −0,2 sur la largeur en passage large) |

## 3. Effet mesuré (14 matériaux)

| Indicateur | DREAMSCAPE | CINEMATIC | DIRECTOR |
|---|---|---|---|
| ΔRMS | −0,58…+0,92 dB | −1,11…+0,96 | −0,44…+1,12 |
| Δ side moyen | **+1,80 pt** (max +6,65) | +1,42 | +0,44 |
| Δ low / sub 20–100 | −0,57…+1,06 / **−0,81…+0,02 dB** | −0,62…+0,92 / −0,81…+0,02 | −0,61…+0,71 / −0,83…+0,02 |
| Δ bande corps | +0,21…+1,15 dB | −0,41…+1,27 | −0,10…+1,33 |
| Balayage d'équilibre (moyenne) | **9,6 dB** (aigu 9,4 ; max 23,7 sur `orchestra_crescendo`) | 8,4 | 6,3 |
| Corrélation de sortie | 0,06…0,97 | 0,07…1,00 | 0,02…1,00 |
| Crête / true-peak | −15,73…−0,26 dBFS / ≤ +0,10 dBTP | ≤ −0,26 / +0,11 | ≤ −0,26 / +0,11 |
| Gardien | neutre 1,1–10,6 % ; veto moyen **0,89 %** (max 5,9 %, `electronic_dense`) | 0,91 % | 0,97 % |
| Peak trim min | 0,35 (3 masters 0 dBFS) | 0,35 | 0,35 |
| Coût | 118,9 µs/bloc moyen | 113,2 | 123,7 |

- **Le plus mobile** : l'ITD est non nul sur 14/14 (corps 64–196 µs, aigu 32–299 µs) et **change de signe** dans le temps (les trajectoires croisent le centre et repassent de l'autre côté) ; le balayage d'équilibre est le plus élevé des trois ; `V027BenchQcTest` vérifie azimut corps ≥ 0,20, ITD corps ≥ 55 µs, croisement de zéro des deux côtés, et span ITD aigu ≥ 60 µs p2p en moyenne.
- **Deux plans distincts** : sur `pop_voice_stereo`, azimut corps 0,75 / aigu 0,95 (req) → 0,67 / 0,92 appliqués ; ITD corps 181 µs / aigu 299 µs.
- **Calme** : `calm_piano` est traité doucement (azimut 0,24 / 0,10, ITD 64 / 32 µs) — le mouvement reste perceptible mais discret.

## 4. Limites

- **Pas de séparation de sources** : « focus mobile » = rotation différentielle de la bande aiguë par rapport au corps, pas un instrument isolé qui tournerait. Ne pas attendre une localisation d'instrument individuel.
- L'ITD aigu approche la borne du `SpatialUnit` (0,45 ms) sans l'atteindre (299 µs max).
- Les trajectoires sont déterministes (pas de hasard) ; la variété vient de la somme de deux sinusoïdes et de l'adaptation aux moments.
- Aucune écoute humaine : la perception d'une « scène vivante » n'est pas vérifiée ; risque de fatigue sur les longues écoutes non mesuré.
