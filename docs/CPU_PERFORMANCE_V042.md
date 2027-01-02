# Performance CPU, mémoire, latence — V0.42.0-alpha01

**Environnement mesuré : JVM desktop uniquement** (HotSpot OpenJDK 17, 8 s audio stéréo 48 kHz,
blocs 256, `V042CpuTest`, `cpu_runs_v042.csv`, `cpu_summary_v042.csv`, `performance_v042.csv`,
`cpu_ablation_v042.csv`, `memory_v042.csv`, `micro_v042.csv`). **Aucune mesure ART, aucun
émulateur, aucun Pixel 6a.** Ces chiffres ne sont pas des performances Android et ne doivent pas
être présentés comme telles. Aucune optimisation n'a été faite pour le chiffre ; V0.42 retire au
contraire du travail (morphée M/S mix, side lift, `azBias`).

## 1. Protocole

- 5 versions × 3 modes × **30 passes** de 8 s (répétitions alternées, médiane et dispersions),
  mêmes signaux (`structured_track` etc. de `V034TestSupport`) et mêmes directives pour toutes les
  versions ; une passe = rendu JVM hors temps réel, JIT chaud après échauffement.
- Mesure wall-clock (`System.nanoTime`) et CPU thread (`ThreadMXBean`) ; allocation thread audio
  via `getThreadAllocatedBytes` (HotSpot, non portable).
- `realtime_x` = durée audio / temps CPU (plus grand = plus rapide) ; `realtime_worst` = pire passe.

## 2. Coût par passe (30 passes, 8 s audio, ms, médiane)

| Version | DIRECTOR | CINEMATIC | DREAMSCAPE | Realtime médian DIR/CINE/DREAM | Realtime pire | Alloc. chaîne (B/s audio) |
|---|---:|---:|---:|---|---|---:|
| V0.37 | 167,09 | 172,88 | 167,42 | 47,88 / 46,28 / 47,78 | 38,68 / 41,17 / 38,95 | 4 411 864 / 4 698 560 / 4 703 283 |
| V0.38 | 319,75 | 328,96 | 322,03 | 25,02 / 24,32 / 24,84 | 24,07 / 21,78 / 20,52 | 4 412 303 / 4 697 639 / 4 704 559 |
| V0.40 | 163,16 | 178,09 | 167,89 | 49,03 / 44,92 / 47,65 | 42,81 / 34,73 / 23,14 | 4 411 989 / 4 697 523 / 4 704 354 |
| V0.41 | 175,94 | 193,25 | 178,79 | 45,47 / 41,40 / 44,75 | 35,12 / 32,17 / 40,43 | 4 423 894 / 4 697 095 / 4 703 387 |
| **V0.42** | **174,62** | **189,11** | **172,00** | **45,81 / 42,30 / 46,51** | **34,88 / 36,62 / 38,99** | **4 421 033 / 4 695 920 / 4 701 848** |

V0.42, moyenne / min / max / p90 (ms) : DIRECTOR 177,76 / 159,23 / 229,38 / 194,20 ;
CINEMATIC 187,34 / 167,62 / 218,44 / 200,03 ; DREAMSCAPE 175,30 / 166,20 / 205,19 / 186,76.
CPU thread médian ≈ wall médian (174,63 / 188,92 / 171,89 ms) : le coût est bien dans le rendu.

Comparaisons (médianes) :
- **vs V0.41** : −0,8 % / −2,1 % / −3,8 % (V0.42 légèrement plus rapide ; pas une revendication
  de gain, bruit de mesure et travail retiré).
- **vs V0.37** : +4,5 % / +9,4 % / +2,7 % (V0.42 reste plus coûteux que V0.37).
- **vs V0.40** : +7,0 % / +6,2 % / +2,4 %.
- **vs V0.38** : 0,55× / 0,57× / 0,53× (V0.38 était le pic historique).
- Pire cas ≥ **34,9× temps réel** (pire passe et pire item) : marge temps réel sur JVM desktop
  seulement.

## 3. Coût par étage et ablation (`cpu_ablation_v042.csv`, 3 items, 1500 blocs = 8 s)

Temps médian scène V0.42 complète : `hot_bass_voice` 120,31 ms, `structured_track` 120,50 ms,
`brickwall_pop` 129,01 ms. Retraits d'un seul étage (delta vs complet) :

| Retrait | hot_bass_voice | structured_track | brickwall_pop |
|---|---:|---:|---:|
| `no_spatial` | −19,0 % | −19,6 % | −20,1 % |
| `dry_all_off` | −27,1 % | −27,9 % | −25,8 % |
| `no_low_limiter` | −5,2 % | −8,9 % | −2,4 % |
| `no_rest_limiter` | −4,7 % | −8,6 % | −2,8 % |
| `no_rider_agc` | +0,6 % | −4,4 % | 0,0 % |
| `no_balance` | −2,4 % | −4,9 % | +1,0 % |
| `no_tp_guard` | +0,7 % | −2,9 % | −0,6 % |
| `no_bass_tamer` | +3,3 % | −3,9 % | +1,5 % |

La spatialisation (wet, HRTF, panner) est le coût dominant (~20 %), suivie des protections et de la
balance ; les deltas < 1 % sont dans le bruit de mesure.

## 4. Micro-mesures (`micro_v042.csv`)

| Composant | Travail | Médiane | Débit / coût | Note |
|---|---|---:|---|---|
| `TruePeakGuardV040` | 8 s stéréo | 12,223 ms | 654,5× temps réel | garde seule |
| `BinauralExpansionUnitV042` | 8 s stéréo | 5,378 ms | 1 487× temps réel | HRTF mid seul |
| `StereoBalanceV042` | 200 000 `updateFinal` | 26,164 ms | 130,8 ns/appel | servo bus final |
| `SmartEngine` contrôle V0.42 | 8 s analyse + tick | 46,169 ms | 173,3× temps réel | analyseur + directeur, hors scène |

## 5. Mémoire et allocations (`memory_v042.csv`, `V042CoreTest`)

- **Thread audio** : `process` de la scène V0.42 alloue **48 octets pour 8 s** (6 B/s ; 0 attendu,
  mesure HotSpot `getThreadAllocatedBytes`, résiduelle de mesure/JIT). Aucune allocation par bloc
  ajoutée : le side lift et `morphSideGain` ont été retirés, `azBias` aussi.
- **Chaîne de contrôle** : `V036Chain` V0.42 alloue **37 806 400 octets pour 8 s**
  (4,726 MB/s audio, thread de contrôle/analyseur/directeur inclus) ; c'est le même ordre que V0.41
  (37,2 MB/8 s), hors thread audio.
- **Heap JVM** : 18,2 MB → 139,2 MB (+121 MB) sur l'ensemble des bancs CPU/ablation/micro (données
  de test incluses ; aucune inférence de fuite).
- **Latence DSP** : 263 échantillons = 5,479 ms à 48 kHz (alignement inchangé). Latence de sortie
  AudioTrack et latence perçue non mesurées.
- **Taille bytecode** : `V042CoreTest` vérifie les méthodes critiques (< 8000 octets pour
  `process` et `EngineCore.render`) — test passé ; pas de méthode géante ajoutée.

## 6. Limites

- **JVM desktop seulement** : pas d'ART, pas de Pixel 6a, pas de thermique, pas d'émulateur. Les
  facteurs × temps réel ne préjugent pas du temps réel Android.
- `realtime_worst` dépend du bruit de la VM partagée ; min/max communiqués.
- Les allocations de la chaîne de contrôle ne sont pas sur le thread audio mais restent réelles.
- Aucune mesure de latence AudioTrack/Bluetooth/casque.
