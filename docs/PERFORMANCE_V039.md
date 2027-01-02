# Performance et ressources V0.39 — régression V0.38 expliquée et corrigée

**Avertissement** : mesures **JVM desktop** (VM partagée, OpenJDK 17, 48 kHz, blocs 256), pas Pixel 6a
ni Android 16 ; le tas JVM n'est pas le RSS Android. Aucune mesure ART, chauffe, batterie ni AudioTrack.

## 1. Cause racine confirmée (D1)

HotSpot refuse de compiler (JIT) une méthode dépassant `DontCompileHugeMethods` = **8 000 bytecodes**.
Mesure des classes compilées (`V039CoreTest`, parseur de fichiers `.class`) :

| Méthode | Bytecode | Statut JIT par défaut |
|---|---:|---|
| `MusicSpatialStageV038.process()` | **8 167** | **interprétée** (cause de la régression V0.38) |
| `MusicSpatialStageV039.process()` | **7 173** | compilée |
| `EngineCore.render()` V0.38 (ancien) | 9 133 | interprétée dans toutes les versions |
| `EngineCore.render()` V0.39 (avec `renderSpatialLayers()`) | **7 258** | compilée |
| `SmartSpatialDirectorV039.update()` | 6 347 | compilée |

Le split V0.39 ne change **aucun calcul audio** : il extrait des blocs de `process()` en méthodes
privées (`computeRestMakeup`, `updateBassGuard`, `updateWetGuardTrims`) et regroupe le câblage spatial
de `EngineCore.render()` dans `renderSpatialLayers()`.

## 2. Banc CPU répété (`V039CpuTest`, `cpu_runs_v039.csv`, `cpu_summary_v039.csv`)

Protocole : 5 passes × 3 versions (V0.37, V0.38, V0.39) × 3 modes × 6 matériaux × 8 s = 270 rendus
mesurés après une passe d'échauffement complète (mêmes matériaux, même directive, même machine).

| Version | Médiane DIRECTOR | Médiane CINEMATIC | Médiane DREAMSCAPE | Médiane toutes modes | Temps réel médian (DIR/CINE/DREAM) | Pire item (DIR/CINE/DREAM) |
|---|---:|---:|---:|---:|---|---|
| V0.37 | 193,42 ms | 192,62 ms | 196,14 ms | **194,06 ms** | 41,4 / 41,5 / 40,8× | 30,1 / 33,7 / 34,5× |
| V0.38 | 361,91 ms | 367,50 ms | 344,91 ms | **358,11 ms** | 22,1 / 21,8 / 23,2× | 18,0 / 16,7 / 18,3× |
| **V0.39** | **185,39 ms** | **193,09 ms** | **184,68 ms** | **187,72 ms** | **43,2 / 41,4 / 43,3×** | **32,8 / 31,4 / 33,3×** |

Rapports : V0.38/V0.39 = **1,95× / 1,90× / 1,87×** (p90 : 1,92 / 1,91 / 1,77), toutes modes **1,91×** ;
V0.39/V0.37 = 0,96 / 1,00 / 0,94 (toutes modes 0,97×). Chiffres issus du passage de la suite complète
V0.39 (voir §7 pour les passages isolés). Budget mémoire : voir §4.

## 3. Preuve par drapeau JIT (`cpu_summary_v039_flag.csv`)

Même test, même JVM, avec `JAVA_TOOL_OPTIONS="-XX:-DontCompileHugeMethods"` (limite supprimée) :

| Version | Médiane DIRECTOR | Médiane CINEMATIC | Médiane DREAMSCAPE | Médiane toutes modes |
|---|---:|---:|---:|---:|
| V0.37 | 204,45 ms | 212,11 ms | 222,77 ms | 213,11 ms |
| V0.38 | 206,86 ms | 228,68 ms | 215,20 ms | 216,91 ms |
| V0.39 | 200,06 ms | 218,23 ms | 222,76 ms | 213,68 ms |

Rapport V0.38/V0.39 = **1,03 / 1,05 / 0,97**, toutes modes **1,01×** ; V0.39/V0.37 = 0,98–1,03 (toutes modes 1,00×).
**L'écart V0.38/V0.39 disparaît quand le seuil de méthode géante est retiré** : la régression V0.38 est
bien un effet de seuil JIT HotSpot, pas un surcoût algorithmique intrinsèque de V0.38. Les valeurs
absolues du passage drapeau sont un peu plus lentes/noisy (charge de la VM partagée) ; seule la
comparaison relative dans le même passage est utilisée. Le test détecte le drapeau par réflexion et
valide les deux modes : normal ≥ 1,4× plus rapide, drapeau écart 0,75–1,35×.

## 4. Mémoire et allocations (`memory_v039.csv`, `cpu_runs_v039.csv`)

- **Chemin audio direct V0.39** : **48 octets pour 8 s** (≈ 6 B/s, en pratique zéro ; `getThreadAllocatedBytes`
  après échauffement). Aucune allocation par bloc dans `process()`.
- **Chaîne complète V0.39** (contrôle + directeur + analyseur inclus) : 4,31–4,61 Mo/s selon mode
  (classe `V036Chain` de test, qui inclut les allocations de contrôle ; ≠ RSS Android).
- **Tas JVM** : `memory_v039.csv` = 279,8 → 169,9 Mo (**−109,9 Mo**, valeurs après échauffement et
  selon le ramasse-miettes ; **inclut tous les jeux de données des tests**) ; ce n'est **pas** une
  fuite ni un RSS. `memory_ab_v039.csv` (seul banc A/B, 288 rendus) = 280,6 → 297,3 Mo (+16,7 Mo,
  même convention que V0.38).
- **Latence de chaîne** : 263 échantillons = 5,479 ms (inchangée).
- **Micro-coûts** (`micro_v039.csv`, 8 s stéréo après échauffement) :
  - `TruePeakGuardV039` : 14,68 ms → **545× temps réel** ;
  - `BinauralExpansionUnitV039` : 5,13 ms → **1 560×** ;
  - `StereoBalanceV039.updateFinal` : 36,7 ms pour 200 000 appels → **183,4 ns/appel** ;
  - `SmartEngine` contrôle (analyse + tick, sans étage audio) : 42,03 ms → **190×**.

## 5. Ablation par composant (`cpu_ablation_v039.csv`, étage direct V0.39, 8 s)

Méthode corrigée : échauffement de toutes les configurations puis **5 tours entrelacés** (médiane),
pour éviter que le JIT à froid ne fausse les deltas. Signal chaud `hot_bass_voice` (3 matériaux,
1500 blocs) ; delta vs scène complète (négatif = plus rapide sans le composant) :

| Composant retiré | hot_bass_voice | structured_track | brickwall_pop | Lecture |
|---|---:|---:|---:|---|
| scène complète (ms) | 121,82 | 124,59 | 134,18 | référence ≈ 60–66× temps réel |
| sans spatialisation | −17,4 % | −22,3 % | −21,1 % | poste le plus lourd |
| tout désactivé (dry) | −30,3 % | −29,8 % | −25,9 % | plancher |
| sans limiteur basses | −3,7 % | −10,6 % | −8,6 % | coût modéré |
| sans rest limiter | −5,4 % | −9,3 % | −6,6 % | coût modéré |
| sans balance | −1,5 % | −4,7 % | −1,2 % | faible |
| sans rider/AGC | +1,0 % | −6,3 % | −2,0 % | variable selon matériau |
| sans garde TP | −1,4 % | −3,4 % | +1,9 % | variable selon matériau |
| sans bass tamer | −0,8 % | −6,0 % | −0,2 % | variable selon matériau |

Le coût CPU dominant est la spatialisation et les couches wet ; aucun composant audio utile n'est
supprimé ou simplifié pour gagner du temps. Ce passage (celui de la suite complète) montre une
dispersion plus forte que le passage isolé sur les petits composants (`structured_track` : −10,6 %
sans limiteur basses, −6,3 % sans rider) : sur cette VM partagée, seuls la spatialisation et le
diffuseur wet (dry −26 à −30 %) sont robustement séparables ; les petits deltas ne sont pas
attribuables avec certitude.

## 6. Comparaison V0.37 / V0.38 / V0.39

- **V0.37** : ~30–33× temps réel selon passage ; `process()` sous 8 000 bytecodes (compilé) mais
  `EngineCore.render()` au-dessus.
- **V0.38** : ~20× temps réel (rapport V0.38) ; `process()` 8 167 → interprété, régression réelle.
- **V0.39** : ~41–43× temps réel médian sur le banc CPU (pire item 31,4×), 32,9–38,0× moyen sur le
  banc A/B (pire item 12,8×) ; revenu au niveau V0.37, **grâce au split sans changement DSP**.
  Passage isolé antérieur (avant la dernière retouche des tests) : V0.39 175,20/185,78/180,49 ms
  contre V0.38 336,21/350,12/340,24 ms (même conclusion).
- **Hors JVM** : le seuil 8 000 est HotSpot ; sur ART (Android), aucune garantie que le même mécanisme
  s'applique. Le split reste une amélioration structurelle saine (méthodes plus petites, pas de
  régression fonctionnelle), mais **aucune performance Pixel 6a n'est affirmée**.

## 7. Passages et dispersion

Le banc CPU a été exécuté deux fois en mode normal (passage isolé puis passage de la suite complète,
ce dernier seul conservé dans `cpu_summary_v039.csv`). Les valeurs absolues changent avec la charge
de la VM partagée (médaianes V0.39 175–193 ms), mais le rapport V0.38/V0.39 reste 1,87–1,95× dans les
deux passages, et le rapport drapeau V0.38/V0.39 reste ~1,0×. La conclusion ne dépend pas d'un passage.

## Fichiers

`V039CpuTest.kt`, `V039CoreTest.kt`, `cpu_runs_v039.csv`, `cpu_summary_v039.csv`,
`cpu_runs_v039_flag.csv`, `cpu_summary_v039_flag.csv`, `cpu_ablation_v039.csv`, `micro_v039.csv`,
`memory_v039.csv`, `memory_ab_v039.csv`, `performance_v039.csv`, graphes `cpu_v039.svg`,
`cpu_ablation_v039.svg`.
