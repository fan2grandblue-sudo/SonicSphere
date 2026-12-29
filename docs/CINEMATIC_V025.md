# CINEMATIC v0.25 — expansion spatiale de la musique

**Rôle :** ouvrir la musique comme une scène de cinéma : montée progressive, refrain large, break recentré, impact de drop = **expansion spatiale** (jamais un son ajouté), respiration lente de la profondeur pilotée par l'activité musicale, voix maintenue au centre pendant que les instruments s'élargissent.

## Ce qui pilote CINEMATIC

- **Événements** (détecteur v0.23) : `DROP` → enveloppe τ 2,4 s (impact spatial), `BREAK` → τ 1,4 s, `RESUME` → τ 1,6 s, `PHRASE_END` → τ 1,6 s, `CUT`/`TRANSITION` → inversion de la direction du focus d'impact (`dropDir`).
- **Montée** : `buildState` (τ 0,9 s) suit `snap.rising` et `risingForMs` (0,35 → 1,0 sur 4 s) ; un DROP divise `buildState` par 4.
- **Respiration** : `cinePhase` avance à 0,045 Hz × (0,70 + 0,60·énergie) × activité (1,0 en couplet / refrain / instrumental / reprise / intro, 0,5 en montée, 0 en break / calme / fin de phrase) → `breath = 0,5 + 0,5·sin(2π·cinePhase)`. **Pas de respiration en calme** : elle est causée par la musique.
- **Moment** : BUILD, DROP, CHORUS, INSTRUMENTAL, VERSE, RESUME, BREAK, CALM, PHRASE_END, INTRO, TRANSITION, UNKNOWN.

## Paramètres demandés par moment

| Moment | Largeur | Profondeur | Sphérique | Réverb | Focus | Mouvement (libellé) |
|---|---|---|---|---|---|---|
| BUILD (`e` = buildState) | 0,20 + 0,45·e | 0,15 + 0,30·e + 0,08·breath | 0,15 + 0,55·e | 0,04 + 0,06·e | 0 | Expansion progressive (montée) |
| DROP (`e` = enveloppe) | 0,62 + 0,18·e | 0,36 + 0,10·e | 0,50 + 0,30·e | 0,10 + 0,03·e | 0,22·e·dropDir | Impact spatial (expansion, sans son ajouté) |
| CHORUS | 0,55 | 0,34 + 0,12·breath | 0,55 | 0,10 | 0 | Ouverture (refrain) |
| INSTRUMENTAL | 0,45 | 0,28 + 0,10·breath | 0,42 | 0,08 | 0 | Scène large (passage instrumental) |
| VERSE | 0,30 | 0,22 + 0,10·breath | 0,26 | 0,06 | 0 | Respiration de profondeur (couplet) |
| RESUME | 0,36 | 0,28 | 0,32 | 0,07 | 0 | Retour progressif (reprise) |
| BREAK | 0,05 | 0,10 | 0,04 | 0,03 | 0 | Recentrage (break) |
| CALM | 0,08 | 0,12 | 0,06 | 0,025 | 0 | Image concentrée (calme) |
| PHRASE_END | 0,28 | 0,22 + 0,06·enveloppe | 0,26 | 0,06 | 0 | Transition douce (fin de phrase) |
| INTRO / TRANSITION | 0,22 | 0,18 | 0,16 | 0,05 | 0 | Ouverture mesurée |
| UNKNOWN | 0,18 | 0,15 | 0,12 | 0,04 | 0 | (libellé générique) |

**Voix protégée** : largeur ≤ 0,38, profondeur ≤ 0,26, sphérique ≤ 0,28, réverb ≤ 0,06, focus ×0,25 (≤ ±0,055) ; le libellé d'impact devient « Impact spatial (voix centrée, instruments autour) ».

**Plafonds d'identité** : largeur ∈ [−0,20 ; +0,82], profondeur ≤ 0,60, sphérique ≤ 0,82, réverb ≤ 0,14, |focus| ≤ 0,22 (**jamais de focus de bande**).

## Effet réel dans l'étage audio

- Refrain type : side aigu ×(1 + 0,70×0,55 + 0,55×0,55) ≈ ×1,69, side bas-mid ×1,33, mid aigu ×0,90 / bas-mid ×0,95 ; profondeur 0,34–0,46 → réflexions 8–11 % du mid, air ~13–14 kHz, distance −0,5 à −0,7 dB, réverb 0,10.
- Drop : largeur jusqu'à 0,80, sphérique 0,80, focus bref ±0,22 (≈ ±1 dB) qui s'éteint en ~2,4 s, sans aucune source ajoutée.
- Break : retour à une image quasi centrée (largeur 0,05, profondeur 0,10) → contraste net avec le refrain.

## Limites

- L'« impact » est une expansion du signal existant (largeur, profondeur, réverb, bref focus) : pas de sub-drop, pas de riser, pas d'impact ajouté (interdit par la mission).
- Le gardien peut annuler l'expansion (veto → neutre) ou réduire la largeur si l'énergie latérale dépasse 38 % (morceaux déjà larges).
- Aucune écoute réelle ; les chiffres d'effet réel sont dans [AB_COMPARISONS_V025.md](AB_COMPARISONS_V025.md) et [docs/measurements/v025/](../measurements/v025/README.md).
