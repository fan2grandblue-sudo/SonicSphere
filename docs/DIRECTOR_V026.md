# DIRECTOR v0.26 — identité naturelle, subtile, immobile

**Rôle :** le mode le plus sobre. Il conserve le caractère original du morceau et n'ajoute **aucun mouvement** : pas de position binaurale (azimut toujours 0, ITD 0), pas de pseudo-spread. Il adapte seulement une largeur discrète et une légère profondeur (réflexions + réverbération légère) au passage musical. Le centre sec (voix, basse, caisse claire) reste tel quel.

## Ce qui pilote DIRECTOR

- **Moment musical** (voir [SPATIAL_ENGINE_V026.md](SPATIAL_ENGINE_V026.md)) : CALM, INSTRUMENTAL, CHORUS, VERSE, BREAK, BUILD…
- **Source déjà large** : `wideScale = clamp((1,30 − sideMidRatio)/(1,30 − 0,45), 0,22, 1)` → pleine largeur jusqu'à side/mid 0,45 (≈ 17 % d'énergie latérale), puis décroissance jusqu'à ×0,22 à 1,30 (≈ 43 %) ; `wideSource` si side/mid ≥ 0,70.
- **Voix** (`ctx.voice`, ancre voix ou `voiceScore ≥ 0,62`) : largeur 0,06, profondeur 0,06 ; le libellé devient « Image stable (voix protégée) ». La scène n'est pas coupée : le centre est déjà sec par construction.
- **Contexte dense + source large** : largeur plafonnée à 0,05.

## Paramètres demandés (avant porte de prudence, rampe et gardien)

| Situation | Largeur | Profondeur | Spread | Azimut | Réverb (dB rel. envoi) | Mouvement |
|---|---|---|---|---|---|---|
| Calme | 0,05 | 0,06 | 0 | 0 | −29,4 | Recentrage (calme) |
| Voix protégée | 0,06 | 0,06 | 0 | 0 | −29,4 | Image stable (voix protégée) |
| Refrain ou passage fort instrumental **et** source non large | **0,16** | 0,12 | 0 | 0 | −27,9 | Ouverture subtile (refrain / passage fort) |
| Passage instrumental | 0,12 | 0,10 | 0 | 0 | −28,4 | Largeur adaptée (passage instrumental) |
| Autre (couplet, etc.) | 0,09 | 0,08 | 0 | 0 | −28,9 | Image stable (aucun mouvement) |

`reverbDb = −31 + 26·profondeur` (coupée sous profondeur 0,02). **Plafonds d'identité** : largeur ≤ **0,16**, profondeur ≤ **0,14**, spread = 0, azimut = 0, `narrowFocus` interdit.

## Effet réel dans l'étage audio

- Largeur 0,16 : `gLm = 1,096` (side 180 Hz–1,4 kHz), `gH = 1,24` (side > 1,4 kHz) ; le mid n'est pas touché ; `leak` compense la corrélation side/mid → image légèrement plus ouverte, équilibre inchangé par construction.
- Profondeur 0,12 : 6 % du signal sans basses envoyé dans les 7 réflexions (LP 4,8 kHz), réverbération `ReverbUnit` pièce 0,62 / amortissement 0,50 / prédélai 16 ms à −27,9 dB sous l'envoi, air LP ≈ 16,0 kHz sur le champ.
- **Position : néant** → aucune ITD, aucun déplacement du champ, aucun mouvement.

## Mesures (banc A/B v0.26, 14 matériaux × 8 configurations)

| Mesure | Valeur mesurée |
|---|---|
| Largeur max appliquée | 0,06 – 0,16 |
| Profondeur max appliquée | 0,06 – 0,12 |
| Azimut max / balayage du champ | **0,000 / 0,00 dB** sur les 14 |
| Side % (entrée → sortie) | +0,0 à +1,1 pt (sauf `orchestra_crescendo` 0,0 → 0,1 pt : +3,1 dB depuis une source sans side ; `narrow_mono` 0,0 → 0,0 : +212 dB relatif) |
| Δ largeur (dB, sortie vs source) | −0,2 … +0,8 dB (hors sources sans side) |
| Δ RMS | −0,67 … +0,02 dB |
| Δ bande basse (< 180 Hz) | −0,98 … −0,02 dB (jamais de boost) |
| Ticks actifs / veto | 90,1–98,9 % / 0–5,3 % (seul `calm_piano` atteint 5,3 %) |
| Résidu niveau égalisé vs CINEMATIC / DREAMSCAPE | ≥ −8,85 dB / ≥ −9,54 dB (toujours distincts) |

**Lecture.** DIRECTOR reste **immobile** (azimut et ITD exactement nuls) et **subtil** : au plus +0,8 dB de largeur sur les matériaux courants, −0,7 dB de RMS au pire (matériaux à 0 dBFS), équilibre non déplacé par la largeur. C'est une **activité technique mesurée** ; la subtilité perçue n'est pas validée par l'écoute.

## Limites

- L'effet est volontairement faible : sur un morceau déjà large et dense, DIRECTOR peut être quasi inaudible (largeur ≈ 0,05–0,06) ; c'est le comportement attendu.
- La réverbération très légère (−27,9 dB sous l'envoi) est mesurable dans les échantillons mais peut être imperceptible.
- Sur `calm_piano` (source large, piano seul), 5,3 % de ticks en veto : le gardien juge la largeur par rapport à la source (side 23,9 %) et l'étage reste neutre une partie du temps.
- Aucune écoute humaine ; « Hikaru Nara » / « I Really Want to Stay at Your House » non testés.
