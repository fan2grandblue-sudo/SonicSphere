# Démarrage SMART et latence V0.37

Fichiers : `docs/measurements/v037/startup_v037.csv`, `startup_midstream_v037.csv`,
graphique `charts/startup_v037.svg`.

## 1. Cause du retard V0.36

1. `MusicSpatialStageV036.STARTUP_WET_SAMPLES = 9600` échantillons = **200 ms** à 48 kHz, alors que
   le commentaire annonçait « 60 ms ».
2. `SmartSpatialDirectorV035.OBSERVATION_MS = 700` ms + plancher d'observation 0,65 : le directeur
   restait neutre 700 ms au minimum avant d'activer la scène.
3. `SmartEngine.tick()` appelait `spatialSystem.stop()` tant que l'analyse n'était pas exploitable :
   même avec un démarrage SMART demandé avant lecture, les premiers blocs repartaient en neutre.
4. Résultat : le premier son utile pouvait attendre ~0,7–1,0 s avant d'être spatialisé.

## 2. Corrections V0.37

- `SmartSpatialDirectorV037.OBSERVATION_MS = 0`.
- `startupDirective(style, nowMs)` : scène active sûre (sans attente d'analyse) définie par mode :
  DIRECTOR orbit 0,50 / wide 0,30 / side 3,0 dB ; CINEMATIC 0,86 / 0,52 / 6,8 dB ;
  DREAMSCAPE 0,80 / 0,46 / 6,2 dB. `neutral = false`, composants complets.
- `SmartEngine.tick()` : quand l'analyse est indisponible et que SMART est activé
  (`atmosphereEnabled=true`), le système V0.37 n'est plus arrêté ; il pousse ou conserve la scène
  de démarrage active. Seule une désactivation explicite appelle `stop()`.
- `EngineHub` pousse `smart.spatialDirectiveV037` dès l'activation SMART ; le premier bloc audio est
  traité par l'étage V0.37.
- Fades raccourcis : `STARTUP_FADE_SAMPLES = 480` (10 ms) et `STARTUP_WET_SAMPLES = 1440` (30 ms)
  contre 9600 (200 ms) en V0.36.
- Activation en cours de lecture : anneau de bypass 512 échantillons + crossfade cosinus sur
  `STARTUP_WET_SAMPLES` (30 ms) entre le flux direct et la sortie traitée, sans clic.

## 3. Résultats mesurés (`V037SmartStartupTest`, JVM desktop)

| Style | Premier bloc actif | Blocs neutres avant analyse | Fade entrée | Fade wet V0.37 / V0.36 | Latence chaîne | Silence résiduel | Δ RMS démarrage |
|---|---|---|---|---|---|---|---|
| DIRECTOR | oui | 0 | 10 ms | 30 ms / 200 ms | 263 éch. = 5,479 ms | 0 ms | −1,50 dB |
| CINEMATIC | oui | 0 | 10 ms | 30 ms / 200 ms | 263 éch. = 5,479 ms | 0 ms | −1,80 dB |
| DREAMSCAPE | oui | 0 | 10 ms | 30 ms / 200 ms | 263 éch. = 5,479 ms | 0 ms | −1,67 dB |

- **Zéro bloc neutre** dans les trois modes ; le premier bloc rendu est traité par V0.37
  (`musicSpatialV037Active=true`, `neutralBlocks=0`).
- Latence mesurée : 64 (look-ahead rest/basses) + 135 (garde TP) + 64 (limiteur final) = **263
  échantillons = 5,479 ms** à 48 kHz. Les 5,479 ms de pré-roll au tout premier démarrage sont la
  latence du pipeline, pas une attente d'analyse.
- Activation en cours de lecture (à 1,5 s) : variation d'échantillon max autour de l'activation
  0,0231 contre 0,0199 avant (pas de clic), silence résiduel 0,021 ms (pas de coupure), variation
  de volume +1,85 dB (pas de saut brutal > 2 dB).
- Fade de démarrage : le RMS des 100 premiers ms est 1,5–1,8 dB sous le régime établi, ce qui
  correspond au fondu de 10 ms et à la montée du wet sur 30 ms.

## 4. Limites

- Mesures JVM desktop uniquement ; aucune mesure de latence AudioTrack, Bluetooth ou Pixel 6a.
- Le test d'activation en cours de lecture utilise un signal stationnaire 330/660/990 Hz ; un
  contenu très transitoire pourrait produire une variation locale plus marquée pendant les 30 ms
  de crossfade.
- Le crossfade ajoute brièvement (30 ms) un mélange entre le flux direct et le flux retardé de
  199 échantillons ; c'est inaudible sur le banc, non vérifié à l'écoute réelle.
