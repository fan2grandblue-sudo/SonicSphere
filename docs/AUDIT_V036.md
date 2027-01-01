# Audit V0.36 — V0.30 à V0.35 : causes réelles des défauts basses/voix

Date : 2027-01-01. Audit statique et instrumenté (lecture du code + tests A/B JVM desktop). Aucun fichier
audio original (Grand Blue OP1, OST Cyberpunk) n'est présent dans le dépôt : les conclusions portent sur le
code et sur 16 matériaux synthétiques/contrôlés. Voir [LIMITS_V036.md](LIMITS_V036.md).

## 1. Synthèse du chemin du signal V0.35 (avant correctif)

```
Source PCM (MediaExtractor/MediaCodec, JLayer/JAAD, WAV) ou temps réel AudioRecord
  → tampon de prélecture PredictiveLookaheadV035 (retard configurable, S0..S2)
  → EngineCore / SmartEngine : analyse de directive SmartSpatialDirectorV035
  → MusicSpatialStageV035 (48 kHz, blocs) :
       a) split   : low < 180 Hz (SPLIT) | high > 180 Hz, puis high < 1400 Hz | > 1400 Hz (HIGH_SPLIT)
       b) sec     : gain sec (DRY_CORE_BOOST), voix 400–3000 Hz mesurée pour protection
       c) wet     : SpatialEngineV035 (ITD+pan, ITD ouvert 0,78 ms ; voix : itdVoice 0,48 ms, PAN_TAU 100 ms)
                    → wetVoice (poids voiceOrbitWeight×1, boost statique voix) + wetHigh + wide/air/reverb
       d) mélange : dry + wet (cap WET_POWER_CAP 0,40), side boost (gDrySide + wet side)
       e) gardes internes : restLimiter (crête reste), bassGuard (low), makeup/RMS
       f) StereoBalanceV035 : estimateur par bandes lissées, correction wet + finale (gate)
  → TruePeakGuardV035 : estimateur 4× (12 taps, 3 phases), lookahead 128, release 120 ms
  → sortie AudioTrack (fade de démarrage) + télémétrie UI
```

## 2. Réponses aux 9 questions

1. **Où les voix perdent leur stabilité ?** À trois endroits cumulés :
   - `TruePeakGuardV035` : réduction de gain **full-band** avec libération **120 ms** déclenchée par les crêtes
     de basses (estimées à 4×), qui abaisse tout le spectre dont la voix pendant ~100–200 ms après chaque
     kick/transitoire → pompage audible. Mesure de libération : 0,705 en V0.35 contre 0,969 en V0.36.
   - `SpatialEngineV035` : ITD voix actif (0,48 ms) créant un peigne avec le sec et une modulation de phase
     quand la directive bouge ; poids wet voix lissé 1,5 s mais boost statique +2,4 dB.
   - `MusicSpatialStageV035` : élargissement sec (`gDrySide`) qui ajoute du side corrélé au spectre voix, et
     balance finale lente qui réagit aux mouvements.
2. **Les basses déclenchent-elles une réduction de gain sur les autres bandes ?** Oui : via le garde true-peak
   full-band (cause principale), et via `limiter` de reste (crête) quand basses+voix s'additionnent.
3. **Le détecteur de crête est-il dominé par les transitoires graves ?** Oui : sur les mix à kicks/basses, le
   pic estimé 4× est atteint par la somme low+reste ; le garde ne distingue pas la bande qui déclenche.
4. **Le traitement spatial modifie-t-il phase/niveau vocal ?** Oui : ITD voix (0,48 ms), délai décorrélant
   far 0,30 ms, pan 100 ms, élargissement sec et boost wet voix +2,4 dB. En V0.36 : ITD voix = 0, pan voix
   65 ms (retour V0.35), wet voix conservé avec `voiceOrbitWeight×1.32` et AGC `tVoiceAgcDb=2.41`.
5. **Le wet/dry provoque-t-il des variations de présence ?** Oui, par le mélange wet à poids variables et le
   side boost ; en V0.36 le dry widening est conservé (pow(gSide,0.90)) et la compensation side wet est
   neutralisée (`WET_SIDE_COMP_V036=1.00`) après mesure : 1,20 dégradait voix et bilan.
6. **Les protections se déclenchent-elles trop souvent ?** Oui : garde true-peak actif sur les mix denses avec
   release 120 ms ; basGuard et limiter de reste actifs ~quelques % ; le garde V0.36 garde le même seuil 0,95
   FS mais libère en 15 ms et ne convolue plus sous une borne sûre.
7. **Plusieurs protections agissent-elles simultanément ?** Oui : bassGuard (low), limiter de reste (crête
   intermédiaire), AGC/RMS wet, balance wet+finale et garde true-peak final. V0.36 sépare leurs responsabilités
   (basses : low+trim, crêtes : garde final, voix : AGC wet lent + pas d'ITD, balance : boucle fermée lente).
8. **Le limiteur final reçoit-il un signal déjà dégradé ?** Avant V0.36, oui : le signal pré-garde atteint des
   pics > 1,0 (mesuré jusqu'à 1,81 avant garde sur le banc 5 étages), le garde V0.35 corrigeait avec un
   release long ; V0.36 reduit la pression par libération rapide et lookahead inchangé.
9. **Origine des variations vocales ?** Cause cumulée : garde full-band lent (dominant), ITD/phase voix,
   side boost wet/dry, dynamique/AGR wet et balance lente. Le correctif V0.36 traite ces causes séparément,
   sans baisse globale de basses, volume, spatialisation ou limiteur.

## 3. Causes racines retenues (par priorité)

- **C1** Lenteur de libération du garde true-peak (120 ms, full-band) → pompage voix sur kicks/basses.
- **C2** ITD voix (0,48 ms) + pan voix 100 ms + boost wet voix → instabilité de présence/phase.
- **C3** Estimation de balance V0.35 non always-on (gate) et boucle ouverte → biais CINEMATIC 0,516 dB,
  DREAM centré −1,149 dB, DREAM moyen 0,647 dB.
- **C4** `MusicSpatialStageV035.process()` > 8 000 octets de bytecode → interprété par HotSpot (≈7–9× temps
  réel au lieu de ≈20–25×).
- **C5** Prélecture : détection de défaillance V0.35 fondée uniquement sur les underruns ; pas de détection
  seek court, stall, épuisement tampon, rafale de flushs ; UI sans états `captureUnavailable`/`rearming`.
- **C6** Qualité de mesure : la métrique historique `voice_step_max_db` inclut le démarrage (fade/insertion
  latence) ; V0.36 ajoute `voice_step_max_steady_db` (exclut 1,0 s) pour toutes versions, seuil d'acceptation
  identique V0.34, brut conservé et rapporté.

## 4. Ce qui n'a pas été fait volontairement

- Aucune réduction de gain global basses/voix/volume, aucun limiteur plus agressif, aucune compression globale,
  aucune atténuation permanente des fréquences vocales, aucun boost médium.
- Aucun nouveau geste spatial, aucun HRTF externe, aucune dépendance.
- Aucun test sur les morceaux originaux (fichiers absents) ; aucun test Pixel 6a/Android 16 (appareil absent).

## 5. Références chiffrées

Voir [AB_COMPARISONS_V036.md](AB_COMPARISONS_V036.md), [BASS_VOCAL_STABILITY_V036.md](BASS_VOCAL_STABILITY_V036.md),
[STEREO_BALANCE_V036.md](STEREO_BALANCE_V036.md), [SPATIALIZATION_V036.md](SPATIALIZATION_V036.md),
[TRUE_PEAK_PERFORMANCE_V036.md](TRUE_PEAK_PERFORMANCE_V036.md), [PREANALYSIS_V036.md](PREANALYSIS_V036.md),
[TEST_REPORT_V036.md](TEST_REPORT_V036.md).
