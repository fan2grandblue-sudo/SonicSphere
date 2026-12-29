# DREAMSCAPE v0.25 — focus en mouvement et sphère évolutive

**Rôle :** faire **voyager l'écoute dans la musique** : le focus se déplace, la sphère s'ouvre et se referme, la perspective change — toujours à partir du signal musical, jamais par un son ajouté, et toujours en mouvement **causé par la musique** (phase avancée par l'activité musicale, gelée en calme / inconnu / faible confiance).

## Moteur de mouvement

- Phase `dreamPhase` (cycles) : `+= dt × 0,055 × (0,70 + 0,60·énergie) × activité × dreamDir`.
  - `activité` : 1,0 en CHORUS / INSTRUMENTAL, 1,25 en BUILD / DROP, 0,60 en VERSE / RESUME, 0,35 en BREAK / PHRASE_END, 0,40 en INTRO / TRANSITION, **0,0 en CALM / UNKNOWN** (aucun mouvement).
  - `dreamDir` : inversé par `CUT` / `TRANSITION` ; le sens du focus d'impact est aussi inversé (`dropDir`).
- `u = frac(dreamPhase)`, `cyc = sin(π·u)` (0 → 1 → 0 : la sphère s'ouvre puis se referme), `radiusMod = 0,80 + 0,20·sin(2π·u2·1,7)` avec `u2 = frac(0,618·dreamPhase + 0,37)` (irrationalité dorée : les cycles ne se répètent pas à l'identique).
- `th = 2π·u + 0,37·2π` : le focus suit un sinus dont l'amplitude est modulée par la sphère.

## Les mouvements DREAMSCAPE

| Mouvement | Moments | Formule | Effet |
|---|---|---|---|
| **Spherical Focus** (centre → sphère → côtés → retour) | CHORUS, INSTRUMENTAL | `r = cyc^0,8` ; `focus = sin(th)·r·0,60·radiusMod` ; largeur 0,08 + 0,37·cyc ; profondeur 0,12 + 0,38·cyc ; sphérique 0,10 + 0,60·cyc ; réverb 0,03 + 0,10·cyc | la sphère s'ouvre au centre puis le focus part d'un côté, revient, part de l'autre |
| **Focus Rotation** (gauche ↔ droite) | VERSE, RESUME, INTRO | `focus = sin(2π·u + 0,37·2π)·0,55·(0,85 + 0,15·radiusMod)` ; largeur 0,24 ; profondeur 0,20 + 0,08·sin(2π·u2) ; sphérique 0,20 ; réverb 0,055 | rotation latérale lente, sans ouverture extrême |
| **Focus Rotation en expansion (montée)** | BUILD | `focus = sin(2π·u)·(0,30 + 0,28·e)` ; largeur 0,20 + 0,35·e ; profondeur 0,18 + 0,25·e ; sphérique 0,18 + 0,35·e ; réverb 0,05 + 0,05·e | la rotation s'amplifie avec la montée |
| **Spherical Focus (impact, sans son ajouté)** | DROP | `focus = sin(2π·u + 0,37)·0,55` ; largeur 0,40 + 0,20·e ; profondeur 0,30 + 0,15·e ; sphérique 0,40 + 0,30·e ; réverb 0,09 + 0,04·e | ouverture + focus qui repart dans la direction du cut |
| **Perspective Shifting (proche ↔ profond)** | BREAK, PHRASE_END | `s = 0,5 − 0,5·cos(2π·u)` ; largeur 0,04 + 0,26·s ; profondeur 0,10 + 0,34·s ; sphérique 0,05 + 0,35·s ; réverb 0,03 + 0,07·s ; `focus = 0,18·sin(2π·u2)·s` | la musique passe du premier plan au fond de la scène et revient |
| **Instrument Journey** (bande > 2,5 kHz, niveau 2) | VERSE, RESUME, INSTRUMENTAL, hors voix | Focus Engine : estimation confiante (`confiance ≥ 0,60`, `bandFocusAllowed`) et `|focus| > 0,05` | le focus ne s'applique qu'à la **bande > 2,5 kHz** ; libellé « Instrument Journey (bande > 2,5 kHz, niveau 2 — pas une séparation de source) » |
| **Recentrage (calme)** | CALM, UNKNOWN | largeur −0,05 ; profondeur 0,10 ; sphérique 0,04 ; réverb 0,02 ; focus 0 | gel du mouvement, retour au centre |

## Bornes

- Plafonds d'identité : largeur ∈ [−0,20 ; +0,60], profondeur ≤ 0,55, sphérique ≤ 0,72, réverb ≤ 0,14, **|focus| ≤ 0,62** (≈ ±2,8 dB de panoramique equal-power), focus de bande seulement au niveau 2.
- **Voix protégée** : largeur ≤ 0,38, profondeur ≤ 0,26, sphérique ≤ 0,28, réverb ≤ 0,06, focus ×0,35 (≤ ±0,21) ; l'étage audio applique en plus, quand `protectVoice`, focus ×0,25, largeur ≤ 0,08, profondeur ≤ 0,08, sphérique ≤ 0,06, réverb ≤ 0,03 et aucun focus de bande, **pas de focus de bande**.
- **Porte de prudence** : `gate = clamp((confiance − 0,32)/0,28, 0, 1)` × rampe d'observation (1,2 s) ; sous 0,32 de confiance, effet nul (neutre).
- **Rampe de sortie** : ±0,025 par tick de 50 ms (0,5/s) pour largeur, profondeur, focus, sphérique ; réverb ±0,006 ; basses ±0,08 dB. La protection vocale, le neutre et le veto s'appliquent immédiatement.
- **Gardien** : dérive d'équilibre lissée > 3,5 dB → veto du focus (jamais atteint par les ±2,8 dB du directeur) ; > 38 % d'énergie latérale ou corrélation < 0,02 → veto largeur ; Δ basses > 1,8 dB → veto basses ; 3 ticks souples consécutifs → neutre 500 ms ; violation dure → neutre 900 ms.

## Limites

- « Instrument Journey » ne sépare **aucun instrument** : c'est un focus de bande > 2,5 kHz (niveau 2). Le niveau 3 (séparation de sources) est une étude non intégrée : voir [FOCUS_ENGINE_V025.md](FOCUS_ENGINE_V025.md).
- Le focus equal-power est appliqué à tout ce qui est au-dessus de 180 Hz : sur une basse seule à 60 Hz, le résidu du split à un pôle déplace l'équilibre de moins de 0,25 dB (mesuré).
- La phase s'arrête en calme : un morceau calme ne « rêve » pas.
- Aucune écoute réelle, aucun test Pixel 6a / Android 16 : les trajectoires mesurées sont dans [docs/measurements/v025/](../measurements/v025/README.md).
