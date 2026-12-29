# Spatialisation de la voix v0.27 — mobile modérément, jamais verrouillée

**Date :** 29 décembre 2026 (UTC) · Code : `SmartSpatialDirectorV027.kt`, `MusicSpatialStageV027.kt` · Données : [measurements/v027/](measurements/v027/README.md).

## 1. Principe

En v0.26, la voix (et le centre) était **verrouillée au centre sec** : aucune position, aucun indice spatial, protection vocale = réduction du champ. En v0.27, la voix fait partie de la **scène** (`mid` = 180 Hz–1,4 kHz et plus, hors basses) et reçoit les indices de `SpatialUnit` :

| Identité | Azimut voix / corps | Azimut aigu | ITD corps | ITD aigu |
|---|---|---|---|---|
| DIRECTOR | 0 (statique, au centre) | 0 | 0 | 0 |
| CINEMATIC | balancement ±0,32 **× 0,60** = ±0,19 max (appliqué 0,05–0,28 avant/avec protection) | ±0,75 × 0,60 = ±0,45 max | ≤ 75 µs | ≤ 205 µs |
| DREAMSCAPE | orbite ±0,80 **× 0,58** = ±0,46 max (appliqué 0,24–0,72 selon protection) | ±0,95 **× 0,85** = ±0,81 max (appliqué 0,10–0,92) | ≤ 196 µs | ≤ 299 µs |

- **Jamais coupée** : le mixage est un remplacement progressif additif (`dry + orbite + largeur + wet`), il n'y a **aucun gate, ducking ou retrait de la voix** ; le panneau `SpatialUnit` à puissance constante garde l'oreille opposée ≥ ~28 % du centre.
- **Jamais verrouillée** : la protection vocale **réduit** la mobilité (×0,58 corps / ×0,85 aigu en DREAMSCAPE, ×0,60 en CINEMATIC), elle ne l'annule pas. DIRECTOR reste volontairement sans mouvement latéral (c'est son identité, pas une protection).
- **Mouvements non brusques** : azimuts lents (0,040–0,085 Hz + dérivés), lissage des paramètres τ 0,15 s dans `SpatialUnit` et dans l'étage, lissage τ 0,15 s des gains.

## 2. Détection de la voix

- Héritée de l'analyse v0.24/v0.26 : présence vocale estimée par analyse spectrale prudente (bande corps, ratios d'énergie), sans séparation de sources.
- Utilisée pour : modulation de la largeur, de la distance, des azimuts (facteurs ci-dessus) et **affichage** (« Protection voix : active : mobilité modérée… »).
- **Aucune promesse d'isolation** : la voix n'est pas extraite du mix ; la « voix » est la bande corps/voix entière.

## 3. Intégrité mesurée sur le banc (matériaux vocaux : pop, ballade piano+voix, rock, chœur)

| Indicateur | Valeur (14 matériaux, surtout vocaux) |
|---|---|
| Δ bande voix | DIRECTOR −0,08…+1,31 dB ; CINEMATIC −0,18…+1,32 ; DREAMSCAPE **+0,18…+1,33** (jamais atténuée sous −0,18) |
| Δ bande corps 180–1400 Hz | −0,41…+1,33 dB |
| Corrélation de sortie | ≥ 0,02 (DIRECTOR), ≥ 0,07 (CINEMATIC), ≥ 0,06 (DREAMSCAPE) |
| Azimut voix (matériaux protégés) | DREAMSCAPE : 0,70–0,76 demandé (×0,58 appliqué → 0,63–0,70) ; `voice_choir` 0,73 → 0,67 ; CINEMATIC 0,14–0,28 |
| ITD voix/corps | DREAMSCAPE 161–196 µs ; CINEMATIC 62–75 µs ; DIRECTOR 0 |
| Gardien | aucun veto lié à la voix ; Δ corps max observé 1,33 dB < seuil 2,8 dB |

Sur `pop_voice_stereo` (substitut synthétique de pop avec voix centrale), DREAMSCAPE mesure un azimut corps appliqué de 0,67 et un ITD corps de 181 µs : la voix **bouge vraiment**, modérément, sans être coupée. `voice_choir` : azimut 0,67, ITD 181 µs, Δ voix +0,85 dB, corps +0,75 dB.

## 4. Limites

- Aucune mesure d'intelligibilité réelle (STOI/PESQ, test d'écoute) n'a été faite : la revendication « intelligibilité préservée » repose sur l'absence d'atténuation/retrait et sur la modération des paramètres, **pas sur une preuve**.
- Les substituts vocaux sont synthétiques ou de la musique chorale : **« Hikaru Nara » et « I Really Want to Stay at Your House » n'ont pas été testées** (protocole : [AB_COMPARISONS_V027.md](AB_COMPARISONS_V027.md) §7).
- La détection vocale peut se tromper (faux positifs sur les cordes/pads) : dans ce cas la mobilité est simplement réduite, sans dégradation.
