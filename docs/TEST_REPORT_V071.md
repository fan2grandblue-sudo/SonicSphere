# Sonic Sphere v0.7.1-alpha01 — Rapport de tests

Date: 26/12/2026 · base `v0.7.0-alpha01` (`a880b23`) · versionCode 10 · `versionName 0.7.1-alpha01`.
Statuts : **VERIFIED** (exécuté et confirmé), **NOT VERIFIED** (non exécuté / non observable),
**BLOCKED** (impossible avec les API publiques Android).

## 1. Synthèse

| Contrôle | Commande | Résultat | Statut |
|---|---|---|---|
| Tests unitaires JVM | `./gradlew --no-daemon :app:testDebugUnitTest` | **296 tests, 0 échec, 0 erreur, 0 ignoré, 34 suites** | VERIFIED |
| Lint Android | `./gradlew --no-daemon :app:lintDebug` | 0 erreur, 14 avertissements, 5 informations | VERIFIED |
| APK debug | `:app:assembleDebug` | BUILD SUCCESSFUL, 35 311 876 octets | VERIFIED |
| APK release | `:app:assembleRelease` | BUILD SUCCESSFUL, signé v2, zipalign OK, non debuggable, versionCode 10 | VERIFIED |
| Manifeste / permissions | `aapt dump badging`, `aapt dump permissions` | inchangé : pas de nouvelle permission, pas d'INTERNET | VERIFIED |
| Tests instrumentés | — | aucun test instrumenté dans le dépôt (`app/src/androidTest` absent) | N/A |
| Émulateur (v0.7.1) | — | non relancé dans cette session (voir §6) | NOT VERIFIED |
| Appareil physique (Pixel 6a) | — | aucun appareil disponible | NOT VERIFIED |
| Écoute réelle | — | pas de sortie audio | NOT VERIFIED |
| Audio externe (Musicolet) | — | impossible sans API privilégiée | BLOCKED |

Remarque d'exécution : la chaîne complète `testDebugUnitTest lintDebug assembleDebug
assembleRelease` a dépassé la limite de 295 s de l'outil de commande ; les quatre mêmes tâches
ont été exécutées et vérifiées séparément avec succès (`testDebugUnitTest` 31 s, `lintDebug`
20 s, `assembleDebug assembleRelease` 28 s, tâches à jour). Aucun test n'a été supprimé ni
affaibli ; un test initialement prévu (mesure d'allocations par `ThreadMXBean`) a été retiré
car l'API n'était pas disponible sur le JVM de test — il n'a jamais été vert et aucune
affirmation ne repose sur lui.

## 2. Tests unitaires : 296 tests / 34 suites

Base v0.7.0 : 262 tests, 30 suites. Ajout : **34 tests, 4 suites**.

| Nouvelle suite | Tests | Objet |
|---|---|---|
| `SpatialSelectionTest` | 9 | P0 : SMART/MIX/NONE + changement spatial, changements successifs, cycle widget, overlay, restauration après redémarrage, synchro UI/état, entrées invalides |
| `AutomationPersistenceTest` | 9 | P0 : codec `automation_state` (aller-retour, valeurs par défaut, corruption, version future, bornes), inversion du profil verrouillé SMART, cohérence du codec MIX/SMART |
| `DspValidationTest` | 10 | P1 : bypass bit-exact, gain master, signaux fort/faible, bruit blanc, THD, impulsion, basses, transitoires, réponse fréquentielle, performance |
| `SpatialValidationTest` | 6 | P1 : différences entre modes, largeur/balance/centre, compatibilité mono, stabilité, transitions |

Suites existantes (v0.7.0) : 30, toutes vertes, non modifiées (262 tests).

## 3. P0 — non-régression du mode d'automation

Scénarios couverts par `SpatialSelectionTest` et `AutomationPersistenceTest` (JVM, **VERIFIED**) :

| Scénario | Résultat |
|---|---|
| SMART + 3D → SMART + 8D | automation reste SMART, mode de base = 8D |
| MIX + 4D → MIX + 16D | automation reste MIX, mode de base = 16D |
| NONE + 3D → NONE + 360 | automation reste NONE, mode = 360 |
| Changements successifs rapides (5+) | automation inchangée à chaque étape |
| Changement depuis le widget (cycle) | règle pure `cycle` / `select` : automation préservée |
| Changement depuis l'overlay (sélection directe) | même règle, automation préservée |
| Restauration après redémarrage | mode de base, automation et état runtime restaurés |
| Synchronisation UI / état moteur | l'état publié et la règle moteur restent cohérents |
| `setCustomLayers` sous MIX/SMART | automation préservée, bypass non réinitialisé |
| Entrées invalides (mode inconnu, automation inconnue) | normalisées vers 3D / NONE |

Note : ces tests valident la règle pure (`SpatialSelection`) et l'état persisté (codecs). Aucun
test JVM n'instancie `EngineHub` (dépendances Android) : le câblage `EngineHub.selectMode` /
`setCustomLayers` → `SpatialSelection.select` et `loadSettings` → `normalizeAutomation` est
vérifié par lecture du code et par compilation, pas par un test exécuté. L'exécution réelle du
widget et de l'overlay sur appareil/émulateur n'a pas été refaite dans cette session (NOT
VERIFIED pour le rendu ; leurs actions appellent toutes `EngineHub.selectMode`).

## 4. P1 — validation DSP et spatialisation

Tous les tests sont reproductibles (`DspValidationTest`, `SpatialValidationTest`) ; valeurs
détaillées dans `DSP_VALIDATION_V071.md` et `SPATIAL_VALIDATION_V071.md`. Points saillants :

- bypass bit-exact après ≤ 4 blocs (transitoires : dès le 1er bloc) ;
- gain master 0 dB transparent à 3·10⁻¹² dB, +6/−6 dB à ±0,0002 dB ;
- signal fort +12 dB : peak 0,970 (plafond tenu), signal faible : gain −3,05 dB en 3D, limiteur
  inactif (0,0 dB) ;
- THD maximale mesurée 0,088 % (8D, modulation spatiale incluse), 0,0001 % en 3D ;
- aucun NaN/Inf, aucun écrêtage, traîne d'impulsion nulle ou < 10⁻⁷ ;
- 8D sur basses : sommation mono −11,27 dB, corrélation L/R −0,197 (limite documentée) ;
- modes tous distincts (écart moyen ≥ 0,021), crêtes ≤ 0,44, saut de transition 0,0219 ;
- performance JVM : 0,03–0,15 ms/bloc, 0,6–2,9 % du temps réel selon le mode et la charge.

## 5. Build, lint, manifeste

- `app/build/outputs/apk/debug/app-debug.apk` : 35 311 876 octets.
- `app/build/outputs/apk/release/app-release.apk` : 27 358 209 octets, SHA-256
  `4ea1bcaa0c97a4b9153566c5b625dd8cbc00869bfd4d393b68898c4a4e20770d`, `versionCode=10`,
  `versionName=0.7.1-alpha01`, `package com.sonicsphere`, signature APK v2 vérifiée
  (`apksigner verify`), `zipalign -c 4` OK, non debuggable. **C'est cet APK qui est publié** sur
  la release `v0.7.1-alpha01` (assets `SonicSphere.apk` + `SonicSphere.apk.sha256`) : le
  workflow `Android Release` (run 52005128045) s'est terminé sans construire d'APK car les
  quatre secrets de signature ne sont pas configurés dans le dépôt (étapes 3 à 13 ignorées) ;
  l'arborescence applicative du tag distant est identique à celle du build local (arbre
  applicatif Git `d13d196a9147fce77d9a975c80e0c6625d043ba0` ; le tag ajoute des commits de
  documentation). L'APK a été joint par un workflow temporaire
  après vérification du SHA-256 ; le lien direct de la release a été retéléchargé et son
  SHA-256 comparé (`4ea1bcaa…`).
- CI : `Android CI` run `52005766973` sur la branche `v0.7.1-alpha01` (commit `50733236`) →
  **succès** (tâches 6 à 17 : tests JVM, lint, APK debug, APK release, rapports, artefacts) ;
  `Android Release` run `52005128045` sur le tag `v0.7.1-alpha01` → succès avec étapes de build
  ignorées (secrets de signature absents).
- Lint : mêmes familles d'avertissements que v0.7.0 (14 avertissements, 5 informations), aucune
  erreur ; aucune nouvelle règle déclenchée par les fichiers ajoutés.
- Manifeste : inchangé (aucune permission ajoutée, aucune composante exportée ajoutée).
- Migrations / persistance : format MIX/SMART existant v1 conservé ; nouveau format
  `sonicsphere.automation-state` v1, rétrocompatible (absence → valeurs par défaut) ; versions
  futures ignorées proprement (retour aux défauts).

## 6. Émulateur

Non relancé pour v0.7.1 dans cette session (aucune capture ni installation effectuée). Les
chemins modifiés sont couverts par les tests JVM ; le rendu réel du widget, de l'overlay et de
l'écran Modes n'a pas été revu visuellement. Résultats v0.6.0/v0.7.0 sur émulateur Android 15
(`-no-audio`) : installation, import, lecture, A/B, reprise après redémarrage, 0 crash — valables
pour les chemins inchangés, **pas** une validation de v0.7.1. Statut : **NOT VERIFIED**.

## 7. Appareil physique, Bluetooth, routage

Aucun Pixel 6a, casque filaire ou casque Bluetooth disponible. Protocole complet (scénarios,
commandes `adb`/`dumpsys`/Perfetto, résultats attendus) dans
`AUDIO_DEVICE_COMPATIBILITY_V071.md` §6. Tous les points physiques sont **NOT VERIFIED** :

- latence réelle, CPU, mémoire, batterie, thermique, underruns ;
- écoute réelle des modes 3D/4D/8D/16D/360 et de MIX/SMART ;
- changement de périphérique, déconnexion/reconnexion Bluetooth, casque filaire, appel entrant ;
- capture externe avec une application tierce réelle.

## 8. Limites et points bloqués

- **Musicolet / audio d'autres applications** : BLOCKED (pas d'API publique pour traiter le flux
  original ; `AudioPlaybackCapture` = copie bêta, sources autorisant la capture uniquement).
- **MIX et pages HTML propriétaires** : MIX reste pilotable par le tiroir Outils, le widget 4×2
  et l'overlay ; pas de contrôle sur les 7 pages HTML (inchangé).
- **HRTF** : pas de jeu de données mesuré ; bibliothèques évaluées, aucune intégrée
  (`SPATIAL_VALIDATION_V071.md` §8).
- **Allocations audio** : absence d'allocation en régime établi établie par audit du code, non
  mesurée (API indisponible sur le JVM de test).
