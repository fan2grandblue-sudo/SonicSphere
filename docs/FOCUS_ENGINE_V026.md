# Focus Engine v0.26 — priorité de focus, niveaux 1 / 2 / 3

**Fichier :** `app/src/main/java/com/sonicsphere/core/stage/FocusEngineV026.kt` (thread de contrôle uniquement).

**Ce que le Focus Engine n'est pas :** un séparateur de sources. SMART ne sépare ni voix, ni instruments, ni batterie. Le Focus Engine estime **quelle partie de la musique mérite la priorité** et **quelle partie du champ spatial peut être positionnée** à partir des métriques d'analyse existantes (v0.24). Il ne nomme jamais un instrument dans un mouvement : au niveau 2, la raison dit toujours « champ aigu > 1,4 kHz ».

**Ce qui change par rapport à la v0.25.** En v0.25, le « focus » était un panoramique equal-power (amplitude) de **tout le signal > 180 Hz**, y compris la voix, réduit ×0,25 sous voix (≤ ±0,6 dB) → inaudible et effondré sous protection vocale. En v0.26, le focus est la **position binaurale du champ** (ITD + ILD + ombre de tête, voir [BINAURAL_SPATIALIZATION_V026.md](BINAURAL_SPATIALIZATION_V026.md)) ; le centre sec (voix, lead) n'est jamais déplacé, donc la priorité de focus sert à **autoriser ou non le niveau 2** et à documenter la scène, pas à brider l'azimut.

## Entrées

- `AnalysisMetrics` : `valid`, `silenceMs`, `voiceScore`, `subBassRatio`, `lowRatio`, `midRatio`, `highRatio`, `presenceRatio`, `airRatio`, `percussiveness`, `onsetRateHz`, `spectralFlatness`, `sideMidRatio`, `rmsDb`.
- `MusicalContextV024` : `voice`, `calm`, `dense`, `energy`, profil.
- `voiceAnchor` (le détecteur v0.23 a vu une voix), horodatage.

## Estimation (toutes les 50 ms)

| Élément | Formule (bornée 0–1) |
|---|---|
| Voix `v` | 0,55·`voiceScore` + 0,45·(ancre ou contexte voix) |
| Basses | 0,60·(sub / 0,30) + 0,55·(low / 0,45) |
| Batterie | 0,60·((percussivité − 0,20)/0,45) + 0,40·((onsets/s − 0,40)/2,40) |
| Tonalité | 1 − platitude spectrale |
| Mélodie | [0,40·((présence − 0,05)/0,16) + 0,35·tonalité + 0,25·((mid − 0,30)/0,35)] × (1 − 0,55·`v`) |
| Instruments | [0,45·énergie + 0,35·((mid + high − 0,40)/0,40) + 0,20·tonalité] × (1 − 0,40·`v`) × (1 − 0,35·batterie) |
| Ambiances | [0,45·((side/mid − 0,45)/0,60) + 0,35·((air − 0,01)/0,06) + 0,25·(1 − (percussivité − 0,20)/0,50)] × (0,55 + 0,45·calme) |

- Lissage **EMA 0,16** par tick et par élément ; **hystérésis** : un nouveau candidat doit rester dominant `HOLD_MS = 700 ms` (300 ms pour la première estimation) avant de devenir l'élément courant.
- `confidence = clamp(0,34 + 0,36·score principal + 1,5·(score principal − second), 0, 1)` ; l'élément principal doit dépasser `MIN_PRIMARY_SCORE = 0,30`.
- **Silence / pause** (`!valid` ou `silenceMs > 1 200 ms`) : confiance ×0,85, aucune nouvelle priorité.
- Ordre en cas de quasi-égalité : VOIX > MÉLODIE > INSTRUMENTS > BATTERIE > BASSES > AMBIANCES.

Sortie : `FocusEstimate(primary, secondary, confidence, level, bandFocusAllowed, voice, bass, drums, melody, instruments, ambience, reason)`.

## Niveaux de focus

| Niveau | Quand | Ce que l'étage audio fait | Limite |
|---|---|---|---|
| **1 — champ complet** | toujours disponible (`level = 1`) | position binaurale de **tout le champ > 180 Hz** : `sfLow + sfHigh` (side élargi + leak + spread) ; le centre reste centré | les basses (< 180 Hz) et le centre ne bougent jamais |
| **2 — champ aigu** | `bandFocusAllowed` : élément courant ≠ NONE et ≠ VOICE, `confidence ≥ 0,60`, `v < 0,55` ; **et** dans le directeur : `!voiceProtect`, `|azimut| > 0,05`, moment CHORUS / INSTRUMENTAL / VERSE / RESUME, en **DREAMSCAPE** uniquement | seule la partie **> 1,4 kHz** du champ (`sfHigh`) est positionnée ; le bas-médium du champ (`sfLow`, 180 Hz–1,4 kHz) reste centré | une bande n'est pas un instrument ; le split LR4 à 1,4 kHz est doux (pente 24 dB/oct.) |
| **3 — séparation de sources** | **non implémenté** | rien | étude seule (§ suivant) |

La protection vocale est prioritaire : sous voix (`ctx.voice`, ancre ou `voiceScore ≥ 0,62`), `bandFocusAllowed = false` et le directeur applique en plus les facteurs « voix » de chaque identité (DREAMSCAPE : orbite ×0,55, largeur ×0,72, profondeur ×0,82, spread ×0,35). Le centre sec n'est jamais déplacé ; l'anneau de retard du champ est alimenté en continu même à azimut nul pour qu'un démarrage d'orbite soit propre.

## Niveau 3 — étude (non intégré)

Une vraie séparation de sources (voix / batterie / basses / autres) demanderait un modèle temps réel embarqué (type U-Net / Demucs distillé, ou séparation par masques spectraux à faible latence) :

- **Coût** : plusieurs centaines de Mo par modèle, latence de plusieurs dizaines à centaines de ms, charge CPU/GPU mobile élevée, batterie et chaleur.
- **Risque qualité** : artefacts de séparation (voix fantômes, souffle musical, pré-écho) — contraires à l'exigence « ne jamais dégrader ».
- **Gouvernance** : licences des modèles et jeux de données à vérifier (voir `AI_LICENSES*.md`).
- **Décision v0.26** : aucun modèle de séparation n'est embarqué ni appelé. Le niveau 2 (« champ aigu > 1,4 kHz ») reste la réponse prudente ; le niveau 1 (champ complet) est le comportement par défaut de DREAMSCAPE.

## Mesures (banc A/B v0.26)

- Focus aigu (niveau 2) actif, en DREAMSCAPE : **92,9–95,0 %** des ticks sur `pop_voice_stereo`, `rock_guitars`, `narrow_mono`, `wide_stereo_electronic` ; 36,6–38,5 % sur `electro_dance`, `wide_decay_stereo` ; 2,8–6,1 % sur `melancholic_nocturne`, `epic_orchestra`, `dynamic_orchestra`, `voice_choir` ; 0 % sur `orchestra_crescendo`, `calm_piano` (`narrow_pct` dans `ab_summary_v026.csv`). DIRECTOR et CINEMATIC : 0 %.
- Composant `focus_only` (banc, azimut forcé à ±0,8 en dents de scie) : azimut max 0,80 sur les 14, balayage d'équilibre du champ 2,5–17,0 dB sur 13 matériaux (y compris `orchestra_crescendo`, 2,5 dB : le spread crée un champ à positionner), 0 dB sur `narrow_mono` (source mono strict : aucun champ à la source, le spread n'est pas actif dans ce composant) ; Δ RMS −0,26 … +0,04 dB ; Δ équilibre −1,71 … +3,80 dB (le signe dépend de la phase de la dent de scie et du trim de crête).
- Le test `V026StageTest.narrowFocusMovesOnlyTheHighBandField` vérifie sur des tons séparés que `narrowFocus` déplace le champ aigu (> 1,4 kHz) et laisse le champ bas-média (< 1,4 kHz) en place.

## Limites

- Scores heuristiques énergétiques : sur des passages ambigus, l'élément principal peut hésiter ; l'hystérésis 700 ms et la porte de prudence limitent l'effet plutôt que de risquer un mauvais focus.
- Le focus de bande ne « cible » ni la voix ni la mélodie : il ne touche que des fréquences du champ.
- Aucun test d'écoute réelle ; « Hikaru Nara » / « I Really Want to Stay at Your House » non testés.
