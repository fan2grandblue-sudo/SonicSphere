# Audit correctif V0.42.0-alpha01 — Sonic Sphere

**Base auditée :** `main` V0.41.0-alpha01 (`7d2feb07676bcc068c8aa743bf9746d5cdb07856`), branche de
travail `v0.42.0-alpha01`. **Date :** 2027-01-02 (UTC). **Portée :** moteur audio Kotlin/JVM, SMART,
protections, focus stéréo, voix/basses, spatialisation, cycle de vie, performances, CI et publication.
Aucun test d'écoute, aucun Pixel 6a / Android 16 / émulateur : tout est mesuré sur **JVM desktop**
avec signaux synthétiques, sauf mention explicite.

## 1. Vérification de l'état réel du dépôt (API GitHub, 2027-01-02)

| Élément | État vérifié |
|---|---|
| `main` distant | `7d2feb07676bcc068c8aa743bf9746d5cdb07856` (V0.41.0-alpha01 + synchronisation README) |
| Tag `v0.41.0-alpha01` | objet annoté `b67289188f2e0483304569d0bfb4fe3c3f58fce0` → fusion `77228ec277281fe781dd17ff0d6f9d1f81b82023` |
| Release `v0.41.0-alpha01` | id `507358887`, pré-release, `published_at=2027-01-02T07:33:20Z`, 2 assets (APK + sidecar) |
| Releases antérieures | v0.40 (507253522), v0.39 (507069215), v0.38 (506913055), etc. — toutes pré-releases |
| Pull requests | aucune ouverte ; les dernières PR (13–17) datent de v0.21/v0.22 ; jeton actuel : HTTP 403 sur POST `/pulls` |
| Android CI (`main`, run 53266842008) | **échec** à l'étape « Tests unitaires JVM » : `java.lang.OutOfMemoryError: GC overhead limit exceeded` dans `:app:compileDebugKotlin` (07:37:37Z) — identique depuis V0.40 (run 53250935168) |
| README Release Check (`main`, run 53291623773) | succès le 2027-01-02T11:34:32Z |
| Android CI / README check sur branche V0.41 | README check en échec sur la branche (normal avant fusion), Android Release succès (secrets absents : pas de reconstruction) |

Le code V0.41 est bien présent sur `main` (classes `*V041`, `versionCode 48`). Les implémentations
V0.37 à V0.41 sont conservées intactes ; V0.42 ajoute `MusicSpatialStageV042`, `SpatialEngineV042`,
`StereoBalanceV042` et `StageCaptureV042`, sans modifier les classes historiques.

## 2. Problèmes initiaux : confirmés, probables, suspectés

| # | Symptôme | Cause supposée V0.41 | Statut V0.42 | Preuve |
|---|---|---|---|---|
| P1 | Focus instable, dérive après gestes asymétriques (`calm_piano/DREAMSCAPE` −6,67 dB) | `azBias*` : moyenne glissante τ 2 s ±0,60 soustraite à la commande d'azimut | **Confirmée** : suppression de `azBias`, `azApply = curAz`. La dérive publiée V0.41 mêlait mouvement volontaire C et biais ; le banc A/B/C à trajectoire identique isole B ≤ 0,005 dB (moyenne `|B|` 0,001/0,005/0,002 dB), `calm_piano/DREAM` `B` gelé = +0,011 dB, repos 0,209/0,442/0 dB (V0.41 0,302/0,732/0) et `legacy_quiet_drift` 0,086/0,313/0,042 (V0.41 0,132/0,647/0,292) | `focus_abc_v042.csv`, `focus_abc_summary_v042.csv`, `V042FocusAbcTest` (échec assumé sur portes pan/latéralité/C) |
| P2 | Voix/basses dégradées en V0.41 (variation vocale 1,977/2,577/3,403 dB vs 1,843/2,363/3,124 ; basses −0,351/−0,386 dB) | Morphée M/S à puissance égale **post-limiteur sur le mix entier** (`postSideWiden`), qui atténue le mid (voix/basses centrées) jusqu'à −2,6 dB | **Confirmée** : suppression de la morphée mix. Un side lift wet par geste (2,60 dB) a été essayé puis **retiré** après ablation (il dégradait le step vocal et le ducking, A12). Bilan V0.42 : step vocal 1,766/2,249/2,765 dB (mieux que V0.41 1,977/2,577/3,403 et V0.40 1,843/2,363/3,124) ; basses −0,178/−0,206/−0,179 (mieux que V0.41 −0,200/−0,351/−0,386) ; ducking −0,455/−0,657/−0,545 (pire que V0.41 −0,434/−0,584/−0,504) : **critère 7 partiel**. Détails `BASS_VOCAL_V042.md` | `bass_vocal_v042.csv`, `ab_summary_v042.csv`, `V042BassVocalTest`, `V042AbComparisonTest` |
| P3 | Largeur V0.41 portée par une transformation nuisible | `WET_SIDE_EXTRA_DB_V041=1,90 dB` + mid floor 0,75 ; `sidePanScale` resserré (1,5/5,0/1,00, τ 0,08) | **Confirmée** : paramètres V0.40 restaurés (τ 0,40 s, 2,5/9,0/0,80) ; morphée mix supprimée ; side lift wet essayé puis retiré. Conséquence mesurée : largeur et mouvement en baisse (DIRECTOR pan 8,82 dB, side 16,59 %, vitesse 59,38 dB/s ; CINE/DREAM side 26,19/28,18 %), 5/3/3 bornes historiques non tenues (`V042SpatialTest` en échec, seuils non élargis ; critère 9 partiel) | `spatial_v042.csv`, `V042SpatialTest` |
| P4 | True peak `V036Chain` 1,0184 en V0.41 (1,0238 V0.40) | Gain après la garde ou directeur après garde (suspecté) | **Confirmée : artefact de harnais**. `V036Chain` aligne la sortie en retirant 263 échantillons et **complète la fin par des zéros** ; l'estimateur 4× voit la cassure brutale de fin de buffer. Preuve : tableau complet **1,01414**, intérieur [1 s, fin−1 s] **0,97139** (référence 16× sinc 0,97131), crête échantillonnée **0,96981**, pic pré-limiteur **0,97890**, GR limiteur max 0,081 dB, GR garde TP max 0,000 dB | `chain_tp_v042.csv`, `true_peak_estimator_v042.csv`, `V042ProtectionTest` |
| P5 | Estimateur true-peak 4× non certifié ITU-R BS.1770 | Approximation polyphase 12 taps | **Limite confirmée** : erreur −0,072 dB à 17 kHz, −0,007 dB à 11,3 kHz, 0,000 dB à 1 kHz et deux tons ; garde conservée, aucune conformité revendiquée | `true_peak_estimator_v042.csv` |
| P6 | Distorsion chaîne V0.41 | Morphée M/S lente / limiteurs | **Mesurée à nouveau** sur la vraie scène V0.42 et l'intérieur de chaîne V0.41/V0.42 (voir `PROTECTION_V042.md`) ; l'IMD de chaîne dépend fortement des gestes du directeur et n'est pas interprétable comme distorsion statique | `distortion_v042.csv` |
| P7 | Pans durs asymétriques (2,2 dB en V0.41) | Non expliqué | **Toujours ouvert** : le banc V0.42 mesure la symétrie L/R (voir `STEREO_FOCUS_V042.md`) | `balance_focus_v042.csv` |

## 3. Défauts découverts par l'audit autonome

| # | Découverte | Gravité | Reproductibilité | Cause confirmée | Conséquence | Correction V0.42 | Test de non-régression |
|---|---|---|---|---|---|---|---|
| A1 | **Test V0.41 mensonger sur la distorsion de scène** : `V041ProtectionTest` lignes 488 et suivantes instanciait `MusicSpatialStageV040` pour les lignes `stage_thd v041_hot_1k` et `stage_thd v041_low_1k`. Les valeurs V0.41 publiées (−113,81/−111,20 dB) étaient celles de la scène V0.40 | Moyenne (preuve fausse) | 100 % (lecture code) | Copie du bloc V0.40 sans changer la classe | Les rapports V0.41 attribuaient à tort la THD de scène à V0.41 | `V042ProtectionTest` mesure la vraie `MusicSpatialStageV042` et `V036Chain.Version.V41/V42` ; lignes dupliquées/mal nommées supprimées ; lignes de chaîne mesurées sur l'intérieur valide | `V042ProtectionTest.distortionThdImdAndTruePeakEstimatorLimits` |
| A2 | **True-peak 1,0184 = artefact de zéro-remplissage du harnais** `V036Chain` (263 échantillons) | Moyenne (fausse alerte) | 100 % | Alignement par `arraycopy` + fin de tableau laissée à zéro ; le buffer tronqué crée une discontinuité que l'estimateur 4× interprète comme un pic inter-échantillon | La « limite ouverte » V0.41 n'était pas une protection manquante | Harnais mesuré sur l'intérieur [1 s, fin−1 s] ; `chain_tp_v042.csv` prouve l'écart ; assertion TP intérieur ≤ 1,000 | idem |
| A3 | **CI Android rouge depuis V0.40** : OOM `GC overhead limit exceeded` à `compileDebugKotlin` sur `main` (run 53266842008, 07:37:37Z) | Moyenne (CI) | 100 % (logs) | `gradle.properties` : `org.gradle.jvmargs=-Xmx1536m`, `kotlin.daemon.jvmargs=-Xmx1024m` ; la base de code (~180 classes de test + stages dupliqués V0.33–V0.42) dépasse 1,5 Go | Aucune validation CI n'était possible sur `main` | `gradle.properties` porté à `-Xmx3072m -XX:MaxMetaspaceSize=768m` et démon Kotlin `-Xmx2048m` (poussé) ; **timeout CI 40 → 90 min non poussé** : le PAT n'a pas le scope `workflow` (git push rejeté : « refusing to allow a Personal Access Token to create or update workflow », API contents 403) ; workflow laissé à 40 min | À vérifier après poussée sur `main` (workflow `Android CI`) ; compilation locale avec ces réglages OK ; timeout restant à modifier via l'UI GitHub ou un jeton avec scope `workflow` |
| A4 | **Métrique « dérive » V0.41 confondait A/B/C** : `balanceStats.driftDb` = dernière fenêtre 1 s − première fenêtre 1 s. Sur `calm_piano/DREAMSCAPE` (−6,67 dB), cette valeur inclut le mouvement volontaire DREAMSCAPE (C) et le biais résiduel `azBias` | Moyenne (interprétation) | 100 % (code `V030TestSupport.kt:240`) | Définition de `driftDb` | Le chiffre −6,67 dB était présenté comme une dérive de focus ; le banc A/B/C à trajectoire identique le décompose : C domine, B gelé = +0,011 dB | Banc `V042FocusAbcTest` : B = sortie gelée − entrée, C = sortie réelle − sortie gelée, même entrée et mêmes directives pour V0.37–V0.42 | `V042FocusAbcTest.focusAbcSameTrajectoryV037ToV042` |
| A5 | **Lignes V0.42 dupliquées / mal étiquetées dans le banc de protection** (développement) : la scène V0.42 était mesurée deux fois, dont une sous noms `v040_*`, et les lignes de chaîne V0.42 utilisaient le TP tableau complet (artefact A2) | Faible (test) | 100 % | Itérations de développement | CSV ambigu | Bloc réécrit : scène V0.42 une seule fois, chaîne V0.40/V0.41/V0.42 distincte, TP de chaîne = intérieur | `V042ProtectionTest` (relu et relancé) |
| A6 | **Commentaires et descriptions de test restés « V0.41 »** dans le code V0.42 (`EngineCore` bloc V042, descriptions `V042ProtectionTest`, messages d'assertion) | Faible (documentation) | 100 % | Copie V0.41 | CSVs/commentaires trompeurs | Corrigés en V0.42 | Revue de code |
| A7 | **Seuil de test ABC initialement mal posé** : plafond 1,00 dB sur une fenêtre 250 ms unique et 0,50 dB sur `rest_err` ; ces bornes échouent sur V0.37–V0.42 de façon identique (interférence de phase transitoire du moteur spatial commun sur les pans rapides : 3,623 dB sur `sudden_transitions/DIRECTOR` en V0.41 comme en V0.42, 3,855 dB V0.37 ; `rest_err` inclut le C résiduel ≤ 0,12 rad et le traitement wet de base : 1,549 dB max V0.42, 2,779 V0.41, 2,480 V0.37). Les valeurs sont **conservées dans le CSV** et documentées ; les assertions portent sur les moyennes pré-enregistrées et la non-régression vs V0.41, sans masquer les cas individuels | Faible (méthode) | 100 % | Définition de la fenêtre | Aurait conduit à un faux échec ou à un seuil caché | Commentaire explicite dans le test + `TEST_REPORT_V042.md` + `LIMITS_V042.md` | `V042FocusAbcTest` |
| A8 | **V0.42 `SIDE_PAN_TAU_S` encore à 0,08 s** alors que le commentaire annonçait les paramètres V0.40 restaurés (τ 0,40 s) | Faible (code) | 100 % | Copie V0.41 | Fade de largeur plus brutal sur pan source | Restauré à 0,40 s (V0.40) ; mesures spatiales régénérées | `V042SpatialTest` |
| A9 | **`V042SpatialTest` : 11 bornes historiques non tenues** (5 DIRECTOR, 3 CINEMATIC, 3 DREAMSCAPE) après retrait du side lift : DIRECTOR pan 8,82 (borne 8,84), vitesse 59,38 (62,87), side 16,59 % (19,29), side exc. 26,90 % (30,04), width exc. 27,23 % (30,60) ; CINE/DREAM side 26,19/28,18 % (30,52/32,90), side exc. 44,17/45,81 % (46,39/48,68 borne V0.37), width exc. 45,07/46,95 % (48,65/51,85 borne V0.37) | Moyenne (critère 9 partiel) | 100 % | Suppression de l'élargissement du cœur sec V0.40 et de la morphée mix V0.41, puis retrait du side lift wet qui dégradait la voix (A12) ; aucun paramètre de largeur n'a été remonté pour le chiffre | Largeur et mouvement en régression vs V0.41 ; identités des 3 modes et gestes conservés ; CINE/DREAM pan et vitesse au-dessus de V0.37/V0.40 | **Non contourné** : seuils non élargis, test laissé en échec, limite documentée ; pas de bump aveugle | `V042SpatialTest` (échec assumé) |
| A10 | **Bancs V0.42 comparant V0.41 sous l'étiquette « v042 »** : `V042BassVocalTest`, `V042AbComparisonTest` et `V042CpuTest` déclaraient `Version.V41 to "v042"` sans ligne `V42` ; les résultats « V0.42 » étaient ceux de V0.41 (valeurs strictement identiques à V0.41 dans `bass_vocal_v042.csv`, échec `V0.42 ≤ V0.41 : NaN`). Découvert à la première exécution | Moyenne (test) | 100 % (code) | Copie V0.41 non adaptée | Aurait publié des comparaisons V0.41/V0.42 fictives | Listes corrigées : `V41→v041`, `V42→v042` ; `V042SpatialTest` identité des modes passe aussi par `Version.V42` ; nombre de lignes A/B porté à 432 (16×9×3) ; tests relancés | `V042BassVocalTest`, `V042AbComparisonTest`, `V042CpuTest`, `V042SpatialTest` |
| A11 | **Filtre de signaux vide dans `V042BalanceTest`** : `balanceFocusBench…` cherchait `fast_trajectory` — signal présent dans le banc V0.41 (22 signaux) mais **plus généré** par le banc V0.42 (23 signaux = 22 V0.41 − `fast_trajectory` + `circular_trajectory` + `converge_diverge`) — d'où `NoSuchElementException` sur `maxOf` d'une liste vide ; les nouveaux signaux `circular_trajectory`/`converge_diverge` n'étaient pas inclus dans les trajectoires évolutives | Faible (test) | 100 % | Filtre non répercuté après retrait de `fast_trajectory` | Crash du test, pas du DSP | Filtre corrigé sur les noms réellement générés (`pan_steps`, `stereo_movement`, `circular_trajectory`, `converge_diverge`) ; test relancé | `V042BalanceTest` |
| A12 | **Le side lift wet par geste (2,60 dB) dégradait la voix** : ablation sur le banc 11 signaux montrait step vocal 1,868/2,765/3,553 dB et ducking −0,473/−0,719/−0,640 avec le lift, contre 1,766/2,249/2,765 et −0,455/−0,657/−0,545 sans | Moyenne (choix DSP) | 100 % | Le lift augmentait le side wet sans réduire le mid → énergie wet donc bande voix modulée pendant les gestes | Aurait publié une V0.42 large mais avec voix instable | Mécanisme retiré du code (`morphSideGain` supprimé) ; largeur réduite assumée | `V042BassVocalTest` (échec ducking assumé), `V042SpatialTest` |
| A13 | **V0.42 non câblée dans le chemin de production `EngineHub`** (découvert par le second audit) : `EngineHub` activait `enableSpatialV041 = true` et appelait `engine.setMusicSpatialV041(...)` / `musicSpatialTelemetryV041()` aux 5 points de poussée ; l'APK versionCode 49 aurait exécuté le DSP V0.41 | **Critique** (correction non livrée) | 100 % | Oubli de câblage lors de la création de la copie V0.42 | L'utilisateur n'aurait pas eu le focus corrigé malgré le numéro de version | `EngineHub` : `enableSpatialV041 = false`, `enableSpatialV042 = true`, 5 × `setMusicSpatialV042(...)`, 3 × `musicSpatialTelemetryV042()` ; test `V042SmartStartupTest.engineHubWiringSelectsV042StageOnTheProductionPath` (source + chemin EngineCore/SmartEngine réel : scène V042 active, blocs V042 > 0, blocs V041 = 0) | `V042SmartStartupTest` (4 tests) ; `EngineHub` compilé dans l'APK Release |

## 4. Défauts recherchés sans anomalie confirmée

- **Allocations thread audio / taille bytecode** : `V042CoreTest` parse les classes réelles ; `process`
  et `EngineCore.render` restent < 8000 octets ; `V042CpuTest` mesure les allocations (voir
  `CPU_PERFORMANCE_V042.md`). Aucune allocation par bloc ajoutée dans `process` (le side lift a été retiré, A12).
- **Réinitialisations / états partagés** : `reset()` remet `sourcePanDb`, `curAz*`, filtres, anneaux,
  gains, servo et garde TP (le mécanisme `morphSideGain`/`azPrev*Block` a été retiré, A12). `V042CoreTest` couvre
  inactif=passthrough bit-exact, ITD voix = 0 µs, gel d'apprentissage pendant mouvement.
- **Démarrage SMART / pause / reprise / changement de mode / changement de source / seek** :
  `V042SmartStartupTest` (3 tests) ; `V042PreanalysisTest` (2 tests : WAV/MP3/M4A synthétiques,
  cache, invalidation, cache legacy honnête, ALAC corrompu, annulation).
- **Concurrence** : champs de télémétrie `@Volatile`, `musicSpatialV042Pending` `@Volatile`, aucun
  verrou dans `process`, capture de test hors thread audio. Pas de nouvelle structure partagée mutable.
- **Interface / câblage de production** : même contrat `EngineCore`, `SmartEngine`,
  `SpatialDirectiveV035` ; **`EngineHub` câble désormais la V0.42** (`enableSpatialV042 = true`,
  `setMusicSpatialV042`, télémétrie V042) — voir A13 ; test d'intégration chemin réel ajouté.
- **Mémoire / CPU** : mesurés (`CPU_PERFORMANCE_V042.md`), JVM seulement.

## 5. Décisions d'architecture V0.42

1. **Focus à la source** : suppression de `azBias*` (`AZ_BIAS_TAU_S`, `AZ_BIAS_MAX`) ; la commande
   d'azimut est appliquée telle quelle (A original jamais recentré, C jamais annulé, B gelé ≈ 0).
2. **Voix/basses** : suppression de la morphée M/S post-limiteur sur le mix entier ; pas de
   side lift wet (essayé à 2,60 dB puis retiré, A12) ; dry et basses inchangés.
3. **Largeur** : paramètres `sidePanScale` V0.40 restaurés (τ 0,40 s ; 2,5/9,0 dB ; max −80 %) ;
   aucune transformation de largeur supplémentaire n'est conservée (baisse de largeur assumée).
4. **Protections** : garde TP, limiteur bas, limiteur rest, rider, garde wet conservés actifs ;
   aucune réduction globale des basses, aucun boost vocal permanent, aucune séparation de sources.
5. **Aucune nouvelle dépendance** (`OPEN_SOURCE_RESEARCH_V042.md`).
6. **CI** : heap Gradle/Kotlin relevé dans `gradle.properties` (A3, poussé) ; timeout 90 min refusé par le PAT (scope `workflow` absent) ; preuve CI à obtenir après poussée.

## 6. Limites de l'audit

Voir `LIMITS_V042.md` : JVM desktop uniquement, pas d'ART/Pixel 6a, pas d'écoute humaine, pas de
morceaux réels, estimateur TP non certifié BS.1770, pas de séparation de sources, régression de
largeur et mouvement DIRECTOR/CINE/DREAM en régression, ducking moyen en régression, CI non re-vérifiée avant poussée.
