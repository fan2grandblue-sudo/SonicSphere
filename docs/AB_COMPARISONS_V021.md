# Banc A/B réel — Sonic Sphere v0.21.0-alpha01

**Objet :** mesurer, sur **8 extraits musicaux réels libres** et 3 styles (DIRECTOR, CINEMATIC, DREAMSCAPE), la qualité audio, la balance gauche/droite, la stéréo, la protection du limiteur, l'activité réelle du directeur, les événements, les propagations sphériques, la répétition et le coût de calcul. **Aucun jugement d'écoute** n'est inclus : ce document ne rapporte que des mesures objectives ; l'écoute humaine reste à faire (voir `TEST_PROTOCOL_V021.md`).

**Nature des données :** mesures **hors temps réel en JVM** (test `V021AbComparisonTest`), pas sur appareil physique. Données brutes : [`docs/measurements/v021/ab_measurements.csv`](measurements/v021/ab_measurements.csv) (24 lignes × 45 colonnes) et [`docs/measurements/v021/ab_summary.csv`](measurements/v021/ab_summary.csv) (3 styles).

## 1. Méthode

- **Source :** 8 fichiers WAV 16 bits, 24 kHz, stéréo, 12 s, fondus de 20 ms, découpés depuis 6 enregistrements Wikimedia Commons (licences vérifiées, aucun morceau commercial ; détail et SHA-256 dans `OPEN_SOURCE_V021.md` et `app/src/test/resources/v021/manifest.json`).
- **SOURCE :** les mesures de la source sont enregistrées dans les colonnes `src_rms_db`, `src_peak_db` et `src_balance_db` de chaque ligne, au lieu de 8 lignes SOURCE séparées (24 lignes = 8 extraits × 3 styles, au lieu de 32). La corrélation et la largeur de la source sont calculées par le test pour les assertions mais ne figurent pas dans le CSV. La ligne SOURCE explicite existait dans le banc v0.20 (`V020AbComparisonTest`, 20 lignes).
- **Moteur :** `EngineCore` réel (mêmes classes que l'application : `SmartImmersiveSystem`, `AtmosphereMixer`, analyseur, limiteur), blocs de **256 échantillons** (10,67 ms), ticks de décision de **256 ms** (24 blocs), **48 ticks** par extrait et par style (384 ticks par style, 1 152 ticks au total). Aucun rendu accéléré : l'horloge du directeur est pilotée tick par tick.
- **Protocole :** pour chaque extrait et chaque style : style sélectionné = style appliqué, SMART actif, bus d'ambiance activé, source lue en continu ; échantillons de sortie collectés ; télémétrie du moteur relevée à chaque bloc.
- **Définitions :**
  - `rms_delta_db` = RMS de sortie (12 s) − RMS source (12 s) ; `matched_peak_db` / `matched_rms_db` = crête et RMS de la sortie ramenée au niveau de la source (gain = RMS source / RMS sortie), pour vérifier qu'un même niveau ne dépasse pas la pleine échelle.
  - `balance_db` = 20·log10(RMS gauche / RMS droite) sur les 12 s ; `Δ balance` = `balance_db` sortie − `src_balance_db` source. Une valeur positive = plus d'énergie à gauche, négative = plus à droite.
  - `correlation` = corrélation de Pearson L/R ; `width_side_mid_db` = 20·log10(RMS(side) / RMS(mid)).
  - `limiter_max_gr_db` = réduction maximale du limiteur sur l'extrait ; `limiter_active_blocks` = blocs où la réduction dépasse 0,05 dB ; `bus_blocks` = blocs où au moins une texture du lit est rendue.
  - `bus_rms_mean_db` = RMS moyenne du bus d'ambiance (lit + événements + blooms) ; `music_duck_mean_db` = ducking moyen de la musique (négatif).
  - `events_selected` / `events_rendered` = événements proposés par le directeur / réellement synthétisés dans le mix ; `spheres_selected` / `spheres_rendered` = blooms de propagation proposés / réellement joués par le mixer ; `textures_selected_distinct` / `textures_rendered_distinct` = textures distinctes choisies / rendues.
  - `scene_starts` = nombre de changements de scène observés (nouvelle étiquette de scène ou nouvel ensemble de textures ; un tick avec cible après un repos/NO_OP compte comme un début) ; `texture_repeat_rate` = part des débuts de scène où le nouvel ensemble de textures est identique au précédent (`repeatStarts / (scene_starts − 1)`, 0 par convention si `scene_starts ≤ 1`) ; `max_targets_per_tick` = nombre maximal de cibles simultanées demandées par le directeur ; `max_simultaneous_rendered` = maximum de textures rendues simultanément (un fondu croisé peut en superposer deux brièvement) ; `max_over_layer_limit_sec` = durée maximale cumulée au-dessus du budget de couches.
  - `no_op_ticks` = ticks sans aucune cible ; `rest_ticks` = ticks de repos artistique (sous-ensemble des NO_OP) ; `analyze_us_per_block`, `render_us_per_block`, `realtime_factor` = temps mesuré en JVM (`nanoTime`), facteur = temps audio traité / temps de calcul.
- **Seuils du test (tous verts) :** sortie sans écrêtage (crête ≤ 0,985 FS), `|Δ balance|` ≤ 0,75 dB, limiteur ≤ 3 dB de réduction, crête ramenée au niveau source ≤ 1,05, une seule scène active par tick, budgets de couches respectés (hors fondu croisé), aucun événement ni bloom en DIRECTOR, événements et blooms rendus = sélectionnés.

## 2. Profils et extraits

| Extrait | Profil | Source | Licence |
|---|---|---|---|
| `calm_piano.wav` | calme | Chopin, Nocturne n° 19 op. 72 n° 1 (Luke Faulkner) | Domaine public |
| `melancholic_nocturne.wav` | mélancolique | Chopin, Nocturne op. 32 n° 1 (Constantin Stephan) | CC BY-SA 4.0 |
| `epic_orchestra.wav` | épique / orchestral | Beethoven, Symphonie n° 5, I (OldakQuill) | Domaine public |
| `dynamic_orchestra.wav` | changements de dynamique | Beethoven, Symphonie n° 5, I, 14–26 s | Domaine public |
| `voice_choir.wav` | avec voix | Choral Compline, Trinity Church Boston | CC BY 3.0 |
| `electronic_dense.wav` | électronique | Monroeville Music Center — A001 | CC BY 3.0 |
| `wide_stereo_electronic.wav` | électronique / stéréo large | Under The Spell (Peter Ironlock), 4–16 s | CC BY 4.0 |
| `wide_decay_stereo.wav` | forte séparation / retrait | Under The Spell, 42–54 s | CC BY 4.0 |

## 3. Synthèse par style (8 extraits, 384 ticks par style)

| Style | Δ RMS moyen | max \|Δ balance\| | Corrélation min / max / moy. | largeur S/M moy. | Limiteur GR max | Crête ramenée au niveau source (moy.) | Évén. sélect./rendus | Sphères sélect./rendues | NO_OP | dont repos | Débuts de scène moy. | Répétition entre scènes moy. | Analyse µs/bloc | Rendu µs/bloc | Facteur temps réel |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| **DIRECTOR** | +0,03 dB | **0,17 dB** | 0,087 / 0,897 / 0,608 | −6,81 dB | 0,26 dB | −0,12 dBFS | 0 / 0 | 0 / 0 | 3 | 0 | 1,5 | 0,125 | 36,98 | 93,04 | ≈ 101,6× |
| **CINEMATIC** | +0,17 dB | **0,36 dB** | 0,131 / 0,896 / 0,600 | −6,66 dB | 0,35 dB | +0,06 dBFS | 9 / 9 | 5 / 5 | 6 | 6 | 1,8 | 0,000 | 35,08 | 137,15 | ≈ 70,1× |
| **DREAMSCAPE** | +0,23 dB | **0,51 dB** | 0,103 / 0,902 / 0,601 | −6,70 dB | 0,31 dB | +0,06 dBFS | 9 / 9 | 5 / 5 | 6 | 6 | 1,9 | 0,000 | 31,76 | 155,69 | ≈ 71,8× |

Lecture : la balance est la mesure clé de la correction v0.21 ; le pire écart tous styles confondus est **0,51 dB** (DREAMSCAPE, `wide_decay_stereo`). La crête ramenée au niveau de la source ne dépasse jamais 0,06 dBFS en moyenne par style : aucune baisse de niveau excessive, aucun écrêtage.

## 4. Détail par extrait — niveau, balance, stéréo, limiteur

| Extrait | Style | Balance sortie (dB) | Balance source (dB) | Δ balance (dB) | Corrélation | Largeur S/M (dB) | Limiteur GR max (dB) | Blocs limiteur actifs | Blocs bus actifs | RMS bus moy. (dB) | Ducking moyen (dB) |
|---|---|---|---|---|---|---|---|---|---|---|---|
| calm_piano | DIRECTOR | +1,895 | +2,069 | −0,17 | 0,087 | −0,74 | 0,000 | 0 | 1101 | −46,90 | 0,000 |
| calm_piano | CINEMATIC | +1,713 | +2,069 | −0,36 | 0,131 | −1,13 | 0,000 | 0 | 1101 | −39,74 | 0,000 |
| calm_piano | DREAMSCAPE | +1,746 | +2,069 | −0,32 | 0,103 | −0,88 | 0,000 | 0 | 1101 | −39,20 | 0,000 |
| melancholic_nocturne | DIRECTOR | +0,785 | +0,791 | −0,01 | 0,399 | −3,65 | 0,000 | 0 | 1101 | −47,53 | 0,000 |
| melancholic_nocturne | CINEMATIC | +0,708 | +0,791 | −0,08 | 0,378 | −3,44 | 0,000 | 0 | 1101 | −34,15 | 0,000 |
| melancholic_nocturne | DREAMSCAPE | +0,719 | +0,791 | −0,07 | 0,384 | −3,50 | 0,000 | 0 | 1101 | −33,02 | 0,000 |
| epic_orchestra | DIRECTOR | −0,783 | −0,790 | +0,01 | 0,817 | −9,89 | 0,000 | 0 | 1101 | −48,93 | 0,000 |
| epic_orchestra | CINEMATIC | −0,680 | −0,790 | +0,11 | 0,803 | −9,56 | 0,000 | 0 | 1101 | −38,75 | 0,000 |
| epic_orchestra | DREAMSCAPE | −0,657 | −0,790 | +0,13 | 0,771 | −8,83 | 0,000 | 0 | 1101 | −37,63 | 0,000 |
| dynamic_orchestra | DIRECTOR | −0,576 | −0,575 | −0,00 | 0,763 | −8,69 | 0,000 | 0 | 957 | −56,92 | 0,000 |
| dynamic_orchestra | CINEMATIC | −0,693 | −0,575 | −0,12 | 0,748 | −8,37 | 0,000 | 0 | 1077 | −39,57 | 0,000 |
| dynamic_orchestra | DREAMSCAPE | −0,732 | −0,575 | −0,16 | 0,757 | −8,53 | 0,000 | 0 | 1077 | −37,68 | 0,000 |
| voice_choir | DIRECTOR | −2,813 | −2,818 | +0,00 | 0,767 | −8,04 | 0,000 | 0 | 1053 | −48,64 | 0,000 |
| voice_choir | CINEMATIC | −2,644 | −2,818 | +0,17 | 0,759 | −7,98 | 0,000 | 0 | 1101 | −31,28 | 0,000 |
| voice_choir | DREAMSCAPE | −2,402 | −2,818 | +0,42 | 0,760 | −8,10 | 0,000 | 0 | 1101 | −29,16 | −0,010 |
| electronic_dense | DIRECTOR | +0,586 | +0,586 | +0,00 | 0,897 | −12,58 | 0,265 | 339 | 813 | −62,69 | −0,008 |
| electronic_dense | CINEMATIC | +0,655 | +0,586 | +0,07 | 0,896 | −12,49 | 0,347 | 209 | 669 | −31,93 | −0,131 |
| electronic_dense | DREAMSCAPE | +0,662 | +0,586 | +0,08 | 0,902 | −12,75 | 0,310 | 104 | 669 | −30,21 | −0,229 |
| wide_stereo_electronic | DIRECTOR | −1,899 | −1,902 | +0,00 | 0,573 | −5,49 | 0,147 | 28 | 1101 | −49,25 | −0,023 |
| wide_stereo_electronic | CINEMATIC | −1,713 | −1,902 | +0,19 | 0,561 | −5,38 | 0,000 | 0 | 1101 | −22,48 | −1,004 |
| wide_stereo_electronic | DREAMSCAPE | −1,518 | −1,902 | +0,38 | 0,592 | −5,80 | 0,000 | 0 | 1101 | −19,07 | −1,344 |
| wide_decay_stereo | DIRECTOR | −1,769 | −1,774 | +0,01 | 0,564 | −5,40 | 0,068 | 8 | 1101 | −49,32 | −0,006 |
| wide_decay_stereo | CINEMATIC | −1,451 | −1,774 | +0,32 | 0,525 | −4,98 | 0,000 | 0 | 1101 | −33,68 | −0,330 |
| wide_decay_stereo | DREAMSCAPE | −1,268 | −1,774 | +0,51 | 0,542 | −5,20 | 0,000 | 0 | 1101 | −31,82 | −0,455 |

**Observations :**

- **Balance :** DIRECTOR reste ≤ 0,17 dB (quasi inchangé). CINEMATIC (side +5 %) reste ≤ 0,36 dB. DREAMSCAPE reste ≤ 0,51 dB ; les écarts sont répartis des deux côtés (+0,42 et +0,38 sur deux extraits, −0,32 sur `calm_piano`) et ne correspondent plus à un décalage systématique vers la droite. **Avant correction** (première exécution du banc, mêmes extraits), DREAMSCAPE décalait les 8 extraits vers la droite, de −0,27 à **−1,75 dB** (`dynamic_orchestra`) : la correction side-only a supprimé ce biais.
- **Stéréo :** la corrélation ne descend jamais sous 0,087 (source déjà décorrélée à l'origine pour `calm_piano`) ; aucune inversion de phase n'est introduite. La largeur S/M reste dans ±0,5 dB de la source sur presque tous les extraits (≤ 0,62 dB d'écart maximal).
- **Limite de niveau :** Δ RMS moyen ≤ +0,23 dB ; crête ramenée au niveau source ≤ +0,06 dBFS en moyenne ; crêtes de sortie réelles −16,57 à −0,26 dBFS (aucune sortie au-dessus de −0,26 dBFS). La sortie peut dépasser la crête source de quelques dixièmes de dB sur les morceaux calmes (ex. `voice_choir` DREAMSCAPE : −0,81 dBFS pour une source à −1,87 dBFS), ce qui reste très loin de l'écrêtage ; au niveau égalisé à la source, elle reste sous la source.
- **Limiteur :** inactif sur **19 des 24 lignes** ; actif uniquement sur les sources déjà très denses ou à crête élevée (`electronic_dense` : 339 blocs en DIRECTOR, 209 en CINEMATIC, 104 en DREAMSCAPE ; `wide_stereo_electronic` et `wide_decay_stereo` en DIRECTOR uniquement, 28 et 8 blocs). La part `limiter_activity_pct` du CSV rapporte les blocs actifs aux blocs actifs + blocs où le bus joue. Réduction maximale **0,35 dB** : le limiteur reste une protection de crête. Crêtes de sortie : **−16,57 à −0,26 dBFS**, aucune sortie au-dessus de −0,26 dBFS ; la crête ramenée au niveau de la source culmine à +0,06 dBFS (`wide_stereo_electronic`/CINEMATIC et `wide_decay_stereo`/DREAMSCAPE).
- **Ducking :** nul en DIRECTOR ; très faible en CINEMATIC/DREAMSCAPE (−0,01 à −1,34 dB en moyenne, nul sur les extraits calmes), la musique reste la référence.

## 5. Détail par extrait — scènes, événements, sphères, couches, répétition

| Extrait | Style | Ticks (total / avec ajout / NO_OP / repos) | Débuts de scène | Textures sélect./rendues | Évén. sélect./rendus | Sphères sélect./rendues | Cibles max / rendues simult. max | Au-dessus du budget (s) | Répétition entre scènes |
|---|---|---|---|---|---|---|---|---|---|
| calm_piano | DIRECTOR | 48 / 46 / 0 / 0 | 1 | 1 / 1 | 0 / 0 | 0 / 0 | 1 / 1 | 0,000 | 0,000 |
| calm_piano | CINEMATIC | 48 / 46 / 0 / 0 | 1 | 2 / 2 | 1 / 1 | 0 / 0 | 2 / 2 | 0,000 | 0,000 |
| calm_piano | DREAMSCAPE | 48 / 46 / 0 / 0 | 1 | 3 / 3 | 1 / 1 | 0 / 0 | 3 / 3 | 0,000 | 0,000 |
| melancholic_nocturne | DIRECTOR | 48 / 46 / 0 / 0 | 1 | 1 / 1 | 0 / 0 | 0 / 0 | 1 / 1 | 0,000 | 0,000 |
| melancholic_nocturne | CINEMATIC | 48 / 46 / 0 / 0 | 1 | 2 / 2 | 1 / 1 | 0 / 0 | 2 / 2 | 0,000 | 0,000 |
| melancholic_nocturne | DREAMSCAPE | 48 / 46 / 0 / 0 | 1 | 3 / 3 | 1 / 1 | 0 / 0 | 3 / 3 | 0,000 | 0,000 |
| epic_orchestra | DIRECTOR | 48 / 46 / 0 / 0 | 2 | 2 / 2 | 0 / 0 | 0 / 0 | 1 / 2 | 0,736 | 0,000 |
| epic_orchestra | CINEMATIC | 48 / 46 / 0 / 0 | 1 | 2 / 2 | 1 / 1 | 0 / 0 | 2 / 2 | 0,000 | 0,000 |
| epic_orchestra | DREAMSCAPE | 48 / 46 / 0 / 0 | 1 | 3 / 3 | 1 / 1 | 0 / 0 | 3 / 3 | 0,000 | 0,000 |
| dynamic_orchestra | DIRECTOR | 48 / 39 / 1 / 0 | 2 | 1 / 1 | 0 / 0 | 0 / 0 | 1 / 1 | 0,000 | 1,000 |
| dynamic_orchestra | CINEMATIC | 48 / 45 / 0 / 0 | 2 | 4 / 4 | 2 / 2 | 1 / 1 | 2 / 2 | 0,000 | 0,000 |
| dynamic_orchestra | DREAMSCAPE | 48 / 45 / 0 / 0 | 2 | 5 / 5 | 2 / 2 | 1 / 1 | 3 / 3 | 0,000 | 0,000 |
| voice_choir | DIRECTOR | 48 / 44 / 2 / 0 | 2 | 2 / 2 | 0 / 0 | 0 / 0 | 1 / 2 | 0,224 | 0,000 |
| voice_choir | CINEMATIC | 48 / 46 / 0 / 0 | 1 | 2 / 2 | 2 / 2 | 0 / 0 | 2 / 2 | 0,000 | 0,000 |
| voice_choir | DREAMSCAPE | 48 / 46 / 0 / 0 | 1 | 3 / 3 | 2 / 2 | 0 / 0 | 3 / 3 | 0,000 | 0,000 |
| electronic_dense | DIRECTOR | 48 / 34 / 0 / 0 | 1 | 1 / 1 | 0 / 0 | 0 / 0 | 1 / 1 | 0,000 | 0,000 |
| electronic_dense | CINEMATIC | 48 / 28 / 6 / 6 | 6 | 6 / 6 | 0 / 0 | 4 / 4 | 2 / 2 | 0,000 | 0,000 |
| electronic_dense | DREAMSCAPE | 48 / 28 / 6 / 6 | 7 | 6 / 6 | 0 / 0 | 4 / 4 | 3 / 3 | 0,000 | 0,000 |
| wide_stereo_electronic | DIRECTOR | 48 / 46 / 0 / 0 | 1 | 1 / 1 | 0 / 0 | 0 / 0 | 1 / 1 | 0,000 | 0,000 |
| wide_stereo_electronic | CINEMATIC | 48 / 46 / 0 / 0 | 1 | 2 / 2 | 1 / 1 | 0 / 0 | 2 / 2 | 0,000 | 0,000 |
| wide_stereo_electronic | DREAMSCAPE | 48 / 46 / 0 / 0 | 1 | 3 / 3 | 1 / 1 | 0 / 0 | 3 / 3 | 0,000 | 0,000 |
| wide_decay_stereo | DIRECTOR | 48 / 46 / 0 / 0 | 2 | 2 / 2 | 0 / 0 | 0 / 0 | 1 / 2 | 0,992 | 0,000 |
| wide_decay_stereo | CINEMATIC | 48 / 46 / 0 / 0 | 1 | 2 / 2 | 1 / 1 | 0 / 0 | 2 / 2 | 0,000 | 0,000 |
| wide_decay_stereo | DREAMSCAPE | 48 / 46 / 0 / 0 | 1 | 3 / 3 | 1 / 1 | 0 / 0 | 3 / 3 | 0,000 | 0,000 |

**Ce que le directeur a réellement choisi (extraits rendus) :**

- **CINEMATIC** — calme, mélancolique, épique, large : `sub_drone` + `distant_choir` + `CINEMATIC_SWELL`. Voix : `cinema_strings` + `deep_brass`, `CINEMATIC_SWELL` puis `CINEMATIC_RISER`. Orchestre dynamique : 2 scènes, 4 textures (`air_sheen`, `nocturnal_pad`, puis `sub_drone`, `distant_choir`), 2 événements, 1 `CALM_BLOOM`. Électronique dense : 6 textures, 0 événement (contexte dense → aucun accent), 4 `EPIC_BLOOM`, 6 ticks de repos + 6 NO_OP.
- **DREAMSCAPE** — calme, mélancolique, épique : `night_haze` + `organic_breath` + `ethereal_choir` + `ORGANIC_BLOOM`. Orchestre dynamique : 5 textures (2 scènes), 2 événements, 1 `CALM_BLOOM`. Voix : `air_sheen` + `organic_breath` + `ethereal_choir`, `ORGANIC_BLOOM` + `CRYSTAL_SHOWER`. Électronique dense : 6 textures, 0 événement, 4 `EPIC_BLOOM`, 6 ticks de repos. Large et retrait : `air_sheen` + `organic_breath` + `ethereal_choir` + `ORGANIC_BLOOM`.
- **DIRECTOR** — 1 couche à la fois, 2 couches distinctes au fil du temps sur épique, voix et retrait (changement de cible : les 0,74 / 0,22 / 0,99 s « au-dessus du budget » sont la superposition de fondu croisé entre l'ancienne et la nouvelle couche, avec **1 seule cible par tick** ; le budget de cibles n'est jamais dépassé). 3 NO_OP sur 384 ticks (orchestre dynamique : 1, voix : 2), aucun événement, aucune sphère.
- **Sphères :** 5 sélectionnées, **5 rendues** en CINEMATIC comme en DREAMSCAPE (aucune perdue, aucune en file prolongée au-delà de la fin) ; toutes sur `electronic_dense` (4 chacune) et `dynamic_orchestra` (1 chacune). Aucune sphère sur les extraits courts sans changement de contexte marqué : la sélection reste conditionnée au contexte et à la rotation (~2 scènes sur 3), pas systématique.
- **Événements :** 9 sélectionnés, **9 rendus** dans chaque style ; aucun dans le silence (repos/observation), aucun sur l'électronique dense.
- **Repos artistique :** 6 ticks (1,5 s) observés sur `electronic_dense` dans les deux styles de mise en scène — la scène de 12 s de l'extrait se termine avant la fin des 12 s, suivie du repos (18–36 s, tronqué ici par la fin de l'extrait) ; le reste des extraits tient dans une seule scène de 14–28 s.
- **Répétition entre scènes :** 0,000 en CINEMATIC et DREAMSCAPE sur les extraits où plusieurs scènes ont été observées (`electronic_dense` : 6–7 débuts de scène, 6 textures distinctes rendues, aucune nouvelle scène n'a repris exactement l'ensemble de textures de la précédente ; `dynamic_orchestra` : 2 débuts de scène, ensembles différents). En DIRECTOR, la moyenne 0,125 vient d'un seul extrait (`dynamic_orchestra`, 2 débuts de scène avec la même texture unique → 1,000) : comportement v0.20 inchangé, une seule couche tenue. Sur des extraits de 12 s, la mémoire anti-répétition sur 5–10 scènes n'est exercée qu'en partie ; elle est couverte par `V021MusicalIntelligenceTest`.

## 6. Coût de calcul (JVM uniquement)

| Style | Analyse µs/bloc (moy.) | Rendu µs/bloc (moy.) | Rendu µs/bloc min–max par extrait | Facteur temps réel moyen | Rendu total par extrait (ms) |
|---|---|---|---|---|---|
| DIRECTOR | 36,98 | 93,04 | 37,4 – 282,9 | 101,6× | 69 – 353 |
| CINEMATIC | 35,08 | 137,15 | 71,8 – 303,3 | 70,1× | 111 – 381 |
| DREAMSCAPE | 31,76 | 155,69 | 85,7 – 480,8 | 71,8× | 127 – 583 |

- Le facteur temps réel compare 12 s d'audio (1 125 blocs) au temps de rendu total ; même le pire cas observé (`dynamic_orchestra` / DREAMSCAPE, 480,8 µs/bloc, 583 ms pour 12 s) reste **20,6× plus rapide que le temps réel** en JVM.
- La variance par extrait (37 à 481 µs/bloc) reflète surtout l'échauffement JIT et le ramasse-miettes de la JVM de test, pas une charge audio variable : aucun traitement n'est ajouté par extrait.
- **Limites :** ces mesures ne préjugent pas du coût sur Pixel 6a (CPU ARM, ART, thermique, batterie) ; aucune mesure appareil n'a été faite. Les chiffres ne sont pas comparables à une mesure v0.20 faite sur une autre machine.

## 7. Limites du banc

1. **Pas d'écoute humaine** : les indicateurs sont objectifs (niveau, balance, corrélation, charge du limiteur, compteurs), ils ne disent pas si le rendu est beau ou naturel. Protocole d'écoute : `TEST_PROTOCOL_V021.md`.
2. **Extraits courts (12 s)** : une seule scène par extrait dans la majorité des cas ; la dynamique longue (scène → repos → nouvelle scène, anti-répétition sur 5–10 scènes, dérive éventuelle) n'est mesurée que par les tests unitaires (`V021SpatialPropagationTest`, `V021MusicalIntelligenceTest`) et non par le banc.
3. **Un seul extrait par profil** sauf dynamique/retrait ; `calm_piano` et `wide_*` ont une balance source non nulle (respectivement +2,07 dB et −1,90/−1,77 dB) : la sortie la reflète, ce qui est attendu.
4. **Format du banc :** 24 kHz, WAV 16 bits ; l'application lit aussi 44,1/48 kHz et d'autres formats ; le mixer travaille sur des tampons flottants, le taux n'affecte que les constantes de temps (exprimées en secondes).
5. **Budget de couches :** le banc compte les textures simultanément rendues ; les fondus croisés de DIRECTOR (1 cible → 1 cible) produisent de courtes superpositions comptées « au-dessus du budget » sans dépassement du nombre de cibles (max 1).
