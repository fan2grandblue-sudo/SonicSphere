# Comparaisons A/B — Sonic Sphere v0.27.0-alpha01

**Date :** 29 décembre 2026 (UTC) · **Branche :** `v0.27.0-alpha01` · **Banc :** `V027AbComparisonTest` (JVM hors temps réel, 24 kHz, blocs de 256 échantillons, ticks de contrôle de 50 ms).
**Sorties brutes :** [docs/measurements/v027/](measurements/v027/README.md) : `ab_summary_v027.csv` (154 lignes × 72 colonnes), `ab_modes_v027.csv` (238 lignes = 14 × 17 paires), `motion_v027.csv` (8 679 lignes), `performance_v027.csv` (154 lignes), `wav/` (22 fichiers, 10 s). Contrôle automatique : `V027BenchQcTest` (8 tests).

> **Avertissement.** **Aucune écoute humaine n'a été faite.** Tous les chiffres viennent du banc JVM hors ligne ; le true-peak est **estimé** (Hermite ×4). Un ITD, un ILD, un résidu ou un balayage ne sont **pas une preuve de perception humaine**. Les morceaux « Hikaru Nara » et « I Really Want to Stay at Your House » ne sont **pas disponibles et n'ont pas été testés** (§6) ; aucun Pixel 6a / Android 16.

## 1. Configurations comparées (11 × 14 = 154 rendus)

Même extrait (même PCM source, même fenêtre, même niveau source pour les 11 configs), même chaîne `EngineCore` (limiteur 0,97 en aval) et `SmartEngine` pour SMART.

| Config | Chemin | Ce qui est actif |
|---|---|---|
| `original` | aucun moteur | PCM d'entrée (référence) |
| `3d` | `EngineCore` + `Modes.paramsFor(SPATIAL_3D)` | SpatialUnit statique 0,60 + ImmersiveUnit 0,65 + ReverbUnit 0,10 + crossfeed 0,25 |
| `4d` | idem `MOTION_4D` | SpatialUnit orbite 0,11 Hz rayon 0,70 + Haas 0,12 + limiteur |
| `8d` | idem `ORBIT_8D` | SpatialUnit orbite 0,18 Hz rayon 1,0 + ReverbUnit 0,10 + crossfeed 0,15 |
| `16d` | idem `MULTILAYER_16D` | 4 × SpatialUnit (0,07/0,13/0,21/0,31 Hz) + ReverbUnit 0,08 |
| `atmos_360` | idem `IMMERSIVE_360` | ImmersiveUnit (largeur 0,85, air 0,45, réflexions 0,40) + crossfeed + ReverbUnit 0,06 — **seul moteur « Atmos » existant**, non certifié Dolby ; couvre « Dolby Atmos » et « 360 » |
| `reverb_room` | idem `REVERB` | ReverbUnit 0,35 (room 0,72, damping 0,38, prédélai 18 ms) |
| `binaural` | idem `BINAURAL` | SpatialUnit 1,0 (HRTF 1,0, pan centre) + ReverbUnit 0,08 — 11ᵉ configuration distincte ajoutée |
| `director` | `SmartEngine(enableSpatialV027 = true)` → `EngineCore` | **DIRECTOR** v0.27 : orbite 0,42–0,50, largeur 0,42–0,58, azimut 0, réverb −25…−12 dB |
| `cinematic` | idem | **CINEMATIC** v0.27 : orbite 0,43–0,82, largeur 0,42–0,82, balancement 0,045 Hz (corps ≤ 0,28 / aigu ≤ 0,63), réverb −15…−9 dB |
| `dreamscape` | idem | **DREAMSCAPE** v0.27 : orbite 0,47–0,88, largeur 0,38–0,62, orbite organique corps 0,24–0,72 / aigu 0,10–0,92 (ITD ≤ 196 / 299 µs) |

## 2. Matériaux (14 : 6 synthétiques, 8 extraits réels libres)

| Matériau | Type | Fenêtre | RMS source | Side source | Crête source | Description |
|---|---|---|---|---|---|---|
| `pop_voice_stereo` | synthétique | 15,4 s | −19,2 dBFS | 5,5 % | −1,11 | voix centrale + pads larges (substitut pop/voix) |
| `electro_dance` | synthétique | 13,5 s | −18,4 dBFS | 3,1 % | −1,11 | électro 128 BPM, basses four-on-floor |
| `piano_ballad_voice` | synthétique | 15,4 s | −14,2 dBFS | 4,6 % | −1,11 | ballade piano + voix centrale |
| `rock_guitars` | synthétique | 13,5 s | −17,4 dBFS | 1,5 % | −1,11 | guitares G/D, basse, batterie |
| `orchestra_crescendo` | synthétique | 15,4 s | −15,0 dBFS | 0,0 % | −1,11 | cordes, cuivres, timbales, crescendo |
| `narrow_mono` | synthétique | 13,5 s | −11,1 dBFS | 0,0 % | −1,11 | pop quasi mono |
| `calm_piano` | réel | 9,5 s | −32,0 dBFS | 23,9 % | −16,04 | Chopin — Nocturne op. 72 n° 1 |
| `melancholic_nocturne` | réel | 9,5 s | −21,8 dBFS | 15,2 % | −3,07 | Chopin — Nocturne op. 32 n° 1 |
| `epic_orchestra` | réel | 9,5 s | −27,1 dBFS | 4,7 % | −8,89 | Beethoven — Symphonie n° 5, I |
| `dynamic_orchestra` | réel | 9,5 s | −21,6 dBFS | 6,8 % | −3,21 | Beethoven — Symphonie n° 5, I (14–26 s) |
| `voice_choir` | réel | 9,5 s | −21,2 dBFS | 7,1 % | −1,87 | Choral Compline — chœur |
| `electronic_dense` | réel | 9,5 s | −14,0 dBFS | 2,9 % | **0,00** | Monroeville Music Center — A001 |
| `wide_stereo_electronic` | réel | 9,5 s | −9,5 dBFS | 11,0 % | **0,00** | Under The Spell (stéréo large) |
| `wide_decay_stereo` | réel | 9,5 s | −15,8 dBFS | 11,8 % | −0,17 | Under The Spell (42–54 s) |

Crédits : [docs/measurements/v021/manifest.json](measurements/v021/manifest.json). **Aucun morceau commercial.** Couverture demandée : vocale (`pop_voice_stereo`, `piano_ballad_voice`, `rock_guitars`, `voice_choir`), instrumentale (`rock_guitars`, `epic_orchestra`), acoustique (`calm_piano`, `melancholic_nocturne`), orchestrale (`orchestra_crescendo`, `epic_orchestra`, `dynamic_orchestra`), électronique (`electro_dance`, `electronic_dense`, `wide_stereo_electronic`), mix très large (`wide_stereo_electronic`, `calm_piano`), très centré (`narrow_mono`, `orchestra_crescendo`), basses importantes (`electro_dance`, `rock_guitars`, `narrow_mono`).

## 3. Sécurité et niveau (14 matériaux par config)

| Config | ΔRMS (dB) | Crête sortie (dBFS) | TP estimé max | Saut max | Corr. min | Δ sub 20–100 (dB) |
|---|---|---|---|---|---|---|
| `original` | 0 | −16,04…0,00 | +0,56 | 1,74 | +0,04 | 0 |
| `3d` | −2,06…+0,47 | −16,34…−0,26 | −0,23 | 1,88 | +0,13 | −3,56…+1,49 |
| `4d` | −4,12…−1,84 | −17,81…−0,26 | −0,08 | 1,47 | −0,16 | −3,36…−1,51 |
| `8d` | −4,33…−1,75 | −18,26…−0,26 | −0,05 | 1,48 | −0,07 | −3,50…−1,56 |
| `16d` | −5,82…−2,44 | −18,37…−0,26 | −0,25 | 1,39 | +0,17 | −3,59…−1,75 |
| `atmos_360` | −5,50…−0,54 | −18,22…−0,26 | −0,26 | 1,68 | −0,23 | −5,91…−0,50 |
| `reverb_room` | −1,01…+2,49 | −15,44…−0,26 | +0,14 | 1,64 | +0,11 | −1,72…+1,55 |
| `binaural` | −2,98…−1,03 | −18,55…−0,86 | −0,76 | 1,25 | +0,36 | −2,77…−1,03 |
| **`director`** | **−0,44…+1,12** | −15,97…−0,26 | **+0,11** | 1,85 | +0,02 | **−0,83…+0,02** |
| **`cinematic`** | **−1,11…+0,96** | −15,68…−0,26 | **+0,11** | 1,81 | +0,07 | **−0,81…+0,02** |
| **`dreamscape`** | **−0,58…+0,92** | −15,73…−0,26 | **+0,10** | 1,94 | +0,06 | **−0,81…+0,02** |

- Aucun dépassement 0 dBFS, aucun non-fini ; zero-run max 478 ms (SMART) vs 544 ms origine.
- Les modes SMART tiennent le niveau (|ΔRMS| ≤ 1,12 dB) là où 4D/8D/16D/360 perdent 1,8–5,8 dB.

## 4. Comparaison des trois SMART (niveau égalisé)

Résidu après égalisation de niveau (dB, plus négatif = plus différent) entre modes ; `frames > 1 dB` = % de trames dont l'écart de spectre dépasse 1 dB.

| Paire (A\|B) | Résidu égalisé moyen | Min…max par matériau | ≤ −5,5 dB sur | Tram. > 1 dB | Tram. voix > 1 dB |
|---|---|---|---|---|---|
| `director\|cinematic` | **−12,3 dB** | −18,4…−7,9 | **14/14** | 2,9 % | 2,1 % |
| `director\|dreamscape` | **−10,7 dB** | −14,9…−5,9 | **14/14** | 4,1 % | 12,3 % |
| `cinematic\|dreamscape` | **−9,5 dB** | −14,3…−3,6 | 13/14 | 3,9 % | 11,1 % |

- Seul `orchestra_crescendo` (synthétique, crescendo) tombe à **−3,6 dB** entre CINEMATIC et DREAMSCAPE ; les paires avec DIRECTOR restent ≤ −7,9 dB sur 14/14.
- `wide_stereo_electronic` (master 0 dBFS) : dir\|cin **−14,0 dB**, dir\|dre **−12,1 dB**, cin\|dre **−11,6 dB** (0 % de trames > 1 dB) — les trois modes restent distincts même quand le peak trim agit (v0.26 : modes confondus).
- **Voix** : `director|cinematic` ne change la bande voix que sur 2,1 % des trames (DIRECTOR statique vs CINÉMATIQUE léger balancement) ; `cinematic|dreamscape` 11,1 % — la voix de DREAMSCAPE bouge modérément, elle n'est ni immobile ni brassée.
- **Lecture** : la différence entre identités est du même ordre que celle entre DIRECTOR v0.26 et l'origine (quasi inaudible), mais ici elle est portée par des indices spatiaux réels (position, profondeur, largeur, réverb), pas par un simple gain.

## 5. Anciens modes vs SMART (même banc)

| Paire | Résidu égalisé moyen | Min…max | ≤ −5,5 dB sur | Tram. voix > 1 dB |
|---|---|---|---|---|
| `3d\|director` | −8,7 dB | −28,1…−5,4 | 13/14 | 61,3 % |
| `atmos_360\|cinematic` | −2,9 dB | −9,1…−0,2 | 2/14 | 93,2 % |
| `4d\|dreamscape` | −5,5 dB | −8,4…−1,7 | 6/14 | 99,5 % |
| `8d\|dreamscape` | −4,3 dB | −6,5…−0,7 | 3/14 | 99,8 % |
| `original\|director` | +1,0 dB | −17,8…+4,5 | 1/14 | 13,6 % |
| `original\|cinematic` | +1,7 dB | −8,7…+4,5 | 1/14 | 15,8 % |
| `original\|dreamscape` | +1,8 dB | −7,5…+4,4 | 1/14 | 32,7 % |

- **SMART v0.27 modifie réellement le signal** par rapport à l'origine (résidu brut moyen +0,9 / +1,7 / +1,7 dB ; trames > 1 dB : 3,1 / 9,5 / 5,1 %), tout en restant **plus proche de l'original que les anciens modes** (pas de baisse de niveau, pas de rotation de tout le mix).
- **Différence de nature avec 4D/8D** : les anciens modes déplacent le mix entier (voix > 1 dB sur 99,5–99,8 % des trames vs 4D/8D) ; DREAMSCAPE laisse la voix cohérente sur ~67 % des trames (32,7 % > 1 dB) tout en produisant **plus d'indices binauraux** sur la bande aiguë (ITD jusqu'à 299 µs, 4D/8D : rotation mécanique du mix à 0,11–0,18 Hz).
- **Exception** : `orchestra_crescendo` (source mono synthétique, peak trim) — `original|director` −17,8 dB : DIRECTOR y est proche de l'origine ; c'est le seul matériau où DIRECTOR est presque transparent, les deux autres modes y restent à −8,7 / −7,5 dB.
- **3D** est le seul ancien mode proche de DIRECTOR (−8,7 dB) : les deux sont statiques et naturels ; DIRECTOR ajoute la pièce et le remplacement du sec.

## 6. Critères perceptifs — ce qui est mesuré, ce qui ne l'est pas

| Question de la mission | Ce que le banc établit | Statut perceptif |
|---|---|---|
| Peut-on percevoir une scène spatiale ? | Indices présents sur **tout le hors-basses** (SpatialUnit ILD/ITD/ombre de tête, largeur 0,42–0,88, réverb −25…−9 dB, sec résiduel 0–0,25) | **Non vérifié à l'écoute** |
| La profondeur est-elle perceptible ? | Distance 0,24–0,60 (atténuation + absorption de l'air), 7 réflexions Immersive, réverbération en dB | **Non vérifié à l'écoute** |
| Les positions sont-elles identifiables ? | Azimut corps 0,05–0,28 (CINE) / 0,24–0,72 (DREAM), ITD 14–299 µs | **Non vérifié** (modèle HRTF-lite, pas de HRTF mesurée) |
| Les déplacements sont-ils audibles ? | CINEMATIC ±0,28/0,63 azimut à 0,045 Hz ; DREAMSCAPE ITD ±196/299 µs, trajectoires non répétitives, croisement de zéro vérifié ; balayage d'équilibre 8,4 / 9,6 dB vs 6,3 (DIR) vs 5,2 (origine) | **Non vérifié** |
| Les trois modes ont-ils des identités distinctes ? | Résidus −12,3 / −10,7 / −9,5 dB, trames > 1 dB 2,9–4,1 %, 14/14, 14/14, 13/14 ≤ −5,5 dB ; ITD 0 / 0–205 / 32–299 µs ; azimut 0 / 0,05–0,28 / 0,24–0,72 | **Distincts en mesure** ; à confirmer à l'écoute |
| La voix peut-elle bouger naturellement ? | Oui : azimut 0,05–0,28 (CINE), 0,24–0,72 (DREAM), ITD 14–196 µs corps, jamais coupée, Δ voix ≥ −0,18 dB | **Non vérifié** |
| Les basses sont-elles traitées indépendamment ? | Oui : sub 20–100 Hz −0,83…+0,02 dB, écart entre modes ≤ 0,04 dB, voie séparée hors rider/trim | **Mesuré** |
| Le résultat reste-t-il musical et agréable ? | |ΔRMS| ≤ 1,12 dB, corr. ≥ 0,02, crête ≤ −0,26 dBFS, TP ≤ +0,11 dBTP, veto ≤ 5,9 %, pas de clipping | **Non vérifié à l'écoute** |
| Supérieur à une simple hausse de largeur ? | CINEMATIC et DREAMSCAPE ajoutent azimut/ITD/réverb que la « largeur seule » n'a pas (cf. v0.26 : `width_only` az 0) ; DIRECTOR est statique par choix | **Non vérifié à l'écoute** |

### Protocole d'écoute utilisateur (Fichiers WAV fournis)

22 WAV 16 bits/24 kHz, 10 s, même niveau source, dans [docs/measurements/v027/wav/](measurements/v027/wav/) : `pop_voice_stereo_*` et `calm_piano_*` × 11 configs (`original`, `3d`, `4d`, `8d`, `16d`, `atmos_360`, `reverb_room`, `binaural`, `director`, `cinematic`, `dreamscape`).

1. Écouter au casque, volume modéré constant, dans un ordre aléatoire sans regarder le nom (renommer A…K).
2. Pour chaque extrait : noter de 1 à 5 (scène perçue, profondeur, positions, mouvement, naturel, fatigue) ; puis répondre aux 9 questions du tableau ci-dessus.
3. Comparer `director` / `cinematic` / `dreamscape` à niveau perçu égal, puis à `original`, `4d`, `8d`, `atmos_360`, `reverb_room`.
4. Reporter les commentaires par mode ; critère de réussite proposé : les 3 SMART sont distingués entre eux ≥ 80 % du temps et jugés « spatialisation perceptible » ≥ 3/5, sans gêne ni fatigue.

### 7.3 Morceaux de référence utilisateur — **non testés**

« Hikaru Nara » (Goose house) et « I Really Want to Stay at Your House » (Rosa Walton / Hallie Coggins) **ne sont pas disponibles dans l'environnement de développement et n'ont pas été testés**. Substituts utilisés : `pop_voice_stereo`, `piano_ballad_voice`, `voice_choir` (voix), `orchestra_crescendo`, `epic_orchestra` (orchestre), `calm_piano` (acoustique), `electro_dance`, `electronic_dense`, `wide_stereo_electronic` (électronique), `narrow_mono` (centré), `wide_decay_stereo` (large).

**Protocole prévu pour la validation utilisateur sur ces deux morceaux :**
1. Extraire 3 segments de 30 s par morceau (intro/calme, couplet ou montée, refrain/climax), WAV 44,1/48 kHz stéréo, même fichier source pour toutes les conditions.
2. Générer pour chaque segment : `original`, `4d`, `8d`, `atmos_360`, `reverb_room`, `director`, `cinematic`, `dreamscape` (mode réel de l'application, sortie enregistrée ou comparaison A/B à l'écoute dans le lecteur avec niveaux égalisés par RMS sur 5 s).
3. Écoute à l'aveugle, ordre aléatoire, casque et haut-parleurs, volume constant ; grille : scène, profondeur, position de la voix, mouvement de la voix, mouvement perçu, naturel, envie de réécouter (1–5) + commentaire libre.
4. Vérifier spécifiquement : (a) DREAMSCAPE ne « gonfle » pas les basses (sub 20–100 Hz, mesurer au besoin avec un analyseur) ; (b) la voix bouge modérément mais reste intelligible ; (c) CINEMATIC est clairement plus immersif que DIRECTOR sans être artificiel ; (d) DIRECTOR reste naturel.
5. Consigner les résultats (date, appareil, casque, version installée `0.27.0-alpha01`) ; aucune conclusion ne sera publiée avant ces retours.

## 7. Limites

- Banc JVM 24 kHz hors ligne, VM partagée (temps de rendu variables) ; pas de mesure de latence Bluetooth, de mémoire ou de CPU sur appareil.
- True-peak estimé (Hermite ×4) ; pas de mesure ITU BS.1770.
- Les résidus « original|mode » ne sont pas compensés en retard pour les modes passant par le limiteur : ils servent d'ordre de grandeur, pas de mesure fine.
- 14 matériaux ne couvrent pas la diversité des morceaux réels ; les chansons de référence de l'utilisateur manquent.
- Aucune écoute humaine : **la perception reste à valider** (protocole ci-dessus).
