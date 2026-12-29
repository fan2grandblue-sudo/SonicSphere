# CINEMATIC v0.26 — large et profond, sans focus ni mouvement

**Rôle :** ouvrir la musique comme une scène de cinéma : **audiblement plus large et plus profond que DIRECTOR** sur tous les matériaux testés, avec une respiration lente de la profondeur pilotée par l'activité musicale, une ouverture au refrain / passage instrumental / montée / drop et un recentrage relatif au break et au calme. **Aucun focus, aucun mouvement de position** : l'azimut est toujours 0 (ITD 0, champ immobile à gauche/droite), le spread est un élargissement statique (décorrélation), pas une trajectoire. Le centre sec (voix, basse) reste centré et sec.

## Ce qui pilote CINEMATIC

- **Événements** (détecteur v0.23, réutilisé) : `DROP` → enveloppe τ 2,2 s, `BREAK` → τ 1,4 s, `RESUME` → τ 1,6 s, `PHRASE_END` → τ 1,4 s.
- **Montée** : `buildState` (τ 0,9 s) suit `snap.rising` et `risingForMs` (0,35 → 1,0 sur 4 s) ; un DROP divise `buildState` par 4.
- **Respiration** : `cinePhase` avance à `0,040 Hz × (0,70 + 0,60·énergie) × activité` (1,0 en couplet / refrain / instrumental / reprise / intro, 0,7 en montée, 0,3 ailleurs) → `breath = 0,5 + 0,5·sin(2π·cinePhase)` ; elle ne module que la profondeur (±0,05 à ±0,10) et l'abonnement des libellés. Aucune position n'est modulée.
- **Largeur de la source** : `wideScale` (1,0 jusqu'à side/mid 0,45 ; ×0,22 à 1,30) ; `narrowness = clamp((0,55 − side/mid)/0,45, 0,12, 1)` applique le spread surtout aux sources étroites.
- **Voix protégée** (`ctx.voice`, ancre voix ou `voiceScore ≥ 0,62`) : largeur ×0,80, profondeur ×0,86, spread ×0,50 ; le libellé ajoute « voix centrée, scène autour ». La scène n'est **pas** effondrée : le centre est sec par construction.

## Paramètres demandés par moment (avant porte de prudence, rampe et gardien)

| Moment | Largeur | Profondeur | Spread | Azimut | Mouvement (libellé) |
|---|---|---|---|---|---|
| BUILD (`e` = buildState) | 0,40 + 0,42·e | 0,34 + 0,40·e + 0,05·breath | 0,20 + 0,20·e | 0 | Expansion progressive (montée) |
| DROP (`ed` = enveloppe) | min(0,85 ; 0,76 + 0,12·ed) | 0,74 + 0,08·ed | 0,45 | 0 | Ouverture large et profonde (drop / climax) |
| CHORUS | **0,84** | 0,68 + 0,10·breath | 0,42 | 0 | Ouverture (refrain) · respiration de profondeur |
| INSTRUMENTAL | 0,74 | 0,60 + 0,08·breath | 0,36 | 0 | Scène large et profonde (passage instrumental) |
| VERSE | 0,58 | 0,46 + 0,08·breath | 0,28 | 0 | Scène ample (couplet) · respiration de profondeur |
| RESUME | 0,64 | 0,52 | 0,30 | 0 | Retour progressif (reprise) |
| BREAK | 0,16 | 0,24 | 0,10 | 0 | Recentrage (break) |
| CALM | 0,22 | 0,30 | 0,10 | 0 | Image concentrée mais déjà ample (calme) |
| PHRASE_END | 0,52 | 0,44 | 0,24 | 0 | Transition douce (fin de phrase) |
| INTRO / TRANSITION | 0,42 | 0,34 | 0,18 | 0 | Ouverture mesurée |
| UNKNOWN | 0,40 | 0,32 | 0,16 | 0 | (libellé générique) |

- **Porte de prudence** : `gate = clamp((confiance − 0,28)/0,27, 0, 1) × rampe d'observation` (0,8 s) ; sous 0,28 de confiance, multiplicateur nul.
- **Plafonds d'identité** : largeur ∈ [0 ; 0,85], profondeur ≤ 0,80, spread ≤ 0,45, **azimut = 0**, `narrowFocus` interdit.
- **Rampes** : par tick de 50 ms, pas max 0,040 (largeur, profondeur), 0,030 (spread), 1,25 dB (réverb) ; neutre / veto immédiats.

## Effet réel dans l'étage audio (refrain type : largeur 0,84, profondeur 0,78, spread 0,42)

- **Largeur** : `gLm = 1 + 0,60×0,84 = 1,504` (side 180 Hz–1,4 kHz ×1,50), `gH = 1 + 1,50×0,84 = 2,26` (side > 1,4 kHz ×2,26, +7,1 dB d'énergie) ; le mid n'est pas touché ; `leak` maintient la corrélation side/mid → image nettement plus large sans déplacement d'équilibre.
- **Spread** : `2,2 × 0,42 = 0,92` × all-pass sur le mid aigu, ajouté au champ (décorrélation statique).
- **Profondeur** : réflexions `0,50×0,78 + 0,14×0,42 = 0,45` du signal sans basses dans 7 prises (11,7–58,7 ms) ; réverbération `−31 + 26×0,78 = −10,7 dB` sous l'envoi sans basses (pièce 0,82, amortissement 0,36, prédélai 26 ms) ; air sur le champ : `17 000 − 11 800×(0,70×0,78 + 0,25×0,42) ≈ 9,3 kHz`.
- **Position** : néant.

## Mesures (banc A/B v0.26, 14 matériaux × 8 configurations)

| Mesure | CINEMATIC | DIRECTOR (rappel) |
|---|---|---|
| Largeur max appliquée | 0,14 – 0,84 | 0,06 – 0,16 |
| Profondeur max appliquée | **0,338 – 0,780** | 0,06 – 0,12 |
| Azimut max / balayage du champ | **0,000 / 0,00 dB** (14/14) | 0,000 / 0,00 |
| Side % (entrée → sortie) | +0,1 à **+4,9 pt** (`electro_dance` 3,1 → 8,1 %) | +0,0 à +1,1 pt |
| Δ largeur (dB) | **+0,3 à +4,8 dB** (7,0 sur `orchestra_crescendo` sans side ; +16 pt de side sur `narrow_mono` 0,0 → 1,2 %) | −0,2 à +0,8 dB |
| Gain de largeur vs DIRECTOR (Δwidth CINE − Δwidth DIR) | **+2,2 à +4,5 dB** sur 9 matériaux ; +0,3 à +0,8 dB sur les 5 matériaux déjà larges / orchestraux réels (calme, nocturne, dynamique, wide) ; +16 pt de side sur `narrow_mono` | — |
| Δ RMS | −0,90 … +0,23 dB | −0,67 … +0,02 dB |
| Δ bande basse (< 180 Hz) | −1,31 … −0,03 dB (jamais de boost) | −0,98 … −0,02 dB |
| Δ équilibre (sortie vs source) | −1,54 … +3,83 dB (les +3,4/+3,8 dB = `wide_stereo_electronic` / `wide_decay_stereo`, master à 0 dBFS + trim de crête ; −1,54 = `calm_piano`) | −1,66 … +3,81 dB |
| Ticks actifs / veto | 77,1 – 98,8 % / 0 – 21,3 % (`wide_stereo_electronic` 21,3 % ; sinon ≤ 8 %) | 90,1–98,9 % / 0–5,3 % |
| Résidu niveau égalisé vs DIRECTOR | **−8,85 … −24,0 dB** (toujours distinct) | — |

**Lecture.** CINEMATIC est **mesurablement plus large et plus profond que DIRECTOR sur les 14 matériaux** (profondeur min 0,338 contre 0,12 ; largeur ≥ +2,2 dB sur 9/14, ≥ +0,3 dB sur les 14) et **ne déplace jamais l'image** (azimut 0, ITD 0). Ce sont des **activités techniques mesurées** ; l'audibilité perçue par rapport à DIRECTOR n'est pas validée par une écoute.

## Limites

- La respiration de profondeur (±0,05 à ±0,10 sur une profondeur de 0,6–0,8) est lente (0,04 Hz × (0,7 + 0,6·énergie) ≈ 0,03–0,05 Hz) et modeste : c'est une variation de stéréo/direct-diffus, pas un effet spectaculaire.
- Sur les matériaux déjà larges ou à 0 dBFS (`wide_stereo_electronic` : 21,3 % de ticks en veto ; `wide_decay_stereo` : 6,4 %), le gardien réduit la largeur ou impose le neutre une partie du temps ; le gain de largeur vs DIRECTOR y est limité (+0,7 dB en largeur, +2,0 pt de side).
- Le Δ équilibre de +3,4/+3,8 dB sur les deux masters à 0 dBFS vient du **trim de crête** de l'étage (outTrim 0,63–0,79) qui s'applique après le champ, pas d'un biais du champ ; il est documenté et non présenté comme un effet spatial.
- Aucune écoute humaine ; « Hikaru Nara » / « I Really Want to Stay at Your House » non testés.
