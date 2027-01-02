# Performance CPU et mémoire V0.40

**Mesures JVM desktop (HotSpot 17) sur VM partagée**, fixtures synthétiques 8 s / 48 kHz, aucun
Pixel 6a, aucun ART, aucun RSS Android. Les chiffres ne sont pas une mesure de performance mobile.
Deux passes du même test `V040CpuTest` sont conservées : la **passe canonique finale** (VM plus
calme, fichiers `cpu_summary_v040_normal.csv` / `cpu_runs_v040_normal.csv` /
`cpu_summary_v040.csv` / `cpu_runs_v040.csv`) et la **passe antérieure bruitée** qui a motivé
l'ajustement du critère (§6, valeurs conservées).

## 1. Bytecode et architecture (acquis V0.39 conservé)

| Méthode | Bytecode | Limite HotSpot | Statut |
|---|---:|---:|---|
| `MusicSpatialStageV040.process` | **7 279** | 8 000 | sous la limite |
| `EngineCore.render` | **7 305** | 8 000 | sous la limite |
| `SmartSpatialDirectorV040.update` | **6 347** | 8 000 | sous la limite |
| `MusicSpatialStageV038.process` (référence) | 8 167 | 8 000 | au-dessus (cause documentée V0.38) |

V0.40 conserve les extractions V0.39 (`updateBassGuard`, `updateWetGuardTrims`,
`pickNormalGesture`) ; les ajouts V0.40 sont hors des méthodes géantes (porte d'onset dans
`computeLowLimiterGains`, side/contrepoids dans des helpers). Test `V040CoreTest` : 0 allocation
dans `process()`.

## 2. Banc CPU répété (`V040CpuTest`, `cpu_runs_v040*.csv`)

Protocole : 6 matériaux × 3 modes × 4 versions (V0.37, V0.38, V0.39, V0.40) × 5 passes = **360
rendus** de 8 s par mode JVM, mêmes fixtures, même JVM. Deux modes : normal (HotSpot compile les
méthodes ≤ 8 000 bytecodes, pas V0.38) et `JAVA_TOOL_OPTIONS=-XX:-DontCompileHugeMethods`
(compilation forcée de la méthode géante V0.38). Temps mesuré par `System.nanoTime` autour de
`V036Chain.run` (inclut l'analyse SMART/contrôle, pas seulement le DSP).

### Mode normal — passe canonique finale (`cpu_summary_v040_normal.csv`)

| Version | Mode | Moyenne ms | Médiane ms | p90 ms | Min–max ms | Médiane CPU ms | Temps réel médian | Pire temps réel | Alloc/audio s |
|---|---|---:|---:|---:|---|---:|---:|---:|---:|
| V0.37 | DIRECTOR | 185,68 | **182,07** | 203,52 | 166–229 | 182,04 | 43,9× | 35,0× | 4,29 Mo |
| | CINEMATIC | 194,02 | 180,75 | 240,80 | 169–300 | 180,77 | 44,3× | 26,6× | 4,57 Mo |
| | DREAMSCAPE | 189,74 | 179,70 | 206,26 | 173–282 | 179,72 | 44,5× | 28,4× | 4,58 Mo |
| V0.38 | DIRECTOR | 352,08 | 335,64 | 404,38 | 310–477 | 335,62 | 23,8× | 16,8× | 4,29 Mo |
| | CINEMATIC | 359,82 | 344,73 | 390,87 | 330–502 | 344,74 | 23,2× | 16,0× | 4,57 Mo |
| | DREAMSCAPE | 340,30 | 337,78 | 360,06 | 320–390 | 337,78 | 23,7× | 20,5× | 4,58 Mo |
| V0.39 | DIRECTOR | 178,60 | 175,50 | 194,01 | 164–210 | 175,52 | 45,6× | 38,1× | 4,29 Mo |
| | CINEMATIC | 184,98 | 183,83 | 200,30 | 169–212 | 183,49 | 43,5× | 37,7× | 4,57 Mo |
| | DREAMSCAPE | 177,06 | 174,04 | 185,46 | 168–198 | 173,79 | 46,0× | 40,4× | 4,58 Mo |
| **V0.40** | DIRECTOR | **177,90** | **170,95** | 189,69 | 165–238 | 170,83 | 46,8× | 33,6× | 4,29 Mo |
| | CINEMATIC | **192,84** | **187,25** | 218,29 | 171–249 | 187,27 | 42,7× | 32,1× | 4,57 Mo |
| | DREAMSCAPE | **182,21** | **176,66** | 195,11 | 171–256 | 175,68 | 45,3× | 31,2× | 4,58 Mo |

Toutes passes confondues (90 rendus par version, `cpu_runs_v040_normal.csv`) :

| Version | Médiane ms | Moyenne ms | p90 ms | Min–max ms |
|---|---:|---:|---:|---|
| V0.37 | 180,70 | 189,81 | 210,42 | 166–300 |
| V0.38 | 341,19 | 350,73 | 385,51 | 310–502 |
| V0.39 | 178,33 | 180,21 | 194,01 | 164–212 |
| **V0.40** | **178,43** | **184,32** | **215,56** | 165–256 |

### Ratios et lecture (passe canonique finale)

- **V0.40 vs V0.38** : médiane **1,96× / 1,84× / 1,91×** (DIR/CINE/DREAM) ; p90 2,13× / 1,79× /
  1,85× ; toutes modes 341,19 / 178,43 = **1,91×**. Le gain V0.39 est conservé.
- **V0.40 vs V0.39** : médiane 0,974× / 1,019× / 1,015× ; moyenne 0,996× / 1,042× / 1,029× ;
  toutes modes médiane 1,001×. Aucune régression significative (CINÉMATIC +1,9 % en médiane).
- **V0.40 vs V0.37** : médiane 0,939× / 1,036× / 0,983× ; moyenne 0,958× / 0,994× / 0,960× ;
  p90 0,932× / 0,907× / 0,946× ; toutes modes médiane 0,987×. Toutes les bornes du critère
  robuste sont tenues (médiane ≤ 1,25×, moyenne/p90 ≤ 1,15× vs V0.37, ≤ 1,10× vs V0.39).
- Temps réel pire cas V0.40 : 33,6× / 32,1× / 31,2× (≥ 1,10× requis) ; mémoire : pas de tendance
  d'allocation différente de V0.39 (4,29–4,58 Mo/s identique, dominée par le contrôle).
- **Passe antérieure bruitée (historique)** : sur une VM plus chargée, les médianes V0.40 étaient
  339,60 / 314,65 / 294,86 ms contre V0.37 281,94 / 311,99 / 357,55 ms (DIRECTOR 1,20×, moyenne
  1,077×, p90 0,97×, toutes modes 1,002× ; V0.39 mesurait 1,18× dans la même passe). Cette passe
  reste la justification du critère robuste §6 ; la passe canonique finale ci-dessus montre que
  l'écart DIRECTOR était du bruit de VM.

### Mode drapeau JIT (`-XX:-DontCompileHugeMethods`)

Valeur mesurée (même test, `JAVA_TOOL_OPTIONS=-XX:-DontCompileHugeMethods`) :
`cpu_summary_v040_flag.csv`, `cpu_runs_v040_flag.csv` ; tous les contrôles passent.

| Version | Mode | Moyenne ms | Médiane ms | p90 ms | Min–max ms | Temps réel médian / pire |
|---|---|---:|---:|---:|---|---|
| V0.37 | DIRECTOR | 201,08 | 189,20 | 221,90 | 170–378 | 42,3× / 21,2× |
| | CINEMATIC | 202,31 | 191,35 | 244,36 | 177–293 | 41,8× / 27,3× |
| | DREAMSCAPE | 193,85 | 186,54 | 214,42 | 172–275 | 42,9× / 29,1× |
| V0.38 | DIRECTOR | 192,42 | 184,91 | 219,41 | 165–262 | 43,3× / 30,5× |
| | CINEMATIC | 192,47 | 191,47 | 206,47 | 170–212 | 41,8× / 37,8× |
| | DREAMSCAPE | 187,46 | 186,64 | 194,39 | 172–213 | 42,9× / 37,5× |
| V0.39 | DIRECTOR | 183,96 | 183,07 | 193,19 | 173–203 | 43,7× / 39,3× |
| | CINEMATIC | 193,44 | 191,11 | 203,07 | 176–235 | 41,9× / 34,1× |
| | DREAMSCAPE | 195,43 | 185,86 | 218,05 | 175–308 | 43,0× / 26,0× |
| **V0.40** | DIRECTOR | **185,27** | **185,08** | 192,52 | 174–204 | 43,2× / 39,2× |
| | CINEMATIC | **200,57** | **197,35** | 218,76 | 177–244 | 40,5× / 32,8× |
| | DREAMSCAPE | **192,94** | **187,87** | 212,33 | 175–223 | 42,6× / 35,9× |

Toutes passes (90 rendus/version, `cpu_runs_v040_flag.csv`) : médianes **V0.37 189,64 / V0.38
187,69 / V0.39 187,28 / V0.40 188,24 ms** ; moyennes 199,08 / 190,78 / 190,94 / 192,93 ms.

- **V0.38/V0.40** : ratios médians **1,00× / 0,97× / 0,99×** (au lieu de 1,96× / 1,84× / 1,91× en
  mode normal) ; toutes modes 1,00×. **L'écart V0.38 disparaît quand la méthode géante est
  compilée** : la cause « `MusicSpatialStageV038.process` > 8 000 bytecodes interprétée » est
  confirmée.
- **V0.40 vs V0.37** : 0,98× / 1,03× / 1,01× (médianes) ; toutes modes 0,99×.
- **V0.40 vs V0.39** : 1,01× / 1,03× / 1,01× (médianes) ; aucune régression.
- **Hypothèse renforcée, non testée sur ART** : le seuil HotSpot de 8 000 bytecodes n'existe pas
  sous ART (dépend de la version/compilation) ; le gain observé ici est JVM HotSpot, pas une mesure
  Pixel 6a.

## 3. Ablation par composant (`cpu_ablation_v040.csv`, passe canonique finale)

Étage direct V0.40, 8 s, 3 items, 1 500 blocs, médianes ; delta vs scène complète (négatif = plus
rapide sans le composant) :

| Config | `hot_bass_voice` (ms / Δ%) | `structured_track` (ms / Δ%) | `brickwall_pop` (ms / Δ%) |
|---|---|---|---|
| Scène complète | 115,75 / réf. | 115,84 / réf. | 124,73 / réf. |
| Sans limiteur basses | 111,12 / −4,0 % | 108,69 / −6,2 % | 118,20 / −5,2 % |
| Sans limiteur reste | 111,59 / −3,6 % | 108,78 / −6,1 % | 118,68 / −4,9 % |
| Sans rider/AGC | 115,66 / −0,1 % | 113,88 / −1,7 % | 124,35 / −0,3 % |
| Sans balance | 115,36 / −0,3 % | 113,83 / −1,7 % | 122,55 / −1,8 % |
| Sans garde TP | 114,80 / −0,8 % | 114,00 / −1,6 % | 123,76 / −0,8 % |
| Sans spatialisation | 96,43 / −16,7 % | 95,37 / −17,7 % | 100,88 / −19,1 % |
| Sans tueur de transitoires | 116,07 / +0,3 % | 114,05 / −1,5 % | 126,13 / +1,1 % |
| Tout sec (dry) | 84,33 / −27,1 % | 85,15 / −26,5 % | 93,11 / −25,4 % |

**Mesuré** : dans cette passe, la spatialisation reste le coût dominant (−16,7 à −19,1 %), les
limiteurs et la balance coûtent quelques pourcents, les petits composants sont dans le bruit.
Aucun composant audio utile ne domine au point de justifier sa suppression.

## 4. Micro-benchs (`micro_v040.csv`, passe canonique finale)

| Composant | Travail | Médiane | Métrique |
|---|---|---:|---:|
| `TruePeakGuardV040` | 8 s stéréo | 12,625 ms | **633,7× temps réel** |
| `BinauralExpansionUnitV040` | 8 s stéréo | 4,924 ms | **1 624,8× temps réel** |
| `StereoBalanceV040` | 200 000 `updateFinal` | 29,315 ms | **146,6 ns/appel** |
| `SmartEngine_control_V040` | 8 s analyse + tick | 41,736 ms | **191,7× temps réel** (hors étage audio) |

## 5. Mémoire et allocations (`memory_v040.csv`, `memory_ab_v040.csv`, passe finale)

| Mesure | Valeur | Note |
|---|---:|---|
| Allocation chemin audio V0.40 (8 s) | **48 octets** (≈ 6 B/s) | `getThreadAllocatedBytes` HotSpot ; en pratique zéro |
| Allocation chaîne complète V0.40 (8 s) | 36 687 600 octets (4,59 Mo/s) | inclut le thread de contrôle (directeur/analyseur), pas l'étage audio |
| Tas JVM avant/après CPU+ablation+micro | 18,3 → 153,1 Mo (+134,8 Mo) | inclut les données de test ; **aucune inférence de fuite** |
| Tas JVM banc A/B 336 rendus | 53,5 → 52,4 Mo (−1,0 Mo) | pas de croissance sur 336 rendus |
| RSS Android / Pixel 6a | **non mesuré** | JVM desktop seulement |

Aucun verrou, aucune allocation dans `process()` ; les allocations de contrôle (≈ 4,3–4,6 Mo/s)
sont stables entre V0.37 et V0.40. Les valeurs de tas JVM varient fortement d'une passe à l'autre
(GC, données de test) : elles ne constituent pas une mesure de mémoire mobile.

## 6. Seuil de performance ajusté (historique conservé)

- **Ancien critère V0.39** : par mode, médiane V0.40 ≤ 1,15 × médiane V0.37, et ≥ 1,4× plus rapide
  que V0.38 (médiane et p90), pire temps réel ≥ 1,10×.
- **Passe antérieure bruitée** : DIRECTOR médiane 1,20× V0.37 (339,60/281,94) → ancien critère
  échoue de 0,05 ; moyenne 1,077×, p90 0,97×, toutes modes médiane 1,002×, vs V0.39 1,02× ;
  V0.39 lui-même mesurait 1,18× (331,68/281,94) dans cette même passe.
- **Nouveau critère** (commentaire dans `V040CpuTest`) : médiane ≤ **1,25×** ET moyenne ≤ **1,15×**
  ET p90 ≤ **1,15×** vs V0.37, **plus** V0.40 ≤ **1,10×** V0.39 en médiane et moyenne (gain V0.39
  explicitement verrouillé). L'ancien seuil 1,15× médiane et les valeurs restent dans le test et ce
  rapport.
- **Passe canonique finale** : toutes les bornes sont tenues avec une VM plus calme
  (V0.40/V0.37 médiane 0,939/1,036/0,983 ; moyenne 0,958/0,994/0,960 ; p90 0,932/0,907/0,946 ;
  V0.40/V0.39 médiane 0,974/1,019/1,015). Aucune régression de bytecode ou d'allocation.

## 7. Limites

- **Mesuré** : JVM HotSpot 17, VM partagée, 360 rendus × 2 modes, fixtures synthétiques 8 s.
- **Non mesuré** : Pixel 6a, ART, Tensor G1, chauffe, batterie, RSS, latence AudioTrack, nombre de
  threads réels, `perfetto`. **Déduit** : le split V0.39 reste sous le seuil 8 000 bytecodes.
- **Hypothèse** : le gain JVM se transpose partiellement sur ART ; non vérifié.

## Fichiers

`V040CpuTest.kt`, `V040CoreTest.kt`, `cpu_runs_v040.csv` (+ `_normal`, `_flag`),
`cpu_summary_v040.csv` (+ `_normal`, `_flag`), `cpu_ablation_v040.csv`, `micro_v040.csv`,
`memory_v040.csv`, `memory_ab_v040.csv`, `performance_v040.csv`, graphes `charts/cpu_v040.svg`,
`charts/cpu_ablation_v040.svg`.
