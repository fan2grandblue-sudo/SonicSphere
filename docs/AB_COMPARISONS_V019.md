# Comparaisons A/B mesurées — v0.19.0-alpha01

**Nature :** mesures numériques JVM (`V019AbComparisonTest`), **pas une écoute réelle**. Cinq extraits **synthétisés originaux** (aucun enregistrement tiers) de 6 s : `vocal_dense` (chant synthétique + nappe), `electronic` (basses/percussions synthétiques), `acoustic` (cordes pincées + médiums), `calm` (nappe douce), `transitions` (3 ruptures forte énergie → silence). Graine fixe, 48 kHz, stéréo.

**Méthode :** chaque extrait passe dans le vrai `SignalAnalyzer`, le vrai `LocalMusicAnalyzer` (repli local, sans modèle) → `SoundDirectionEngine` → `SmartImmersiveSystem` → `EngineCore` → `AtmosphereMixer`. Même signal d'entrée, même alignement et mêmes instants d'événements pour les 3 styles. Deux mesures sont données : sortie **brute** (niveau réel avec le lit) et sortie **égalisée RMS** sur la source pour comparer à volume perçu égal. La colonne « headroom » est la marge du pic brut sous 0 dBFS. Le CSV source est `app/build/reports/v019_ab/ab_measurements.csv` (régénéré par le test).

## Résultats (extraits)

| Extrait | Style | Pic brut (dBFS) | RMS brute (dBFS) | Pic égalisé RMS (dBFS) | Headroom (dB) | Centroïde source → sortie (Hz) | Couches | Événements | Textures actives |
|---|---|---:|---:|---:|---:|---|---:|---|---|
| vocal_dense | SOURCE | −1,5 | −12,6 | — | 1,5 | 531 | — | — | — |
| vocal_dense | DIRECTOR | −1,4 | −12,6 | −1,4 | 1,2 | 531 → 564 | 1 | 0 | air_sheen |
| vocal_dense | CINEMATIC | −0,6 | −12,4 | −0,7 | 0,4 | 531 → 500 | 2 | 1 : CINEMATIC_SWELL | deep_brass + cinema_strings |
| vocal_dense | DREAMSCAPE | −0,7 | −12,6 | −0,8 | 0,6 | 531 → 559 | 3 | 1 : ORGANIC_BLOOM | crystal_chimes + organic_breath + ethereal_choir |
| electronic | SOURCE | −1,3 | −14,0 | — | 1,3 | 105 | — | — | — |
| electronic | DIRECTOR | −1,2 | −14,0 | −1,2 | 1,0 | 105 → 132 | 1 | 0 | air_sheen |
| electronic | CINEMATIC | −0,4 | −12,7 | −1,7 | 0,2 | 105 → 98 | 2 | 1 : CINEMATIC_SWELL | deep_brass + cinema_strings |
| electronic | DREAMSCAPE | −1,0 | −14,0 | −1,1 | 0,9 | 105 → 138 | 3 | 1 : ORGANIC_BLOOM | crystal_chimes + organic_breath + night_haze |
| acoustic | SOURCE | −2,9 | −14,1 | — | 2,9 | 292 | — | — | — |
| acoustic | DIRECTOR | −2,7 | −14,1 | −2,8 | 2,6 | 292 → 320 | 1 | 0 | air_sheen |
| acoustic | CINEMATIC | −1,7 | −13,7 | −2,1 | 1,6 | 292 → 273 | 2 | 1 : CINEMATIC_SWELL | cinema_strings + sub_drone |
| acoustic | DREAMSCAPE | −2,5 | −14,1 | −2,6 | 2,4 | 292 → 295 | 3 | 1 : ORGANIC_BLOOM | organic_breath + ethereal_choir + night_haze |
| calm | SOURCE | −8,4 | −17,4 | — | 8,4 | 147 | — | — | — |
| calm | DIRECTOR | −7,8 | −17,4 | −7,8 | 7,6 | 147 → 203 | 1 | 0 | air_sheen |
| calm | CINEMATIC | −5,8 | −16,2 | −7,0 | 5,7 | 147 → 136 | 2 | 1 : CINEMATIC_SWELL | sub_drone + distant_choir |
| calm | DREAMSCAPE | −6,5 | −17,3 | −6,6 | 6,4 | 147 → 183 | 3 | 1 : ORGANIC_BLOOM | organic_breath + ethereal_choir + crystal_chimes |
| transitions | SOURCE | −1,1 | −14,2 | — | 1,1 | 209 | — | — | — |
| transitions | DIRECTOR | −0,7 | −14,1 | −0,8 | 0,6 | 209 → 207 | 1 | 0 | sub_drone |
| transitions | CINEMATIC | −0,1 | −13,5 | −0,8 | 0,0 | 209 → 196 | 2 | 2 : SOFT_IMPACT (dernier) | cinema_strings + sub_drone |
| transitions | DREAMSCAPE | −1,3 | −14,1 | −1,4 | 1,2 | 209 → 240 | 3 | 2 : DREAM_SWEEP (dernier) | organic_breath + crystal_chimes + ethereal_choir |

## Lecture des écarts

- **Présence :** le lit Cinematic est mesuré à −24,1 dBFS RMS (musique témoin 0,85 FS) contre −38,7 dBFS pour Director et −27,2 dBFS pour Dreamscape, dans le test de rendu dédié (`V019SmartImmersiveTest`). Cinematic est donc ≈ 14,6 dB au-dessus de Director et 3,1 dB au-dessus de Dreamscape ; Dreamscape reste distinct (matière cristalline/aérée au lieu des cordes/cuivres).
- **Timbre :** les extraits sombres (`electronic`, `acoustic`, `calm`, `transitions`) sont **assombris** par Cinematic (−36,5 Hz pour `calm`, −77 Hz pour `transitions`) et **éclaircis** par Dreamscape (+64 Hz pour `transitions`, +33 Hz pour `electronic`) ; Director reste très proche de la source (+13 à +56 Hz), avec seulement un voile d'air. Sur `vocal_dense`, Cinematic baisse le centroïde (cordes/cuivres) et Dreamscape le remonte légèrement (cristaux).
- **Événements :** 0 en Director ; 1 événement de fondu/montée en Cinematic et 1 événement organique en Dreamscape sur les extraits calmes ou denses ; 2 événements sur l'extrait à fortes transitions (impact doux puis accent Cinematic ; balayage onirique en Dreamscape). Aucun événement n'est déclenché sans événement musical.
- **Crêtes :** sur 15 rendus, aucun dépassement de 0 dBFS. Le pire cas est `transitions` + CINEMATIC : pic brut −0,1 dBFS, headroom 0,0 dB, limiteur doux actif ; le garde-fou `EngineCore` borne la sortie à 0,985 FS.
- **Équilibre :** les lits sont centrés (voir `V019SmartImmersiveTest` : biais plein cycle −0,006 / −0,114 / +0,086 dB ; mouvement Dreamscape à énergie symétrique).

## Ce que ce banc ne prouve pas

Le rendu synthétique peut différer d'un morceau réel (mixage, voix, compression, réverbération). La pertinence musicale des choix, le naturel des événements, la sensation d'espace, la distinction perçue des styles et le confort à long terme **exigent une écoute réelle** (protocole `docs/TEST_PROTOCOL_V019.md`). Aucune conclusion esthétique n'est tirée de ces chiffres.
