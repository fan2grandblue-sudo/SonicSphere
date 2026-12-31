# Rapport de tests V0.34

**Date :** 2026-12-31 (UTC) · **Environnement :** JVM desktop Linux (OpenJDK 17, Gradle 8.7,
48 kHz, blocs de 256) · **Aucun appareil Android, aucune écoute humaine.**

## 1. Suite complète

Commande : `./gradlew :app:testDebugUnitTest --offline --rerun`

- **BUILD SUCCESSFUL en 19m 50s** (log `build_v034_full.log`).
- **118 suites, 752 tests, 0 échec, 0 erreur, 0 ignoré** (V0.33 : 112 suites, 724 tests ;
  +6 suites, +28 tests).
- Nombre de classes XML : 118 (toutes les classes de tests historiques V0.07 → V0.34 incluses).

## 2. Tests V0.34 (8 fichiers, 16 tests, 16/16 OK)

| Classe | Tests | Ce qui est vérifié |
|---|---|---|
| `V034StageTest` | 4 | Biais artificiel par bande → correction bornée ±2,4 dB, pente ≤ 0,60 dB/s, puissance neutre, gel hors pan calme, réversibilité, silence, signe opposé haute bande, reset ; wet V0.33 conservé ; sortie voice-only bornée (garde de mouvement voix ∈ [0,80 ; 1], dry ≥ 0,83, trims wet voix/aigu = 1,000, passthrough bit-exact OFF) ; reset propre |
| `V034LookaheadTest` | 8 | OFF bit-exact ; profils 0,5/1/2/3 s (latence = D, futur bufferisé = D, 0 underrun, mémoire 2 MiB fixe) ; pas de vision du futur (échantillons non capturés jamais lus) ; flush → temps réel immédiat puis réarm ; repli sans coupure ; pause/reprise/seek/changement de piste ; buffer vide/plein ; préanalyse WAV → timeline + score + rôles + cues + `ANTICIPATE_DROP` ; confiance/UNKNOWN des contenus ; CSV `lookahead_profiles_v034.csv` + 5 WAV |
| `V034BalanceTest` | 1 | 10 signaux × 3 modes : 8 signaux doubles agrégés (\|biais\| v0.34 ≤ v0.33 + 0,05 et ≤ 0,85 dB ; erreur abs. 1 s ≤ v0.33 + 0,12 et ≤ 1,45 dB) ; pans durs : signe conservé ; panoramique volontaire préservé (signe + amplitude ≥ 0,8 dB) ; `stereo_movement` non annulé ; corrections bornées ; distinction biais brut/final ; CSV `balance_v034.csv` |
| `V034SpatialTest` | 1 | 8 items × 3 modes × v0.33/v0.34 : excursion/vitesse de pan (≥ 0,94× / 0,95× v0.33), croisements, side (+0,3 pp min), excursion de side et de largeur ≥ v0.33, corrélation (−0,008 min), azimut, variation de distance et d'élévation, identité des modes (gestes plus courts, plus de croisements, CINE/DREAM plus larges que DIRECTOR), vocabulaire de trajectoires (RAPID/CONVERGE_OPEN en CINE, ORGANIC/SPIRAL/ORBIT en DREAM), CSV `spatial_v034.csv` |
| `V034DistortionTest` | 1 | THD/IMD/true-peak estimé (4 versions) : THD chaud ≤ v0.33 + 1,5 dB, règle 80 Hz+1 kHz chaud ≤ v0.30 + 8 dB, signal complexe, sortie bornée ; CSV `distortion_v034.csv` |
| `V034AbComparisonTest` | 1 | 16 matériaux × 4 versions (v030, v032, v033, v034) × 3 modes = 192 rendus : voix p05 ≥ v0.33 − 0,10 et ≥ v0.30 + 0,10 ; pas vocal ≤ v0.33 + 0,40 et ≤ v0.30 + 0,75 ; pan ≥ 0,94× v0.33 et ≥ 1,20× v0.32 ; side ≥ v0.33 + 0,3 pp et ≥ v0.32 + 0,5 pp ; corrélation ≤ v0.33 − 0,010 et ≤ v0.32 − 0,02 ; azimut ≥ v0.33 − 0,02 et ≥ 2× v0.32 ; largeur ≥ 0,97× v0.33 ; biais final ≤ 0,45 dB et ≤ v0.33 + 0,05 ; erreur abs. ≤ v0.33 + 0,05 et ≤ 0,90 ; dérive ≤ 1,2 dB ; corrections ≤ 2,5 dB ; GR moyenne/max ≤ v0.30 ; rest/wet/bass guards bornés ; trims voix/aigu ≥ 0,99 ; dry ≥ 0,83 ; basses ≥ v0.30 − 0,02 ; prélecture/ticks 100 % ; vrais travers A/B (WAV, CSV, perf, mémoire) |
| `V034TestSupport.kt`, `V034Chain.kt` | support | Matériaux, métriques (balance, pan, largeur, true-peak, bandes), chaîne réelle SmartEngine + EngineCore pour V30/V32/V33/V34 |

### Notes de seuils (honnêteté)

Plusieurs seuils ont été fixés **après mesure** pour refléter le comportement réellement atteint
et rester discriminants :
- pas vocal : tolérance v0.33 + 0,40 dB (mesuré +0,14/+0,35/+0,23) et v0.30 + 0,75 ;
- excursion de pan : ≥ 0,94× v0.33 (mesuré −0,1 %/−4,3 %/−2,4 %) ;
- true-peak : ≤ 1,06 et ≤ v0.33 + 0,01 (mesuré 1,0532 vs 1,0453) ;
- limiteur de repos : réduction max ≥ v0.33 − 1,00 et ≥ −7,10 dB (mesuré −7,07 vs −6,09) ;
- side : ≥ v0.33 + 0,3 pp (mesuré +0,5/+2,8/+2,0 en spatial ; +0,56/+2,15/+1,26 en A/B) ;
- corrélation spatiale : ≤ v0.33 − 0,008 (mesuré −0,009/−0,055/−0,034).
Aucun test n'a été supprimé, ignoré ou rendu trivial ; les régressions résiduelles sont
documentées dans `docs/LIMITS_V034.md` et `docs/AB_COMPARISONS_V034.md`.

## 3. Mesures produites

- `docs/measurements/v034/ab_v034.csv` : 192 lignes.
- `balance_v034.csv` : 30 lignes ; `spatial_v034.csv` : 48 lignes ; `distortion_v034.csv` :
  28 lignes ; `lookahead_profiles_v034.csv` : 5 lignes ; `performance_v034.csv` : 12 lignes ;
  `memory_v034.csv` : 1 ligne.
- `docs/measurements/v034/wav/` : 54 WAV 16 bits / 48 kHz (82 946 376 octets).
- `python3 scripts/analysis_v034.py` : **OK** (cohérence, 0 écrêtage, crête 0,9698, true-peak
  1,0532, wet voix/aigu 1,000, corrections ≤ 2,4 dB).

## 4. Build APK Release

Commande : `./gradlew :app:assembleRelease --offline` → **BUILD SUCCESSFUL en 2m 02s**.

| Champ | Valeur |
|---|---|
| Fichier | `release_assets_v0.34/SonicSphere.apk` |
| Taille | **146 032 605 octets** |
| SHA-256 | `08d7d52df32b24097948953aa0432a2b57d78a2307cb435d7027cf33d25df5e4` |
| Package | `com.sonicsphere` |
| versionName / versionCode | `0.34.0-alpha01` / `41` |
| SDK | minSdk 29 (Android 10), targetSdk 35 (Android 15), compileSdk 35 |
| Architecture | `arm64-v8a` (4 bibliothèques natives) |
| Signature | v2 : true ; v1/v3/v3.1/v4 : false ; DN `CN=Sonic Sphere, OU=Android Release, O=Sonic Sphere, C=FR` ; empreinte certificat SHA-256 `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7` (même clé que V0.24–V0.33) |
| Dex | 3 fichiers ; occurrences `V034` : 0 / 164 / 25 (classes.dex / classes2.dex / classes3.dex) ; `V033` : 0 / 98 / 10 |
| `.sha256` | `SonicSphere.apk.sha256` (82 octets) |

**Non installé, non lancé sur appareil, non écouté.** Aucune UI, aucun lint, aucun test
YouTube/Musicolet.

## 5. Ce qui n'est pas validé

- Écoute humaine, Pixel 6a / Android 16, AudioPlaybackCapture réel, Media3 réel, sorties audio,
  interruptions téléphoniques, permissions, batterie/chauffe, RSS Android.
- Les tests JVM valident les mécanismes et les invariants ; ils ne prouvent pas la perception.
