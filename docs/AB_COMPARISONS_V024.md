# Comparaisons A/B — Sonic Sphere v0.24.0-alpha01

**Date :** 28 décembre 2026 (UTC) · **Branche :** `v0.24.0-alpha01` · **Périmètre :** banc reproductible `V024AbComparisonTest` (JVM, hors temps réel, 24 kHz).
**Sorties brutes :** [docs/measurements/v024/](measurements/v024/README.md) (`ab_summary.csv` 90 lignes, `ab_events.csv` 398 cues, `ab_detections.csv` 480 détections, `profile_analysis.csv` 15 lignes, 47 WAV dans `wav/`).

> **Aucune écoute réelle n'a été faite pour ce rapport.** Tous les chiffres viennent du banc JVM hors ligne (blocs de 256 échantillons, ticks de contrôle de 64 ms, PCM 24 kHz). Le true-peak est **estimé** (interpolation de Hermite 4×). Le morceau « I Really Want to Stay at Your House » n'est pas disponible : il est remplacé par le scénario synthétique `electronic_voice_bass` (battement électro + basse sub + nappe + lead « voix »). **Aucun Pixel 6a / Android 16, aucun test instrumenté, aucun émulateur.**
> Les chiffres v0.23 restent dans [AB_COMPARISONS_V023.md](AB_COMPARISONS_V023.md) pour comparaison.

## 1. Configurations comparées (6 × 15 matériaux = 90 rendus)

| Config (`config`) | Ce qui est actif |
|---|---|
| `original` | PCM d'entrée inchangé (référence) |
| `director` | SMART Immersive **DIRECTOR** = chemin de référence v0.22 (`AtmosphereMixer`, aucun cue de scène, aucun étage spatial v0.24) |
| `cinematic_spatial_on` | **CINÉMATIQUE** + `SpatialStageV024`, gain spatial demandé × 0,92 |
| `cinematic_spatial_off` | **CINÉMATIQUE** + `SpatialStageV024` avec `spatialGain = 0` (panner neutre, envoi/réverbération inchangés) |
| `dreamscape_spatial_on` | **DREAMSCAPE** + `SpatialStageV024`, gain spatial demandé × 1,0 |
| `dreamscape_spatial_off` | **DREAMSCAPE** + `SpatialStageV024` avec `spatialGain = 0` |

Chaque run traverse le vrai chemin audio : `EngineCore` (limiteur, duck, mélange du bus) + `SmartEngine` (analyse, profil, détecteur v0.23, directeur v0.24) + `SpatialStageV024`. Pour les configs ON, le banc rend aussi chaque cue **isolé** (bus seul, musique muette) pour mesurer son équilibre L/R, son énergie latérale et son enchaînement temporel, et calcule la différence **ON − OFF** sur la sortie complète (musique + bus).

## 2. Matériaux

- **7 scénarios synthétiques à vérité terrain** : `build_drop` (16 s), `break_resume` (18 s), `cuts` (12 s, 7 coupes), `calm` (34 s), `electronic_voice_bass` (18 s, substitut de la chanson commerciale), `rock` (16 s, guitares saturées + batterie), `orchestral_build` (22 s).
- **8 extraits réels libres** (24 kHz, 12 s, crédits dans [docs/measurements/v021/manifest.json](measurements/v021/manifest.json)) : `calm_piano`, `melancholic_nocturne`, `epic_orchestra`, `dynamic_orchestra`, `voice_choir`, `electronic_dense`, `wide_stereo_electronic`, `wide_decay_stereo`.

## 3. Profils musicaux détectés (`profile_analysis.csv`)

| Matériau | Profil attendu | Profil élu | Confiance | Bascule(s) | Note |
|---|---|---|---|---|---|
| `build_drop` | ELECTRONIC_DENSE / EA / ORCH / UNKNOWN | `ELECTRONIC_DENSE` | 1,00 | 2 | | 
| `break_resume` | ORCH / ED / EA / UNKNOWN | `ELECTRONIC_DENSE` | 1,00 | 3 | |
| `cuts` | ED / ELECTRONIC_VOCAL / EA | `ELECTRONIC_VOCAL` | 1,00 | 1 | ancre de voix |
| `calm` | ACOUSTIC_CALM / MEL / AMB / ORCH | `ORCHESTRAL` | 1,00 | 0 | |
| `electronic_voice_bass` | ELECTRONIC_VOCAL / ED | `ELECTRONIC_DENSE` | 1,00 | 0 | **voix retenue par `VOICE_IN`** (l'ancre spectrale seule ne se déclenche pas : sub 0,82) |
| `rock` | ROCK | `ROCK` | 0,68 | 0 | |
| `orchestral_build` | ORCHESTRAL | `ORCHESTRAL` | 1,00 | 0 | |
| `calm_piano` | ACOUSTIC_CALM / MEL | `ACOUSTIC_CALM` | 0,57 | 2 | |
| `melancholic_nocturne` | MEL / AC / ORCH | `MELANCHOLIC` | 0,61 | 5 | |
| `epic_orchestra` | ORCHESTRAL | `ORCHESTRAL` | 0,90 | 0 | |
| `dynamic_orchestra` | ORCHESTRAL | `ORCHESTRAL` | 1,00 | 3 | |
| `voice_choir` | ORCHESTRAL | `ORCHESTRAL` | 0,96 | 3 | |
| `electronic_dense` | ED / EV / EA | `ELECTRONIC_VOCAL` | 1,00 | 3 | ancre de voix |
| `wide_stereo_electronic` | ED / EV / EA | `ELECTRONIC_DENSE` | 0,79 | 0 | |
| `wide_decay_stereo` | AMB / AC / ORCH / MEL | `AMBIENT` | 1,00 | 1 | |

**15/15 matériaux dans la famille acceptée.** Limites honnêtes : les bascules (1 à 5) montrent qu'un morceau réel peut traverser plusieurs profils en 12–18 s ; la confiance reste basse sur `calm_piano` (0,57) et `melancholic_nocturne` (0,61) ; `calm` (nappe/notes très douces) est lu `ORCHESTRAL` (la famille « acoustique » n'est pas distinguée finement). L'heuristique est calée sur ces 15 matériaux : d'autres morceaux peuvent être mal classés.

## 4. Résultats par matériau — CINÉMATIQUE et DREAMSCAPE, spatialisation ON

Cues déclenchés, pics et énergie du bus, Δ de la sortie par rapport à la source, télémétrie spatiale agrégée (sur toute la sortie), durée de queue, cloches/mélodies sous voix.

| Matériau | Style | Nb cues | Refus | Pic bus (dBFS) | Énergie bus (%) | Δ RMS (dB) | Δ balance (dB) | Énergie spatiale (%) | ILD max (dB) | Balayage pan. | Excursion | Balayage cue isolé max (dB) | Cloches | Mélod. sous voix |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| `build_drop` | CINÉ | 3 | 8 | −11,51 | 6,60 | +0,30 | −0,16 | 20,99 | 41,16 | 1,831 | 0,915 | 2,70 | 0 | 0 |
| `build_drop` | DREAM | 5 | 16 | −10,60 | 5,74 | +0,25 | −0,07 | 20,11 | 27,51 | 1,890 | 0,989 | 4,08 | 0 | 0 |
| `break_resume` | CINÉ | 9 | 6 | −10,20 | 8,12 | +0,33 | −0,14 | 19,87 | 24,75 | 1,831 | 0,915 | 8,51 | 0 | 0 |
| `break_resume` | DREAM | 9 | 2 | −10,70 | 7,71 | +0,46 | −0,20 | 17,46 | 28,25 | 1,906 | 0,995 | 4,90 | 3 | 0 |
| `cuts` | CINÉ | 6 | 1 | −8,33 | 9,70 | +0,43 | +0,19 | 21,87 | 24,75 | 1,831 | 0,915 | 10,09 | 0 | 0 |
| `cuts` | DREAM | 12 | 8 | −8,41 | 9,29 | +0,42 | +0,16 | 19,05 | 32,92 | 1,990 | 0,995 | 5,71 | 1* | 0 |
| `calm` | CINÉ | **0** | 0 | **−240** | 0 | 0,00 | 0,00 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| `calm` | DREAM | 13 | 4 | −13,94 | 16,93 | +0,80 | −0,37 | 19,02 | 27,95 | 1,990 | 0,995 | 7,66 | 3 | 0 |
| `electronic_voice_bass` | CINÉ | 6 | 6 | −8,95 | 3,46 | +0,12 | −0,02 | 15,48 | 24,01 | 1,831 | 0,915 | 10,15 | **0** | **0** |
| `electronic_voice_bass` | DREAM | 9 | 10 | −9,28 | 4,95 | +0,17 | +0,05 | 20,23 | 24,74 | 1,890 | 0,985 | 2,06 | **0** | **0** |
| `rock` | CINÉ | 10 | 14 | −9,75 | 3,42 | +0,15 | +0,03 | 20,79 | 27,92 | 1,831 | 0,915 | 13,21 | **0** | 0 |
| `rock` | DREAM | 6 | 19 | −13,38 | 1,12 | +0,05 | −0,01 | 18,75 | 25,18 | 1,705 | 0,973 | 1,60 | **0** | 0 |
| `orchestral_build` | CINÉ | 5 | 3 | −10,82 | 5,20 | +0,24 | 0,00 | 15,82 | 21,41 | 1,739 | 0,870 | 3,27 | 0 | 0 |
| `orchestral_build` | DREAM | 14 | 1 | −9,41 | 15,03 | +0,73 | −0,34 | 17,49 | 26,85 | 1,990 | 0,995 | 8,78 | 3 | 0 |
| `calm_piano` | CINÉ | 3 | 6 | −22,93 | 14,26 | +0,66 | −0,43 | 15,35 | 39,74 | 1,831 | 0,915 | 6,75 | 0 | 0 |
| `calm_piano` | DREAM | 7 | 2 | −19,93 | 16,69 | +0,81 | −0,47 | 15,11 | 26,49 | 1,586 | 0,981 | 3,86 | 2 | 0 |
| `melancholic_nocturne` | CINÉ | 11 | 9 | −9,81 | 17,44 | +0,84 | −0,32 | 12,42 | 40,09 | 1,831 | 0,915 | 6,07 | 1 | 1 |
| `melancholic_nocturne` | DREAM | 13 | 4 | −12,29 | 13,16 | +0,62 | −0,22 | 18,73 | 28,71 | 1,880 | 0,990 | 1,28 | 3 | 0 |
| `epic_orchestra` | CINÉ | 4 | 3 | −12,55 | 9,16 | +0,44 | +0,25 | 20,09 | 24,75 | 1,831 | 0,915 | 8,54 | 0 | 0 |
| `epic_orchestra` | DREAM | 5 | 3 | −12,36 | 6,24 | +0,28 | +0,09 | 20,96 | 25,99 | 1,890 | 0,992 | 2,00 | 0 | 0 |
| `dynamic_orchestra` | CINÉ | 6 | 5 | −11,54 | 5,47 | +0,26 | −0,10 | 16,96 | 24,75 | 1,831 | 0,915 | 11,81 | 0 | 0 |
| `dynamic_orchestra` | DREAM | 6 | 3 | −16,55 | 3,91 | +0,17 | 0,00 | 19,13 | 20,75 | 1,692 | 0,935 | 4,53 | 0 | 0 |
| `voice_choir` | CINÉ | 5 | 6 | −15,20 | 4,89 | +0,22 | +0,17 | 16,48 | 19,38 | 1,652 | 0,867 | 2,93 | 0 | 0 |
| `voice_choir` | DREAM | 7 | 6 | −9,51 | 4,93 | +0,22 | +0,18 | 21,32 | 26,89 | 1,990 | 0,995 | 2,50 | 0 | 0 |
| `electronic_dense` | CINÉ | 1 | 1 | −18,51 | 0,69 | −0,19 | +0,05 | 15,71 | 11,33 | 0,994 | 0,497 | 2,50 | **0** | 0 |
| `electronic_dense` | DREAM | 2 | 8 | −12,51 | 0,45 | −0,26 | 0,00 | 21,15 | 24,92 | 1,705 | 0,973 | 1,14 | **0** | 0 |
| `wide_stereo_electronic` | CINÉ | 2 | 3 | −17,42 | 0,89 | −0,17 | 0,00 | 17,42 | 34,25 | 1,739 | 0,870 | 2,45 | **0** | 0 |
| `wide_stereo_electronic` | DREAM | 4 | 2 | −8,71 | 1,60 | −0,26 | +0,04 | 24,35 | 27,37 | 1,990 | 0,995 | 11,65 | **0** | 0 |
| `wide_decay_stereo` | CINÉ | 6 | 5 | −18,86 | 0,98 | −0,05 | +0,02 | 18,10 | 34,25 | 1,739 | 0,870 | 4,62 | 0 | 1 |
| `wide_decay_stereo` | DREAM | 10 | 5 | −9,52 | 1,55 | −0,22 | +0,10 | 21,83 | 27,37 | 1,990 | 0,995 | 2,65 | 1 | 0 |

\* `cuts` / DREAM : le cue « cloche » est `orbital_resonance` déclenché à 6,21 s sur un `VOICE_IN` **avant** que le profil ne bascule à `ELECTRONIC_VOCAL` (le message du cue indique encore « Orchestral / cinématique ») ; les **coupes** elles-mêmes (événement `CUT`) ne reçoivent aucune cloche (sphères/orbites uniquement, vérifié par assertion).

### 4.1 Ce que le tableau montre

- **La spatialisation est réelle et mesurable** : sur les configs ON, l'énergie spatiale (part side de la sortie complète) atteint 12,4–24,4 % (15–21 % en médiane), l'ILD maximal 11–41 dB, le balayage de panorama télémétrique 0,74–1,99, l'excursion 0,37–0,995. Le cue isolé (musique muette) balance de 1,1 à 13,2 dB entre ses deux moitiés.
- **CINÉMATIQUE sur `calm` = 0 cue, 100 % NO_OP, bus à −240 dBFS** (silence numérique exact, aucune trace de lit continu).
- **DREAMSCAPE sur `calm`** : 13 cues sur 34 s (budget 14 / 20 s), 32,3 % de ticks en repos explicite — pas un générateur permanent.
- **Protection des identités** : DROP de `build_drop` — CINÉ : `reverse_impact` (impact contrôlé) ; DREAM : scène « pierre dans l'eau » (WATER_DROP au centre, `reverse_impact` banni, `sub_drop`/`cinematic_impact` absents car basses chargées). Les cues DROP CINÉ et DREAM sont **disjoints**.
- **Protection voix/basses** : sur `electronic_voice_bass`, 0 cloche, 0 son `SUB`/`BASS`, 0 note mélodique sous voix ; la bande vocale de la sortie reste dans ±0,2 dB de la source (CINÉ −0,03 dB, DREAM +0,15 dB ; assertion du banc ≤ 0,5 dB) (voir `delta_voice_band_db` de `electronic_voice_bass` dans `ab_summary.csv` ; toutes configs ON : −0,55…+1,24 dB, le +1,24 venant d'un extrait orchestral sans voix). La voix est retenue par l'événement `VOICE_IN` (l'ancre spectrale seule ne se déclenche pas sur ce mix à 82 % de sub).
- **Anti-répétition** : `same_sound_within_2s = 0` sur les 90 configurations (aucun même son deux fois en moins de 2 s).
- **Musique intacte** : Δ RMS de la sortie vs source **−0,26…+0,84 dB** (ON), Δ balance **−0,47…+0,25 dB**, vrai-peak estimé ≤ +0,22 dBTP, réduction du limiteur ≤ 0,26 dB (sur les morceaux source déjà à 0 dBFS), duck max 1,27 dB (CINÉ) / 2,47 dB (DREAM). Aucune coupure : `zero_run_ms` max 18,6 ms (silences internes de la musique, identiques dans la source).
- **DIRECTOR** : 0 cue, 0 refus, bus 0–3,53 % d'énergie (lit d'ambiance v0.22 discret), Δ RMS −0,14…+0,33 dB, Δ balance ≤ 0,16 dB.
- **`original`** : Δ RMS −0,14 dB au pire (`electronic_dense`, source à 0,00 dBFS : le limiteur de protection agit 49,6 % du temps, 0,26 dB max) ; c'est le seul écart.

### 4.2 Spatialisation ON vs OFF (même style, même scène, seul le gain spatial change)

| Config | Cues | Δ différence ON−OFF (énergie, dB) | Δ balance ON−OFF (dB) | Corrélation sortie ON/OFF |
|---|---|---|---|---|
| CINÉMATIQUE (15 matériaux) | 77 | −232,9 (calme, sorties identiques) … −13,05 | 0,00…0,10 | 0,975–1,000 |
| DREAMSCAPE (15 matériaux) | 122 | −24,8…−13,3 | −0,07…+0,13 | 0,977–0,998 |

- Avec `spatialGain = 0`, la sortie ON et la sortie OFF sont identiques quand aucun cue n'est joué (calme) ; dès qu'un cue joue, la sortie diffère réellement (corrélation < 0,999, différence jusqu'à −13 dB sous l'original), et **OFF ne bouge pas** : la variation de balance ON−OFF reste ≤ 0,13 dB.
- Sur le cue isolé, **OFF** garde le son immobile (|balayage| ≤ 5,3 dB, dû au contenu stéréo propre du son), **ON** le déplace (balayage fenêtré 3,0–24,0 dB sur les 14 mouvements de `spatial_movements.csv`).

### 4.3 Vérité terrain et détections

| Scénario | Vérité | Détection | Écart |
|---|---|---|---|
| `build_drop` | RISE [2–10] s, DROP [10,0–10,8] s | Montée @ 4,16 s, DROP @ 10,24 s (latence 128 ms) | RISE +3504 ms, DROP **+240 ms** |
| `break_resume` | BREAK [8,5–11] s, RESUME [14–15] s | BREAK @ 9,41 s (latence 704 ms), RESUME @ 14,46 s | BREAK +908 ms, RESUME **+464 ms** |
| `cuts` | 7 coupes (1,5 → 10,5 s) | **6/7** (3,26 → 10,75 s, latence 128–256 ms) | 1re coupe manquée (1,5 s) |
| `orchestral_build` | RISE [2,5–14] s, DROP [14,0–14,9] s | RISE @ 4,61 s ; pas de DROP (Transition @ 14,59 s) | DROP final non détecté |
| `electronic_voice_bass`, `rock`, `calm` | aucun événement imposé | voir `ab_detections.csv` | faux positifs possibles (accents, largeur, fin de phrase) |

**11 événements de vérité sur 13** sont détectés dans leur fenêtre. Latences du détecteur (toutes détections, 480 lignes) : DROP 128–896 ms, BREAK 704–832 ms, RESUME 64 ms, CUT 64–960 ms, RISE 640–1024 ms, accents/transitions/voix 50 ms. Latence de déclenchement des cues (file) : **20–60 ms** (≤ 1 tick).

Faux positifs notables sur extraits réels : `calm_piano` (CINÉ) reçoit une Montée et un Impact (3 cues, 14,3 % d'énergie du bus) ; `wide_decay_stereo` (DREAM) 10 cues ; `melancholic_nocturne` 11–13 cues (17,4 % d'énergie du bus en CINÉ). Le détecteur v0.23 reste sensible aux pianos très doux ; la sélection contextuelle évite les sons incohérents mais **pas** le déclenchement lui-même.

### 4.4 Ce que ces chiffres ne démontrent pas

- Que le rendu est **perceptible à l'oreille** : aucune écoute n'a eu lieu. Les mesures prouvent que les échantillons changent, que le balayage L/R existe, que le panner applique ILD/ITD/ombre/élévation et que la sortie ON diffère de OFF — pas que l'effet « tourne autour de la tête » subjectivement.
- Que la sélection est **artistiquement juste** sur d'autres morceaux que ces 15 matériaux (heuristique locale, 59 sons, 8 profils ; les confiances 0,57–0,68 sont faibles).
- Que le comportement temps réel sur Pixel 6a est tenu (mesures JVM sur VM partagée ; voir [PERFORMANCE_V024.md](PERFORMANCE_V024.md)).
- Que le scénario `electronic_voice_bass` se comporte comme la chanson commerciale (substitut synthétique explicite).

## 5. Assertions du banc qui verrouillent ces résultats

`V024AbComparisonTest` vérifie, pour chaque matériau × config : identité DIRECTOR (0 cue), invariants de file (`rendered == triggered`, `triggered + pending_end == scheduled`), `cues_dropped ≤ 2` (0 mesuré partout), polyphonie bornée, aucune répétition (même son + même mouvement < 2,5 s), refus expliqués, protection voix/basses/cloches, profil accepté, spatialisation ON≠OFF et OFF immobile, pics de bus bornés, limiteur non détourné (stage ≤ source + 5 points), cohérence scènes/vérité terrain (DROP CINÉ vs DREAM, BREAK/RESUME, CUT whoosh alternés / sphères DREAM, RISE, calm CINÉ = 0 cue, calm DREAM ≤ 15 cues), et le contenu de `ab_summary.csv` (spot-checks).
