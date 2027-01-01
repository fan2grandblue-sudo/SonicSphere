# True-peak et performances V0.36

## TruePeakGuardV036 — ce qui change

Même principe que V0.35 : estimateur 4× (12 taps, 3 phases, retard d'estimation 7), lookahead 128,
seuil `DEFAULT_CEILING = 0,95` FS, attaque 0,6 ms, sortie alignée `OUT_DELAY = 7 + 128 = 135` échantillons
(≈ 2,81 ms à 48 kHz). Changements :

1. **Minimum glissant O(1)** : file monotone (deque) remplace le balayage O(129) par échantillon.
2. **Libération 15 ms** (au lieu de 120 ms) : supprime le pompage full-band après un kick ; test de libération
   `V036CoreTest` : gain résiduel 0,9693 (V0.36) contre 0,7046 (V0.35) 150 ms après une crête.
3. **Skip de convolution sous borne sûre** (`skipThreshold`) : si le pic d'entrée reste sous une borne
   garantissant le seuil, la convolution polyphase n'est pas exécutée ; le garde reste actif.
4. **Réglage du plafond par constructeur** `(sampleRate, ceiling)` et constantes `DEFAULT_CEILING`.
5. Aucune allocation dans `process` ; état borné (RING 512) ; `reset()` testé.

## Mesures true-peak

- `V036CoreTest` : true-peak max mesuré 0,9154 sur le signal de test dédié ; passthrough bit-exact ;
  entrées finies après reset ; pic de sortie ≤ 0,95 FS.
- `V036AbComparisonTest` (16 matériaux × 3 modes) : max `true_peak_est` V0.36 = **0,9850** dans les 3 modes
  (V0.34 : 1,0532 / 1,0398 / 1,0412 ; V0.35 : 0,9850) ; 0 hard clip ; crête échantillon max 0,9698 FS.
- `V036BassVocalTest` (11 signaux × 3 modes) : max 0,9693 ; crête ≤ 0,971.
- Banc 5 étages : pics pré-garde jusqu'à 1,813 avant garde, ramenés à 0,9562 après garde, 0,9693 final.

## Performances (JVM desktop uniquement, pas Android)

| Mesure | V0.34 | V0.35 | **V0.36** | Rapport V0.36 / V0.35 |
|---|---|---|---|---|
| Garde seul, 8 s, médiane | — | 44,03 ms (181,7×) | **22,41 ms (356,9×)** | **1,96×** |
| Chaîne A/B totale (144 rendus) | 19,50× | 6,96× | **19,54×** | **2,81×** |
| Rendus mesurés | 48 | 48 | 48 | — |

- Le gain chaîne vient de l'extraction de `buildWetAndMeasure` et `composeFinalRest` :
  `MusicSpatialStageV036.process` passe de 8 757 octets de bytecode (V0.35, au-dessus de la limite HotSpot
  `DontCompileHugeMethods` = 8 000 → interprété) à 7 645 octets (compilé JIT). Gain ≈ 2,8–3,0× selon les runs
  (mesures antérieures isolées : 25,6× vs 8,6×, soit 2,97×), ramenant le coût au niveau de V0.34 tout en
  gardant la protection 4× et les améliorations qualité.
- Mémoire : `memory_v036.csv` — tas JVM +14,4 Mo sur 144 rendus (48,5 → 62,9 Mo), mesure desktop, pas RSS
  Android. Aucune allocation par bloc sur le thread audio (buffers préalloués) ; le garde n'alloue pas.
- Latence : garde 135 échantillons ≈ 2,81 ms (inchangée vs V0.35) ; prélecture ajoute le retard configurable.
- Coût par bloc (48 kHz, blocs de 128/256) : non instrumenté séparément ; le test 8 s couvre 8 000 blocs de
  48 échantillons ou 1 500 blocs de 256 ; la médiane 22,4 ms / 8 s = 2,8 µs par seconde audio.

## Limites

- Ces chiffres sont **JVM desktop** (HotSpot JDK 17) : aucune mesure CPU, mémoire ou latence sur Pixel 6a /
  Android 16 n'a été faite. Le gain JIT dépend d'ART sur appareil et doit être vérifié par profiling Android.
- Le garde reste full-band (pas de détection par bande) : la release rapide réduit le pompage mais ne
  l'élimine pas théoriquement sur des crêtes extrêmes répétées.
- Le skip de convolution est une optimisation exacte sous borne ; il ne désactive jamais le limiteur.
