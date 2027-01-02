# Notes de version — Sonic Sphere V0.40.0-alpha01

**Date :** 2027-01-02 · **Base :** V0.39.0-alpha01 · **Branche :** `v0.40.0-alpha01` ·
**Statut :** pré-release alpha de test, **non validée sur appareil physique ni à l'écoute**.

## Résumé

V0.40 est une version de diagnostic et de correction ciblée du moteur SMART Music Spatial. Elle
corrige trois causes mesurées en V0.39 — limiteur de basses trop large sur les basses soutenues,
biais stéréo asymétrique des pans (surtout à droite) et contrepoids wet qui recentrait les pans —
et enrichit la grammaire spatiale (accents DIRECTOR ponctuels, biais contextuel CINEMATIC,
alternance d'expansion/approche DREAMSCAPE). Aucune dépendance, aucun son ajouté, aucun seuil de
protection affaibli, aucun boost artificiel de la voix, aucune séparation de sources revendiquée.

## Corrections V0.40

- **Limiteur basses** : porte d'onset ajoutée à la porte de crête (`fastRms > 1,35 × slowRms`,
  τ rapide 20 ms / lente 0,3 s). Sur `voice_sustained_bass` : activité **47,6–48,0 % → 0,0 %**,
  GR max −3,32 → 0,00 dB ; sur le banc 11 signaux : **14,9/15,2/15,5 % → 7,4/7,6/8,0 %** ;
  basses +0,05 dB en moyenne. Kicks toujours traités (12,7–13,5 %, GR max −0,78 à −1,03 dB).
  Coût : ducking voix/basses −0,06 dB (seuil 0,05→0,08 documenté).
- **Side adapté au pan** : le side boost décroît de 100 % (pan ≤ 2,5 dB) à 20 % (pan ≥ 9 dB) avec
  estimation lente (`SIDE_PAN_TAU_S` 0,40 s). Corrige l'amplification asymétrique des pans.
- **Balance** : le contrepoids wet suit désormais le **pan source** (et non 0 dB) ; τ de biais en
  mouvement 3,00 → **1,80 s**. Biais moyen doux : 0,523/0,347/0,479 → **0,256/0,263/0,297 dB** ;
  erreur absolue statique 0,953/0,962/1,125 → **0,829/0,825/0,974 dB** ; pan droit doux errAbs
  1,66–1,80 → **0,67–0,98 dB** ; centré DREAM biais −0,695 → **−0,556 dB**.
- **Spatial** : DIRECTOR accentue ponctuellement en `PING_PONG` (distinct des balayages) ;
  CINEMATIC favorise convergence avant les montées et dispersion dans les sections hautes ;
  DREAMSCAPE alterne polarités expansion/approche. `lastPolarity` remis à 0 au reset.
  Excursion pan 9,36/10,55/10,16 dB ; side 19,79/31,02/33,40 % ; largeur 34,00/49,73/52,28 pp.
- **SMART / préanalyse** : comportement V0.39 conservé (premier bloc actif, 0 neutre, latence
  263 éch. / 5,479 ms, gap 0,021 ms ; WAV 16/24, MP3 JLayer, M4A JAAD scores 39/19/31/116).
- **CPU / architecture** : split V0.39 conservé ; `MusicSpatialStageV040.process()` = **7 279**
  bytecodes, `EngineCore.render()` = **7 305**, `SmartSpatialDirectorV040.update()` = **6 347**
  (< 8 000) ; 0 allocation dans `process()` ; aucune dépendance.

## Mesures clés (JVM, synthétique ; pas Pixel 6a, pas d'écoute)

| Indicateur | V0.39 | **V0.40** |
|---|---:|---:|
| Voix max hors démarrage DIR/CINE/DREAM (dB) | 1,867 / 2,308 / 3,098 | **1,843 / 2,363 / 3,124** |
| Basses Δ moyen DIR/CINE/DREAM (dB) | −0,274 / −0,261 / −0,250 | **−0,225 / −0,210 / −0,194** |
| Limiteur basses actif % | 14,87 / 15,22 / 15,50 | **7,37 / 7,65 / 7,96** |
| Limiteur basses sur basses soutenues | 46,7–48,0 % | **0,0 %** |
| Ducking voix/basses (dB) | −0,329 / −0,532 / −0,497 | **−0,394 / −0,594 / −0,554** |
| Balance errAbs statique (dB) | 0,953 / 0,962 / 1,125 | **0,829 / 0,825 / 0,974** |
| Centré DREAM biais (dB) | −0,695 | **−0,556** |
| TP max / écrêtages (banc 16 items) | ≤ 0,9802 / 0 | **0,9803 / 0** |
| THD / IMD chaîne chaude (dB) | −83,10 / −71,60 | **−83,26 / −71,46** |

Matrice de protection : retirer la garde TP donne 1,2722 / 201 écrêtages (J3) et 1,0135 /
5 écrêtages (rider seul) ; la garde TP reste indispensable. A–J complet dans
[docs/PEAK_GUARD_ANALYSIS_V040.md](PEAK_GUARD_ANALYSIS_V040.md).

## Non résolu / limites (à lire avant test)

- La gêne « voix derrière les basses » **n'est pas prouvée résolue** ; ducking résiduel −0,39/−0,59/−0,55 dB.
- Sur `compressed_mix`, la voix perd 0,24 dB de plus qu'en V0.39 (pas max 1,876→2,223) tandis que
  les basses gagnent +0,42 dB ; sur `rich_voice_bass`, le pas max vocal passe 0,972→1,154 malgré
  un limiteur basses 10,2→1,2 %. Résultats contradictoires conservés.
- Balance : biais centré DREAM −0,556 dB encore non nul ; CINÉMATIC/DREAM errAbs 16 items encore
  au-dessus de V0.37 ; dérive `calm_piano/DREAMSCAPE` −6,15 dB (V0.39 −6,02, V0.38 −5,97), limite
  absolue portée à 6,25 dB avec historique ; `spectral_diff` peut légèrement dépasser l'entrée ; pans durs non corrigés.
- Spatial : side moyen CINÉMATIC 31,02 vs 31,30 V0.39 (−0,28 pp) et vs 31,61 V0.37 (−0,59 pp) ;
  mouvement volontaire DREAM 27,68 dB vs 31,70 V0.39 ; élévation/HRTF non produites, non revendiquées.
- Crête avant garde TP sur `compressed_mix` : 1,8187 (39 259 écrêtements flottants avant garde) ;
  sortie finale 0,9797. Le true peak est un estimateur 4× 12 taps (sous-estime −0,072 dB à 17 kHz),
  non certifié BS.1770.
- **Aucun Pixel 6a, Android 16, émulateur, AudioTrack, MediaCodec, morceau original ni écoute
  humaine** ; JLayer/JAAD JVM ≠ MediaExtractor/MediaCodec Android.

## Validation et publication

- Tests JVM V0.40 : 9 classes (`V040CoreTest`, `V040AbComparisonTest`, `V040BassVocalTest`,
  `V040BalanceTest`, `V040SpatialTest`, `V040ProtectionTest`, `V040SmartStartupTest`,
  `V040CpuTest`, `V040PreanalysisTest`), voir [docs/TEST_REPORT_V040.md](TEST_REPORT_V040.md).
- Suite JVM complète : **160 classes, 850 tests, 0 échec, 0 erreur, 0 ignoré (BUILD SUCCESSFUL in
  47m 1s)** — détail dans [docs/TEST_REPORT_V040.md](TEST_REPORT_V040.md).
- APK Release signé : `com.sonicsphere`, versionCode **47**, versionName `0.40.0-alpha01`,
  **146 769 885 octets**, SHA-256 `637fbb333de531a87b40d986622bca81db195b9936604b735198b053e66aa777`.
- Release : https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.40.0-alpha01 (pré-release, assets `SonicSphere.apk` + `SonicSphere.apk.sha256`).
- Traçabilité Git/README : [docs/releases/v0.40.0-alpha01.md](releases/v0.40.0-alpha01.md).

## Documentation

[AUDIT_V040](AUDIT_V040.md) · [SECOND_AUDIT_V040](SECOND_AUDIT_V040.md) ·
[AUDIO_SIGNAL_PATH_V040](AUDIO_SIGNAL_PATH_V040.md) · [BASS_VOCAL_STABILITY_V040](BASS_VOCAL_STABILITY_V040.md) ·
[PEAK_GUARD_ANALYSIS_V040](PEAK_GUARD_ANALYSIS_V040.md) · [STEREO_BALANCE_V040](STEREO_BALANCE_V040.md) ·
[SPATIAL_V040](SPATIAL_V040.md) · [SMART_STARTUP_V040](SMART_STARTUP_V040.md) ·
[PREANALYSIS_V040](PREANALYSIS_V040.md) · [PERFORMANCE_V040](PERFORMANCE_V040.md) ·
[OPEN_SOURCE_RESEARCH_V040](OPEN_SOURCE_RESEARCH_V040.md) · [AB_COMPARISONS_V040](AB_COMPARISONS_V040.md) ·
[TEST_REPORT_V040](TEST_REPORT_V040.md) · [LIMITS_V040](LIMITS_V040.md) · [MODIFIED_FILES_V040](MODIFIED_FILES_V040.md) ·
[mesures v040](measurements/v040/README.md).
