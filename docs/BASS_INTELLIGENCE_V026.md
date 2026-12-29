# Bass Intelligence v0.26 — commune aux trois modes, correction seule

**Fichiers :** `app/src/main/java/com/sonicsphere/core/stage/BassIntelligenceV026.kt` (thread de contrôle) + bande < 180 Hz de `MusicSpatialStageV026` (thread audio).

## Principe

Un seul évaluateur des basses pour DIRECTOR, CINEMATIC et DREAMSCAPE. La règle v0.26 est simple : **la cible est toujours 0 dB — aucun boost automatique, jamais**. La seule intervention est une **coupure prudente** (≤ 1,2 dB sous 180 Hz) quand l'analyse prouve une bande basse chargée, lissée sur plusieurs secondes. Les trois modes ne diffèrent **jamais** par le niveau de basses : même évaluateur, même gain, même lissage.

**Pourquoi ce changement (audit v0.25).** La v0.25 ajoutait jusqu'à +1,0 dB (CINÉMATIQUE) et +0,75 dB (DREAMSCAPE, plafond +0,9) sur les morceaux jugés « peu chargés » et nourrissait la réverbération partagée avec le mid complet, basses comprises. Sur un morceau pop à basses modérées, DREAMSCAPE était perçu comme « ajoutant des basses » — c'était un boost de basses et de l'énergie basse dans la pièce, pas un effet spatial.

## Évaluation (toutes les 50 ms)

- Lissage EMA 0,12 de `subBassRatio` (sub < 120 Hz) et `lowRatio` (graves < 250 Hz).
- **Verrou « basses chargées »** avec hystérésis :
  - enclenché si `sub ≥ 0,30` **ou** `low ≥ 0,42` **ou** `ctx.bassHeavy` (profil v0.24) ;
  - relâché seulement si `sub < 0,22` **et** `low < 0,34` **et** pas de confirmation du profil.
- `energy = clamp((rmsDb + 50)/34, 0, 1)` ; `present = low ≥ 0,08 && energy ≥ 0,15`.
- Silence / pause : basses laissées telles quelles (`valid = false`), la coupure revient vers 0.
- Raison lisible : `graves < 250 Hz … · sub < 120 Hz … · énergie … → passage chargé en basses : correction prudente (max −1,2 dB, jamais de boost)` ou `basses laissées telles quelles (0 dB, aucun boost automatique)`.

## Gain demandé (dB)

| Style | Basses chargées | Sinon |
|---|---|---|
| **DIRECTOR** | coupure en cours, 0 → **−1,2 dB** | **0 dB** |
| **CINEMATIC** | identique | **0 dB** |
| **DREAMSCAPE** | identique | **0 dB** |

- `targetGainDb = clamp(−1,2 × cutMix, −1,2, 0)` ; `cutMix` suit l'état « chargé » avec un pas de 0,014 par tick (50 ms) → coupure complète atteinte en **~3,5 s**, retour en ~3,5 s. `boostAllowed(a)` renvoie toujours `false` ; `maxAbsGain() = 1,2`.
- Dans le directeur : `bassTrimDb = gainDb(ba)` ; le drapeau souple `GUARD_BASS` (|Δ basses| > 1,8 dB) annule la coupure pour le tick (gain 0).

## Application dans l'étage audio

- `bassF = 10^(bassTrimDb/20)` ; **toute la bande basse** est multipliée : `bM × bassF` (mid < 180 Hz) **et** `bS × bassF` (side < 180 Hz) → l'équilibre L/R des basses est inchangé.
- Le centre sec s'écrit `core = M + (bassF − 1)·LP2(M)` : à 0 dB, `core = M` exactement (aucune rotation de phase, aucune altération) ; avec coupure, seul le grave est atténué, le reste du mid est intact.
- La bande basse n'est **jamais** élargie, panoramisée, réfléchie, envoyée à la réverbération ni filtrée par l'air : le side sans basses (`restS = HP4(S)`) et le mid sans basses (`freeM = HP4(M)`, LR4 −38 dB à 60 Hz, −16 dB à 120 Hz) alimentent seuls le champ et la pièce.
- Le rider RMS lent prend comme référence le RMS d'entrée **ajusté de la coupure** (`inBass·(bassF² − 1)`), pour ne pas annuler la coupure.
- Le gardien de contrôle vérifie `|Δ bande basse| ≤ 1,8 dB` (bandes reconstruites, lissé τ 0,4 s ; non applicable si la bande porte < 2 % de l'énergie du bloc ou bloc sous −60 dBFS) ; au-delà : drapeau souple `GUARD_BASS` → coupure annulée au tick suivant ; 3 ticks souples → neutre 500 ms.

## Mesures (banc A/B v0.26, 14 matériaux)

| Mesure | Valeur |
|---|---|
| `delta_low_db` (< 180 Hz) sur les **42 rendus des 3 modes** | **−1,31 … −0,02 dB** — aucun boost |
| `delta_low_db` sur les 112 rendus (y compris composants isolés) | −2,13 … **+0,13 dB** (`voice_choir` `depth_only` : +0,13 dB, résidu de mesure/limiteur, pas un gain de basses) |
| Dispersion du Δ basses entre les 3 modes, par matériau | ≤ **0,70 dB** (`electronic_dense` : −0,57 / −1,27 / −1,07 dB — écart dû au rider/limiteur, pas au gain demandé) ; ≤ 0,35 dB sur 13/14 |
| Gain de basses demandé par le directeur (identique dans les 3 modes) | 0,00 dB sur `calm_piano`, `voice_choir` ; −0,33 à −1,17 dB sur les 12 autres (verrou « chargé ») |
| `bass_only` (banc, coupure −1,20 dB) | Δ basse −0,97 dB (`pop_voice_stereo`), −1,07 (`narrow_mono`), −0,49 (`epic_orchestra`), −0,89/−0,91 (`wide_stereo`/`wide_decay`), **0,00 dB** sur 9 matériaux non chargés (chemin neutre bit-exact) ; Δ aigus −0,49 … 0,00 dB (trim de crête) ; Δ side ±0,6 pt ; Δ RMS −0,84 … 0,00 dB |
| Dérive de basses télémétrée (max absolu, 3 modes) | ≤ 2,25 dB (lissé, `wide_stereo_electronic` CINÉMATIQUE) ; pics sur les masters à 0 dBFS (trim de crête), pas sur les autres (≤ 1,9 dB) |
| Veto pour basses (3 modes) | 0 tick |

**Lecture.** Les basses ne sont **jamais augmentées** : le gain demandé est ≤ 0 et le Δ mesuré sur la bande basse est négatif ou nul. Les modes partagent le même gain de basses (même valeur demandée, écart mesuré ≤ 0,7 dB dû au rider/limiteur) → les différences entre modes ne viennent **pas** des basses. Activité technique mesurée ; aucune écoute.

## Limites

- Ce n'est **pas** un processeur de subwoofer ni un compresseur multibande : pas de détection de résonance par fréquence, pas de correction de phase, pas d'harmoniques de basses.
- Le verrou « chargé » est une hystérésis énergétique : un morceau dont les basses montent lentement peut être classé « chargé » avec un retard d'un à deux ticks (50–100 ms), et la coupure met ~3,5 s à s'installer.
- Le Δ basses mesuré inclut le rider RMS lent et le trim de crête : sur les masters à 0 dBFS, −0,9 à −1,2 dB de Δ basse peut venir du trim plus que de la coupure (−1,1 dB demandée).
- Les ratios proviennent de l'analyseur v0.24 ; aucune mesure d'écoute ; « Hikaru Nara » / « I Really Want to Stay at Your House » non testés.
