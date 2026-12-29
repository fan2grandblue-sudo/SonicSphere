# DREAMSCAPE v0.26 — focus et perspective en mouvement

**Rôle :** faire **voyager l'écoute dans la musique** : le champ spatial (side élargi + ambiance décorrélée) **orbite** autour d'un centre sec immobile, la profondeur respire, la perspective bascule entre concentrée et large/profonde, le focus aigu peut être positionné seul. Toujours à partir du signal musical, jamais par un son ajouté, et toujours **causé par la musique** (phases avancées par l'activité et l'énergie). **La voix n'est jamais décentrée** : le centre ne reçoit aucun indice binaural ; sous voix, l'orbite du champ est réduite (×0,55), jamais annulée.

## Moteur de mouvement

| Phase | Avance | Période typique |
|---|---|---|
| **Orbite** `dreamPhase` | `0,095 Hz × (0,72 + 0,56·énergie) × activité` (activité : 1,15 build/drop ; 1,0 refrain/instrumental ; 0,8 couplet/reprise ; 0,6 intro/transition ; 0,45 break/fin de phrase ; 0,25 calme) | 6,5 – 15 s (≈ 10 s au repos) |
| **Perspective** `perspPhase` | `0,031 Hz × (0,70 + 0,60·énergie) × max(0,40, activité)` | 20 – 30 s |
| **Respiration radiale** | liée à l'orbite : `cos(2π·u)` et or irrationnel `u3 = frac(0,618·dreamPhase + 0,37)` → les cycles ne se répètent pas à l'identique | — |

```
  az   = azMax · (0,72·sin(2π·u) + 0,28·sin(2π·u2))            orbite + composante perspective
  w    = wBase · (0,80 + 0,20·sin(2π·u3)) · (0,92 + 0,08·cos(2π·u))
  d    = dBase · (0,80 + 0,12·sin(2π·u2) + 0,08·cos(2π·u + 0,6))
  sp   = spBase · narrowness · (0,75 − 0,25·sin(2π·u3))
```

## Les mouvements DREAMSCAPE

| Mouvement (libellé) | Moments | Azimut max | Largeur base | Profondeur base | Spread base | Effet |
|---|---|---|---|---|---|---|
| **Orbite binaurale du champ (gauche ↔ droite) · Depth Journey · respiration** | CHORUS, INSTRUMENTAL | 0,85 | 0,76 | 0,64 | 0,42 | le champ (side + ambiance) orbite lentement autour du centre ; largeur, profondeur et spread respirent ; ITD ≤ 0,36 ms, ILD + ombre de tête sur le canal opposé |
| **Focus Rotation (champ en mouvement lent) · Perspective Shifting** | VERSE, RESUME, INTRO | 0,62 | 0,60 | 0,48 | 0,28 | rotation latérale plus douce, perspective qui s'inverse lentement (`perspPhase`) |
| **Orbite du champ en expansion (montée)** | BUILD (`e` = buildState) | 0,55 + 0,28·e | 0,44 + 0,30·e | 0,36 + 0,34·e | 0,20 + 0,20·e | l'orbite, la largeur, la profondeur et le spread croissent avec la montée |
| **Sphère large en mouvement (climax)** | DROP (`ed` = enveloppe) | 0,80 | 0,74 + 0,06·ed | 0,70 + 0,06·ed | 0,45 | ouverture et profondeur maximales + orbite |
| **Perspective Shifting (proche ↔ profond)** | BREAK, PHRASE_END | 0,42 | 0,46 | 0,46 | 0,18 | la profondeur et la largeur basculent au rythme de la phase de perspective |
| **Recentrage lent (calme)** | CALM | 0,18 | 0,28 | 0,28 | 0,08 | ralentissement (activité 0,25), orbite réduite mais toujours présente |
| **Focus aigu (champ > 1,4 kHz, niveau 2)** | CHORUS, INSTRUMENTAL, VERSE, RESUME, hors voix | — | — | — | — | ajouté au libellé quand le Focus Engine niveau 2 est confiant (`bandFocusAllowed`, confiance ≥ 0,60) et `|az| > 0,05` : seule la partie `sfHigh` du champ est positionnée, `sfLow` reste centré |

- **Voix protégée** (`ctx.voice`, ancre ou `voiceScore ≥ 0,62`) : azimut max ×0,55, largeur ×0,72, profondeur ×0,82, spread ×0,35 puis ≤ 0,16 (directeur) / ≤ 0,12 (étage) ; **pas de focus aigu** ; libellé « … · voix centrée, champ en mouvement autour ». Le centre reste sec et centré.
- **Largeur de la source** : `wideScale` (voir [CINEMATIC_V026.md](CINEMATIC_V026.md)) ; `narrowness` sur le spread.
- **Porte de prudence** : `gate = clamp((confiance − 0,28)/0,27, 0, 1) × rampe d'observation` (0,8 s) ; s'applique à l'azimut comme au reste.
- **Plafonds d'identité** : largeur ≤ 0,78, profondeur ≤ 0,80, spread ≤ 0,45, **|azimut| ≤ 0,85**.
- **Rampes** : pas max par tick de 50 ms : 0,040 (largeur, profondeur), 0,030 (spread), **0,045 (azimut)**, 1,25 dB (réverb) ; neutre / veto immédiats.
- **Gardien** : drapeau souple de dérive > 4,5 dB → azimut ×0,45 ; drapeau souple de largeur avec référence source → trim adaptatif ×0,82 toutes les 350 ms (jamais de neutre) ; veto dur ou 3 ticks souples non-largeur → neutre 900 / 500 ms.

## Effet réel dans l'étage audio (refrain type : azimut 0,85, largeur 0,76, profondeur 0,64, spread 0,42)

- **Position** : ILD 1,0 dB + ITD 0,36 ms (17,1 éch. à 48 kHz) + ombre de tête à ~4,3 kHz sur le canal opposé du champ ; le centre et les basses ne reçoivent rien.
- **Largeur** : `gLm = 1,46`, `gH = 2,14` (side > 1,4 kHz ×2,14) ; **spread** 0,92 × all-pass ; **profondeur** : réflexions 0,38, réverbération −14,4 dB sous l'envoi (pièce 0,84, amortissement 0,34, prédélai 34 ms), air ≈ 10,8 kHz sur le champ.

## Mesures (banc A/B v0.26, 14 matériaux × 8 configurations)

| Mesure | Valeur mesurée |
|---|---|
| Azimut maximal appliqué (valeur absolue) | **0,136 – 0,639** sur les 14 (> 0,12 partout) |
| ITD maximale (série, tick 50 ms) | **39 – 239 µs** (DIRECTOR / CINEMATIC : 0 µs) |
| Balayage de l'équilibre du champ (série après 2,5 s) | **3,2 – 16,8 dB** (3,2 `narrow_mono` ; 16,5 `rock_guitars` ; 16,8 `orchestra_crescendo` ; 12,4 `calm_piano` ; 15,9 `wide_decay_stereo`) ; 8,7 – 48,6 dB si l'on inclut la première seconde d'amorçage (résumé) |
| Fréquence dominante du mouvement (détendance + balayage 0,040–0,320 Hz) | **0,075 – 0,320 Hz** (résolution de fenêtre ≈ 0,1 Hz ; 14/14 dans 0,05–0,36 Hz) |
| Amplitude à 0,095 Hz (dB relatif) | −28,1 … +7,2 dB |
| Largeur max / profondeur max appliquées | 0,120 – 0,759 / 0,290 – 0,640 |
| Focus aigu (niveau 2) | actif **0 – 95,0 %** des ticks : 92,9–95,0 % sur `pop_voice_stereo`, `rock_guitars`, `narrow_mono`, `wide_stereo_electronic` ; 36,6–38,5 % sur `electro_dance`, `wide_decay_stereo` ; ≤ 6,1 % sur les matériaux orchestraux réels et le chœur ; 0 % sur `orchestra_crescendo` et `calm_piano` |
| Side % (entrée → sortie) | −4,3 à +2,5 pt (`calm_piano` 23,9 → 19,7 % : l'orbite et la largeur demandée faible réduisent le side ; `electro_dance` 3,1 → 5,6 %) |
| Δ largeur (dB, hors sources sans side) | −1,5 … +3,3 dB (`rock_guitars` +3,3 ; `electro_dance` +2,8 ; `pop_voice_stereo` +1,7 ; `piano_ballad_voice` +1,4 ; `calm_piano` −1,5) ; `narrow_mono` 0,0 → 0,6 % (+224,6 dB relatif) |
| Δ RMS | −0,83 … +0,17 dB |
| Δ bande basse (< 180 Hz) | −1,21 … −0,08 dB (jamais de boost) |
| Ticks actifs / veto | 83,0 – 98,9 % / 0 – 15,4 % (`wide_stereo_electronic` 15,4 % ; sinon ≤ 5,3 %) |
| Résidu niveau égalisé vs DIRECTOR / vs CINEMATIC | **−9,54 … −26,4 dB** / **−10,05 … −21,0 dB** |

**Lecture.** DREAMSCAPE est le **seul mode à déplacer l'image** : azimut et ITD non nuls sur les 14 matériaux, équilibre du champ balayé de 3 à 17 dB (série), mouvement lent confirmé. Ces chiffres mesurent une **activité binaire et une trajectoire** ; ils ne prouvent pas que le mouvement est perçu ni agréable — aucune écoute humaine n'a eu lieu.

## Limites

- **La voix reste centrée par construction**, pas par mesure de la voix dans le champ : le centre (mid) ne reçoit jamais d'ITD/ILD ; les voix doubles ou panoramisées hors centre (chœurs, doublages) vivent dans le champ et suivent donc son mouvement.
- **`calm_piano`** : source très large (side 23,9 %) et calme → largeur demandée faible (0,12 max), side final 19,7 % (−4,3 pt) ; l'effet d'ouverture est nul sur ce matériau, seul le mouvement du champ est mesuré.
- **`wide_stereo_electronic`** : 15,4 % de ticks en veto (largeur relative à la source) et Δ équilibre +3,4 dB dû au trim de crête (master à 0 dBFS) ; largeur max 0,640.
- **Fréquence dominante** : la fenêtre d'analyse de 9,5 s donne une résolution ≈ 0,1 Hz ; la mesure confirme un mouvement lent (0,075–0,32 Hz selon le matériau), pas la valeur exacte de la consigne d'orbite.
- **L'orbite ne s'arrête plus complètement au calme** (activité 0,25, azimut max 0,18) : choix v0.26 pour que DREAMSCAPE reste « en mouvement » même sur un passage calme, avec une amplitude réduite.
- Le **Focus aigu** ne sépare aucun instrument : c'est le champ > 1,4 kHz positionné seul (niveau 2).
- Aucune écoute humaine ; « Hikaru Nara » / « I Really Want to Stay at Your House » non testés.
