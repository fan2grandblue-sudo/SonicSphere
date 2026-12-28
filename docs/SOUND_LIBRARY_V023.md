# Bibliothèque sonore — Sonic Sphere v0.23.0-alpha01

**Version :** `v0.23.0-alpha01` · **Date :** 28 décembre 2026 (UTC) · **Périmètre :** bus de scène « SMART Cinematic Director » (`core/stage/`, Kotlin), utilisé par les styles **CINEMATIC** et **DREAMSCAPE** ; le style **DIRECTOR** conserve intact le mixer d'atmosphère v0.22.

**Principe :** la v0.23 remplace le lit de bruit continu de la v0.22 (entendu comme un grésillement permanent) par une bibliothèque de **39 sons one-shot** et **41 mouvements spatiaux**, tous **procéduraux et originaux** : aucun échantillon, aucun fichier audio, aucune dépendance. Chaque son est synthétisé à la volée par `VoiceSynth` (`core/stage/VoiceSynth.kt`), placé dans l'espace par les primitives existantes du projet (`SpatialUnit`, `ReverbUnit`), puis **s'arrête** : sans cue actif et sans queue de réverbe, le bus rend un **silence numérique exact**. Aucun lit continu, aucun oscillateur laissé actif, aucune boucle. Licence : **Apache-2.0 (Sonic Sphere)**. Synthèse déterministe (graine par cue).

## 1. Les 39 sons (`StageSound`)

Chaque entrée porte un moteur de synthèse distinct (`SoundEngine`), une durée bornée (1,1–6,0 s), un `basePeak`, un envoi de réverbe (`reverbSend`) et un drapeau Voice Anchor (`voiceSensitive` : le gain est réduit ×0,55 quand une voix est estimée ; les moteurs `PAD` sont en plus réduits ×0,80). Tous les sons sont enveloppés par une attaque douce (≥ 4 ms) et un relâchement lissé (45 ms ou 25 % de la durée) : sortie exactement nulle à `t ≤ 0` et `t ≥ durée`, donc aucun clic possible.

| id | Nom | Famille | Moteur | Durée | `reverbSend` | Voice Anchor | Rôle |
|---|---|---|---|---|---|---|---|
| `water_drop` | Goutte d'eau | Nature | `CHIRP` | 1.8 s | 0.9 | non | Goutte ronde : naissance d'une onde |
| `rain_fine` | Pluie fine | Nature | `SEQ_CHIRP` | 3.6 s | 0.5 | non | Gouttelettes éparses, jamais un grésillement continu |
| `waves_calm` | Vague calme | Nature | `NOISE` | 4.2 s | 0.7 | non | Houle unique bornée, sans boucle |
| `wind_light` | Vent léger | Nature | `NOISE` | 3.4 s | 0.5 | non | Souffle de vent court |
| `distant_birds` | Oiseaux lointains | Nature | `SEQ_CHIRP` | 3.2 s | 0.9 | non | Trois appels lointains |
| `distant_thunder` | Tonnerre distant | Nature | `NOISE` | 4.6 s | 0.9 | non | Grondement grave lointain |
| `atmospheric_veil` | Voile atmosphérique | Aérien | `PAD` | 5.5 s | 1.0 | non | Nappe aérienne qui se déploie |
| `ethereal_breath` | Souffle éthéré | Aérien | `PAD` | 5.0 s | 1.0 | oui | Halo respirant au-dessus du morceau |
| `celestial_resonance` | Résonance céleste | Aérien | `BELL` | 5.0 s | 1.2 | non | Cloche lointaine à attaque douce |
| `mist` | Brume | Aérien | `NOISE` | 4.4 s | 0.8 | non | Voile de brume filtré, borné |
| `halo` | Halo | Aérien | `PAD` | 5.2 s | 1.0 | non | Nappe chaude en quinte |
| `reverse_rise` | Montée inversée | Aérien | `NOISE` | 2.8 s | 1.1 | non | Souffle qui gonfle puis se résout |
| `soft_bell` | Cloche douce | Cristallin | `BELL` | 3.6 s | 1.0 | non | Cloche douce, partiels inharmoniques |
| `crystal_drop` | Goutte cristalline | Cristallin | `CHIRP` | 2.2 s | 1.0 | non | Goutte de verre descendante |
| `harp_pluck` | Harpe | Cristallin | `PLUCK` | 2.4 s | 0.8 | non | Corde pincée cristalline |
| `glass_resonance` | Résonance de verre | Cristallin | `BELL` | 4.4 s | 1.1 | non | Verre frotté, longue résonance |
| `ethereal_notes` | Notes éthérées | Cristallin | `SEQ_BELL` | 4.2 s | 1.1 | non | Trois cloches espacées |
| `bowed_strings` | Cordes frottées | Organique | `STRING` | 5.2 s | 0.9 | non | Archet lent, 8 harmoniques, vibrato |
| `plucked_string` | Cordes pincées | Organique | `PLUCK` | 2.6 s | 0.7 | non | Corde pincée grave |
| `low_piano` | Piano grave | Organique | `PIANO` | 4.8 s | 0.9 | non | Marteau doux sur corde grave |
| `soft_percussion` | Percussion douce | Organique | `MODAL` | 1.5 s | 0.5 | non | Peau douce, modes inharmoniques |
| `wood_resonance` | Résonance de bois | Organique | `MODAL` | 1.8 s | 0.6 | non | Lame de bois, modes 1/3/5,4 |
| `atmospheric_synth` | Synthé atmosphérique | Électronique et futuriste | `PAD` | 5.5 s | 0.9 | non | Nappe de synthèse désaccordée |
| `soft_pulses` | Pulsations | Électronique et futuriste | `SEQ_PULSE` | 2.6 s | 0.6 | non | Pulsations décroissantes douces |
| `arpeggio` | Arpège | Électronique et futuriste | `SEQ_PLUCK` | 2.4 s | 0.8 | non | Cinq notes pincées montantes |
| `digital_sparkles` | Scintillements numériques | Électronique et futuriste | `SEQ_CHIRP` | 3.2 s | 1.0 | non | Brèves étincelles sinusoïdales |
| `metallic_resonance` | Résonance métallique | Électronique et futuriste | `BELL` | 3.6 s | 0.9 | non | Métal frappé, partiels serrés |
| `harmonic_drone` | Drone harmonique | Électronique et futuriste | `PAD` | 6.0 s | 0.9 | non | Drone grave lent |
| `cinematic_impact` | Impact cinématique | Cinématique | `MODAL` | 3.0 s | 1.2 | non | Boom grave et queue de frappe |
| `sub_drop` | Sub-drop | Cinématique | `SUB` | 2.4 s | 0.5 | non | Glissando sub 86 → 31 Hz |
| `whoosh` | Whoosh | Cinématique | `NOISE` | 1.1 s | 0.6 | non | Traversée filtrée 260 → 2 800 Hz |
| `cinematic_swell` | Swell cinématique | Cinématique | `STRING` | 4.6 s | 1.0 | non | Cordes qui gonflent avant le climax |
| `riser` | Riser | Cinématique | `NOISE` | 5.2 s | 1.0 | non | Montée filtrée 180 → 3 400 Hz |
| `reverse_impact` | Reverse impact | Cinématique | `NOISE` | 1.8 s | 0.9 | non | Grondement inversé coupé net |
| `stinger` | Stinger | Cinématique | `STRING` | 1.8 s | 0.8 | non | Accent de cordes court |
| `particles` | Particules | Abstrait et spatial | `SEQ_CHIRP` | 4.0 s | 1.1 | non | Nuage de petites particules |
| `circular_resonance` | Résonance circulaire | Abstrait et spatial | `BELL` | 4.6 s | 1.2 | non | Anneau résonant |
| `harmonic_waves` | Ondes harmoniques | Abstrait et spatial | `PAD` | 6.0 s | 1.1 | non | Ondes lentes superposées |
| `receding_pulses` | Pulsations qui s'éloignent | Abstrait et spatial | `SEQ_PULSE` | 4.2 s | 1.0 | non | Sept impulsions décroissantes |

### Les 13 moteurs de synthèse (`VoiceSynth`)

| Moteur | Structure DSP réelle (code `VoiceSynth.kt`) | Sons |
|---|---|---|
| `BELL` | 5 partiels inharmoniques (1, 1 + r, 1 + 1,76r, 1 + 4,4r, 1 + 7,93r), paire de battement ×1,0035, frappe de maillet (bruit × exp(−95t)) ; les partiels hauts décroissent plus vite. | `celestial_resonance`, `soft_bell`, `glass_resonance`, `metallic_resonance`, `circular_resonance` |
| `MODAL` | 4 modes (1, 1 + r, 1 + 2,2r, 1 + 3,9r), bruit de maillet filtré (passe-bas ~1,8 kHz), pression sub si f₀ < 70 Hz, saturation `tanh` douce. | `soft_percussion`, `wood_resonance`, `cinematic_impact` |
| `PLUCK` | Corde pincée Karplus-Strong : ligne à retard préallouée (4 096 échantillons), excitation de bruit sur 55 % de la période, perte 0,996 − …, filtre un pôle de corps. | `harp_pluck`, `plucked_string` |
| `PAD` | Additif : 4 harmoniques (1, 2, 3, 4) × 2 jeux désaccordés (±r), vibrato 0,13 Hz, gonflement unique en sin(πx) borné (jamais un LFO de bus). | `atmospheric_veil`, `ethereal_breath`, `halo`, `atmospheric_synth`, `harmonic_drone`, `harmonic_waves` |
| `STRING` | Archet : 8 harmoniques (1/k^roll), vibrato 4,8 Hz, pression d'archet 0,21 Hz, arche en sin sur la durée. | `bowed_strings`, `cinematic_swell`, `stinger` |
| `PIANO` | Corde frappée : 6 harmoniques légèrement inharmoniques (√(1 + 0,0004h²)), décroissance par rang, bruit de marteau filtré. | `low_piano` |
| `CHIRP` | Glissando sinusoïdal exponentiel `freq → freq × ratio` (temps de glissando = `attackSec`), 2ᵉ harmonique à 0,22, enveloppe exp. | `water_drop`, `crystal_drop` |
| `NOISE` | Bruit à graine, passe-bas à coupure balayée `freq × abs(ratio)^x` + passe-haut complémentaire (bande), enveloppe en cloche (whoosh), houle lente (`attackSec > 0,5 s`) ou montée puis coupure (`ratio < 0`). | `waves_calm`, `wind_light`, `distant_thunder`, `mist`, `reverse_rise`, `whoosh`, `riser`, `reverse_impact` |
| `SUB` | Sinusoïde descendante (86 → 31 Hz) avec `tanh`, enveloppe exp. | `sub_drop` |
| `SEQ_CHIRP` | Suite de petits chirps (espacement `attackSec`) à hauteurs pseudo-aléatoires déterministes (hash de graine). | `rain_fine`, `distant_birds`, `digital_sparkles`, `particles` |
| `SEQ_PLUCK` | 5 pincés Karplus-Strong montants (ratios 0, 0,25, 0,45, 0,70, 1,00). | `arpeggio` |
| `SEQ_BELL` | 3 cloches espacées (ratios 1, 1,25, 1,50), 5 partiels inharmoniques. | `ethereal_notes` |
| `SEQ_PULSE` | Impulsions sinusoïdales amorties dont l'amplitude décroît de `ratio^index`. | `soft_pulses`, `receding_pulses` |

## 2. Les 41 mouvements spatiaux (`StageMovement`)

Chaque mouvement est une **trajectoire réelle** calculée par `MovementTrajectories.pose(mouvement, p, phase, out)` (`core/stage/MovementLibrary.kt`, sans allocation, déterministe) et écrite dans `out` : `out[0]` azimut (rad, −π/2..π/2, converti en pan equal-power par `SpatialUnit`), `out[1]` indice d'élévation (−1..1, inclinaison douce du filtre dans `SpatialUnit`, pas une vraie hauteur), `out[2]` distance (0..1 : atténuation + absorption de l'air de `SpatialUnit`), `out[3]` ouverture (`spread`, augmente l'envoi de réverbe et la largeur), `out[4]` gain (0..1,2). `p` va de 0 à 1 sur la durée du cue ; `phase` décale les mouvements répétés (`s = smooth(p)`). Les mouvements directionnels (`isDirectional`) sont volontairement asymétriques sur un cue : le directeur alterne les directions (cuts L→R / R→L).

### Horizontaux (7)

| id | Libellé | Geste spatial (trajectoire réelle dans `MovementTrajectories.pose`) |
|---|---|---|
| `LEFT_TO_RIGHT` | Gauche → droite | Traversée latérale : pan −1,6 → +1,6 (loi equal-power sin), distance 0,18, spread 0,25, gain 0,55 + 0,45·cloche. |
| `RIGHT_TO_LEFT` | Droite → gauche | Traversée inverse : pan +1,6 → −1,6, mêmes distance/spread/gain. |
| `CENTER_TO_LEFT` | Centre → gauche | Départ centre → pan −1,55, distance 0,20 → 0,45, spread 0,3·s, gain 1 → 0,75. |
| `CENTER_TO_RIGHT` | Centre → droite | Symétrique : pan 0 → +1,55, distance 0,20 → 0,45, spread 0,3·s, gain 1 → 0,75. |
| `ROUND_TRIP` | Aller-retour | Aller-retour : pan 1,45·sin(2πp), distance 0,22, gain 0,75–1,0. |
| `PENDULUM` | Pendule | Oscillation 3 demi-tours : pan 1,25·sin(6πp + φ), distance 0,25, spread 0,15. |
| `HORIZONTAL_ORBIT` | Orbite horizontale | Orbite : pan sin(2πp + φ), distance 0,30–0,50 modulée, spread 0,35. |

### Sphériques et aquatiques (12)

| id | Libellé | Geste spatial (trajectoire réelle dans `MovementTrajectories.pose`) |
|---|---|---|
| `CENTER_BURST` | Center Burst | Explosion depuis le centre : distance 0,05 → 0,60, spread s, gain 1 → 0,45, léger tremblement de pan 0,25·sin(12πp). |
| `SPHERICAL_WAVE` | Spherical Wave | Onde sphérique : distance 0,08 → 0,88, spread sin(πp), gain (1 − 0,45p)(0,35 + 0,65·sin πp), pan 0,55·sin(6πp + φ). |
| `EXPANDING_RING` | Expanding Ring | Anneau en expansion : distance 0,15 → 0,70, spread s, pan sin(4πp + φ), gain 1 → 0,70. |
| `DOUBLE_WAVE` | Double Wave | Deux vagues successives : distance 0,08 → 0,76 par vague, spread sin, pan 0,6·sin(2πa + φ). |
| `RIPPLE` | Ripple | Ondulation proche : distance 0,14 → 0,24 + 0,03·sin(8πp), pan 0,35·sin(8πp + φ), spread 0,6·sin(πp). |
| `RIPPLE_CASCADE` | Ripple Cascade | Cascade en 5 paliers : distance 0,10 → 0,82, spread 0,8·(1 − k), gain 1 − 0,5k, pan 0,8·sin(6πp + φ). |
| `WATER_DROP` | Water Drop | Goutte : distance 0,08 → 0,18, spread s, gain 1 → 0,45, pan 0,12·sin(10πp). |
| `RADIAL_DIFFUSION` | Radial Diffusion | Diffusion radiale : distance 0,18 → 0,96, spread s, gain 1 → 0,40, pan 1,15·sin(6πp + φ). |
| `SPHERICAL_FADE` | Spherical Fade | Fondu sphérique : distance 0,12 → 0,92, spread sin(πp), gain (1 − p)^1,5. |
| `INFINITE_WAVE` | Infinite Wave | Vague continue : pan sin(2πp + φ) modulé par sin(πp), distance 0,25–0,60, gain 0,65 + 0,35·sin(πp). |
| `WAVE_COLLISION` | Wave Collision | Deux fronts partis de ±1,2 se rejoignent au centre (p = 0,5), distance 0,12 → 0,62, spread 1 − a. |
| `WAVE_REFLECTION` | Wave Reflection | Réflexion : pan sin(2πp + φ)·s, distance 0,15 + 0,4·sin(πp) + 0,25·(1 − p), spread sin(πp). |

### Profondeur (7)

| id | Libellé | Geste spatial (trajectoire réelle dans `MovementTrajectories.pose`) |
|---|---|---|
| `NEAR_TO_FAR` | Near to Far | Éloignement : distance 0,05 → 0,90, spread 0,3·s, gain 1 → 0,70, pan 0,20·sin(2πp + φ). |
| `FAR_TO_NEAR` | Far to Near | Rapprochement : distance 0,90 → 0,10, spread 0,3·(1 − s), gain 0,70 → 1,00. |
| `FLYBY` | Flyby | Survol : pan −1,6 → +1,6 et distance 0,08 → 0,88 → 0,08, gain 0,55–1,0. |
| `DEPTH_ORBIT` | Depth Orbit | Orbite en profondeur : pan sin(θ), distance 0,50 − 0,35·cos θ, spread 0,40. |
| `RECEDING_ECHO` | Receding Echo | Écho qui s'éloigne : distance 0,15 → 0,97, spread 0,5·s, gain 1 → 0,30. |
| `APPROACHING_PULSE` | Approaching Pulse | Impulsion qui approche : distance 0,93 → 0,05, gain 0,60 → 1,00. |
| `FOREGROUND_TO_BACKGROUND` | Foreground to Background | Arrière-plan : distance 0,06 → 0,96, spread 0,6·s, gain 1 → 0,45. |

### Verticaux simulés (5)

| id | Libellé | Geste spatial (trajectoire réelle dans `MovementTrajectories.pose`) |
|---|---|---|
| `ASCENDING` | Ascending | Montée : indice d'élévation −0,85 → +0,85, pan 0,55·sin(πp) + 0,15·sin(6πp + φ), gain 0,8–1,0. |
| `DESCENDING` | Descending | Descente : élévation +0,85 → −0,85, pan 0,55·sin(πp) − 0,15·sin(6πp + φ). |
| `FLOATING` | Floating | Flottement : élévation 0,35·sin(3πp + φ), pan 0,45·sin(4πp + φ), gain 0,85–1,0. |
| `FALLING_PARTICLES` | Falling Particles | Particules descendantes : élévation +0,75 → −0,65, pan 0,9·sin(8πp + φ), distance 0,18 → 0,73. |
| `RISING_PARTICLES` | Rising Particles | Particules montantes : élévation −0,75 → +0,65, pan 0,9·sin(8πp + φ + 1,3), distance 0,18 → 0,73. |

### Complexes (10)

| id | Libellé | Geste spatial (trajectoire réelle dans `MovementTrajectories.pose`) |
|---|---|---|
| `SPIRAL_IN` | Spiral In | Spirale rentrante : distance 0,88 → 0,12, rayon de pan (1 − 0,75s), élévation −0,45 → +0,45, spread 0,7 + 0,3·(1 − s), gain 0,55 → 1,00. |
| `SPIRAL_OUT` | Spiral Out | Spirale sortante : distance 0,10 → 0,82, rayon (0,25 + 0,75s), élévation +0,45 → −0,45, spread 0,4 + 0,6s, gain 1 → 0,70. |
| `HELIX` | Helix | Hélice (2 tours) : pan sin(4πp + φ), élévation −0,8 → +0,8, distance 0,25–0,55. |
| `DOUBLE_ORBIT` | Double Orbit | Deux orbites superposées (2 tours + 1 tour à φ/2), distance 0,35 ± 0,20, élévation 0,3·sin(2πp). |
| `CROSS_ORBIT` | Cross Orbit | Orbites croisées : pan sin(2πp + φ)(0,55 + 0,45·cos 4πp), distance 0,30–0,55, élévation 0,25·sin(4πp + φ). |
| `SPHERICAL_ORBIT` | Spherical Orbit | Orbite sphérique : pan sin(2πp + φ), distance 0,48 + 0,32·sin(2πp + φ + π/2), élévation 0,45·sin(2πp + φ). |
| `WAVE_SPIRAL` | Wave Spiral | Spirale ondulée (3 tours) : rayon 0,30 + 0,70s, distance 0,15 → 0,77, élévation 0,35·sin(4πp), gain 1 → 0,75. |
| `EXPANDING_GALAXY` | Expanding Galaxy | Galaxie à 4 bras : pan sin(8πp + φ)·s, distance 0,08 → 0,90, élévation 0,4·sin(6πp + φ), spread s. |
| `SURROUNDING_PULSE` | Surrounding Pulse | Impulsions enveloppantes : pan sin(8πp + φ), distance 0,35, spread 0,5 + 0,4·sin(πp), gain pulsée 0,50–1,00. |
| `PASSING_SPHERE` | Passing Sphere | Sphère qui passe : pan sin(2πp + φ)(0,35 + 0,65·sin πp), distance 0,14 → 0,76, élévation 0,3·(1 − 2p), gain 0,6–1,0. |


## 3. Mapping événement → sons et mouvements (`CinematicDirectorV023`)

Règles communes : observation initiale (1,5 s CINEMATIC / 0,7 s DREAMSCAPE) puis **repos d'ouverture** (aucune scène d'ambiance avant 3 s d'observation valide) ; budget glissant de **12 cues / 20 s** (CINEMATIC) et **14 / 20 s** (DREAMSCAPE) ; cooldown par son (180 ms–3 s, ex. `WHOOSH` 200 ms, `WATER_DROP` 700 ms, `SUB_DROP` 1,2 s, `CINEMATIC_IMPACT` 2 s, `RISER` 3 s) ; gain = gain nominal × (0,80 + 0,20 × confiance d'analyse), puis ×0,55 si le son est `voiceSensitive` en présence de voix, ×0,80 pour les `PAD`, borné 0,20–1,00 (puis 0,2–1,25 au déclenchement) ; 8 voix maximum, la plus ancienne est volée et comptée (`cuesDropped`). Les événements `VOICE_IN`, `VOICE_OUT`, `WIDTH_CHANGE` sont **informatifs** (seule la protection de voix s'applique) ; `SILENCE` et `NONE` n'ajoutent rien. `ACCENT` et `PHRASE_END` ne sont mis en scène qu'en contexte actif (`EPIC`, `INTENSE`, `BUILD`, `TRANSITION`) : un passage calme, mélancolique ou neutre reste au repos (NO_OP).

### CINEMATIC

| Événement | Décalage | Son / mouvement | Gain | Scène (durée) |
|---|---|---|---|---|
| `DROP` | 0 ms | `cinematic_impact` / `CENTER_BURST` | 0,95 | « Impact cinématique : expansion » (7,5 s) + repos 12 s |
| `DROP` | +40 ms | `sub_drop` / `SPHERICAL_FADE` | 0,82 | |
| `DROP` | +130 ms | `atmospheric_veil` / `EXPANDING_RING` | 0,62 | |
| `RISE` | 0 ms | `atmospheric_veil` / `SPIRAL_OUT` | 0,60 | « Montée : voile et expansion (build) » (6 s) |
| montée soutenue (+2,2 s) | 0 ms | `riser` / `ASCENDING` | 0,72 | « Montée : souffle ascendant » (5,2 s) |
| `CUT` | 0 ms | `whoosh` / `LEFT_TO_RIGHT` ou `RIGHT_TO_LEFT` (alternance stricte) ; 1 cut sur 4 : `reverse_impact` / `SPHERICAL_ORBIT` | 0,78 / 0,66 | « Traversée rapide (cut) » (1 s) |
| `BREAK` | 0 ms | `mist` / `RADIAL_DIFFUSION` | 0,78 | « Respiration : dispersion (break) » (4,6 s) |
| `BREAK` | +280 ms | `glass_resonance` / `RECEDING_ECHO` | 0,52 | |
| `RESUME` | 0 ms | `reverse_rise` / `FAR_TO_NEAR` | 0,80 | « Retour : convergence (reprise) » (4,4 s) + repos 10 s |
| `RESUME` | +140 ms | `cinematic_swell` / `EXPANDING_RING` | 0,62 | |
| `PHRASE_END` (contexte actif) | 0 ms | `soft_bell` / `RECEDING_ECHO` | 0,70 | « Résolution de phrase : cloche qui se dissout » (3,6 s) + repos 8 s |
| `TRANSITION` (sans scène, ≥ 6 s depuis le dernier) | 0 ms | `low_piano` / `NEAR_TO_FAR` | 0,52 | « Transition : piano qui s'éloigne » (4,6 s) |
| `ACCENT` (contexte actif, sans scène, ≥ 3 s) | 0 ms | `soft_percussion` / `PASSING_SPHERE` | 0,46 | aucune (cue isolé) |
| scène d'ambiance (EPIC / INTENSE uniquement, après 3 s, hors montée) | 0 ms / +1,6 s | `cinematic_swell` / `EXPANDING_RING` puis `low_piano` / `CENTER_BURST` | 0,68 / 0,52 | « Ouverture cinématographique » (6 s) + repos 11 s |

En contexte calme, mélancolique ou neutre, CINEMATIC n'ajoute **rien** sans événement.

### DREAMSCAPE

| Événement | Décalage | Son / mouvement | Gain | Scène (durée) |
|---|---|---|---|---|
| `DROP` | 0 ms | `water_drop` / `CENTER_BURST` | 0,92 | « Drop : pierre dans l'eau » (8,2 s) + repos 13 s |
| `DROP` | +330 ms | `crystal_drop` / `EXPANDING_RING` | 0,78 | |
| `DROP` | +1 250 ms | `ethereal_notes` / `SPIRAL_OUT` | 0,64 | |
| `DROP` | +3 300 ms | `mist` / `RADIAL_DIFFUSION` | 0,52 | |
| `RISE` | 0 ms | `bowed_strings` / `SPIRAL_IN` | 0,62 | « Montée intérieure (build) » (6 s) |
| montée soutenue (+2,2 s) | 0 ms | `harmonic_waves` / `HELIX` | 0,60 | « Montée onirique : spirale » (5,2 s) |
| `CUT` | 0 ms | `crystal_drop` / `PASSING_SPHERE` ou `DOUBLE_ORBIT` (alternance) ; 1 cut sur 3 : `digital_sparkles` / `CROSS_ORBIT` | 0,72 / 0,52 | « Traversée cristalline (cut) » (1,3–1,5 s) |
| `BREAK` | 0 ms | `water_drop` / `SPHERICAL_FADE` | 0,70 | « Dispersion onirique (break) » (5,4 s) |
| `BREAK` | +300 ms | `ethereal_breath` / `RADIAL_DIFFUSION` | 0,62 | |
| `BREAK` | +950 ms | `mist` / `SPHERICAL_FADE` | 0,55 | |
| `RESUME` | 0 ms | `crystal_drop` / `FAR_TO_NEAR` | 0,78 | « Retour de l'eau (reprise) » (5,2 s) + repos 11 s |
| `RESUME` | +220 ms | `glass_resonance` / `SPHERICAL_WAVE` | 0,68 | |
| `RESUME` | +900 ms | `ethereal_breath` / `SPIRAL_IN` | 0,54 | |
| `PHRASE_END` (contexte actif) | 0 ms | `glass_resonance` / `RECEDING_ECHO` | 0,66 | « Résolution de phrase : verre qui s'éloigne » (4,2 s) + repos 9 s |
| `TRANSITION` (sans scène, ≥ 6 s depuis le dernier) | 0 ms | `plucked_string` / `WAVE_SPIRAL` | 0,55 | « Transition : corde qui tourne » (3 s) |
| `ACCENT` (contexte actif, sans scène, ≥ 3 s) | 0 ms | `circular_resonance` / `EXPANDING_RING` | 0,44 | aucune (cue isolé) |
| scène « Pierre dans l'eau calme » (calme, mélancolique, neutre, repos) | 0 / +380 / +1 250 / +2 900 ms | `water_drop` / `CENTER_BURST`, `crystal_drop` / `EXPANDING_RING`, `glass_resonance` / `SPIRAL_OUT`, `ethereal_breath` / `DEPTH_ORBIT` | 0,80 / 0,66 / 0,62 / 0,56 | « Pierre dans l'eau calme » (8,6 s) + repos 11 s |
| scène « Œil du cyclone » (EPIC / INTENSE) | 0 / +450 / +2 100 / +4 300 ms | `low_piano` / `CENTER_BURST`, `bowed_strings` / `SPIRAL_IN`, `glass_resonance` / `DOUBLE_ORBIT`, `harmonic_waves` / `SPHERICAL_ORBIT` | 0,78 / 0,64 / 0,58 / 0,50 | « Œil du cyclone » (9,5 s) + repos 12 s |

La scène calme de DREAMSCAPE ne comporte que **4 cues étagés** (2,9 s d'écart total) pour que la queue de réverbe s'éteigne avant la fin du repos. En `BUILD` ou `TRANSITION`, DREAMSCAPE n'ouvre pas de scène d'ambiance (la montée est portée par les événements).

## 4. Exemples mesurés dans le banc A/B (`docs/measurements/v023/ab_events.csv`, 198 lignes)

Le banc (`V023AbComparisonTest`) rend des scénarios synthétiques à vérité terrain et 8 extraits réels en JVM hors temps réel (24 kHz, blocs de 256 échantillons, tick de contrôle 64 ms : les horodatages sont donc arrondis au tick). Chiffres relevés dans le CSV du run courant :

| Scénario / style | Cues émis (séquence réelle) | Latence de détection mesurée | Bus : actif / énergie / crête / RMS |
|---|---|---|---|
| `build_drop` / CINEMATIC | `atmospheric_veil` `SPIRAL_OUT` (Montée, 4,16 s) → `riser` `ASCENDING` (5,38 s) → `cinematic_impact` `CENTER_BURST` + `sub_drop` `SPHERICAL_FADE` + `atmospheric_veil` `EXPANDING_RING` (Drop, 10,24–10,43 s) — 5 cues | RISE 1 024 ms (conf. 0,86) ; DROP 128 ms (conf. 1,00) | 73,9 % / 8,87 % / −15,32 dBFS / −29,82 dBFS |
| `build_drop` / DREAMSCAPE | scène « Pierre dans l'eau calme » (3,84 s : `water_drop`, `crystal_drop`, `glass_resonance`, `ethereal_breath`) → `bowed_strings` `SPIRAL_IN` (4,16 s) → `harmonic_waves` `HELIX` (5,38 s) → Drop (10,24 s : `water_drop`, `crystal_drop`, `ethereal_notes`, `mist`) — 10 cues | RISE 1 024 ms ; DROP 128 ms | 76,4 % / 7,50 % / −15,66 dBFS / −30,42 dBFS |
| `break_resume` / CINEMATIC | `whoosh` `LEFT_TO_RIGHT` (2,18 s) → `atmospheric_veil` `SPIRAL_OUT` (2,75 s) → `riser` `ASCENDING` (4,42 s) → `mist` `RADIAL_DIFFUSION` + `glass_resonance` `RECEDING_ECHO` (Break, 9,41–9,73 s) → `reverse_rise` `FAR_TO_NEAR` + `cinematic_swell` `EXPANDING_RING` (Reprise, 14,46–14,66 s) — 7 cues | BREAK 704 ms (conf. 0,93) ; RESUME 64 ms (conf. 1,00) | 88,1 % / 6,63 % / −12,95 dBFS / −28,91 dBFS |
| `cuts` / CINEMATIC | `whoosh` `LEFT_TO_RIGHT` (3,26 s), `whoosh` `RIGHT_TO_LEFT` (4,74 s), `whoosh` `LEFT_TO_RIGHT` (6,34 s), `reverse_impact` `SPHERICAL_ORBIT` (7,81 s), `whoosh` `RIGHT_TO_LEFT` (9,34 s), `whoosh` `LEFT_TO_RIGHT` (10,75 s) — 6 cues, alternance des whoosh respectée | 128–256 ms (conf. 0,54–0,63) | 73,1 % / 6,59 % / −11,07 dBFS / −28,92 dBFS |
| `calm` / DREAMSCAPE | scène « Pierre dans l'eau calme » : `water_drop` `CENTER_BURST` (3,90 s), `crystal_drop` `EXPANDING_RING` (4,29 s), `glass_resonance` `SPIRAL_OUT` (5,18 s), `ethereal_breath` `DEPTH_ORBIT` (6,85 s) — 4 cues | — | 63,5 % / 7,50 % / −17,13 dBFS / −40,31 dBFS ; repos 21,5 % des ticks |
| `calm` / CINEMATIC | aucun cue (NO_OP) | — | 0 % / 0 % / **−240 dBFS** / **−240 dBFS** (silence numérique exact) |

Sur les 8 extraits réels, le banc a joué **20 sons différents** et **20 mouvements différents** (CINEMATIC : 37 cues ; DREAMSCAPE : 56 cues), sans aucun cue perdu (`cues_dropped = 0`).

## 5. Silence et absence de lit continu

- `SpatialStageV023` ne contient **aucun lit** : si aucune voix n'est active et que la réverbe est retombée, la sortie est exactement `0` (les tampons sont remis à zéro à chaque bloc).
- **Drain gate** : quand `sendRms < 1e-6` et `wetPeak < 3e-5` (−90 dBFS), la réverbe partagée est vidée (`reverb.reset()`) et la queue est coupée : le bus revient au silence numérique au lieu de laisser un résidu.
- Le style **DIRECTOR** n'utilise pas cette bibliothèque : il conserve le mixer d'atmosphère v0.22 (`AtmosphereMixer`, référence intacte).
- Mesures : `calm`/CINEMATIC donne 0 cue et un bus à −240 dBFS (plancher du calcul en dBFS du banc) ; les extraits réels passent de 28 % à 82 % de blocs actifs (seuil −60 dBFS) selon le morceau, jamais 100 %.

## 6. Limites et vérifications

- **Aucune écoute réelle** n'a été faite : les sons sont décrits par leur code de synthèse et par des mesures (durée, enveloppe, RMS/crête par cue dans `ab_events.csv`) ; leur qualité artistique reste à juger à l'oreille (protocole : [TEST_PROTOCOL_V023.md](TEST_PROTOCOL_V023.md)).
- **Aucun test sur appareil** (Pixel 6a / Android 16), aucun test instrumenté, aucun émulateur : seules les mesures JVM **hors temps réel** (24 kHz, offline) existent. Le coût CPU réel sur téléphone n'est pas mesuré.
- Tables de partiels constantes préallouées (`private val` de `VoiceSynth` : `BELL_OFF`, `BELL_AMP`, `MODAL_AMP`, `PAD_HARM`, `PAD_AMP`, `PIANO_AMP`, `SEQ_STEPS`, `SEQ_RATIOS`, `SEQ_BELL_AMP`) : la synthèse par échantillon ne crée plus de tableau temporaire (les multiplicateurs modaux dépendant du ratio sont calculés scalairement). Le rendu du bus est donc sans allocation par échantillon (voir [AUDIO_PIPELINE_V023.md](AUDIO_PIPELINE_V023.md)).
- Les 39 sons existent dans la bibliothèque, mais le banc n'en a exercé que 20 : les 19 autres (pluie, oiseaux, tonnerre, harpe, arpège, etc.) ne sont couverts que par les tests unitaires de la bibliothèque (`V023StageTest`), pas par un scénario musical.
- Seuls 20 des 41 mouvements sont exercés par le banc ; les autres sont vérifiés par les tests de bornes de `pose` (azimut, distance, spread, gain) dans `V023StageTest`.

Docs liées : [SMART_CINEMATIC_DIRECTOR_V023.md](SMART_CINEMATIC_DIRECTOR_V023.md) · [MUSIC_EVENT_DETECTION_V023.md](MUSIC_EVENT_DETECTION_V023.md) · [SPATIAL_ENGINE_INTEGRATION_V023.md](SPATIAL_ENGINE_INTEGRATION_V023.md) · [AUDIO_PIPELINE_V023.md](AUDIO_PIPELINE_V023.md) · [AB_COMPARISONS_V023.md](AB_COMPARISONS_V023.md) · [mesures v023](measurements/v023/README.md)
