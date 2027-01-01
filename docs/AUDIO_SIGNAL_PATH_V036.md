# Chemin du signal V0.36 (entrée → sortie)

## Diagramme détaillé

```
[Décodage / source]
  WAV PCM (WavPcmSourceV035) | MP3/M4A (AndroidMediaPcmSourceV035 : MediaExtractor+MediaCodec ; JVM : JLayer/JAAD)
  | capture externe AudioRecord (prélecture) | temps réel local
        │
        ▼
[Prélecture] PredictiveLookaheadV035 : tampon à retard configurable, stats (pulled/pushed, underruns, overflows, flushs)
  → LookaheadAutoFallbackV036 (politique pure) :
       underruns>delta | overflow>delta | capture_stall 1,5 s | buffer_depletion 0,6 s (<25 % du retard) | flush_storm 3/5 s
       réarmement : cooldown 12 s + lecture active + progrès de capture récent (<1,5 s) + pas de rafale
  → EngineHub : détection seek court (<2,5 s) par delta position vs temps écoulé (>450 ms), UI 6 états
        │
        ▼
[Analyse / direction] PreanalysisPipelineV035 (WAV/MP3/M4A, cache SSSCORE2) → SmartSpatialDirectorV035 (V036)
  → directive : style DIRECTOR / CINEMATIC / DREAMSCAPE, mix orbit/wide/air, largeur, réverb, protectVoice
        │
        ▼
[MusicSpatialStageV036.process (48 kHz, blocs, zéro allocation)]
  1. Split bandes : low < 180 Hz | high ≥ 180 Hz ; high ≥ 1400 Hz | mid 180–1400 Hz ; air → highHp
  2. Chemin sec : gDrySide = pow(gSide,0.90) (élargissement sec V0.35 restauré), voix mesurée 400–3000 Hz
  3. Chemin wet :
       SpatialEngineV036 / BinauralExpansionUnitV036 :
         ouvert : ITD 0,78 ms, pan tau 18 ms ; voix : itdVoice = 0 ms (désactivé), pan tau 65 ms
         wetVoice = voiceOrbitWeight × 1.32, AGC wet tVoiceAgcDb = 2.41, élévation voix 0, voiceMotion 0,32
         wetHigh, wide, air, réverb → buildWetAndMeasure (mesure RMS voix/basses, peaks)
       WET_SIDE_COMP_V036 = 1.00 (pas de compensation side supplémentaire)
  4. Mélange dry + wet (WET_POWER_CAP 0,40) → composeFinalRest :
       restLimiter (crête reste, ceiling 0,90), bassGuard (low), makeup/RMS lents
  5. StereoBalanceV036 (always-on lent) :
       estimateur biais (BIAS_TAU 2,0 s), corrélation (CORR_TAU 0,50 s), lissage 0,40 s
       correction wet ±2 dB (0,8 dB/s) + correction finale low & high ±2,4 dB (1,0 dB/s)
       boucle fermée : res = out − in − corr ; gate continu (quietGate=1) ; power-neutral
        │
        ▼
[TruePeakGuardV036]
  estimateur 4× : 12 taps, 3 phases, EST_DELAY 7, ceiling 0,95 FS
  lookahead 128, OUT_DELAY 135, attaque 0,6 ms, release 15 ms, min glissant par file monotone O(1)
  skip de convolution sous borne sûre (skipThreshold) ; pas d'allocation
        │
        ▼
[Sortie] gain de sortie / fade démarrage (960 wet 9600 éch.) → AudioTrack (ou fichier WAV mesure)
        │
        ▼
[Télémétrie] UI carte « Prélecture & préanalyse » : temps réel, prélecture active, préanalyse disponible,
  réarmement, repli automatique, source non capturable ; métriques internes (garde, balance, wet, gestes)
```

## Interactions et responsabilités V0.36

| Étage | Rôle | Ce qu'il ne fait pas |
|---|---|---|
| Split 180/1400 Hz | Mesures et protections par bande | Ne coupe pas les basses |
| SpatialEngineV036 | Mouvements orbit/wide/air, ITD/pan | ITD voix désactivé ; voix reste dans le wet |
| Wet/dry | Image spatiale, largeur | Dry widening conservé ; pas de side boost wet ajouté |
| restLimiter + bassGuard | Crêtes reste et low | Ne remplacent pas le garde true-peak |
| StereoBalanceV036 | Corrige le biais introduit | Laisse passer les panoramas artistiques (slew 1 dB/s, ±2,4 dB) |
| TruePeakGuardV036 | Garantit true-peak ≤ 0,95 FS visé | Release 15 ms au lieu de 120 ms, pas de pompage long |

## Latence et alignement

- Alignement de la chaîne de mesure : `V036Chain.alignV36 = TruePeakGuardV036.OUT_DELAY` (135 échantillons
  à 48 kHz ≈ 2,81 ms), identique pour toutes les versions comparées.
- Prélecture : retard configurable (S0..S2) hors chaîne DSP ; fallback temps réel immédiat.
- Aucune allocation sur le thread audio : buffers préalloués, graphes sans `new` dans `process`, vérifié par
  les tests de stabilité (NaN/Inf, reset, passthrough).
