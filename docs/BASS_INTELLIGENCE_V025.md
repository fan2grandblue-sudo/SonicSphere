# Bass Intelligence v0.25 — commune aux trois modes

**Fichier :** `app/src/main/java/com/sonicsphere/core/stage/BassIntelligenceV025.kt` (thread de contrôle) + bande < 180 Hz de `MusicSpatialStageV025` (thread audio).

## Principe

Un seul évaluateur des basses pour DIRECTOR, CINEMATIC et DREAMSCAPE. Il **ne booste jamais un morceau dont les basses sont déjà chargées**, ne touche jamais au side des basses, ne déplace jamais les basses dans le champ stéréo, et borne tout gain à **±1,5 dB** (plafond d'identité : ±0,4 dB en DIRECTOR, +1,0 dB en CINEMATIC, +0,9 dB en DREAMSCAPE).

## Évaluation (toutes les 50 ms)

- Lissage EMA 0,12 de `subBassRatio` (sub < 120 Hz) et `lowRatio` (graves < 250 Hz).
- **Verrou « basses chargées »** avec hystérésis :
  - enclenché si `sub ≥ 0,30` **ou** `low ≥ 0,42` **ou** `ctx.bassHeavy` (profil v0.24) ;
  - relâché seulement si `sub < 0,22` **et** `low < 0,34` **et** pas de confirmation du profil.
- `energy = clamp((rmsDb + 50)/34, 0, 1)` ; `present = low ≥ 0,08 && energy ≥ 0,15`.
- Silence / pause : basses laissées telles quelles (`valid = false`).
- Raison lisible : `graves < 250 Hz … · sub < 120 Hz … · énergie … → passage chargé / basses présentes, marge disponible / peu de basses`.

## Gains demandés (dB)

| Style | Basses chargées | Voix protégée | Instrumental léger | Vocal non protégé |
|---|---|---|---|---|
| **DIRECTOR** | **−0,4** | −0,4 | **+0,4** si `low < 0,14`, sinon 0 | idem |
| **CINEMATIC** | **0** | **+0,3** max | **+1,0** | +1,0 (plafonné à +0,3 sous voix) |
| **DREAMSCAPE** | **0** | **0** | **+0,6** ; **+0,75 ± 0,15** si le Focus Engine pointe les basses (confiance ≥ 0,45) et passage instrumental | +0,25 |

Tous les gains sont bornés à ±1,5 dB ; sous voix, aucun gain > +0,3 dB.

## Application dans l'étage audio

- Gain `10^(dB/20)` appliqué à la **bande < 180 Hz du mid uniquement** (`bMg = bM × gain`) ; le side de la bande basse (`bS`) n'est **jamais** multiplié, déplacé ni panoramisé.
- La bande basse ne reçoit ni largeur, ni sphérique, ni focus (voir la limite du split à un pôle dans [AUDIT_V025.md](AUDIT_V025.md) §5 : résidu en quadrature < 0,25 dB d'équilibre sur une basse seule à 60 Hz en focus maximal).
- Le gardien de contrôle vérifie `|Δ bande basse| ≤ 1,8 dB` (mesuré sortie vs entrée) ; au-delà : drapeau souple `GUARD_BASS` → gain de basses annulé pour le tick suivant ; 3 ticks souples → neutre 500 ms.
- Le rider RMS lent (0,80–1,25) et le trim de crête (0,985 / 0,999 FS) s'appliquent après le gain de basses, comme à tout le signal.

## Limites

- Ce n'est **pas** un processeur de subwoofer ni un compresseur multibande : pas de détection de résonance par fréquence, pas de correction de phase, pas d'harmoniques de basses.
- Le verrou « chargé » est une hystérésis énergétique : un morceau dont les basses montent lentement peut être classé « chargé » avec un retard d'un à deux ticks.
- Les ratios proviennent de l'analyseur v0.24 (fenêtres existantes) ; aucune mesure d'écoute réelle.
- Mesures : [docs/measurements/v025/](../measurements/v025/README.md) (banc A/B, colonnes basses).
