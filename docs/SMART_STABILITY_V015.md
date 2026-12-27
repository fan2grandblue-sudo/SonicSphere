# STABILITÉ SMART IMMERSIVE — V0.15

## Correctifs

1. **Slot spatial stable par (type, occurrence)** (`EngineCore.spatialSlotGroupFor` + compteur par type) : SPATIAL_3D groupe 0, BINAURAL 1, ORBIT_4D 2, ORBIT_8D 3, LAYER_16D 4 ; 4 slots par type → `MAX_SPATIAL = 20`. Les modes multicouches (4 × LAYER_16D) gardent leurs unités indépendantes ; une couche supprimée garde son unité et son état pendant sa décroissance ; une nouvelle couche d'un autre type démarre dans son propre slot avec son propre mix lissé. Une 5e couche du même type dans un plan est ignorée (plafond 4).
2. **Lissage des paramètres** (constante de temps ~40 ms par bloc via `approachInit`, valeur initiale collée au premier plan sans balayage depuis 0) : `SpatialUnit.smoothedKeep` / `smoothedHrtf` (lissage par échantillon dans le bloc, ~35 ms) ; `ImmersiveUnit.width/air/reflections` ; `ReverbUnit.room/damping/width/preDelay` ; `HaasUnit.delayMs` ; `Widener.width/bassMono` ; `Crossfeed.level` ; `BassEnhancer.boostDb/harmonics`.
3. **Bypass / loudnessMatch** : seuls changements de chemin, toujours protégés par fondu 4 ms + reset limiteur.

## Mesures JVM reproductibles (labo, pas Pixel 6a)

Environnement : VM cloud 4 vCPU, JDK 17, JVM unit tests, 48 kHz, blocs de 512 échantillons (10,667 ms de temps réel par bloc). Signal : L = 0,30·sin(220 Hz) + 0,12·sin(1760 Hz), R = 0,30·sin(330 Hz) + 0,12·sin(1320 Hz) → pente naturelle maximale ≈ 0,036 FS.

| Scénario (`V015SmartStabilityTest`) | Avant correctif v0.15 (code v0.14) | Après correctif v0.15 |
|---|---|---|
| Bascule de type spatial ORBIT_8D ↔ SPATIAL_3D (mix 0,5 ; stereoKeep 0,2 ↔ 0,95 ; focus 0,1 ↔ 0,8) — pas max | **0,0897 FS** (clic) | **0,0360 FS** (= pente naturelle) |
| 2400 blocs, changement de plan à chaque bloc, 5 types spatiaux + reverb/haas/widener/crossfeed/bass/tone, extrêmes — pas max | 0,0738 FS | **0,0364 FS** |
| Même test : blocs silencieux / swapFades / limiterResets | 0 / 0 / 0 | 0 / 0 / 0 |
| Même test : planSwaps | 2401 | 2401 |
| Même test : temps de rendu par bloc (VM partagée) | p50 0,202 ms · p99 0,409 ms · max 5,27 ms | **p50 0,13–0,53 ms · p99 0,33–1,74 ms · max 1,18–7,63 ms** selon la charge de la VM (2 exécutions) |
| Balayage continu des paramètres (motion keep 1→0,2 ; reverb room 0,3→0,9, damping 0,9→0,2, preDelay 8→90 ms ; immersive width/air/refl ; haas delay 6→34 ms) — pas max | 0,0428 FS | 0,0451 FS (< 0,06) |
| Entrée forte 1,15 FS, 10 couches, master +6 dB, 300 blocs — pic sortie | 0,97 FS | 0,97 FS (limiteur), 0 non-fini, 0 reset |
| Bypass basculé toutes les 3 × 2 blocs (60 blocs) | 20 swapFades, 20 limiterResets, pas max 0,0362 | idem |

Interprétation : la pente résiduelle (0,036 FS) est celle du signal d'entrée lui-même, pas un transitoire. Le pic de rendu max (1,18 ms) inclut la gigue de la VM/JIT ; il reste très inférieur au budget de 10,67 ms par bloc. **Aucune mesure d'underrun, de CPU, de RAM ou d'énergie sur appareil n'est réalisée.**

## Comparaison état des effets

- `spatialPrev[s]`, `immersivePrev`, `ambisonicsPrev`, `reverbPrev`, `haasPrev`, `widenerPrev`, `crossfeedPrev` ne sont libérés qu'une fois le mix lissé ≤ 0,001.
- Unités jamais recréées ni réinitialisées lors d'un changement de plan ; `reset()` n'est appelé qu'au (re)start de flux ou sur swap de chemin.
- Limiteur : seul `applySwapFade` appelle `limiter.reset()` (bypass / loudness match).

## Risques restants connus

- `compressor`, `night`, `loudness`, `adaptive`, `adaptiveBass` gardent leurs mixes de bloc (non lissés) : SMART Immersive ne les pilote pas ; à traiter si SMART Artistic les utilise.
- `ImmersiveUnit` ne lisse pas ses délais de réflexion (fixes) ; `Reverb` lisse ses paramètres en bloc (40 ms) sans rampe par échantillon.
- Les compteurs `maxBlockNanos` restent dépendants de la charge de la VM.

## Protocole de validation Pixel 6a / Android 16 (à exécuter quand l'appareil est disponible)

1. Installer l'APK Release v0.15 (debug désactivé), mode avion, écran allumé puis éteint.
2. SMART Immersive sur 3 morceaux complets (1 calme, 1 dense, 1 avec voix), 15 min chacun, casual + haut-parleur.
3. Relever dans l'écran Diagnostics : `planSwaps`, `swapFades`, `limiterResets`, `maxBlockNanos`, `outPeak`, `limiterGrDb`, `inPeak`, `clippingInput`.
   - Attendu : `swapFades = 0` et `limiterResets = 0` en usage normal ; `maxBlockNanos` < 25 % de la durée d'un bloc ; aucun `clippingInput`.
4. Écoute critique : noter chaque coupure/grésillement (horodatage, action, mode) ; enregistrer la sortie via `adb shell dumpsys media.audio_flinger` (underruns) et `dumpsys audio` avant/après.
5. Mesurer CPU/RAM/énergie via `adb shell top -H -p <pid>` (thread audio) et Battery Historian ; comparer SMART Immersive ON/OFF.
6. Test de charge : basculer rapidement les couches depuis l'écran SMART pendant 2 min ; vérifier 0 coupure, 0 reset limiteur.
7. Critère de sortie : 3 sessions sans coupure audible, 0 reset limiteur hors bypass, 0 underrun, `maxBlockNanos` documenté.
