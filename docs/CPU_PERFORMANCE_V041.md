# CPU, mémoire et latence — V0.41.0-alpha01

**Environnement :** JVM desktop OpenJDK 17, Gradle 8.7 hors ligne, 48 kHz, blocs 256, 8 s par rendu
(6 matériaux × 3 modes × 5 passes = 30 rendus par version et par mode). Sources :
`docs/measurements/v041/cpu_summary_v041.csv`, `cpu_runs_v041.csv`, `cpu_ablation_v041.csv`,
`micro_v041.csv`, `memory_v041.csv`. **Aucune mesure Android/ART/Pixel 6a** : les chiffres ci-dessous
ne sont pas des performances téléphone.

## 1. Synthèse V0.37–V0.41 (médiane des temps mur, ms par rendu de 8 s)

| Version | DIRECTOR | CINEMATIC | DREAMSCAPE | Médiane toutes modes | Temps réel médian |
|---|---:|---:|---:|---:|---:|
| V0.37 | 172.10 | 177.81 | 172.51 | 172.51 | 45–46× |
| V0.38 | 331.00 | 340.74 | 332.66 | 332.66 | 23–24× |
| V0.39 | 172.58 | 184.22 | 173.18 | 173.18 | 44–46× |
| V0.40 | 171.95 | 182.29 | 174.25 | 174.25 | 44–46× |
| **V0.41** | **179.81** | **200.05** | **181.41** | **181.41** | **40–44×** |

Ratios V0.41 : vs V0.38 **1.84× / 1.70× / 1.83×** plus rapide (critère ≥ 1.4×, p90 ≥ 1.4× :
189.46/337.37 = 1.78×, 210.90/348.82 = 1.65×, 190.43/344.41 = 1.81×) ; vs V0.37 médiane
1.045× / 1.125× / 1.052×, moyenne 1.049× / 1.098× / 1.047×, p90 1.036× / 1.117× / 1.043×
(critères ≤ 1.25 médiane, ≤ 1.15 moyenne/p90 : respectés) ; vs V0.39 1.042× / 1.086× / 1.047×
médiane et 1.049× / 1.079× / 1.044× moyenne (critère ≤ 1.10 : respecté, marge faible en CINEMATIC
1.086–1.097) ; vs V0.40 1.046× / 1.097× / 1.041× médiane. **Le coût augmente de 4 à 12,5 % vs
V0.37 et de 4 à 10 % vs V0.40**, principalement par le panner par canal (deux filtres/anneaux) et la
morphée de largeur ; le gain V0.39/V0.40 est conservé dans les bornes du test, sans être gratuit.

Pire cas mesuré (`realtime_worst`, item le plus lent) : DIRECTOR 36.83×, CINEMATIC 36.36×,
DREAMSCAPE 41.52× (contre 39.78 / 39.53 / 42.30× V0.40 et 23–24× V0.38). Tous les rendus restent
très au-dessus du temps réel en JVM.

## 2. Coût par étage (ablation sur `MusicSpatialStageV041`, 4 matériaux, 5 passes entrelacées)

Médiane des deltas vs scène complète (négatif = temps économisé quand l'étage est retiré) :

| Étage retiré | hot_bass_voice | structured_track | brickwall_pop | Part indicative |
|---|---:|---:|---:|---|
| Limiteur basses | −5.01 ms (−4.0 %) | −5.19 ms (−4.2 %) | −5.11 ms (−3.9 %) | ~4 % |
| Limiteur rest | −3.93 ms (−3.1 %) | −4.34 ms (−3.5 %) | −3.80 ms (−2.9 %) | ~3 % |
| Spatialisation + wet | −23.12 ms (−18.4 %) | −20.21 ms (−16.5 %) | −24.24 ms (−18.5 %) | ~17–18,5 % |
| Balance | +0.40 ms | −0.16 ms | +1.39 ms | ≈ 0–1 % (bruit) |
| Garde TP | +0.87 ms | +0.48 ms | +2.96 ms | ≈ 0–2 % (bruit) |
| Rider/AGC | +1.97 ms | +1.35 ms | +2.01 ms | non mesurable (bruit) |
| Bass tamer | +0.27 ms | +0.76 ms | +0.45 ms | < 1 % (bruit) |
| Tout éteint (dry) | −34.62 ms (−27.5 %) | −30.31 ms (−24.7 %) | −34.97 ms (−26.7 %) | plancher |

Les deltas positifs de rider/balance/garde sont dans le bruit de mesure (l'ordre des passes et le
JIT varient de ±1–2 ms) : ils ne signifient pas un coût négatif. La spatialisation est le poste
dominant ; les protections restent minoritaires.

## 3. Micro-benchmarks (`micro_v041.csv`, médianes sur 3 passes)

| Composant | Travail | Médiane | Métrique |
|---|---|---:|---:|
| `TruePeakGuardV040` | 8 s stéréo | 13.126 ms | **609.5× temps réel** |
| `BinauralExpansionUnitV041` | 8 s stéréo | 5.673 ms | **1410.1× temps réel** |
| `StereoBalanceV041.updateFinal` | 200 000 appels | 27.049 ms | **135.2 ns/appel** |
| `SmartEngine` contrôle V0.41 (analyse + tick) | 8 s stéréo | 38.491 ms | **207.8× temps réel** |

## 4. Allocations, heap, latence

- **Chemin audio direct** (`MusicSpatialStageV041.process`, 8 s, après chauffe) :
  **48 octets au total** (6,0 B/s), soit ≤ 1024 octets autorisés. Ce n'est pas exactement zéro :
  ce résidu est marginal (probablement un artefact de télémétrie/mesure HotSpot) et aucune
  allocation par bloc n'a été observée ; il n'a pas été isolé plus finement.
- **Chaîne complète `V036Chain`** (inclut le fil de contrôle/analyse) : 37 209 008 octets pour 8 s
  (4,65 MB/s). Ces allocations ne sont pas sur `process()` ; elles restent un point d'attention
  pour ART (ramasse-miettes), non mesuré ici.
- **Heap JVM** : 18,2 → 134,7 MB après tous les bancs (+116,5 MB incluant les données de test) ;
  aucune conclusion anti-fuite n'est tirée de ce delta.
- **Latence DSP** : 263 échantillons = **5,479 ms** à 48 kHz (mesurée dans `startup_v041.csv`,
  chaîne active) ; latence AudioTrack/AAudio totale non mesurée.
- **Bytecode** (critère < 8000 pour le JIT HotSpot) : `MusicSpatialStageV041.process` 7 228,
  `EngineCore.render` 7 352 (vérifié par `V041CoreTest`).

## 5. Ce qui n'est pas mesuré / limites

- **ART, Pixel 6a, Android 16, thermique, batterie** : non mesurés. Les ratios JVM ne se
  transposent pas directement ; le panner par canal et la morphée peuvent coûter différemment sur
  ART.
- **Drapeau `-XX:-DontCompileHugeMethods`** : le test `V041CpuTest` prévoit un mode « drapeau »
  (écart V0.38/V0.41 attendu ≈ 1,0×) mais la passe finale n'a été exécutée qu'en mode HotSpot par
  défaut (critères V0.41 ≥ 1.4× V0.38 respectés) ; le mode drapeau n'a pas été relancé pour V0.41.
- **Allocations ART** : estimateur HotSpot `getThreadAllocatedBytes` uniquement.
- **Charge réelle** : aucun décodage audio réel, aucun AudioTrack, aucune UI ; ces coûts s'ajoutent
  côté application et ne sont pas inclus dans les rendus DSP.
