# Voix et spatialisation — v0.28.0-alpha01

**Date :** 29 décembre 2026 (UTC) · **Objet :** comment la voix est traitée en v0.28 : mobile mais raisonnable, intelligible, jamais verrouillée au centre.
**Voir aussi :** [SMART_ARCHITECTURE_V028.md](SMART_ARCHITECTURE_V028.md) · [DIRECTOR_V028.md](DIRECTOR_V028.md) · [CINEMATIC_V028.md](CINEMATIC_V028.md) · [DREAMSCAPE_V028.md](DREAMSCAPE_V028.md) · [mesures](../measurements/v028/README.md).
**Aucune écoute humaine** : l'intelligibilité n'est pas mesurée perceptivement ; les indicateurs ci-dessous sont des mesures de signal.

## 1. Ce que la protection vocale fait (et ne fait plus)

La voix détectée par le directeur (`voiceProtect = ctx.voice || voiceAnchor || voiceScore ≥ 0,62`, heuristique locale sur la bande voix 300–3400 Hz) n'est **pas isolée** (aucune séparation de sources) : elle est modulée dans les mêmes moteurs que le reste, avec des coefficients réduits sur le **corps/voix**, l'aigu restant plus libre.

| Paramètre (voix protégée) | DIRECTOR | CINEMATIC | DREAMSCAPE |
|---|---|---|---|
| Azimut corps | ×0,70 | ×0,55 | ×0,55 |
| Azimut aigu | ×1 (plafond 0,42) | ×0,88 | ×0,90 |
| Orbite | ×1 | ×0,92 | ×0,97 |
| Largeur (wet) | ×1 | ×0,94 | ×0,95 |
| Distance / réverb / side boost | inchangés | inchangés | inchangés |
| Verrouillage au centre | **jamais** (`az` garde sa forme sinusoïdale) | jamais | jamais |

Avant v0.28 : v0.26 verrouillait la voix au centre sec ; v0.27 la faisait bouger très peu (azimut corps ≤ 0,32 et **0 en DIRECTOR**, ITD 0/0 en DIRECTOR, 75/205 µs max en CINEMATIC). En v0.28, la voix **voyage dans les trois modes** :

| Matériau | DIRECTOR az corps / ITD | CINEMATIC az corps / ITD | DREAMSCAPE az corps / ITD |
|---|---|---|---|
| `voice_solo` (voix seule) | 0,15 / 68 µs (aigu 0,40 / 180 µs) | 0,32 / 146 µs (0,60 / 272 µs) | 0,36 / 161 µs (0,69 / 309 µs) |
| `voice_band` (voix + accompagnement) | 0,20 / 92 µs (0,40 / 180 µs) | 0,42 / 187 µs (0,68 / 308 µs) | 0,50 / 226 µs (0,73 / 328 µs) |
| `voice_choir` (chœur, extrait réel) | 0,15 / 68 µs | 0,33 / 147 µs | 0,41 / 187 µs |
| `centered_mix` (mono, voix dominante) | 0,21 / 96 µs | 0,61 / 276 µs | 0,50 / 225 µs |

Dans les 20 matériaux, l'azimut corps appliqué maximum va de 0,12 à 0,21 (DIRECTOR), 0,11 à 0,61 (CINEMATIC), 0,18 à 0,54 (DREAMSCAPE) et l'ITD corps maximum de 55 à 96, 49 à 276, 83 à 241 µs. Les trajectoires **traversent 0** sur 20/20 matériaux dans les trois modes (mesure `motion_v028.csv`, fenêtres 0,25 s) : la voix n'est pas confinée d'un côté.

## 2. Niveau et équilibre de la voix (bande 300–3400 Hz, `delta_voice_db`)

| Style | Moyenne Δ voix | Plage | Δ corps (180 Hz–1,4 kHz) | Plage |
|---|---|---|---|---|
| DIRECTOR | +0,09 dB | −1,06 ; +1,43 | −0,15 dB | −1,34 ; +0,73 |
| CINEMATIC | −0,01 dB | −1,26 ; +1,47 | −0,21 dB | −1,44 ; +0,66 |
| DREAMSCAPE | 0,00 dB | −1,27 ; +1,49 | −0,26 dB | −1,48 ; +0,69 |

Par matériau vocal :
- `voice_solo` : Δ voix −0,65 (DIR), −1,11 (CINE), −1,27 dB (DREAM) — la voix seule est un cas chaud (crête source 0,89) : le peak guard réduit le gain (trim min 0,78–0,85) ; ΔRMS −0,86 / −1,00 / −1,34 dB.
- `voice_band` : Δ voix +0,37 / +0,42 / +0,43 dB ; `voice_choir` : +0,05 / +0,05 / +0,03 dB.
- La voix ne subit **aucune** coupure de bande : le crossover LR4 180 Hz laisse la fondamentale (196 Hz : Δ corps +0,04 dB sur ton de test) et le corps (180 Hz–1,4 kHz) intacts à ±1,5 dB près.
- Aucun boost systématique : la moyenne est à 0 dB ; les extrêmes (±1,5 dB) viennent du rideau de sécurité (peak guard) et de la répartition d'énergie entre bandes, pas d'une égalisation voix.

## 3. Intelligibilité : ce qui est protégé et ce qui ne l'est pas

**Protégé par construction :**
- La bande voix n'est ni filtrée, ni déplacée hors de la scène : elle est spatialisée avec le corps (SpatialUnit HRTF 1,0, ITD ≤ 226 µs pour la voix, ombre de tête douce) — des indices compatibles avec la localisation sans dépasser la limite d'ITD de 0,45 ms.
- Le niveau de la bande voix reste dans ±1,5 dB ; la voix n'est jamais remplacée par du wet (mix en puissance : dry + wet additifs en énergie, pas de suppression).
- Les transitions restent lentes : τ de paramètres 0,15 s, rampes de slew du directeur (azimut 0,050/tick, orbite 0,055, etc.), donc pas de saut de position.
- Compatibilité mono : corrélation de sortie minimale mesurée −0,05 (DIR), −0,12 (CINE), −0,11 (DREAM) ; le côté ajouté reste limité (side ≤ 11,9 % sur les 20 matériaux).

**Non protégé / incertain :**
- Aucune mesure d'intelligibilité (STOI, mots reconnus) ni d'écoute n'a été faite. Une voix qui se déplace de ±0,36–0,61 (ITD 146–276 µs) avec réverbération à −8 à −9 dB **pourrait** être moins nette sur certains casques ; c'est à vérifier à l'écoute (protocole : [PIXEL6A_VALIDATION_V028.md](PIXEL6A_VALIDATION_V028.md)).
- Sur `voice_solo`, DREAMSCAPE déclenche 4,5 % de vetos (contre 0 % en DIRECTOR) : le mouvement de la voix seule est brièvement suspendu quand le gardien juge la largeur/corrélation hors cible.
- Le détecteur de voix est une heuristique locale (score de voix, ancre) : sur un instrument solo dans la bande 300–3400 Hz, la « protection vocale » peut s'appliquer par erreur (elle réduit alors le mouvement du corps, sans dégrader le niveau).

## 4. Comparaison aux versions précédentes

| | v0.26 | v0.27 | **v0.28** |
|---|---|---|---|
| Voix au centre sec | oui | non (spatialisée) | non |
| Azimut voix | 0 | 0 (DIR) / jusqu'à 0,28 (CINE) / 0,72 (DREAM) | **0,12–0,21 / 0,11–0,61 / 0,18–0,54** |
| ITD corps max | 0 | 0 / 75 / 196 µs | **55–96 / 49–276 / 83–241 µs** |
| Voix verrouillée | oui | DIRECTOR oui | **jamais** |
| Bande voix | non touchée | non touchée | **±1,5 dB**, jamais coupée |

## 5. Limites

1. Pas de séparation de sources : « voix » = bande 300–3400 Hz du mix ; les instruments qui y vivent sont traités comme la voix.
2. Pas d'écoute : l'effet sur l'intelligibilité reste une **hypothèse**.
3. « Hikaru Nara » et « I Really Want to Stay at Your House » **non testés** (indisponibles).
