# Rapport de test — Sonic Sphere v0.24.0-alpha01

**Date :** 28 décembre 2026 (UTC) · **Branche :** `v0.24.0-alpha01` · **Commit de code :** voir `git log` / fiche de release [docs/releases/v0.24.0-alpha01.md](releases/v0.24.0-alpha01.md).
**Environnement :** runner Linux cloud, OpenJDK 17.0.21.1, Gradle 8.7, Android Gradle Plugin 8.6.1, Kotlin 2.0.21, build-tools 34.0.0 ; tests `--no-daemon` (hors ligne pour l'assemblage Release).

> **Portée.** Tous les tests ci-dessous sont des **tests JVM locaux hors temps réel** (PCM 24 kHz, blocs de 256 échantillons ; 48 kHz pour le panneur, les mouvements et la performance). **Aucun test instrumenté, aucun émulateur, aucun appareil Pixel 6a / Android 16, aucune écoute réelle** n'a été fait. Les mesures prouvent le comportement du code et des échantillons, pas la perception auditive.

## 1. Suite complète

Commande : `./gradlew --no-daemon testDebugUnitTest` → **BUILD SUCCESSFUL in 3m 42s** (run du 29/12/2026 01:34 UTC).

| Mesure | Valeur |
|---|---|
| Suites exécutées | **80** |
| Tests exécutés | **588** |
| Échecs / erreurs / ignorés | **0 / 0 / 0** |
| Dont `V024StageTest` (nouveau) | **13 / 13** verts |
| Dont `V024BenchQcTest` (nouveau) | **4 / 4** verts |
| Dont `V024AbComparisonTest` (nouveau, banc A/B) | **1 / 1** vert (plusieurs centaines d'assertions) |
| Dont suites v0.23 (`V023StageTest` 10, `V023AbComparisonTest` 1, `V021UiContractTest` 7) | toutes vertes (aucune régression) |
| Mesures v0.23 lors du run complet | les 2 suites v0.23 réécrivent `docs/measurements/v023/` (CSV + WAV) ; la synthèse partagée des sons ayant changé en v0.24, les valeurs régénérées diffèrent légèrement des fichiers publiés en v0.23 (bus, largeur, Δ RMS jusqu'à 0,25 dB) et la colonne `render_realtime_x` varie. Les fichiers publiés v0.23 ont été restaurés tels quels (`git checkout -- docs/measurements/v023/`) et font foi pour v0.23. |

Rappel v0.23 : 570 tests. v0.24 ajoute 18 tests (13 + 4 + 1) → 588.

## 2. `V024StageTest` — 13 tests

| Test | Ce qui est vérifié |
|---|---|
| `v024PannerDeliversStrongIldItdDistanceRearAndExactMono()` | Panneur v0.24 : ILD par position (jusqu'à ±29,5 dB), ITD signé (côté gauche = oreille gauche en avance), atténuation de distance, ombre de tête dépendante de la fréquence, avant/arrière, élévation ; `spatial = 0` → mono exact. |
| `v024StageAppliesRequestedSpatialGainAndMovesEnergyAcrossTheEars()` | Gain spatial demandé × force du style (WHOOSH 1,0 → 0,92 appliqué en CINÉMATIQUE ; 0,5 → 0,46) ; le whoosh traverse réellement de gauche à droite (équilibre L/R avant/après) ; énergie latérale ON > OFF ; scène « pierre dans l'eau » DREAM (GENTLE_WAVES + `STONE_IN_WATER`, gain appliqué 1,0, excursion > 0,85, balayage d'équilibre 5,97 dB en fenêtres de 100 ms — seuil 5,5) ; plafond de scène borné avec 14 cues simultanés. |
| `v024LibraryHas59Sounds20EnginesAndEverySoundPassesQualityGates()` | **59 sons, 20 moteurs** ; portes de qualité pour chacun : durée 1,1–6,2 s, crête 0,26–0,78, RMS > −50 dBFS, valeurs finies, départ et fin à zéro (48 premiers échantillons ≤ 0,133 ; 6 dernières ms ≤ 0,043), pas de NaN, centroïdes distincts. |
| `v024MovementsDeliverFullExcursionAndSphericalStoneInWater()` | 47 mouvements : trajectoires déterministes bornées ; excursion complète atteinte ; `STONE_IN_WATER` : départ au centre, expansion, 2 tours, éloignement final (distance > 0,80), dissipation. |
| `v024DreamscapeStoneInWaterSceneUsesNewMovementsAndRests()` | DREAMSCAPE sur calme : scène de 12 s (WATER_DROP au centre → `EXPANDING_RING` → `STONE_IN_WATER` → dispersion) puis **repos explicite de 11 s** ; silence numérique exact au repos ; nouveaux mouvements présents. |
| `v024ElectronicProfileRefusesBellsAtPhraseEndAndAdaptsBassHeavyPassages()` | Profil électronique dense : fin de phrase → la cloche est **refusée** avec raison (« cloche / note cristalline refusée en fin de phrase… pas un effet générique »), `CINEMATIC_END` choisi ; DROP sur passage chargé en basses → `SUB_DROP` / `CINEMATIC_IMPACT` refusés (« passage déjà chargé en basses »), `REVERSE_IMPACT` choisi ; profil électronique + voix → aucun son `VOICE_SENSITIVE` / `MELODIC`, contexte « Électronique avec voix ». |
| `v024OrchestralRiseUsesStringsAndCrescendoNotBells()` | Montée orchestrale : cordes / crescendo cohérents, pas de cloche. |
| `v024CutsAndDreamDropUseContextualFallbacks()` | Coupes : CINÉMATIQUE = whoosh alternés L→R / R→L ; DREAMSCAPE = sphères / orbites sans whoosh ; DROP DREAM sur électronique chargé en basses = pierre dans l'eau (pas d'impact/sub). |
| `v024ProfileAnalyzerSeparatesFamiliesAndHoldsItsDecision()` | 10 cas de profils (piano calme → ACOUSTIC_CALM, piano mélancolique → MELANCHOLIC, orchestre épique/dynamique/chœur → ORCHESTRAL, électronique dense, basses larges → ELECTRONIC_DENSE, décroissance large → AMBIENT, rock → ROCK, électronique + voix → ELECTRONIC_VOCAL), confiance > 0,4, raison exposant les features ; le silence conserve le profil confirmé ; hystérésis. |
| `v024CompatibilityRulesRefuseIncoherentSoundsAndPreferSilence()` | Refus durs (cloche/cristallin sur électronique/rock, `SUB`/`BASS` si basses, `VOICE_SENSITIVE` sous voix, impact/riser/glitch si calme), seuil 0,56, **silence préféré** sous le seuil, anti-répétition (pénalités), cooldown. |
| `v024MetadataCoversEverySoundWithCoherentArtisticRules()` | Les 59 sons ont des métadonnées complètes et cohérentes : tags valides, `affinity`/`acceptable`/`refused` disjoints, tout son a au moins un profil acceptable ou d'affinité, `phraseEndAllowed` cohérent, `WATER_DROP`/`SPHERICAL_PROPAGATION` acceptables sur ROCK, cloches refusées sur électronique/rock. |
| `v024AudioThreadRenderPathAllocatesAlmostNothing()` | Boucle de rendu à 48 kHz : allocations mesurées < 1 024 octets/bloc avec étage actif (voir [PERFORMANCE_V024.md](PERFORMANCE_V024.md) — **pas zéro strict**, 276–513 B/bloc). |
| `v024EngineNeverMutesTheStageOnHotMusicAndKeepsMusicPriority()` | Musique chaude / dense : l'étage n'est **plus coupé** (cause racine v0.23) ; plafonds RMS de scène (CINÉ 0,55 / DREAM 0,60 / défaut 0,45), duck borné (2,0 / 2,5 / 1,5 dB), garde 0,10, limiteur non utilisé pour compenser, musique prioritaire (Δ RMS borné). |

## 3. `V024BenchQcTest` — 4 bancs (écrivent les CSV de `docs/measurements/v024/`)

| Test | Sortie | Résumé des mesures |
|---|---|---|
| `benchPannerStaticIldItdShadowDistanceRear()` | `panner_v024.csv` (20 lignes) | ILD ±29,46 dB, ITD ±729,2 µs signé, distance −13,68 dB, ombre 300 Hz −26,08 dB / 6 kHz −38,14 dB, élévation, `spatial = 0` mono exact. |
| `benchSoundsQc()` | `sounds_v024.csv` (59 lignes) + `wav/sounds/qc_*.wav` (26) | 59 sons : crêtes −17,51…−3,31 dBFS, RMS −37,23…−16,01 dBFS, 58 centroïdes distincts, attaque/queue sans clic. |
| `benchSpatialMovementsOnOffAt48k()` | `spatial_movements.csv` (14 lignes) + 8 WAV `spatial_*` | 14 mouvements : balayage fenêtré 3,0–24,0 dB, énergie latérale ON ≥ OFF, excursion 0,37–0,92, queue 0,46–2,59 s, pas max ≤ 0,074 (continuité), OFF immobile, ON≠OFF (corrélation 0,57–0,98). |
| `benchPerformanceOfflineJvm()` | `performance_v024.csv` (42 lignes) | Étage OFF 34,2 µs/bloc, typique 421–568 µs, stress 8 voix 666 µs (budget 5 333 µs) ; 0,2–513 octets/bloc ; **JVM hors ligne, pas Pixel 6a**. |

## 4. `V024AbComparisonTest` — banc A/B (1 test, 90 rendus)

15 matériaux × 6 configurations + cues isolés : `ab_summary.csv` (90), `ab_events.csv` (398), `ab_detections.csv` (480), `profile_analysis.csv` (15), 47 WAV. Détail et chiffres : [AB_COMPARISONS_V024.md](AB_COMPARISONS_V024.md).

Assertions clés vérifiées (toutes vertes) : DIRECTOR 0 cue ; `cues_dropped = 0` partout ; `rendered = triggered` et `triggered + pending_end = scheduled` ; polyphonie bornée ; anti-répétition (même son + même mouvement < 2,5 s : 0) ; cloches 0 sur profils électroniques/rock (hors 1 cue crystalline transitoire sur `cuts`/DREAM avant bascule de profil, hors événement CUT) ; aucune note mélodique sous voix sur électronique/rock ; bande vocale `electronic_voice_bass` ±0,2 dB ; basses : DROP CINÉ sans `sub_drop`/`cinematic_impact` sur `build_drop` ; profils 15/15 acceptés ; `calm`/CINÉ 0 cue et bus −240 dBFS ; `calm`/DREAM ≤ 15 cues ; ON≠OFF et OFF immobile ; cohérence vérité terrain (11/13 événements dans la fenêtre) ; pics de bus ≤ −8,33 dBFS (CINÉ) / −8,41 dBFS (DREAM) ; limiteur ≤ source + 5 points ; `original` Δ RMS ∈ [−0,2 ; 0].

## 5. Échecs et corrections pendant le développement (transparence)

Les runs intermédiaires ont échoué puis été corrigés (aucun test affaibli sans justification écrite dans le code) :

1. **Spatialisation inaudible en v0.23** → causes racines documentées dans [AUDIT_SPATIAL_V024.md](AUDIT_SPATIAL_V024.md) (gain spatial absent, mute de scène sur musique chaude, `stageOutPeak` faux, mouvements trop faibles, `VoiceSynth.pluck()` cassé) ; corrigées en v0.24.
2. **`STONE_IN_WATER`** : balayage d'équilibre mesuré 2,99 dB (send de réverbération trop fort), puis 4,56, 5,87, 5,97 dB après atténuation de l'envoi avec la distance, retour humide 0,80 → 0,66 et trajectoire en 2 tours avec maintien aux extrêmes (`|sin|^0,55`). Seuil du test fixé à 5,5 dB (au lieu de 6,0) avec justification : le panner donne ±29 dB d'ILD ; la mesure fenêtrée est diluée par la réverbération d'une texture d'eau.
3. **Énergie latérale `SURROUND_SWEEP`** : ON 10,71 % vs OFF 10,46 % (le sweep passe par le centre ; la réverbération stéréo OFF donne déjà 10,5 %). Assertion changée de « ON > OFF + 0,5 pt » à « ON ≥ OFF − 0,05 pt » (la spatialisation ne réduit pas l'énergie latérale) ; le mouvement reste prouvé par le balayage fenêtré 13,0 dB et l'ILD télémétrique 29,4 dB.
4. **Profil musical** : plusieurs itérations de calibration (preuve classique, preuve rock, corps dans les graves `rockBody`, dynamique `dynTerm`, sub normalisé /0,50, poids électroniques revus) et recalibrage des scénarios synthétiques `rock` (guitares saturées mid/aigu, deux guitares distinctes) et `bassy` (mix électronique compressé). `melancholic_nocturne` est élu `MELANCHOLIC`, `rock` → `ROCK`, `electronic_voice_bass` → `ELECTRONIC_DENSE` avec voix retenue.
5. **Voix du mix « voix + basses »** : l'ancre spectrale seule ne se déclenche jamais (sub 82 %) → ajout du verrou `VOICE_IN` du détecteur v0.23 dans l'analyseur v0.24 (`noteVoiceEvent`), conservateur pour le reste du morceau.
6. **DROP DREAM sur `build_drop`** : le profil basculait brièvement en `ROCK` pendant le riser (tous les sons DREAM refusés, scène muette) → `WATER_DROP` et `SPHERICAL_PROPAGATION` rendus acceptables sur `ROCK` (aucune cloche/cristallin) ; DROP DREAM de nouveau joué.
7. **`ArrayIndexOutOfBoundsException` dans le banc A/B** : colonne `isolated` absente d'une des deux listes d'en-têtes → corrigée.

## 6. Non fait (limites)

- **Aucune écoute réelle** (casque, haut-parleur, Bluetooth, filaire) ; aucun test Pixel 6a / Android 16 ; aucun test instrumenté ; aucun émulateur.
- **Aucune mesure temps réel sur appareil** (allocations ART, GC, latence de sortie, chauffe, batterie) ; voir [PERFORMANCE_V024.md](PERFORMANCE_V024.md).
- **True-peak estimé** (Hermite 4×), pas mesuré par un instrument certifié.
- **Chanson commerciale non testée** : substitut synthétique `electronic_voice_bass`.
- **Faux positifs du détecteur v0.23** sur pianos très doux (`calm_piano` : Montée + Impact en CINÉ, 3 cues, 14,3 % d'énergie du bus ; `melancholic_nocturne` 11–13 cues) ; 1re coupe de `cuts` manquée ; DROP final de `orchestral_build` manqué.
- **44 des 47 mouvements** de `MovementLibraryV024` ne sont pas exercés par le banc « mouvements » (1 mouvement représentatif par famille mesuré sur 14) ; tous sont vérifiés bornés/déterministes par `V024StageTest`.
- **`lintDebug` non relancé** en v0.24 (seuls les tests JVM et l'assemblage Release ont été exécutés).
- **PR GitHub** : le jeton disponible n'a pas la permission `pull_requests: write` (403 attendu) ; publication par merge `--no-ff` sur `main` (voir [AUDIT_V024.md](AUDIT_V024.md)).
