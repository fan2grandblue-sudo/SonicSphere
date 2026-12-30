# Direction artistique et trajectoires spatiales v0.30

## Quatre responsabilités distinctes
1. **Music Intelligence** : sections/transitions/émotions/instruments estimés (thread contrôle).
2. **Music Knowledge** : score pré-calculé ou indice documentaire facultatif, jamais DSP.
3. **Artistic Director** (`SmartSpatialDirectorV030`) : choisit geste, amplitudes, largeur,
   profondeur, reverb, avec lissage et protection de voix.
4. **Spatial Engine** (`MusicSpatialStageV030`) : rend le son (3 `SpatialUnit` corps/aigu/air,
   `WideUnit`, `ReverbUnit`, basses intactes, limiteur final d'`EngineCore`).

## 15 gestes, zéro-centrés
`HOLD` (maintien), `SWEEP_LR` (gauche → droite), `SWEEP_RL` (droite → gauche), `ARC` (arc),
`ORBIT_CW` (cercle horaire), `ORBIT_CCW` (cercle antihoraire), `SPIRAL` (spirale), `FIGURE8` (huit),
`CONVERGE` (convergence), `DIVERGE` (divergence), `GATHER` (rassemblement), `DISPERSION` (dispersion),
`DEPTH` (voyage en profondeur), `ORIENTATION` (changement d'orientation), `ALTERNATE` (alternance rapide
gauche ↔ droite). Chaque forme utilise une enveloppe `sin²(πp)` : nulle au début et à la fin, moyenne
nulle ; le repos est au centre ; les balayages existent en paires symétriques. Aucune compensation
arbitraire de canal ; aucun mouvement circulaire permanent (variété imposée par mode et par section).

Appliqués aux **couches** : corps 180–1400 Hz (voix protégée : facteur 0,45 sur l'azimut corps),
aigu > 1400 Hz, **air** > 1400 Hz en contre-phase avec azimut/élévation opposés et distance accrue
(mix air max 0,10 DIRECTOR / 0,24 CINÉMATIQUE / 0,34 DREAMSCAPE). Distance/élévation, largeur M/S,
side boost, réflexions.

## Trois modes réellement distincts
| | DIRECTOR | CINEMATIC | DREAMSCAPE |
|---|---|---|---|
| Intention | naturel, retenu, respect du morceau | profondeur, ampleur, transitions marquées | libre, organique, complexe, rêveur |
| Azimut corps max | 0,34 | 1,00 | 0,86 |
| Side boost constructeur | base + geste, jusqu'à 6 dB | plus fort | plus fort + air |
| Air max | 0,10 | 0,24 | 0,34 |
| Durées de gestes | les plus longues | plus courtes, accélèrent aux moments clés | intermédiaires, variées |
| Reverb Room | discrète, souvent off (ex. électronique dense 100 % off) | plus présente | la plus présente (gate par section) |
| Mesures panneau | az max 0,077–0,214 | az max 0,251–0,482 | az max 0,281–0,435 |
| Side boost moyen | 0,38–2,68 dB | 0,58–4,69 dB | 0,69–5,10 dB |

Les tests A/B vérifient pour **chaque** matériau : az max CINÉMATIQUE > DIRECTOR + 0,04 et
DREAMSCAPE > DIRECTOR + 0,04 ; side boost CINÉMATIQUE > DIRECTOR + 0,3 dB sur `hot_bass_voice`,
`brickwall_pop`, `structured_track` ; gestes structurés variés (≥ 4 gestes distincts, 2–20 changements).

## Réactions aux sections (exemples, pas règles rigides)
- Build-up → expansion/gathering, anticipation de drop.
- Drop → convergence courte puis ouverture ; geste prioritaire `ALTERNATE`/`GATHER` selon mode.
- Refrain → scène plus large ; passage instrumental → mouvements plus complexes ; bridge → activité
  réduite ; climax → profondeur + largeur + gestes plus rapides ; transition techno/rythmique →
  nouvelle chorégraphie (changement de geste et de section).
- Reverb Room : `roomDepthFor` dépend mode/section/protection voix ; demande −60 dB = off ; montée
  150 ms, descente 1,0 s, queue tenue en pause, reset après extinction.

## Ce qui reste expérimental / limites
- Les gestes et seuils sont heuristiques ; aucune validation d'écoute humaine n'a été faite.
- Sur source déjà très large/décorrélée, largeur et side boost sont réduits (facteur 0,12) pour ne pas
  ajouter de côté brut ; l'azimut/air continuent de bouger.
- La voix reste protégée mais les gestes rapides font varier la somme stéréo de sa bande (mesuré :
  jusqu'à ~2,9 dB de pas, p05 −0,32 dB sur voix tenue synthétique) : à valider à l'écoute.
- Aucune impression de hauteur « réelle » ou de Dolby Atmos : seule la simulation HRTF/ILD/ITD du
  projet est utilisée.
