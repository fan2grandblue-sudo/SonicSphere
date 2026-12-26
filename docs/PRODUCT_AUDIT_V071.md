# Sonic Sphere v0.7.1-alpha01 — Audit produit et rapport de version

Date: 26/12/2026 · base `v0.7.0-alpha01` (`a880b23`) · branch `v0.7.1-alpha01` ·
`versionName 0.7.1-alpha01` · `versionCode 10` · package `com.sonicsphere` · Android 10–15
(API 29–35). Statuts : **VERIFIED**, **PARTIALLY VERIFIED**, **NOT VERIFIED**, **BLOCKED**.

## A. État initial (vérifié le 26/12/2026 avant modification)

| Élément | Valeur vérifiée |
|---|---|
| Branche distante `v0.7.0-alpha01` | commit `a880b237a7b5ae0baaf16d02157b4e18bc60f935` |
| Branches distantes | 6 : `main`, `v0.5.0-alpha01`, `v0.5.1-alpha01`, `v0.5.1.1-alpha01`, `v0.6.0-alpha01`, `v0.7.0-alpha01` |
| `main` | `81dc6af2ea29f671789b317029c858827e78b042` (docs de publication v0.7) |
| PR ouvertes | 0 |
| Release `v0.7.0-alpha01` | id 498740335, pré-release, tag `v0.7.0-alpha01`, notes = renvoi vers `docs/releases/v0.7.0-alpha01.md` |
| Assets v0.7 | `SonicSphere.apk` 27 341 005 octets, SHA-256 `1a7a218927c2b99cb315d528ec1433bfacadc6270583c7b87390b57b2d79cc16` ; `SonicSphere.apk.sha256` |
| Arbre local | propre sur `a880b23`, `keystore.properties` présent (ignoré par git) |
| Build de référence | `:app:testDebugUnitTest` + `:app:lintDebug` → BUILD SUCCESSFUL, **262 tests** (30 suites), lint 0 erreur / 14 avertissements |

Rapports lus : `docs/PRODUCT_AUDIT_V07.md`, `docs/TEST_REPORT_V07.md`, notes v0.7, README,
CHANGELOG, workflows CI. Aucune PR ni modification non fusionnée à préserver.

Défauts identifiés à l'audit :

1. **P0 — perte de l'automation au changement de mode spatial** : `EngineHub.selectMode`
   remettait `automation = NONE` (et `setCustomLayers` aussi), donc changer de spatialisation
   depuis le widget, l'overlay ou l'écran Modes arrêtait MIX ou SMART. Cause : un seul champ
   `activeMode` servait à la fois de mode de base et de signature de compilation MIX/SMART ;
   la sélection rapide écrasait l'état d'automation.
2. **P0 — persistance MIX/SMART incomplète** : le flag d'automation et les configurations
   étaient sauvegardés, mais l'état d'exécution MIX (scène courante, pause, verrouillage)
   n'était pas persisté : après redémarrage, MIX repartait sur la scène par défaut, non pausé,
   non verrouillé. `lockSmart(true, null)` ne mémorisait pas le profil réellement appliqué par
   SMART (risque de reprise sur un autre profil après redémarrage).
3. **P1 — pas de validation DSP/spatialisation chiffrée** : les tests existants vérifiaient des
   invariants qualitatifs, sans mesures reproductibles de peak/RMS/THD/réponse fréquentielle/
   compatibilité mono/transitions/performance à 48 kHz.
4. **P1 — validation appareil réel absente** : aucun protocole reproductible documenté ; risque
   de revendications non étayées.
5. **P2 — incohérence UI sous automation** : la surbrillance des puces de l'overlay et la liste
   des modes reflétaient l'état d'automation ou l'ancien mode ; aucun texte n'indiquait que
   MIX/SMART restait actif lorsqu'on changeait la spatialisation.
6. **Documentation** : README v0.7 affichait le SHA-256 de l'APK v0.6 (`f285…`) sous la version
   0.7.0 (corrigé en v0.7.1) ; aucun document v0.7.1.
7. **Non-défauts confirmés** : A/B sous SMART/MIX, reset SMART thread-safe, reprise après fin de
   file, bouton Paramètres HTML, MIX/SMART fonctionnels (corrigés en v0.6/v0.7 ; non touchés).

## B. Corrections

| # | Défaut | Cause | Solution | Vérification |
|---|---|---|---|---|
| 1 | Mode spatial qui coupe MIX/SMART | `selectMode` remettait `automation = NONE` ; MIX/SMART recompilaient sur `activeMode` | nouveau helper pur `core/engine/SpatialSelection.kt` (`State`, `select`, `cycle`, `startAutomation`, `stopAutomation`, `restore`, `normalizeAutomation`) ; `EngineHub.selectMode` et `setCustomLayers` passent par lui et ne touchent jamais `automation` ; signature MIX = `"MIX"`, signature SMART = décision SMART, donc aucune recompilation du moteur sur changement spatial sous MIX/SMART ; bypass réinitialisé seulement hors automatisation | `SpatialSelectionTest` (9) ; JVM **VERIFIED** ; rendu widget/overlay non revu (NOT VERIFIED) |
| 2 | État MIX perdu au redémarrage | seul `mix_config` était persisté | codec `sonicsphere.automation-state` v1 (`AutomationRuntimeState(sceneIndex, paused, locked)`) dans `Profiles.kt` ; `EngineHub.persistMixRuntimeIfChanged` écrit scène cible (stable pendant un fondu), pause et verrou ; restauration dans `init()` (`mix.start(now, scene)` + `pause`/`lock`) ; `startMix()` reprend la scène persistée ; clamp 0..11 ; audit : aucune lecture audio relancée automatiquement | `AutomationPersistenceTest` (9) ; JVM **VERIFIED** |
| 3 | Profil verrouillé SMART non fiable au redémarrage | `lockSmart(true, null)` ne résolvait pas le profil appliqué | `lockSmart` résout `smartDecision?.profile ?: smart.current().profile` et persiste `lockedProfile` ; `smart_config` reste en format v1 ; restauration = config + profil verrouillé, la décision de contenu est recalculée après le redémarrage (elle dépend du signal) | `AutomationPersistenceTest` ; JVM **VERIFIED** |
| 4 | UI ambiguë sous automation | surbrillance liée à l'état effectif ; pas de mention du mode de base | surbrillance des puces overlay et liste Modes suivant `activeMode` ; ligne `ow_overlay_mode_automation` (« SMART · base 8D ») ; même info dans le widget 4×2 ; bannière Modes précisant que MIX/SMART continue | code + tests de règle ; rendu **NOT VERIFIED** |
| 5 | Mesures DSP/spatial absentes | aucune suite dédiée | `DspValidationTest` (10), `SpatialValidationTest` (6) ; voir `DSP_VALIDATION_V071.md`, `SPATIAL_VALIDATION_V071.md` | JVM **VERIFIED** |
| 6 | README : hash v0.6 sous version v0.7 | copie/colle lors de la v0.7 | README v0.7.1 réécrit avec la version, la release et le hash publiés | vérifié après publication |
| 7 | Pas de protocole appareil | — | `AUDIO_DEVICE_COMPATIBILITY_V071.md` §6 (scénarios, outils, mesures attendues) | document livré ; tests **NOT VERIFIED** |

Fichiers touchés : `SpatialSelection.kt` (nouveau), `EngineHub.kt`, `Profiles.kt`,
`OverlayService.kt`, `SonicWidgetProvider.kt`, `ModesScreen.kt`, `overlay_widget_strings.xml`
(2 chaînes), `app/build.gradle.kts` (version), 4 nouvelles suites de tests, 7 documents,
README, CHANGELOG. Aucune dépendance, permission, Activity, WebView ou page HTML modifiée ;
DSP, Media3, EngineCore, MIX et SMART non refondus.

## C. Persistance

- **Stockage unique** : `SharedPreferences` `sonic_sphere_prefs`, écritures `apply()` (remplacement
  atomique du fichier : ancien ou nouveau contenu, jamais partiel).
- **MIX** : `mix_config` (format `sonicsphere.mix` v1) = scènes (noms, couches, paramètres),
  types autorisés/interdits, transitions autorisées, `minDwellMs`, `transitionMs`, courbe, tempo,
  plage d'intensité, imprévisibilité, boucle. Nouveau `automation_state` (v1) = index de scène,
  pause, verrouillage. Redémarrage : MIX démarre sur la scène persistée avec pause et verrou
  restaurés ; la lecture audio, elle, n'est jamais relancée automatiquement.
- **SMART** : `smart_config` (`sonicsphere.smart` v1) = sensibilité, profils activés, confiance
  minimale, hold, dwell, verrouillage, profil verrouillé, intensité adaptative, historique ;
  `automation` = activation. La décision instantanée n'est pas une donnée persistante : elle
  est recalculée sur le signal après reprise.
- **Versionnement / migration** : formats existants v1 conservés ; champs absents → valeurs par
  défaut ; `formatVersion` futur ou JSON corrompu → `null` → défauts ; bornes numériques
  clampées (index 0..11, etc.) ; taille maximale de payload 200 000 caractères. Aucun format
  concurrent créé : `automation_state` est un codec du même `ProfileCodec`.
- **Tests** : `AutomationPersistenceTest` (aller-retour, défauts, corruption, version future,
  bornes), suites existantes `ProfilesTest` / `MixEngineTest` / `SmartEngineTest` inchangées.

## D. DSP

Résumé (détail : `DSP_VALIDATION_V071.md`) : bypass bit-exact après ≤ 4 blocs ; gain master
0 dB transparent à 3·10⁻¹² dB, ±6 dB à ±0,0002 dB ; signal fort +12 dB plafonné à 0,970 sans
écretage ; signal faible non amplifié par le limiteur (GR 0,0 dB) ; THD maximale 0,088 % (8D,
modulation spatiale incluse), 0,0001 % en 3D ; aucun NaN/Inf ; traîne d'impulsion nulle ou
< 10⁻⁷ ; réponse 3D régulière (−2,57 dB à 125 Hz → −4,46 dB à 8 kHz) ; performance JVM
0,03–0,15 ms/bloc (0,6–2,9 % du temps réel). Limite documentée : 8D sur basses → sommation mono
−11,27 dB, corrélation L/R −0,197. Aucun coefficient DSP modifié : aucun défaut justifiant une
retouche sans écoute réelle.

## E. Spatialisation

Résumé (détail : `SPATIAL_VALIDATION_V071.md`) : les 5 modes sont mesurablement distincts
(écart moyen 0,021–0,127) ; 360 se démarque le plus ; crêtes 0,22–0,44 ; saut de transition
maximal 0,0219 ; centre stable en 3D (0,488 vs 0,486) et 360 (0,520), mobile en 4D/8D/16D ;
corrélation mono ≥ 0,987. Tous les modes sont des rendus **stéréo binauriaux**, pas du
multi-enceintes ni de l'Atmos : « 16D » = empilement de couches binaurales, « 360 » = rendu
enveloppant stéréo. HRTF : bibliothèques open source évaluées (Steam Audio Apache-2.0, libmysofa
BSD-3-Clause, libspatialaudio LGPL-2.1+, Resonance Audio Apache-2.0 archivé) ; **aucune
intégrée** — pas de bénéfice démontrable sans écoute, coût natif/ABI/licence ; Steam Audio
retenu comme candidat futur derrière `SpatialUnit`.

## F. Appareils

Pixel 6a, casque filaire, casque Bluetooth, appels réels : **NOT VERIFIED** (aucun appareil
disponible). Protocole reproductible, outils (`adb`, `dumpsys`, Perfetto, `logcat`), scénarios
et résultats attendus : `AUDIO_DEVICE_COMPATIBILITY_V071.md` §6. Comportement du code documenté
et vérifié par lecture : focus audio Media3 (`handleAudioFocus = true`) et `becoming noisy` pour
la musique ; focus dédié pour le chemin interne ; `DeviceMonitor` (filaire > USB > Bluetooth >
haut-parleur) ; repli PCM float → PCM 16 bits ; reconstruction de piste sur erreur d'écriture ;
politique `ALLOW_CAPTURE_BY_NONE` sur notre propre sortie. Limites Bluetooth (latence 100–250 ms,
codec, SCO/BLE mono) documentées, aucune compatibilité universelle promise. Émulateur : non
relancé pour v0.7.1 (NOT VERIFIED) ; les résultats v0.6/v0.7 restent valables pour les chemins
inchangés.

## G. Compatibilité externe

Musicolet et autre audio d'application : **BLOCKED**, inchangé. Aucune API publique ne permet de
traiter le flux original d'une autre application (session `AudioEffect` non exposée, rôle
privilégié requis). `AudioPlaybackCapture` reste une **copie bêta** sur consentement
`MediaProjection`, limitée aux apps qui autorisent la capture, sans traitement du son original
ni garantie de continuité ; ce n'est pas présenté comme une intégration universelle. Aucune
contournement de protection, aucune double lecture cachée, aucun détournement de flux.

## H. Performances

- Moteur DSP seul (JVM, 48 kHz) : 0,03–0,15 ms par bloc de 256 frames, **0,6–2,9 % du temps
  réel** (16D le plus coûteux, mesures complètes dans `DSP_VALIDATION_V071.md` §10).
- Chemin audio : buffers préalloués, aucun objet/collection créé dans `render`, aucun verrou ni
  E/S dans le thread audio (audit du code ; mesure d'allocation indisponible sur le JVM de test,
  donc non revendiquée).
- MIX/SMART : calculs de contrôle à 20 Hz sur le thread de contrôle, hors thread audio.
- Latence moteur : limiteur look-ahead 64 échantillons ≈ 1,33 ms ; latence réelle de sortie
  (AudioTrack, Bluetooth) **non mesurée**. CPU/mémoire/batterie/thermique sur Pixel 6a :
  **NOT VERIFIED**. Aucune optimisation spéculative appliquée (règle : optimiser après mesure).

## I. Tests

- **296 tests JVM, 0 échec, 0 erreur, 0 ignoré, 34 suites** (base 262 / 30 ; +34 / +4 :
  `SpatialSelectionTest` 9, `AutomationPersistenceTest` 9, `DspValidationTest` 10,
  `SpatialValidationTest` 6). Aucun test supprimé ni affaibli.
- Lint : 0 erreur, 14 avertissements, 5 informations. APK debug et release : BUILD SUCCESSFUL.
- Tests instrumentés : aucun dans le dépôt. Émulateur v0.7.1 : non relancé. Détail :
  `TEST_REPORT_V071.md`.

## J. GitHub et publication

- Branche dédiée `v0.7.1-alpha01` créée depuis `v0.7.0-alpha01` (`a880b23`) : 3 commits de
  code, tests et documentation (locaux `90d0046`, `6d989b8`, `938be81` ; distants après
  `git am` : `560b81f`, `25cec58`, `5073323` ; arbre applicatif
  `d13d196a9147fce77d9a975c80e0c6625d043ba0`), puis les commits de documentation de
  publication (dont `4e9b8ef0`, arbre `625511cc…` identique à l'arbre local `5bb51e8`, et la
  présente mise à jour). `main` n'est pas fusionnée avec la branche.
- Tag annoté `v0.7.1-alpha01` aligné sur la tête de branche (déplacé une fois pour inclure le
  commit de documentation de publication ; le commit de la présente mise à jour ne change que
  de la documentation).
- Release préliminaire `v0.7.1-alpha01` (id `498837372`), `prerelease=true`,
  `make_latest=false` : `SonicSphere.apk` (27 358 209 octets, SHA-256
  `4ea1bcaa0c97a4b9153566c5b625dd8cbc00869bfd4d393b68898c4a4e20770d`), `SonicSphere.apk.sha256`
  et notes (`docs/releases/v0.7.1-alpha01.md`). La « latest release » GitHub reste
  `v0.5.0-alpha01`.
- CI : `Android CI` run `52005766973` sur la branche `v0.7.1-alpha01` → **succès** (tests JVM,
  lint, APK debug, APK release). `Android Release` run `52005128045` sur le tag → succès mais
  étapes de build ignorées : les quatre secrets de signature ne sont pas configurés dans le
  dépôt. L'APK publié est donc le build Release signé local des mêmes sources (sources
  applicatives identiques au tag), joint après vérification SHA-256 ; aucun APK non signé
  n'est publié.
- Échafaudage de publication temporaire (`ops-push.yml`, `ops-publish-asset.yml`,
  `ops-push-docs.yml`, `ops/v071.part*`, `ops/docs071.*`) supprimé de `main` (commits
  `e57d77a6…` et `b98c02f6…`) ; `main` ne contient plus aucun fichier de publication (workflows
  restants : `android-ci.yml`, `android-release.yml`).

## K. Problèmes restants

1. Validation physique et écoute réelle absentes (pas de Pixel 6a / casque / Bluetooth) ;
   protocole prêt, à exécuter.
2. 8D (et 4D) : grave atténué en sommation mono, corrélation L/R négative sur basses en 8D ;
   limite de rendu, non corrigée sans écoute réelle.
3. HRTF : toujours analytique simplifiée ; intégration d'un dataset mesuré (Steam Audio)
   reportée à une version ultérieure.
4. Allocations du chemin audio : vérifiées par audit, non mesurées.
5. Musicolet / audio externe : BLOCKED par l'API publique Android.
6. MIX : pas de contrôle sur les 7 pages HTML propriétaires (tiroir Outils, widget 4×2 et
   overlay uniquement).
7. Widget 2×1 non testé sur lanceur réel ; rendu overlay/widget v0.7.1 non revu visuellement.
8. `EngineHub` reste volumineux (dette technique préexistante, non refactorisée).
9. Latence Bluetooth non compensée (pas de synchronisation labiale) ; non testée.

## L. Notes sur 5

| Domaine | Note | Justification |
|---|---|---|
| Architecture | 4/5 | Séparation propre mode de base / automation par helper pur ; `EngineHub` reste gros |
| DSP | 4/5 | Transparent en bypass, borné, stable, THD très faible ; pas de validation à l'écoute |
| Spatialisation | 3,5/5 | Modes distincts et mesurés, transitions douces ; rendu binaural simplifié, limite mono en 8D, HRTF non mesurée |
| MIX | 4/5 | Config et état runtime persistés et restaurés ; non testé en conditions réelles |
| SMART | 4/5 | Activation, config et profil verrouillé persistés ; décision recalculée au redémarrage |
| Persistance | 4,5/5 | Format unique versionné, défauts, corruption, bornes, atomique, sans lecture automatique |
| Compatibilité Android | 3/5 | Focus audio, devicemonitor, repli AudioTrack documentés ; Bluetooth/appareil non validés |
| Performances | 3,5/5 | 0,6–2,9 % du temps réel sur JVM ; aucune mesure réelle sur appareil |
| Stabilité | 4/5 | 296 tests verts, 0 NaN, 0 écrêtage ; non testé sur matériel |
| Maturité globale | 3,5/5 | Version alpha solide et honnête sur ses limites ; validation physique encore requise |

## Comparaison v0.7.0 → v0.7.1

| Critère | v0.7.0-alpha01 | v0.7.1-alpha01 |
|---|---|---|
| Changement de mode spatial sous MIX/SMART | arrêtait MIX/SMART (automation → NONE) | conserve MIX/SMART, aucune recompilation du moteur, mode de base mis à jour |
| Persistance MIX | configuration seule | configuration + scène courante + pause + verrouillage |
| Persistance SMART | activation + config | + profil réellement appliqué mémorisé au verrouillage |
| UI sous automation | ambiguë | surbrillance du mode de base, mention « SMART · base 8D » overlay et widget |
| Tests JVM | 262 | **296** (+34) |
| Validation DSP | qualitative | 10 tests chiffrés (THD, peak, RMS, réponse, impulsion, transitoires, perf) |
| Validation spatiale | distinctivité qualitative | 6 tests comparatifs (différences, largeur, centre, mono, transitions, stabilité) |
| HRTF | non étudiée | 4 bibliothèques évaluées, décision documentée |
| Appareil réel | non validé | non validé, **protocole reproductible livré** |
| Documentation | audit v0.7 | 6 documents v0.7.1 + notes de release + README/CHANGELOG corrigés |
| Version | versionCode 9 / 0.7.0-alpha01 | versionCode 10 / 0.7.1-alpha01 |
| Limites | audio externe BLOCKED, pas d'écoute réelle | identiques, désormais mesurées et documentées (limite mono 8D, portée binaurale, allocations non mesurées) |
