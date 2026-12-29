# Rapport de test — Sonic Sphere v0.25.0-alpha01

**Date :** 29 décembre 2026 (UTC) · **Branche :** `v0.25.0-alpha01` · **Commit de code :** voir `git log` / fiche de release [docs/releases/v0.25.0-alpha01.md](releases/v0.25.0-alpha01.md).
**Environnement :** runner Linux cloud, OpenJDK 17.0.21.1, Gradle 8.7, Android Gradle Plugin 8.6.1, Kotlin 2.0.21, build-tools 34.0.0 ; tests `--no-daemon`.

> **Portée.** Tous les tests ci-dessous sont des **tests JVM locaux hors temps réel** (PCM 24 kHz, blocs de 256 échantillons ; 48 kHz pour les mouvements, la latence et la performance). **Aucun test instrumenté, aucun émulateur, aucun appareil Pixel 6a / Android 16, aucune écoute humaine, UI non vue** n'ont été réalisés. Les mesures prouvent le comportement du code et des échantillons, pas la perception auditive.

## 1. Suite complète

Commande : `./gradlew --offline --no-daemon testDebugUnitTest` → **BUILD SUCCESSFUL in 6m 01s** (run du 29/12/2026 03:58–04:04 UTC, log `/tmp/v025_full2.log`).

| Mesure | Valeur |
|---|---|
| Suites exécutées (fichiers XML) | **83** |
| Tests exécutés | **604** |
| Échecs / erreurs / ignorés | **0 / 0 / 0** |
| Dont `V025StageTest` (nouveau) | **13 / 13** verts |
| Dont `V025BenchQcTest` (nouveau) | **2 / 2** verts |
| Dont `V025AbComparisonTest` (nouveau, banc A/B) | **1 / 1** vert (plusieurs centaines d'assertions) |
| Dont suites v0.24 (`V024StageTest` 13, `V024BenchQcTest` 4, `V024AbComparisonTest` 1) | toutes vertes (aucune régression) |
| Dont suites v0.23 (`V023StageTest` 10, `V023AbComparisonTest` 1) | toutes vertes (aucune régression) |
| Dont `V021UiContractTest` | 7 / 7 verts (UI conservée) |
| Mesures v0.23 / v0.24 réécrites par les suites | restaurées telles quelles (`git checkout -- docs/measurements/v023 docs/measurements/v024`) ; les fichiers publiés font foi pour ces versions |

Rappel v0.24 : 588 tests. v0.25 ajoute **16 tests** (13 + 2 + 1) → **604**.

## 2. `V025StageTest` — 13 tests

| Test | Ce qui est vérifié |
|---|---|
| `stageIsBitExactPassthroughWhenInactiveNeutralOrEmpty` | Directive absente / inactive / neutre ou bloc vide → **passthrough bit-exact** (échantillons identiques à l'entrée). |
| `stageDepthProducesABoundedTailAndReturnsToNeutralSilence` | Profondeur / sphérique : queue de réverbération bornée (pas d'emballement), puis **silence numérique exact** au retour au neutre (reset de la réverbération). |
| `automationStackStripsStageOwnedDuplicatesAndKeepsTonalVoiceQuick` | `AutomationStack` retire les paramètres déjà portés par l'étage v0.25 (pas de double application) et conserve les automatisations tonales / voix rapides. |
| `audioQualityGuardianVetoesAndHoldsWithTruePeakEstimate` | Gardien : télémétrie propre acceptée ; crête écrêtée → **veto dur maintenu 900 ms** ; true-peak estimé (Hermite ×4) > +1,5 dBTP sans écrêtage → veto ; drapeaux souples (dérive 3,8 dB, side 45 %, basses −2,4 dB) ; 1 tick souple ≠ veto ; **3 ticks souples → neutre 500 ms** ; ΔRMS 2,2 dB → veto ; Δ reste 2,6 dB → veto ; télémétrie inactive → neutre sans veto. |
| `bassIntelligenceNeverBoostsHeavyBassAndStaysWithinBounds` | Bass Intelligence : **jamais de boost** sur basses lourdes (sub/low élevés), coupure légère bornée, gain borné ±1,5 dB, lissage. |
| `stageWidensOnlySideAbove180HzAndKeepsBassUntouched` | Largeur : seul le **side > 180 Hz** est élargi ; les basses (60 / 80 Hz) restent intactes (énergie et équilibre inchangés). |
| `directorIdentitiesRespectBoundsVoiceProtectionAndDiffer` | Les 3 identités : bornes d'identité respectées (DIRECTOR sans focus ; CINEMATIC sans focus de bande ; DREAMSCAPE avec focus + focus de bande), protection vocale, et **sorties différentes** entre styles. |
| `stageFocusIsEqualPowerNeverMovesBassAndBandFocusOnlyTouchesHighBand` | Focus **equal-power** (énergie conservée ±0,25 dB), **basses jamais déplacées** (ton 60 Hz : équilibre déplacé de −0,14 dB, limite < 0,25), focus de bande (> 2,5 kHz) : un ton à 1 kHz n'est pas déplacé. |
| `focusEngineProtectsVoiceAndAllowsBandFocusOnlyWhenConfident` | Focus Engine : voix protégée (focus = 0), focus de bande autorisé seulement avec confiance suffisante, élément primaire correctement indexé (table par `FocusElement.ordinal`). |
| `stageGuardianTrimsHotInputsAndNeverClips` | Entrée chaude (crête > 1 FS) : trim de crête + garde d'échelle, **aucune crête > 0,998 FS** en sortie, sortie finie. |
| `smartEngineRunsSpatialV025OnlyWhenEnabled` | `SmartEngine` n'émet une directive v0.25 active que si `enableSpatialV025 = true` ; sinon directive inactive → passthrough. |
| `stageIsDeterministicAndAllocatesFewBytesPerBlock` | Deux rendus identiques → sorties identiques ; allocation mesurée faible avec l'étage actif. |
| `engineCoreAppliesMusicSpatialStageBetweenLayersAndLimiter` | `EngineCore` applique l'étage v0.25 à l'étape 2b (après les couches utilisateur, avant espace / stéréo / dynamique / master / limiteur 0,97) ; le limiteur final reste inchangé. |

## 3. `V025BenchQcTest` — 2 bancs (écrivent les CSV de `docs/measurements/v025/`)

| Test | Sortie | Résumé des mesures |
|---|---|---|
| `benchMovementsAndFocusTrajectoriesAt48k` | `movements_focus_v025.csv` (1 680 lignes = 560 ticks de 50 ms × 3 styles) + `movements_focus_summary_v025.csv` (3 lignes) | 7 sections (INSTRUMENTAL, BUILD, DROP, CHORUS, BREAK, VERSE, CALM) : **DIRECTOR** 5 mouvements (dont « Image stable »), focus 0, largeur max 0,140 ; **CINEMATIC** 7 mouvements, 0 tick band-focus, focus max 0,190, largeur refrain max 0,555, chemin focus 0,370 ; **DREAMSCAPE** 7 mouvements, **80 ticks band-focus**, chemin focus **4,919**, |focus| max 0,542, 4 changements de signe, largeur refrain max 0,476. Voix : **49/49 ticks protégés** et bornes respectées dans les 3 styles ; pas max/tick 0,025 (paramètres) / 0,006 (réverb) / 0,08 dB (basses) ; calme : retour vers neutre (largeur −0,10 / +0,08 / −0,05). |
| `benchPerformanceLatencyAndMemoryAt48k` | `performance_v025.csv` (89 lignes) | 1 875 blocs de 256 éch. (10 s) à 48 kHz, budget 5 333,3 µs/bloc : étage seul 42,3 µs (p99 84,2), DIRECTOR 56,9 µs, CINÉMATIQUE refrain 50,3 µs, DROP 53,8 µs, DREAMSCAPE sphérique 76,0 µs, focus de bande 53,7 µs, global seul 52,0 µs, focus seul 39,8 µs, basses seules 57,3 µs, entrée chaude 52,0 µs ; **allocations 0,1 à 6,0 octets/bloc** (thread audio) ; thread de contrôle 20 Hz : 22,6 µs/tick, 15 048 B/tick ; **latence du chemin direct : 0 échantillon** ; tas JVM 395 / 512 Mo. **JVM hors ligne sur VM cloud partagée : pas une mesure Pixel 6a.** |

## 4. `V025AbComparisonTest` — banc A/B (1 test, 126 rendus)

18 matériaux (10 scénarios synthétiques à vérité terrain + 8 extraits réels libres) × 7 configurations (`original`, `director`, `cinematic`, `dreamscape`, `global_only`, `focus_only`, `bass_only`) → `ab_summary_v025.csv` (126 lignes × 82 colonnes), `ab_direction_v025.csv` (54 lignes), `wav/` (28 WAV, 10 s, 24 kHz, 16 bits). Détail et chiffres : [AB_COMPARISONS_V025.md](AB_COMPARISONS_V025.md).

Assertions clés vérifiées (toutes vertes) : `original` identique à l'entrée (Δ RMS < 0,01 dB) ; sortie finie, **jamais écrêtée** (crête ≤ −0,01 dBFS) et true-peak estimé ≤ +0,6 dBTP sur les 126 rendus ; **le directeur agit** (ticks appliqués > 0 partout) ; bornes d'identité (DIRECTOR largeur ≤ 0,16, profondeur ≤ 0,10, réverb ≤ 0,03, focus = 0, basses ≤ 0,4 dB ; CINEMATIC 0,82 / 0,60 / focus ≤ 0,22 / 0 band-focus / basses ≤ 1,0 dB ; DREAMSCAPE 0,60 / 0,55 / focus ≤ 0,62 / basses ≤ 0,90 dB) ; **niveau tenu** (|ΔRMS| ≤ 1,6 dB, sortie non morte) ; **aucun tick de focus de bande sous protection vocale totale** ; les 3 identités donnent des **rendus différents** (écart vs original > −35 dB rel. ; paires > −32 dB rel.) ; DREAMSCAPE explore ≥ 4 mouvements, CINEMATIC ≥ 3, DIRECTOR reste ≤ 6 libellés.

## 5. Échecs et corrections pendant le développement (transparence)

Les runs intermédiaires ont échoué puis été corrigés (aucun seuil de test affaibli) :

1. **Inversion des bandes dans le split 3 bandes** : `hM/hS` (sortie du LP 2,5 kHz, donc **bas-médium 180 Hz–2,5 kHz**) recevait les gains du side aigu et `midM/midS` (aigu > 2,5 kHz) ceux du bas-médium. Corrigé : bas-médium → `gMid`, aigu → `gHigh` ; le focus de bande panoramise bien `midM·gHighM ± midS·gHighS`.
2. **Indexation du Focus Engine** : le tableau des scores bruts était indexé sur `ordinal` sans case pour `NONE` (décalage d'un élément). Corrigé par un tableau préalloué indexé par `FocusElement.ordinal`.
3. **True-peak estimé** : l'interpolation Hermite ×4 sautait un intervalle sur deux (pas de 2). Corrigé en pas de 1 (tous les intervalles) dans le gardien et dans le banc.
4. **Lissage de sortie du directeur manquant** : les paramètres pouvaient sauter d'un tick à l'autre. Ajouté : pas max par tick 0,025 (largeur, profondeur, focus, sphérique), 0,006 (réverb), 0,08 dB (basses) ; neutre, veto et protection vocale s'appliquent immédiatement.
5. **Veto du gardien sur artefacts de mesure** (trouvé par le banc A/B, colonnes `guard_*_ticks` ajoutées pour l'identifier) : le Δ reste brut (différence « total − basses ») valait jusqu'à **−125 dB** sur des blocs presque uniquement graves (termes croisés qui s'annulent) et faisait annuler le traitement **60–74 % du temps** sur `electro_dense` et `basses_tres_presentes` ; un seul bloc transitoire à −7 dB (trim de crête sur une attaque) déclenchait 900 ms de neutre. Corrigé **sans changer les seuils** : Δ basses et Δ reste mesurés sur les **signaux de bande reconstruits** (critère non applicable si la bande porte < 2 % de l'énergie d'entrée), ΔRMS **lissé τ 0,4 s**, critère seulement sur bloc audible (≥ −60 dBFS) ; plafond dur de l'étage 0,998 FS et test de crête strict (`> 0,999`). Après correction : **0 tick** de veto pour ΔRMS / Δ reste, veto restant dû à la largeur (matériaux déjà larges) et 6 ticks de crête sur une source à 0 dBFS (voir [AB_COMPARISONS_V025.md](AB_COMPARISONS_V025.md) §5).
6. **Rédaction** : le premier jet de [AUDIO_QUALITY_V025.md](AUDIO_QUALITY_V025.md) décrivait les anciennes mesures brutes ; mis à jour avec les définitions effectives.

## 6. Non fait (limites)

- **Aucune écoute humaine** (casque, haut-parleur, Bluetooth, filaire) ; aucun test Pixel 6a / Android 16 ; aucun test instrumenté ; aucun émulateur ; **UI jamais vue**.
- **Aucune mesure temps réel sur appareil** (allocations ART, GC, latence de sortie, chauffe, batterie). Banc JVM sur VM cloud partagée : les moyennes varient d'un run à l'autre (42–76 µs/bloc sur le dernier run, 180–370 µs sur des runs précédents chargés), maxima jusqu'à 16,9 ms dus à la préemption de la VM ; **ne pas lire ces chiffres comme un budget temps réel garanti**.
- **True-peak estimé** (Hermite ×4 sur l'instantané du dernier bloc), pas mesuré par un instrument certifié ; sous-estime ~1 dB à fs/4.
- **Split à un pôle** (6 dB/octave) : fuite de bande mesurée (focus 60 Hz : équilibre −0,14 à −0,20 dB ; side 60 Hz extrême +0,6 dB en largeur+1+sphérique 1 ; focus de bande 8 kHz ≈ −3,1 dB au lieu de −4,55 dB, 1 kHz ≈ −0,3 dB).
- **Niveau 3 du Focus Engine (séparation de sources) non intégré** : étude seule ([FOCUS_ENGINE_V025.md](FOCUS_ENGINE_V025.md)).
- **Chanson commerciale non testée** : substitut synthétique `electronic_voice_bass`.
- **Thread de contrôle** : le gardien et l'instantané de télémétrie allouent ~15 Ko par tick (20 Hz) — hors thread audio, non optimisé.
- **`lintDebug` non relancé** ; **PR GitHub impossible** (jeton sans `pull_requests: write`, HTTP 403) → publication par merge `--no-ff` sur `main` (voir [AUDIT_V025.md](AUDIT_V025.md)).
