# STABILITÉ SMART IMMERSIVE ET DSP — V0.16

Objectif : consolider v0.14/v0.15 sans ajouter d'effet. Aucune modification du lecteur, de l'interface ou du DSP n'a été faite en v0.16 ; ce document vérifie l'état, audite le thread audio et ajoute des tests de non-régression.

## 1. Revue du lissage (état vérifié dans le code)

| Paramètre | Mécanisme en place | Source |
|---|---|---|
| Slots spatiaux | Keyés par (type, occurrence), 4 slots par type, `MAX_SPATIAL = 20` | `EngineCore.kt` (v0.15) |
| `stereoKeep`, `hrtf` | Lissage bloc par bloc (~35 ms de constante) dans `SpatialUnit.process` ; pas de saut de gain side/ITD | `core/spatial/Spatial.kt` |
| Immersion (`width`, `air`, `reflections`) | `approachInit` par bloc, mix lissé | `EngineCore.kt` |
| Reverb (`room`, `damping`, `width`, `preDelay`) | Lissage dédié (`reverbRoomSmooth`…) | `EngineCore.kt` |
| Haas (`delay`) | `haasDelaySmooth` | `EngineCore.kt` |
| Widener (`width`, `bassMono`) | `widenerWidthSmooth`, `widenerBassMonoSmooth` | `EngineCore.kt` |
| Crossfeed (`level`) | `crossfeedLevelSmooth` | `EngineCore.kt` |
| Bass (`boost`, `harmonics`) | `bassBoostSmooth`, `bassHarmSmooth` | `EngineCore.kt` |
| Mixes de couches | Rampes de mix + plan précédent conservé pendant la décroissance ; fondu de chemin réservé à bypass/loudness match ; limiteur non réinitialisé | `EngineCore.kt` (v0.14/v0.15) |

Conclusion de revue : les huit familles demandées sont lissées. Aucun correctif DSP supplémentaire n'a été nécessaire.

## 2. Audit du thread audio pour les ajouts v0.16

- `SmartEngine.analyze` (thread audio) : seul ajout = écriture dans un ring buffer flottant préalloué (`musicAiRing`, 10 s) et incrément d'un compteur ; **aucune allocation, aucun lock, aucune I/O, aucun appel JNI**.
- `MusicAiAnalyzer.submit` / `audioSnapshot48k` / `fresh` : appelés depuis `SmartEngine.tick` (thread de contrôle), pas depuis `render`.
- Inférence ONNX, front-end, têtes : worker dédié `musicai-analyzer` (daemon, priorité basse), hors thread audio.
- `Clap2EmotionEngine` : chargé une fois via `EngineHub` (thread principal), asset mmapé (pas de copie de 68 Mo en heap Java).
- `AtmosphereConductor` / `EmotionAtmosphereBridge` : liste de cibles préallouées, calcul dans `tick`.
- Risque résiduel : contention CPU/mémoire lors des inférences (2 threads intra-op) sur appareil réel → **non mesuré sur Pixel 6a** ; à vérifier (underruns AudioTrack) lors du protocole.

## 3. Nouveaux tests de non-régression JVM (`V016SmartStabilityTest`, 3 tests)

Mesures JVM 48 kHz, blocs de 512 trames (labo, pas appareil) :

| Test | Scénario | Résultat |
|---|---|---|
| `extremeParameterStepsOnSameLayersStayClickFree` | 8 couches actives identiques, saut **min ↔ max** de toutes les valeurs (stereoKeep 0,05↔1, hrtf 0↔1, immersion 0↔1, reverb, Haas 6↔34 ms, widener 1,0↔2,4 / bassMono 60↔300 Hz, crossfeed 0↔1, bass 0↔6 dB) à chaque bloc pendant 240 blocs | pas max **0,0341 FS**, crête 0,370, 0 silence, 0 swap fade, 0 reset limiteur, 0 non-fini |
| `silenceToFullScaleBurstAndBackIsHandledWithoutGlitch` | silence numérique → burst à 0,94 FS (60 blocs) → silence (160 blocs) | crête 0,815, 0 reset limiteur, décroissance réverbération sans discontinuité (pas max 0,0120 FS), queue finale 0,0044 FS (< 0,005) ; la discontinuité de coupure de source (0,51 FS sur le premier échantillon) est imputée à l'entrée, pas au moteur |
| `clippedInputAndImpulseTransientsStayBoundedAndFinite` | onde carrée écrêtée ±1,12 + impulsions ±2,0, master +3 dB, 120 blocs | crête **0,97**, 0 non-fini, 0 reset limiteur, sortie toujours active |

Les 5 tests v0.15 (`V015SmartStabilityTest`) restent verts (churn 2 400 blocs, 5 types spatiaux, 1,15 FS borné, balayages, bypass).

## 4. Protocole d'écoute A/B Pixel 6a (non exécuté)

But : déterminer si les coupures/clics perçus avant v0.14 sont réellement résolus à l'oreille et sans underrun.

1. Appareil : Pixel 6a Android 16, mode avion, luminosité fixe, batterie > 50 %, casque filaire **et** haut-parleur (deux passes), volume 50 %.
2. Morceaux identiques et stables : 3 titres (calme, dynamique, percussif), 3 minutes chacun, réglages identiques.
3. Configurations : (A) SMART Immersive désactivé ; (B) SMART Immersive activé avec plusieurs bascules de plan forcées (changer de mode/profil toutes les 10 s) ; (C) 10 transitions ORBIT_8D ↔ SPATIAL_3D répétées ; (D) écoute prolongée 30 min.
4. Mesures pendant l'écoute : `adb shell dumpsys media.audio_flinger | grep -i underrun` (ou compteur AudioTrack de l'app), journal `SmartEngine` (planSwaps, swapFades, limiterResets), fréquence CPU (`adb shell top`), température/batterie (`dumpsys battery`).
5. Notation par 2 auditeurs à l'aveugle : clics (0–5), coupures (0–5), pompage (0–5), préférence A/B.
6. Critère de succès : aucun clic/coupure signalé sur B et C, 0 underrun non expliqué, planSwaps > 0 et swapFades = 0, pas de dégradation de préférence vs A.
7. Tant que ce protocole n'a pas été exécuté sur un Pixel 6a physique, la stabilité audible sur Android reste **non validée**.
