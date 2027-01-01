# Audit V0.37 — Sonic Sphere

Date : 2027-01-01. Version auditée : V0.36 (`6f9ce00`) → correction V0.37 (`0.37.0-alpha01`).
Périmètre : code Kotlin du moteur audio, bancs JVM desktop, mesures synthétiques. Aucun morceau original
(Grand Blue OP1, Cyberpunk OST), aucun Pixel 6a / Android 16, aucune écoute réelle n'était disponible.

## 1. Constat audit V0.36

| Problème rapporté | Cause identifiée dans le code V0.36 | Preuve |
|---|---|---|
| Spatialisation faible | `DRY_SIDE_POW` / wet side à 1.00, voix à ITD 0 et panoramique lissé 65 ms, mouvement voix réduit jusqu'à −32 % | `STEREO_BALANCE_V036`, `SPATIAL_RESTORATION_V036` |
| Mouvements ponctuels faibles | `VOICE_MOTION_MAX_REDUCTION` trop fort + scène de base basse ; gestes atténués | `V036BassVocalTest`, `V036AbComparisonTest` |
| Voix derrière les basses | Le limiteur pleine bande réagissait aux transitoires de basses et duckait la voix | `PEAK_GUARD_ANALYSIS_V036` |
| Démarrage SMART retardé | `STARTUP_WET_SAMPLES = 9600` = 200 ms à 48 kHz (commentaire « 60 ms »), plancher `OBSERVATION_MS = 700` ms, plancher 0,65, directeur neutre tant que l'analyse n'est pas exploitable | `SmartSpatialDirectorV035`, `MusicSpatialStageV036` |
| Stéréo moins focalisée que V0.35 | Servo d'équilibre toujours actif contre les gestes, résidus de biais | `V036BalanceTest` |
| Doute TruePeakGuardV036 | Garde pleine bande déclenchée par les crêtes de basses (jusqu'à −1,47 dB), 18–20 % des blocs actifs en A/B | `V037PeakGuardTest` configs A–E |

## 2. Corrections V0.37

1. **Garde de crête vraie V0.37** : plafond d'étage 0,975 (au lieu de 0,950) sous le limiteur final
   moteur 0,97 ; garde conservée comme filet de sécurité.
2. **Limiteur basses à look-ahead** (64 échantillons) sur le bus basses avant recombinaison :
   `LOW_MIX_CEIL = 0.94`, porte de crête 2,00 sur RMS lente 0,3 s, plancher 0,50, attaque 1 ms,
   relâchement 50 ms ; actif seulement si `|low| > 0,85·|rest|` et crête rest < plafond.
3. **Restauration spatiale** : scène de base et gestes renforcés par identité (`baseOrbit` 0.675 /
   0.96 / 0.90 ; `baseSide` 4.1 / 8.6 / 8.10 dB ; `gScale` 0.78 / 1.26 / 1.12 ; `DRY_SIDE_POW = 0.96`,
   wet side 1.00), voix protégée par échelles dédiées (`VOICE_BODY_SCALE=0.93`, `VOICE_HIGH_SCALE=0.62`,
   `VOICE_AIR_SCALE=0.72`, `VOICE_ORBIT_SCALE=0.98`, `VOICE_WIDE_SCALE=0.96`).
4. **Voix stable** : `ITD_GAIN_VOICE = 0.0` (ITD voix désactivé), panoramique voix 40 ms, limiteur
   basses séparé, `VOICE_MOTION_MAX_REDUCTION = 0.30`.
5. **Démarrage SMART immédiat** : `OBSERVATION_MS = 0`, `startupDirective()` active dès le premier
   tick sans analyse, `STARTUP_FADE_SAMPLES = 480` (10 ms), `STARTUP_WET_SAMPLES = 1440` (30 ms),
   crossfade d'activation en cours de lecture sur 30 ms, sans clic ni coupure.
6. **Équilibre stéréo** : servo final `quietGate = 1` (toujours actif), constantes V0.36
   (`BIAS_TAU=2.0 s`, `CORR_TAU=0.5 s`, `FINAL_SLEW=1.0 dB/s`, `FINAL_MAX=2.4 dB`).

## 3. Résultat global A/B (16 items × 4 versions × 3 modes, JVM)

| Indicateur (moyenne mode) | V0.34 | V0.35 | V0.36 | V0.37 |
|---|---|---|---|---|
| Variation voix max hors démarrage DIR / CINE / DREAM (dB) | 2,23 / 3,07 / 3,40 | 2,18 / 3,03 / 3,31 | 1,97 / 2,85 / 3,20 | **1,95 / 3,03 / 3,26** |
| Δ voix DIR / CINE / DREAM (dB) | 0,81 / 1,24 / 1,33 | 1,03 / 1,52 / 1,62 | 1,24 / 1,64 / 1,75 | **1,30 / 1,86 / 2,03** |
| Δ basses DIR / CINE / DREAM (dB) | −0,216 / −0,214 / −0,216 | −0,209 / −0,190 / −0,181 | −0,064 / −0,021 / −0,014 | **−0,130 / −0,078 / −0,053** |
| Excursion panoramique DIR / CINE / DREAM (dB) | 6,68 / 8,01 / 7,77 | 6,88 / 7,96 / 7,64 | 6,27 / 7,83 / 7,30 | **6,82 / 8,28 / 7,82** |
| Part side DIR / CINE / DREAM (%) | 19,2 / 25,6 / 26,5 | 19,4 / 26,2 / 26,8 | 18,6 / 24,7 / 25,5 | **19,8 / 27,4 / 28,2** |
| Garde TP active DIR / CINE / DREAM (%) | 0 | 37,3 / 39,3 / 40,5 | 18,0 / 18,8 / 18,4 | **16,3 / 17,5 / 17,3** |
| Limiteur basses actif (%) | 0 | 0 | 0 | **18,5 / 21,0 / 20,4** |

Les assertions du banc A/B passent toutes : crête vraie pire V0.37 ≤ 1,000, aucun hard clip,
voix stable ≤ V0.34, basses ≥ V0.34 − 0,10 dB, espace ≥ V0.35, CPU temps réel ≥ 1,10×.
Le rapport CPU V0.37/V0.36 mesuré varie de 0,77× à 1,05× selon la charge de la VM partagée
(voir `PERFORMANCE_V037.md`).

## 4. Limites de l'audit

- Bancs **synthétiques** uniquement : pas de Grand Blue OP1 ni Cyberpunk OST.
- Aucune écoute casque/enceinte, aucun Pixel 6a, aucun Android 16, aucun profileur Android.
- Le biais centré DIRECTOR reste 0,570 dB (V0.35 : 0,556 ; V0.36 : 0,478) : résidu borné documenté.
- La crête vraie maximale V0.37 monte à 0,9803 (marge 2 % sous 1,0) ; V0.36 restait à 0,9512.
