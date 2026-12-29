# Comparaison des moteurs spatiaux — anciens modes vs SMART v0.27

**Date :** 29 décembre 2026 (UTC) · Banc : `V027AbComparisonTest` (JVM hors temps réel, 24 kHz, blocs de 256, ticks 50 ms) · Sorties : [measurements/v027/](measurements/v027/README.md).
**Aucune écoute humaine** ; true-peak **estimé** (Hermite ×4) ; « Hikaru Nara » et « I Really Want to Stay at Your House » **non testés** (indisponibles).

## 1. Ce que chaque moteur existant fait réellement

| Moteur (fichier) | Algorithme | Utilisé par SMART v0.27 |
|---|---|---|
| `SpatialUnit` (`core/spatial/Spatial.kt`) | Panneur stéréo à puissance constante borné (l'oreille opposée garde ≥ ~28 % du centre), ITD ≤ 0,45 ms (retard fractionnaire, anneau 128), ombre de tête one-pole 18 → 6 kHz, atténuation de distance ≤ 4,5 dB + absorption de l'air, élévation (tilt aigu), conservation du side `stereoKeep` ; lissage bloc par bloc | **Oui** : deux instances — corps/voix (`HRTF 0,60`) et aigu > 1,4 kHz (`HRTF 0,72`), sur le mid hors basses et sur la bande aiguë |
| `ImmersiveUnit` (`core/spatial/Spatial.kt`) | 3 bandes (< 220 Hz au centre) ; largeur médiums ×(1 + …), aigus ×(1 + …) plafonné, air, réflexions précoces amorties asymétriques (12,5 / 21,3 ms), compensation de gain sur le side/l'air uniquement | **Oui** : « largeur » (largeur, air, réflexions) |
| `ReverbUnit` (`core/dsp/Space.kt`) | Freeverb ré-implémenté : 8 combs amortis + 4 allpass par canal, room/damping/width/prédélai | **Oui** : « wet » sans basses, wet en dB relatif à l'envoi |
| `HaasUnit`, `CrossfeedUnit` (`core/dsp/Space.kt`) | Retard Haas / crossfeed casque | Non (restent dans les anciens modes) |
| `SpatialPannerV024` (`core/spatial/SpatialPannerV024.kt`) | Panneur binaural de la scène v0.24 (sons ajoutés) | Non : déconnecté du chemin SMART depuis v0.25 |
| Limiteur final 0,97 (`EngineCore`) | Limiteur look-ahead 64 échantillons | **Oui** : en aval de l'étage, inchangé |

## 2. Trajet du signal : anciens modes vs SMART v0.27

| | Anciens modes spatiaux (4D, 8D, 16D…) | SMART v0.26 | SMART v0.27 |
|---|---|---|---|
| Étage | couches de `EngineCore` (étape 1) | étape 2b `MusicSpatialStageV026` | étape 2b `MusicSpatialStageV027` |
| Matière traitée | **mix entier** L/R | **champ seul** (side + mid aigu décorrélé) ; centre sec intouché | **tout le morceau hors basses** (corps/voix + aigu) |
| Moteurs | `SpatialUnit`, `ImmersiveUnit`, `ReverbUnit` en couches | DSP propres | **les mêmes moteurs existants** |
| Wet/dry | couche ajoutée à 100 % (mix 0,6–1,0) | sec dominant (dry 0,44–1) | remplacement progressif (`dry = 1 − orbite − largeur`) |
| Compensation | aucune (baisse de niveau assumée) | compensation `leak` du side | **rider RMS + bisection de crête sur la couche spatiale seule** |
| Voix | non protégée (mix entier tourne) | centre sec verrouillé | **mobile modérément** (×0,58 / ×0,85) |
| Basses | tournent et baissent (−1,5…−3,5 dB) | coupure seule | **voie séparée**, coupure seule, jamais boostées |
| Protection | limiteur 0,97 | gardien relatif à la source, seuils serrés (side hard 26 %), trim de crête 0,63–0,79 sur master 0 dBFS | gardien v0.27 (side hard 40 %, clipping relatif), trim borné ×0,35 |
| Mouvement | orbite mécanique continue du mix | DREAMSCAPE seul (champ), CINÉMATIQUE az 0 | **CINÉMATIQUE** balancement lent + **DREAMSCAPE** double trajectoire organique |

## 3. Mesures comparées (mêmes 14 matériaux, même banc, même run)

Ranges sur 14 matériaux (CSV `ab_summary_v027.csv`) ; balayage = moyenne de l'amplitude d'équilibre L/R (dB) ; sub = Δ bande 20–100 Hz (dB).

| Config | ΔRMS (dB) | Δ side (pt) | Δ sub 20–100 (dB) | Δ low 20–180 (dB) | Balayage (dB) | Corr. sortie | Crête sortie (dBFS) | Veto moyen / max | µs/bloc moyen |
|---|---|---|---|---|---|---|---|---|---|
| `original` | 0 | 0 | 0 | 0 | 5,2 | 0,73 | −16,04…0,00 | — | 0 |
| `3d` | −2,06…+0,47 | −2,12…+0,36 | −3,56…+1,49 | −3,07…+0,57 | 5,4 | 0,75 | −16,34…−0,26 | — | 164 |
| `4d` | −4,12…−1,84 | −3,32…+28,85 | −3,36…−1,51 | −3,23…−1,81 | 21,3 | 0,44 | −17,81…−0,26 | — | 107 |
| `8d` | −4,33…−1,75 | +0,94…+26,63 | −3,50…−1,56 | −3,33…−1,83 | 22,0 | 0,37 | −18,26…−0,26 | — | 139 |
| `16d` | −5,82…−2,44 | −3,07…+8,49 | −3,59…−1,75 | −3,46…−2,22 | 13,6 | 0,69 | −18,37…−0,26 | — | 197 |
| `atmos_360` | −5,50…−0,54 | −0,68…+7,30 | −5,91…−0,50 | −5,14…−1,36 | 5,7 | 0,59 | −18,22…−0,26 | — | 131 |
| `reverb_room` | −1,01…+2,49 | −1,98…+8,04 | −1,72…+1,55 | −0,76…+1,24 | 6,8 | 0,62 | −15,44…−0,26 | — | 67 |
| `binaural` | −2,98…−1,03 | −7,83…+0,41 | −2,77…−1,03 | −2,32…−1,20 | 5,0 | 0,83 | −18,55…−0,86 | — | 139 |
| **`director`** | **−0,44…+1,12** | −1,46…+1,78 (moy. +0,44) | **−0,83…+0,02** | −0,61…+0,71 | 6,3 (aigu 6,0) | 0,71 | −15,97…−0,26 | 0,97 % / 5,3 % | 124 |
| **`cinematic`** | **−1,11…+0,96** | −1,23…+4,61 (moy. +1,42) | **−0,81…+0,02** | −0,62…+0,92 | 8,4 (aigu 8,1) | 0,67 | −15,68…−0,26 | 0,91 % / 5,3 % | 113 |
| **`dreamscape`** | **−0,58…+0,92** | −1,99…+6,65 (moy. +1,80) | **−0,81…+0,02** | −0,57…+1,06 | 9,6 (aigu 9,4) | 0,65 | −15,73…−0,26 | 0,89 % / 5,9 % | 119 |

Lecture :
- **Anciens modes** : geste énorme (side +26–29 pt, balayage 21–22 dB, corrélation 0,37–0,44) mais **niveau qui chute de 1,8 à 4,3 dB** (4D/8D) ou jusqu'à −5,8 dB (16D), **basses −1,5…−3,6 dB**, crête qui baisse autant : le « relief » vient en grande partie d'une baisse de niveau et de grave. 3D, Atmos-360, Binaural, Reverb Room sont **statiques** (balayage 5,0–6,8 dB ≈ origine).
- **SMART v0.27** : Δ side moyen +0,44 (DIRECTOR), +1,42 (CINEMATIC), +1,80 (DREAMSCAPE) — modeste sur le plan du side global, **mais** c'est un indicateur grossier : l'essentiel du geste est dans la **position** (SpatialUnit sur tout le hors-basses, ITD/ILD/ombre de tête), le **balayage** (6,0 → 9,4 dB d'aigu), la **profondeur** (distance 0,24–0,60 + réverb −25…−9 dB) et le **dry** (0–0,25 de sec résiduel). Le niveau est tenu (|ΔRMS| ≤ 1,12 dB) et les basses ne bougent pas (sub ≤ +0,02 dB).
- **ITD mesurés** (motion CSV) : DIRECTOR 0 / 0 µs ; CINEMATIC corps 14–75 µs, aigu 39–205 µs ; DREAMSCAPE corps 64–196 µs, aigu 32–299 µs (le calme `calm_piano` reste à 32 µs aigu / az 0,10).
- **Azimuts appliqués max** (télémétrie) : CINEMATIC corps 0,05–0,28, aigu 0,12–0,63 ; DREAMSCAPE corps 0,24–0,72, aigu 0,10–0,92.

## 4. Capacités retenues des anciens moteurs

| Capacité de l'ancien mode | Reprise en v0.27 |
|---|---|
| Orbite binaurale du mix (4D/8D) | `SpatialUnit` appliqué au corps/voix et à l'aigu, avec trajectoires organiques (DREAMSCAPE) ou balancement lent (CINÉMATIQUE) — **sans** rotation mécanique permanente ni baisse de niveau |
| Déplacement du mix entier, y compris voix | tout le hors-basses est spatialisé ; la voix bouge modérément |
| Largeur/air/réflexions (3D, 360°) | `ImmersiveUnit` piloté (0–0,82) avec compensation RMS |
| Réverbération (Reverb Room) | `ReverbUnit` sans basses, niveau en dB (−30…−9 dB) au lieu de +1 à +2,5 dB non maîtrisés |
| Couches multiples (16D) | deux plans distincts (corps/voix et aigu) à vitesses liées par le nombre d'or ; pas de 16 canaux fictifs |
| Limiteur final 0,97 | conservé, en aval |

## 5. Limites

- 24 kHz, JVM, hors ligne ; pas de mesure sur appareil, pas d'écoute.
- Le banc ne mesure pas la perception : ITD/ILD/résidus sont des indices, pas une preuve.
- Le rendu « Dolby Atmos » n'existe pas dans le dépôt : une seule config `atmos_360` couvre « Atmos » et « 360 ».
- Les résidus entre modes SMART sont détaillés dans [AB_COMPARISONS_V027.md](AB_COMPARISONS_V027.md).
