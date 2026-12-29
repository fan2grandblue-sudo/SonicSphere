# DIRECTOR v0.27 — spatialisation naturelle, réellement perceptible

**Date :** 29 décembre 2026 (UTC) · Code : `SmartSpatialDirectorV027.kt` (identité `DIRECTOR`), `MusicSpatialStageV027.kt` · Données : [measurements/v027/](measurements/v027/README.md).

## 1. Intention

DIRECTOR est le mode **le plus naturel**, pas un mode sans spatialisation. La scène est **statique** (aucun mouvement latéral, aucun azimut), mais le morceau quitte le « centre sec » de la v0.26 : **tout le hors-basses** passe par `SpatialUnit` (pan centre, HRTF 0,60 sur le corps/voix et 0,72 sur l'aigu), `ImmersiveUnit` (largeur/air/réflexions) et `ReverbUnit` (pièce), avec un **remplacement progressif du sec**.

## 2. Directives (mesurées sur les 14 matériaux)

| Paramètre | Valeur |
|---|---|
| `orbitMix` (SpatialUnit) | 0,42–0,50 (calme 0,37 appliqué) |
| `wideMix` (ImmersiveUnit) | 0,42–0,58 |
| Sec résiduel `dry` | 0,00–0,25 (≤ 0,16 hors `calm_piano`) |
| Azimut corps / aigu | **0 / 0** (jamais de mouvement latéral, ITD 0 µs) |
| Distance / élévation | 0,24–0,30 / 0 |
| Réverb | `reverbDb` −24,9…−11,9 dB selon la pièce (+0,9 dB de wet `ReverbUnit`), sans basses |
| Largeur Immersive / air / réflexions | 0,78–0,96 / 0,46–0,62 / 0,50–0,68 |
| Adaptation au contenu | calme → scène plus intime (orbite 0,40, largeur 0,46, dist 0,20) ; voix → 0,44 / 0,52, dist 0,24 ; refrain/instrumental → 0,48–0,50 / 0,56–0,58, dist 0,28–0,30 ; dense + source large → plafonné 0,42 / 0,48 |

## 3. Effet mesuré (14 matériaux, banc `V027AbComparisonTest`)

| Indicateur | Mesure |
|---|---|
| ΔRMS | −0,44…+1,12 dB |
| Δ side | −1,46…+1,78 pt (moyenne **+0,44 pt**) |
| Δ low 20–180 Hz / sub 20–100 Hz | −0,61…+0,71 / **−0,83…+0,02 dB** (jamais boosté) |
| Δ bande corps 180–1400 Hz | −0,10…+1,33 dB |
| Δ largeur (dB) | −0,69…+3,28 (moyenne +16,5, tirée par le mono) |
| Balayage d'équilibre L/R | 0,9–11,5 dB (moyenne 6,3 ; origine 5,2) — c'est le **matériau**, aucun mouvement ajouté |
| Corrélation de sortie | 0,02…1,00 |
| Crête / true-peak estimé | −15,97…−0,26 dBFS / ≤ +0,11 dBTP |
| Gardien | actif 87,2–98,9 % ; neutre 1,1–12,8 % ; veto moyen **0,97 %** (max 5,3 %, `electronic_dense`) |
| Peak trim | min 0,35 sur 3 masters 0 dBFS, 1,00 partout ailleurs |
| Coût | 123,7 µs/bloc en moyenne (VM JVM 24 kHz) ; ≥ 50× temps réel |

## 4. Ce qui change par rapport à la v0.26

- v0.26 : largeur 0,05–0,16, profondeur 0,06–0,14, centre sec intact → Δ side ≤ +1,06 pt, aucune position.
- v0.27 : orbite 0,42–0,50 + largeur 0,42–0,58 **en remplacement** → tout le hors-basses reçoit distance, air, ombre de tête, largeur et pièce ; le niveau est tenu par le rider (|ΔRMS| ≤ 1,12 dB).
- Ce qui **ne change pas** : statique, voix au centre (azimut 0), aucune basse touchée autrement que par une coupure éventuelle.

## 5. Limites

- Le side global ne bouge presque pas (+0,44 pt moyen) : le gain perceptif vient de la **profondeur/pièce** et de la **remplacement du sec**, pas d'un élargissement spectaculaire. Sur un master déjà très large (`calm_piano`, `melancholic_nocturne`), le Δ side est même légèrement négatif.
- Aucune écoute humaine : la perception réelle de DIRECTOR n'est **pas** vérifiée ; voir le protocole dans [AB_COMPARISONS_V027.md](AB_COMPARISONS_V027.md).
