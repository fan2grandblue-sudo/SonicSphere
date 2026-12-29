# DIRECTOR v0.25 — identité retenue, image naturelle

**Rôle :** le mode le plus sobre des trois. Il conserve le caractère original du morceau et n'ajoute **aucun mouvement artificiel** : pas de focus, pas de balayage, pas de rotation. Il adapte seulement la largeur et une légère profondeur au passage musical.

## Ce qui pilote DIRECTOR

- **Moment musical** (voir [SMART_ARCHITECTURE_V025.md](SMART_ARCHITECTURE_V025.md) §3) : CALM, INSTRUMENTAL, CHORUS, VERSE, BREAK, BUILD…
- **Source déjà large** : `sideMidRatio ≥ 0,80` → pas d'élargissement (on n'élargit pas un morceau déjà très large).
- **Voix** : `ctx.voice`, `voiceAnchor` ou `voiceScore ≥ 0,62` → protection vocale.
- **Contexte dense** (`ctx.dense`) sur source large → largeur plafonnée à 0,04.

## Paramètres demandés (avant porte de prudence, rampe et gardien)

| Situation | Largeur | Profondeur | Sphérique | Réverb | Focus | Basses |
|---|---|---|---|---|---|---|
| Calme | −0,10 | 0,04 | 0 | 0,015 | 0 | selon Bass Intelligence |
| Voix protégée | 0 | 0,06 | 0 | 0,02 | 0 | ≤ +0,3 dB |
| Refrain / passage fort (`CHORUS` ou énergie ≥ 0,55 instrumental) **et** source non large (`sideMidRatio < 0,80`) | **+0,14** | 0,10 | 0,06 | 0,03 | 0 | |
| Passage instrumental | +0,10 | 0,08 | 0,03 | 0,025 | 0 | |
| Autre (couplet, etc.) | 0 | 0,06 | 0 | 0,02 | 0 | |
| Dense + source large | ≤ 0,04 | | | | 0 | |

**Plafonds d'identité (appliqués en dernier)** : largeur ∈ [−0,15 ; +0,16], profondeur ≤ 0,10, sphérique ≤ 0,08, réverb ≤ 0,03, **focus toujours 0**, focus de bande interdit.

## Mouvements (libellés de diagnostic)

`Image stable (aucun mouvement)`, `Image stable (voix protégée)`, `Ouverture subtile (refrain / passage fort)`, `Largeur adaptée (passage instrumental)`, `Recentrage (calme)`, `Aucun mouvement (neutre)`.

## Basses (Bass Intelligence, commune)

- Basses chargées (verrou) : **−0,4 dB** (léger allègement).
- Basses très légères (`lowRatio < 0,14`) et signal audible : **+0,4 dB**.
- Sinon : **0 dB**.

## Effet réel dans l'étage audio

- Largeur +0,14 sur un morceau mono : side aigu ×(1 + 0,70×0,14) ≈ ×1,10, side bas-mid ×1,05, mid compensé (~−0,4 dB sur l'aigu) → ouverture discrète, niveau conservé par le rider RMS.
- Profondeur 0,10 : réflexions précoces 2,4 % du mid + 1 % sphérique, atténuation −0,15 dB, air LP ~15,8 kHz, réverb 0,02–0,03.
- **Focus : néant** → aucune dérive d'équilibre (hors 0,0 dB), aucune latéralisation artificielle.

## Limites

- Le mode ne « répare » pas un mix ; il ne fait qu'ajuster largeur / profondeur / basses dans des bornes étroites.
- L'effet est volontairement faible : sur un morceau déjà large et dense, DIRECTOR peut être quasi inaudible (largeur 0 à 0,04) ; c'est le comportement attendu.
- Aucun test d'écoute réelle n'a été fait.
