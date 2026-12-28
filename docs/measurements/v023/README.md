# Mesures v0.23 — banc A/B SMART Cinematic Director

Données brutes produites par le test JVM **`V023AbComparisonTest`** (`app/src/test/java/com/sonicsphere/core/stage/V023AbComparisonTest.kt`), **hors temps réel**, au format 24 kHz / stéréo / PCM 16 bits (comme le banc v0.21). Elles servent à **écouter** et à **mesurer** : original, DIRECTOR (référence v0.22), CINEMATIC, DREAMSCAPE, preset spatial seul, SMART combiné au preset, et bus d'effets isolé.

> **Aucune écoute réelle n'a été faite** ; aucun test Pixel 6a / Android 16, instrumenté ou émulateur n'a été exécuté pour la v0.23. Le protocole d'écoute à réaliser est dans [`docs/TEST_PROTOCOL_V023.md`](../../TEST_PROTOCOL_V023.md). Les chiffres ci-dessous ne prouvent ni l'audibilité ni l'agrément d'un son.

## Contenu du dossier

| Élément | Contenu |
|---|---|
| `ab_summary.csv` | **72 lignes** de données (73 avec l'en-tête), **41 colonnes** : 4 scénarios synthétiques × 6 configurations (`kind=scenario`) + 8 extraits réels libres × 6 configurations (`kind=real_excerpt`). |
| `ab_events.csv` | **198 lignes** (199 avec l'en-tête), **23 colonnes** : une ligne par cue **planifié** par le directeur (CINEMATIC, DREAMSCAPE, combined) avec son événement d'origine, son temps de déclenchement, son identifiant, son mouvement et la mesure du cue dans le bus isolé. |
| `wav/` | **38 extraits de 4 s** (24 kHz, stéréo, PCM 16 bits, **384 044 octets** chacun, **~14 Mo** au total) : `sc_<scénario>_source.wav`, `sc_<scénario>_<config>.wav`, `sc_<scénario>_bus_<cinematic|dreamscape>.wav` (4 scénarios × 8 fichiers = 32) + `excerpt_calm_piano_<config>.wav` (6). |

Les **WAV complets** (16–20 s) ne sont **pas versionnés** : le banc les écrit à chaque exécution dans `app/build/reports/v023_ab/wav/` (84 fichiers : `scenario_<scénario>_*.wav` et `excerpt_<extrait>_<config>.wav` pour les 8 extraits réels de 12 s).

### Configurations (`config`)

| `config` | Style / chemin | Rôle |
|---|---|---|
| `original` | aucun traitement (PCM de référence) | référence intacte |
| `director` | `AtmosphereStyle.DIRECTOR` — lit `AtmosphereMixer` v0.22 | référence v0.22, aucun cue de scène |
| `cinematic` | `AtmosphereStyle.CINEMATIC` — `CinematicStageSystem` + `SpatialStageV023` | identité cinématographique |
| `dreamscape` | `AtmosphereStyle.DREAMSCAPE` — `CinematicStageSystem` + `SpatialStageV023` | identité onirique (scènes + repos) |
| `preset_spatial` | preset `ORBIT_4D` seul (couche spatiale brute, sans SMART) | référence du traitement spatial |
| `combined` | CINEMATIC + même preset `ORBIT_4D` | vérifie que SMART n'ajoute pas de dérive au preset |

Dans `wav/`, la source des scénarios s'appelle `sc_<scénario>_source.wav` (colonne `original` du CSV) ; pour l'extrait réel, c'est `excerpt_calm_piano_original.wav`.

### Scénarios à vérité terrain

| `item` | Durée | Vérité terrain (`truth`) |
|---|---|---|
| `build_drop` | 16 s | `RISE@[2.00-10.00]s` (montée), `DROP@[10.00-10.80]s` (kick percussif à 10,0 s, +9 dB) |
| `break_resume` | 18 s | `BREAK@[8.50-11.00]s` (chute d'énergie, musique toujours présente), `RESUME@[14.00-15.00]s` (retour percussions + basse à 14,0 s) |
| `cuts` | 12 s | 7 blocs alternés clair / feutré, frontières à 1,5 · 3,0 · 4,5 · 6,0 · 7,5 · 9,0 · 10,5 s (coupe vers le bloc clair / vers le bloc feutré) |
| `calm` | 16 s | aucun événement structurel attendu |

Extraits réels (`kind=real_excerpt`, 12 s chacun, sources libres Wikimedia Commons du banc v0.21, licences dans `app/src/test/resources/v021/manifest.json` et `docs/OPEN_SOURCE_V021.md`) : `calm_piano`, `melancholic_nocturne`, `epic_orchestra`, `dynamic_orchestra`, `voice_choir`, `electronic_dense`, `wide_stereo_electronic`, `wide_decay_stereo`. Le détail (titre, auteur, licence) est dans la colonne `notes`.

## Colonnes de `ab_summary.csv`

| Colonne | Unité / définition |
|---|---|
| `item`, `kind`, `config`, `style` | identifiant du matériau ; `scenario` ou `real_excerpt` ; configuration ; `CINEMATIC` / `DREAMSCAPE` / `DIRECTOR` / `SOURCE` / `PRESET_ORBIT_4D` |
| `duration_s` | durée du matériau (s) : 12, 16 ou 18 s |
| `src_rms_dbfs`, `src_peak_dbfs` | RMS et crête d'échantillon de la source (dBFS) |
| `src_balance_db` | balance de la source : 20·log10(RMS gauche / RMS droite) (dB) |
| `src_width_db` | largeur side/mid de la source : 20·log10(RMS(side) / RMS(mid)) (dB) |
| `out_rms_dbfs`, `out_peak_dbfs` | RMS et crête d'échantillon de la sortie (dBFS) |
| `true_peak_est_dbtp` | true-peak **estimé** par interpolation de Hermite 4× (dBTP) — pas un mètre ITU-R BS.1770 |
| `out_balance_db`, `out_width_db`, `out_corr` | balance (dB), largeur side/mid (dB) et corrélation L/R de la sortie |
| `delta_rms_db` | RMS sortie − RMS source (dB) |
| `bus_peak_dbfs`, `bus_rms_dbfs` | crête et RMS du **bus d'effets isolé** (rendu séparé, musique muette à la sortie ; mêmes analyse et déclenchements) — −120 dBFS = silence numérique |
| `bus_energy_pct` | énergie du bus / énergie de la sortie totale × 100 (%) |
| `bus_active_pct` | % des blocs de 10,67 ms où le pic du bus isolé dépasse −60 dBFS (0,001) |
| `duck_max_db` | réduction maximale appliquée à la musique par le bus (dB) |
| `limiter_max_gr_db` | réduction maximale du limiteur de sécurité du moteur (dB) |
| `limiter_active_pct` | % de blocs moteur où le limiteur réduit de plus de 0,05 dB |
| `max_sample_jump` | plus grand écart |x[n] − x[n−1]| de la sortie (FS) — indice de discontinuité |
| `zero_run_ms` | plus longue plage de silence numérique (< 1e-6) de la sortie (ms) |
| `render_realtime_x` | facteur temps réel JVM : durée audio traitée / (analyse + rendu mesurés au `nanoTime`) — **hors temps réel** |
| `ticks` | nombre de ticks de contrôle (64 ms en scénario, 50 ms en extrait réel) |
| `applied_pct`, `noop_pct`, `rest_pct` | % de ticks avec application (`StagePlan.appliedToAudio`), NO_OP, repos artistique |
| `scenes_started` | nombre de scènes commencées (changement d'étiquette de scène) |
| `events_detected` | événements détectés avec leur heure de première vue (`libellé@N s`) |
| `scenes` | étiquettes de scènes avec leur heure de début (`libellé@N s`) |
| `cues_scheduled`, `cues_rendered`, `cues_completed`, `cues_dropped` | cues planifiés / déclenchés dans le moteur / terminés / volés faute de voix (0 attendu) |
| `voices_peak` | nombre maximal de voix simultanées dans le bus (≤ 8) |
| `truth`, `truth_match` | vérité terrain et correspondance (`RISE:ok@4.16s(+2160ms,lat1024ms)` ou `MISS`) |
| `notes` | source / licence de l'extrait réel, ou commentaire |

## Colonnes de `ab_events.csv`

`item`, `config`, `index` (n° du cue), `triggered_ms_from_start` (instant de déclenchement dans le moteur, ms depuis le début du matériau), `scheduled_abs_ms` (instant planifié, horloge absolue), `detected_event` (événement d'origine du cue : `RISE`, `DROP`, `BREAK`, `RESUME`, `CUT`, `ACCENT`, `PHRASE_END`, `TRANSITION`, `VOICE_IN`, `NONE`…), `event_confidence` (0–1), `detector_latency_ms` (latence détecteur→plan mesurée, ms), `scene` (scène au moment du cue), `sound_id`, `sound_label`, `sound_family`, `movement_id`, `movement_label`, `gain` (0,2–1,25), `seed`, `start_s`, `end_s` (bornes du cue dans le bus, s), `measured_rms_dbfs`, `measured_peak_dbfs` (mesurés sur le bus isolé pendant le cue), `measured_balance_first_half_db`, `measured_balance_second_half_db` (balance L/R sur la 1re / 2e moitié du cue), `measured_swing_db` (amplitude du mouvement de balance perçu, dB).

Répartition des lignes : `cinematic` 55, `combined` 55, `dreamscape` 88. Événements d'origine : `BREAK` 42, `CUT` 35, `DROP` 27, `RISE` 21, `NONE` 16 (cues de scène d'ambiance), `RESUME` 13, `ACCENT` 12, `VOICE_IN` 12, `TRANSITION` 10, `PHRASE_END` 7, `WIDTH_CHANGE` 3.

## Régénérer

```bash
export JAVA_HOME=$HOME/tools/jdk17
export ANDROID_HOME=$HOME/tools/android-sdk
./gradlew --no-daemon --offline testDebugUnitTest --tests "com.sonicsphere.core.stage.V023AbComparisonTest"
```

Le test réécrit `docs/measurements/v023/ab_summary.csv`, `ab_events.csv`, les 38 extraits de `wav/` **et** les 84 WAV complets dans `app/build/reports/v023_ab/wav/`. Il vérifie lui-même ses assertions (pas d'écrêtage, pas de dérive de balance > 1 dB, limiteur non utilisé pour compenser, budget de cues, correspondance à la vérité terrain, bus non permanent, etc.) : le test échoue si une mesure sort des bornes. Les tests unitaires associés sont dans `V023StageTest` (10 tests) : `./gradlew --no-daemon --offline testDebugUnitTest --tests "com.sonicsphere.core.stage.V023StageTest"`.

## Comment lire les WAV

- Piste `original` puis `director`, `cinematic`, `dreamscape`, `preset_spatial`, `combined`, puis `bus_cinematic`, `bus_dreamscape` (ordre du protocole : `docs/TEST_PROTOCOL_V023.md`).
- Outils : `ffplay`, `sox`, `aplay`, ou tout lecteur ; dans l'application, importer les WAV via **+ Importer** (aucune copie) fonctionne aussi.
- Le bus isolé est rendu au niveau exact du mix (RMS mesurés de −40 à −21 dBFS selon les cas) : le monter pour l'écouter, puis revenir au volume de comparaison.
- `wav/` ne contient que des extraits de 4 s ; pour une scène complète (DREAMSCAPE : scène 8,6 s + repos 11 s), régénérer et ouvrir les WAV complets dans `app/build/reports/v023_ab/wav/`.

## Résultats clés mesurés (lus dans `ab_summary.csv`)

**Scénarios à vérité terrain — CINEMATIC / DREAMSCAPE**

| Scénario | Config | Cues (planifiés/joués/perdus) | Bus : énergie (% sortie) | Bus : actif (% blocs) | Bus : crête / RMS (dBFS) | Δ RMS (dB) | Limiteur GR max (dB) | Vérité terrain |
|---|---|---|---|---|---|---|---|---|
| `build_drop` | CINEMATIC | 5 / 5 / 0 | 8,87 | 73,87 | −15,32 / −29,82 | +0,18 | 0,00 | RISE ok @4,16 s ; DROP ok @10,24 s (+240 ms) |
| `build_drop` | DREAMSCAPE | 10 / 10 / 0 | 7,50 | 76,40 | −15,66 / −30,42 | +0,30 | 0,00 | RISE ok @4,16 s ; DROP ok @10,24 s (+240 ms) |
| `break_resume` | CINEMATIC | 7 / 7 / 0 | 6,63 | 88,09 | −12,95 / −28,91 | +0,29 | 0,00 | BREAK ok @9,41 s (+908 ms) ; RESUME ok @14,46 s (+464 ms) |
| `break_resume` | DREAMSCAPE | 9 / 9 / 0 | 6,32 | 88,26 | −16,05 / −28,97 | +0,44 | 0,00 | BREAK ok @9,41 s ; RESUME ok @14,46 s |
| `cuts` | CINEMATIC | 6 / 6 / 0 | 6,59 | 73,07 | −11,07 / −28,92 | +0,28 | 0,00 | 6 frontières sur 7 (CUT @3,26 · 4,74 · 6,34 · 7,81 · 9,34 · 10,75 s) |
| `cuts` | DREAMSCAPE | 9 / 9 / 0 | 6,46 | 73,87 | −13,85 / −29,00 | +0,29 | 0,00 | 5 frontières sur 7 (CUT @4,74 · 6,34 · 7,81 · 9,34 · 10,75 s ; les deux premières coupes tombent pendant l'observation / la scène d'ambiance) |
| `calm` | CINEMATIC | 0 / 0 / 0 | 0,00 | 0,00 | −120,00 / −120,00 | −0,00 | 0,00 | aucun cue, bus au silence numérique |
| `calm` | DREAMSCAPE | 4 / 4 / 0 | 7,50 | 63,53 | −17,13 / −40,31 | +0,34 | 0,00 | aucun événement ; scène « Pierre dans l'eau calme », 21,5 % de ticks en repos |

- Tous scénarios confondus (CINEMATIC / DREAMSCAPE) : **0 cue perdu**, **5 voix simultanées au maximum** sur les scénarios (7 sur les extraits réels ; limite 8), **limiteur 0,00 dB**, Δ RMS entre −0,00 et +0,44 dB, `out_peak` ≤ −1,12 dBFS, `true_peak_est` ≤ −0,96 dBTP.
- Le DIRECTOR (référence v0.22) reste un lit discret : 0 cue ; sur les 8 extraits, bus RMS de −54,6 à −47,2 dBFS (−84,9 dBFS sur `electronic_dense`, lit à l'arrêt : énergie 0,00 %), énergie ≤ 2,99 % de la sortie (`calm_piano`), Δ RMS de −0,14 à +0,33 dB.
- La ligne `original` reste la référence : Δ RMS de −0,00 à −0,14 dB (les deux sources masterisées à 0 dBFS perdent 0,14 dB dans le limiteur de sécurité du moteur, déjà actif sur l'original).

**Extraits réels (8 extraits × 6 configurations)**

| Config | max \|Δ balance\| (dB) | Δ RMS min / max (dB) | Limiteur GR max (dB) | Énergie bus max (%) | Crête bus max (dBFS) | True-peak max (dBTP) | Cues planifiés |
|---|---|---|---|---|---|---|---|
| `director` | 0,16 | −0,14 / +0,33 | 0,26 | 2,99 | −29,10 | +0,22 | 0 |
| `cinematic` | 0,49 | −0,19 / +1,09 | 0,26 | 22,21 | −10,53 | +0,22 | 1 à 10 |
| `dreamscape` | 0,18 | −0,36 / +1,06 | 0,26 | 21,60 | −10,88 | +0,06 | 4 à 12 |
| `preset_spatial` | 3,18 | −2,43 / −1,69 | 0,43 | 0,00 | −120,00 | −0,15 | 0 |
| `combined` | 3,11 | −2,09 / −0,72 | 0,43 | 24,34 | −11,13 | −0,15 | 1 à 10 |

- Le limiteur à 0,26 dB sur `electronic_dense` et `wide_stereo_electronic` (et 0,43 dB avec le preset spatial) vient de la **source elle-même**, déjà masterisée à 0 dBFS de crête : la ligne `original` mesure déjà 0,26 dB de réduction et la ligne `director` (référence inchangée) 0,26 dB. CINEMATIC / DREAMSCAPE ne dépassent jamais la réduction propre de la source (assertion du banc : GR ≤ max(0,2 ; GR de la source + 0,05) dB).
- `combined` conserve la balance du preset seul (écart ≤ 0,8 dB) et reste dans ±2 dB RMS du preset seul ; il déclenche exactement les mêmes cues que CINEMATIC seul.
- `max_sample_jump` maximal toutes lignes : 1,376 FS, mesuré sur la ligne `original` de `electronic_dense` (la source elle-même) ; `true_peak_est` maximal toutes lignes : +0,22 dBTP (`electronic_dense` en `original`, `director` et `cinematic`, donc déjà présent dans la source) ; `out_peak` maximal : −0,26 dBFS.
- Facteur temps réel JVM mesuré sur les extraits réels : 18,8× à 242,1× (analyse + rendu hors temps réel, `nanoTime`, JVM de développement — **pas** une mesure Pixel 6a).

## Limites

- **Hors temps réel, sur JVM** : ni latence audio Android réelle, ni périphérique, ni charge CPU réelle ; le facteur temps réel n'est pas une mesure sur appareil.
- **24 kHz, stéréo, 16 bits** : le banc ne dit rien du chemin 44,1/48 kHz de l'application ni du rendu AudioTrack.
- **Aucune écoute** : aucune conclusion sur l'agrément, l'audibilité ou le naturel n'est tirée des chiffres ; c'est l'objet de `docs/TEST_PROTOCOL_V023.md`.
- **True-peak estimé** (Hermite 4×), pas une mesure normalisée ITU-R BS.1770.
- **Scénarios synthétiques** : construits pour avoir une vérité terrain connue (montée/drop, break/reprise, cuts, calme) ; les 8 extraits réels sont des cas réels mais courts (12 s) et libres de droits, pas les morceaux commerciaux de l'utilisateur.
- **Aucune validation Pixel 6a / Android 16, ni test instrumenté, ni émulateur** pour la v0.23.
- Les 4 scénarios et le premier extrait réel sont tronqués à 4 s dans `wav/` (poids du dépôt) ; seuls les WAV complets de `app/build/reports/v023_ab/wav/` permettent d'écouter les scènes et les repos en entier.
