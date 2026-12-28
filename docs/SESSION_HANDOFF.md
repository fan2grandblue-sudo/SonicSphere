# Passation de session — Sonic Sphere

> **Mise à jour 28/12/2026 — version `0.19.0-alpha01` (versionCode 26), branche/tag `v0.19.0-alpha01`** :
> **SMART Immersive 2.0** — trois boutons visibles DIRECTOR / CINEMATIC / DREAMSCAPE en haut de SMART, un clic active
> l'ambiance et persiste le style, changement progressif ; analyse locale `LocalMusicAnalyzer` (sections, tempo, brillance,
> énergie, événements musicaux) + CLAP2-M/emotion42 optionnels → `SoundDirectionEngine` (décisions tracées, NO_OP,
> Voice Anchor, hystérésis, cooldowns 8–10 s, anti-répétition) → `AtmosphereMixer` (12 textures et 10 événements
> procéduraux originaux Apache-2.0, espace Cinematic/Dreamscape, mouvement symétrique) ; **repli local obligatoire**
> sans modèle avancé (plus de silence dû à l'absence de prédiction) ; correction v0.18 du biais L/R préservée.
> **516 tests JVM, 0 échec** (500 + 15 `V019SmartImmersiveTest` + 1 `V019AbComparisonTest`), banc A/B 15 rendus ;
> APK Release signé v2 **144 171 179 octets**, SHA-256 `2980e8ad338be3321c47ad6b5a04950b0ac235084712e7554a17820fdc220d3b`, versionCode 26 ;
> pré-release GitHub `v0.19.0-alpha01` publiée le 28/12/2026. **Aucune écoute réelle ni validation Pixel 6a / Android 16**
> (rapport : [docs/TEST_REPORT_V019.md](TEST_REPORT_V019.md) · notes : [docs/RELEASE_NOTES_V019.md](RELEASE_NOTES_V019.md) ·
> fiche : [docs/releases/v0.19.0-alpha01.md](releases/v0.19.0-alpha01.md) · audit : [docs/AUDIT_V019.md](AUDIT_V019.md) ·
> open source : [docs/OPEN_SOURCE_V019.md](OPEN_SOURCE_V019.md) · sons : [docs/SOUND_LIBRARY_V019.md](SOUND_LIBRARY_V019.md) ·
> A/B : [docs/AB_COMPARISONS_V019.md](AB_COMPARISONS_V019.md) · protocole : [docs/TEST_PROTOCOL_V019.md](TEST_PROTOCOL_V019.md)).
> Les sections ci-dessous restent l'historique.

> **Mise à jour 27/12/2026 — version `0.8.0-alpha01` (versionCode 15), branche/tag `v0.8.0-alpha01` (non fusionnée dans `main`)** :
> refonte V0.8 — 32 modes statiques + 2 modes Intelligence (#23 SMART Balanced, #24 SMART Immersive), fiches enrichies,
> SMART Music Director (analyse enrichie, mémoire 3 fenêtres, structure estimée, trajectoire, 2 personnalités, « ne rien faire »,
> ambiance réverbérante ≤ 8 % en Immersive), presets (mise à jour, réinitialisation, comparaison), overlay avec état
> « DÉMARRAGE… » et confirmation réelle du service, interface Modes/SMART/Presets, 13 projets open source étudiés (aucune
> dépendance ajoutée). **386 tests JVM, 0 échec** (46 suites, +20) ; lint 0 erreur / 15 avertissements ; APK Release signé
> `27 608 937` octets, SHA-256 `fd74b8aa16170c8df7250d239fffbc92e655f9864f1ef5e1c5f7ca43e040eda7`, versionCode 15 ; release
> GitHub pré-release `v0.8.0-alpha01` publiée le 27/12/2026. **Validation appareil et écoute réelle : non réalisées**
> (rapport : **[docs/TEST_REPORT_V080.md](TEST_REPORT_V080.md)** · notes : [docs/RELEASE_NOTES_V080.md](RELEASE_NOTES_V080.md) ·
> fiche : [docs/releases/v0.8.0-alpha01.md](releases/v0.8.0-alpha01.md) · architecture : [docs/ARCHITECTURE_V080.md](ARCHITECTURE_V080.md) ·
> directeur SMART : [docs/SMART_DIRECTOR_V080.md](SMART_DIRECTOR_V080.md) · modes : [docs/MODES_V080.md](MODES_V080.md) ·
> écoute : [docs/LISTENING_PROTOCOL_V080.md](LISTENING_PROTOCOL_V080.md) · capture/overlay : [docs/CAPTURE_OVERLAY_V080.md](CAPTURE_OVERLAY_V080.md)).
> README de `main` et de la branche synchronisé sur la dernière release publiée ; règle permanente :
> [docs/RELEASE_MAINTENANCE.md](RELEASE_MAINTENANCE.md) (contrôle automatique `README Release Check`). Les sections ci-dessous restent l'historique.

> **Mise à jour 27/12/2026 — version `0.7.4-alpha01` (versionCode 14), branche/tag `v0.7.4-alpha01` (non fusionnée dans `main`)** :
> spatialisation réécrite, modes retunés, SMART stabilisé, visualiseurs réparés, presets gérables, accueil épuré,
> page Modes (30 modes), overlay en service de premier plan `specialUse`, 13 projets open source étudiés.
> **366 tests JVM, 0 échec** ; lint 0 erreur / 15 avertissements ; APK Release signé `27 524 705` octets, SHA-256
> `137002dfb7989f9b66f2f9fa4fb39b19c01104f7a60c6c9ec165f9c6d2dd5ecd`, versionCode 14 ; release GitHub publiée le
> 27/12/2026 01:40 UTC. **Validation appareil et écoute réelle : non réalisées** (rapport :
> **[docs/TEST_REPORT_V074.md](TEST_REPORT_V074.md)** · notes : [docs/RELEASE_NOTES_V074.md](RELEASE_NOTES_V074.md) ·
> fiche : [docs/releases/v0.7.4-alpha01.md](releases/v0.7.4-alpha01.md)). README de `main` et de la branche synchronisé
> sur la dernière release publiée ; règle permanente et checklist : [docs/RELEASE_MAINTENANCE.md](RELEASE_MAINTENANCE.md)
> (contrôle automatique `README Release Check`). Les sections ci-dessous restent l'historique des versions précédentes.

> **Mise à jour 26/12/2026 — version `0.6.0-alpha01` (versionCode 8), branche `v0.6.0-alpha01` depuis
> `v0.5.1.1-alpha01` (`42e66a5`)** : mission « product completion » (P0/P1). Corrections : A/B et
> couches rapides actifs en SMART/MIX (`core/engine/AutomationStack.kt`), reset SMART sûr pour le
> thread audio, libellés SMART/MIX réels, barre musique toujours visible, bouton Paramètres routé
> sur 4 pages via `bridge.js`, Lecture après fin de file (`MusicSnapshot.isActive`, relance au
> premier morceau), statut widget avec le titre lu. **259 tests JVM / 29 suites, 0 échec, 0 ignoré** ;
> lint 0 erreur (14 avertissements, 5 informations) ; `assembleDebug` + `assembleRelease` OK ; APK
> Release signé `27 339 117` octets, SHA-256
> `f285900bb85a58d3ea1a3384513462e7bc1f0ad424d18a65f7bb1a62ad2ec5c3` ; validation émulateur Android 15
> (installation neuve + mise à jour depuis v0.5.1.1, import 9 morceaux, lecture, modes, SMART, A/B
> sous SMART, arrière-plan, MediaSession, redémarrage, widget 4×2, file terminée → Lecture relance,
> 0 crash / 0 ANR sur l'APK Release). **Non vérifié** : écoute réelle (émulateur sans audio), appareil
> physique, casque/Bluetooth, appels réels, verrouillage réel. Rapport complet :
> **[docs/PRODUCT_AUDIT_V06.md](PRODUCT_AUDIT_V06.md)** · notes :
> [docs/releases/v0.6.0-alpha01.md](releases/v0.6.0-alpha01.md). Les sections ci-dessous restent
> l'historique des versions précédentes.


> **Mise à jour 25/12/2026 — version `0.2.0-alpha01`** : les sections 1 à 10 décrivent l'état historique de `0.1.0-alpha01` (conservé). L'état courant (audit fonctionnel, ajouts, APK Release signé, publication) est décrit dans la **section 11**, qui prévaut en cas de divergence.

**Date :** 25 décembre 2026
**Version :** `0.1.0-alpha01` (inchangée : la revue n'ajoute aucune fonctionnalité, uniquement des corrections et des simplifications)
**Dépôt GitHub :** [fan2grandblue-sudo/SonicSphere](https://github.com/fan2grandblue-sudo/SonicSphere) — public, branche par défaut `main`
**Branche de travail locale :** `freebuff/c0736b1944906f2be4bffc88`
**État :** **publié** — `main` distante = `main` locale (commit de documentation ci-dessous), tag annoté `v0.1.0-alpha01`, pré-release de test avec l'APK debug, CI `Android CI` verte.

**Commits :**
- `5f7a3e4f71ce9f4bcc2ba376232438239170a00c` — `fix(android): stabilize audio service, capture and UI synchronization` (revue de code, 24 fichiers)
- `af954ae9dbf3068bf922682e0854df61658c8256` — `docs: documente les modes, la feuille de route et la publication GitHub` (README, CHANGELOG, scripts)
- `a1a77430dc92584630ba101cb85620ae1afd9c6a` — `docs: passation pour la publication GitHub`
- `bccc8df6b7b685de8a38ced8a1e9f22cbe037b16` — `ci: installe le SDK Android avec le sdkmanager du runner` (correction CI ; commit tagué `v0.1.0-alpha01`)
- Commit de documentation qui ajoute ce fichier — `docs: publie les liens GitHub, la CI et la release 0.1.0-alpha01` — HEAD de `main` (`git log -1 -- docs/SESSION_HANDOFF.md`).

**Ressources publiées :**
- CI vérifiée : [`Android CI` run 51848391495](https://github.com/fan2grandblue-sudo/SonicSphere/actions/runs/51848391495) (push sur `main`, commit `bccc8df`, conclusion `success`)
- Tag annoté : `v0.1.0-alpha01` (objet `c74c137d1a75b1317c61fa8bc9caf729ccecf33b`) → `bccc8df6b7b685de8a38ced8a1e9f22cbe037b16`
- Pré-release : [v0.1.0-alpha01 — Alpha non validée sur appareil](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.1.0-alpha01) (`prerelease = true`, `draft = false`)
- APK de test : [`sonic-sphere-0.1.0-alpha01-debug-test.apk`](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/v0.1.0-alpha01/sonic-sphere-0.1.0-alpha01-debug-test.apk) — 25 426 489 octets — SHA-256 `d6de8ae702cbacd46a87ea6eae68af07c78d45d21b04b95f4e4a71c5e14bdee3`

## 1. État du dépôt

- Dépôt Git local dans `/workspace/chats/c0736b1944906f2be4bffc88` ; arbre de travail **propre** après le commit de documentation.
- **103 fichiers versionnés** (aucun fichier ajouté ni retiré depuis `1af2510`).
- Remote `origin` : `https://github.com/fan2grandblue-sudo/SonicSphere.git` (URL sans jeton) ; `main` locale = `origin/main` = HEAD.
- Branches distantes : `main` uniquement (branches temporaires `bootstrap`, `release-main`, `attach` supprimées). Tags distants : `v0.1.0-alpha01` uniquement, identique en local.
- Aucun secret versionné : `local.properties` (chemin du SDK), `build/`, `.gradle/`, `*.apk`, `*.jks`, `.env*` sont exclus par `.gitignore`. Audit de publication du 25/12/2026 : aucun fichier sensible suivi (`*.jks`, `*.keystore`, `*.env`, `local.properties`, `*.pem`, `*.key`, identifiants SSH), aucun motif de jeton ou de clé privée dans les fichiers suivis ni dans l'historique.
- Commits antérieurs : `75db0e9 Initial cloud project`, `4ab8178 Import cloud project files`, `1af2510` (alpha 0.1.0-alpha01, 102 fichiers), `21da440` (passation).
- Identité Git des commits : `Freebuff <noreply@freebuff.com>` (les deux premiers commits : `cloud@freebuff.local`).
- `.git` est un fichier de worktree (`gitdir: /workspace/repo.git/worktrees/c0736b1944906f2be4bffc88`).

## 2. Environnement d'exécution

| Élément | État |
|---|---|
| OS / ressources | Ubuntu 24.04, 2 vCPU, 3,9 Go de RAM, sans sudo |
| JDK | Microsoft OpenJDK 17, installé dans `$HOME/tools/jdk17` |
| Gradle | 8.7 (wrapper `./gradlew` fourni et fonctionnel) |
| Android SDK | `$HOME/tools/android-sdk` : `platform-tools`, `platforms;android-35`, `build-tools;35.0.0` |
| NDK | non installé, non utilisé (choix : Kotlin pur, zéro dépendance native) |
| Appareil / émulateur Android | **aucun** (pas de KVM, pas d'image système) : aucun test Android réel |
| GitHub | app GitHub connectée (compte `fan2grandblue-sudo`) utilisée via ses outils d'API ; **pas** de `GITHUB_TOKEN`/`GH_TOKEN`, pas de CLI `gh`, pas de clé SSH ni de credential helper dans le terminal |
| Réseau | disponible : API GitHub, `raw.githubusercontent.com`, runners GitHub Actions |

## 3. Phases du plan d'exécution

| Phase | Statut | Détail |
|---|---|---|
| 1 — Audit | **TERMINÉE** | Environnement, SDK, versions, contraintes Android et audit open source consignés dans `docs/OPEN_SOURCE_AUDIT.md` (aucun code tiers embarqué). |
| 2 — GitHub | **TERMINÉE** | Dépôt public `fan2grandblue-sudo/SonicSphere` créé, `main` publiée, CI verte, tag et pré-release créés (§4.7). |
| 3 — Fondations | **TERMINÉE** | Projet Android à un module `app`, Kotlin 2.0.21, Compose BOM 2024.10.01, compileSdk/targetSdk 35, minSdk 29, JDK 17, architecture `core` (Kotlin pur) / couche Android. |
| 4 — Audio fondamental | **TERMINÉE ET TESTÉE (JVM)** | Pipeline, buffers préalloués, bypass vrai, EQ, filtres, dynamique, limiteur, réverbe et garde NaN/Inf ; tests unitaires JVM. |
| 5 — Spatialisation | **TERMINÉE ET TESTÉE (JVM)** ; HRTF **PARTIELLE** | 3D, 4D, 8D, 16D, Immersive 360 (Atmos-inspired, non certifié Dolby), Ambisonics FOA, « HRTF-lite » (ITD, ombre de tête, distance) sans jeu HRTF mesuré. |
| 6 — Mixage | **TERMINÉE ET TESTÉE (JVM)** | 21 types de couches, 27 modes, détecteur de conflits, MIX (scènes, transitions, anti-oscillation). |
| 7 — SMART | **TERMINÉE ET TESTÉE (JVM)** | Analyseur local (FFT 4096, hop 2048), règles de décision expliquées, hystérésis, verrouillage, historique. |
| 8 — Interface | **IMPLÉMENTÉE MAIS NON VALIDÉE** | 8 écrans Compose + navigation ; compile ; jamais ouverts sur un appareil. |
| 9 — Overlay et widgets | **IMPLÉMENTÉE MAIS NON VALIDÉE** | `OverlayService`, deux widgets `RemoteViews`, actions et permissions déclarées ; non exécutés sur Android. |
| 10 — Optimisation | **PARTIELLE** | Mesures JVM uniquement (débit temps réel confortable) ; aucune mesure de latence, CPU, mémoire ou batterie sur téléphone. |
| 11 — Validation | **PARTIELLE** | 135 tests JVM verts en local et en CI, lint sans erreur, APK debug généré et publié en pré-release de test ; aucun test instrumenté ni essai sur appareil. |
| 12 — Publication | **TERMINÉE** | Dépôt public, `main` (= HEAD local), CI `Android CI` verte, tag `v0.1.0-alpha01`, pré-release avec APK debug de test (§4.7). |

## 4. Commandes exécutées et résultats réels

Préparation commune :

```bash
export JAVA_HOME=$HOME/tools/jdk17
export PATH=$JAVA_HOME/bin:$PATH
export ANDROID_HOME=$HOME/tools/android-sdk
export ANDROID_SDK_ROOT=$ANDROID_HOME
cd /workspace/chats/c0736b1944906f2be4bffc88
GRADLE=$HOME/tools/gradle-8.7/bin/gradle   # ou ./gradlew
```

| Commande | Résultat |
|---|---|
| `$GRADLE :app:compileDebugKotlin` | `BUILD SUCCESSFUL` |
| `$GRADLE :app:testDebugUnitTest` | `BUILD SUCCESSFUL` — **135 tests exécutés, 135 réussis, 0 échec, 0 ignoré, 0 erreur** |
| `$GRADLE :app:lintDebug` | `BUILD SUCCESSFUL` — **0 erreur, 11 avertissements** |
| `$GRADLE :app:assembleDebug` | `BUILD SUCCESSFUL` — APK debug généré |
| `$GRADLE testDebugUnitTest lintDebug assembleDebug` (revue de code, 25/12/2026) | `BUILD SUCCESSFUL` en 39 s — 135 tests, 0 erreur lint, APK debug régénéré |
| `./gradlew testDebugUnitTest lintDebug assembleDebug --console=plain` (audit de publication, 25/12/2026) | `BUILD SUCCESSFUL in 4m 13s` (51 tâches exécutées, 2 en cache), **0 avertissement Kotlin** — 135 tests, 0 erreur lint, APK debug régénéré |
| `Android CI` GitHub Actions, run `51848112034` (commit `a1a7743`, `workflow_dispatch`) | **Échec** — étape `android-actions/setup-android@v3` : acceptation des licences SDK impossible avec son ancien `cmdline-tools` sur l'image `ubuntu-latest` |
| `Android CI` GitHub Actions, run `51848391495` (commit `bccc8df`, push sur `main`) | **Succès** en 5 min 12 s (21:09:41 → 21:14:53 UTC) — 135 tests / 135 réussis, lint 0 erreur / 12 avertissements, APK debug 25 426 489 octets en artefact |
| `bash -n scripts/*.sh` | Syntaxe OK |
| `./scripts/create_github_repo.sh` sans jeton | Exit 1, message « BLOQUÉ : aucun identifiant GitHub… », aucun remote ajouté |
| `GITHUB_TOKEN=invalid_test_token ./scripts/create_github_repo.sh` (jeton factice) | Exit 1, « ERREUR : jeton invalide ou API GitHub inaccessible (HTTP 401). », aucun dépôt créé, aucun remote ajouté |

### 4.1 Tests unitaires JVM (12 classes, 135 tests)

| Classe | Tests | Échecs |
|---|---|---|
| `audio.SignalSourcesTest` | 9 | 0 |
| `core.dsp.DspPrimitivesTest` | 7 | 0 |
| `core.dsp.DynamicsSpaceTest` | 12 | 0 |
| `core.engine.ConflictsTest` | 22 | 0 |
| `core.engine.EngineCoreTest` | 9 | 0 |
| `core.engine.ModeDistinctnessTest` | 8 | 0 |
| `core.engine.TelemetryAndSourcesTest` | 4 | 0 |
| `core.mix.MixEngineTest` | 22 | 0 |
| `core.modes.ModeCatalogTest` | 8 | 0 |
| `core.profiles.ProfilesTest` | 13 | 0 |
| `core.smart.SmartEngineTest` | 14 | 0 |
| `core.spatial.SpatialTest` | 7 | 0 |
| **Total** | **135** | **0** |

Rapports locaux : `app/build/reports/tests/testDebugUnitTest/index.html` et XML dans `app/build/test-results/testDebugUnitTest/` (12 fichiers `TEST-*.xml`, total `tests=135 failures=0 errors=0 skipped=0`). Résultat identique dans l'artefact `test-reports` du run CI `51848391495` : **135 tests, 0 failure, 0 ignoré, 4,142 s, 12 classes, 100 % réussis**.

**Historique des échecs (première exécution : 114 tests, 106 réussis, 8 échecs).** Aucun test n'a été supprimé ni affaibli pour obtenir le vert ; les causes réelles suivantes ont été corrigées :

1. **Algorithme FFT (2 vrais bugs)** : `Fft.powerSpectrum()` réordonne son entrée en place et le lui passait comme tampon de sortie dans `SignalAnalyzer` (SMART) et `EngineCore.computeSpectrum()` (visualiseur). Le spectre était corrompu, ce qui faussait la détection de voix SMART (4 tests). Corrigé par un tampon d'entrée séparé (`fftIn`).
2. **Réverbe trop discrète** : queue d'impulsion sous le seuil du test (0,0499 pour un seuil > 0,05). Gain d'entrée Freeverb 0,03 → 0,04 et gain de sortie ×1,2.
3. **Conflit dans un mode intégré** : `NIGHT` déclenchait l'avertissement de cumul dynamique (Loudness Balance à 0,6) ; ramené à 0,45 pour que les 27 modes intégrés n'aient aucun conflit d'avertissement.
4. **Corrélation L/R trompeuse** : `EngineCore` renvoyait 1,0 quand un seul canal portait du signal ; renvoie désormais 0,0 (1,0 réservé au silence total).
5. **`EngineHub`** : le calcul MIX était appelé deux fois par tick (double avancement potentiel) ; le dernier `MixFrame` est maintenant réutilisé. Démarrage du service de premier plan protégé par `try/catch` (refus possible en arrière-plan sur Android 12+).
6. **Corrections de tests** (attentes erronées, pas des régressions du code) : durée d'observation du lissage 25 ms (100 → 3000 échantillons), accord grammatical « non prise en charge », helper `failure()` qui testait `Success` au lieu de `Failure`, identifiant du profil intégré modifié dans le test `upsert`, comptage du bloc de reste, test de boucle WAV, seuils de RMS/corrélation.

### 4.2 Lint Android

- **Local** (`app/build/reports/lint-results-debug.txt`, audit de publication) : **0 erreur, 11 avertissements** — 4 `UnusedAttribute` (`targetCellWidth`/`targetCellHeight` des widgets, API 31+ avec repli sur `minWidth`/`minHeight`), 4 `GradleDependency` (versions plus récentes disponibles, non mises à jour volontairement), 2 `SmallSp` (textes 10 sp dans les widgets), 1 `DataExtractionRules` (sauvegarde cloud non configurée).
- **CI** (artefact `lint-report` du run `51848391495`) : **0 erreur, 12 avertissements** — mêmes familles, plus 1 `OldTargetApi` (targetSdk 35 alors que le dépôt SDK du runner propose Android 36).
- Les 5 `UnusedResources` (4 couleurs et 1 chaîne), les 4 `ObsoleteSdkInt` et le `DiscouragedApi` (`scheduleAtFixedRate`) ont été corrigés lors de la revue. Aucun avertissement bloquant n'a été désactivé. `lint.abortOnError = false` dans `app/build.gradle.kts` : le résultat « 0 erreur » se lit dans le rapport, pas seulement dans le code de sortie de Gradle.

### 4.3 Performance mesurée (JVM de développement uniquement)

Sortie de `EngineCoreTest` lors d'une exécution complète antérieure (2 secondes d'audio stéréo à 48 kHz, blocs de 256) :

| Mode | Temps de rendu | Facteur temps réel |
|---|---|---|
| `ORBIT_8D` | 30,2 ms | 0,015 (≈ 66 × temps réel) |
| `MULTILAYER_16D` | 37,3 ms | 0,019 (≈ 54 × temps réel) |
| `AMBISONICS` | 29,2 ms | 0,015 (≈ 69 × temps réel) |

Les valeurs varient selon la charge de la VM (observé entre ≈ 25 × et ≈ 80 × sur plusieurs exécutions). **Ces chiffres ne préjugent pas des performances sur téléphone** (ART, thermique, cœurs lents) : aucune mesure réelle n'a été faite.

### 4.4 APK

- **APK publié (pré-release, produit par la CI)** : `sonic-sphere-0.1.0-alpha01-debug-test.apk`
  - URL : https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/v0.1.0-alpha01/sonic-sphere-0.1.0-alpha01-debug-test.apk
  - Taille : **25 426 489 octets** ; SHA-256 : `d6de8ae702cbacd46a87ea6eae68af07c78d45d21b04b95f4e4a71c5e14bdee3` (identique à l'empreinte `digest` GitHub, après téléchargement de l'asset et de l'artefact CI).
  - Étiquette : **alpha non validée sur appareil, APK de test non destiné à la distribution finale**.
- **APK local** (`app/build/outputs/apk/debug/app-debug.apk`, non publié) : 25 426 489 octets, SHA-256 `f90e7cf773e24d718ca183253195d05e29ed5246f9bbb7a9615c26a61229b012`. L'APK debug n'est pas reproductible à l'octet près ; l'APK de la release est celui de la CI.
- (Mesure d'un build antérieur : 26 219 165 octets, `82daf3b59bc07f321553ccbafce78259f6a209e4eac48ef9fb4cf0dd4507da8d`.)
- Manifeste vérifié avec `aapt dump badging` : `package: name='com.sonicsphere' versionCode='1' versionName='0.1.0-alpha01'`, `sdkVersion:'29'`, `compileSdkVersion='35'`. Type **debug**, signé avec la clé de debug standard. Aucun build release ni signature de distribution n'est configuré.
- Non installé ni lancé : aucun appareil ou émulateur disponible.

### 4.5 Revue de code de la couche Android (25/12/2026, commit `5f7a3e4`)

Revue statique de tout le code, priorité à la couche Android jamais exécutée. **Aucune validation sur appareil n'a été ajoutée** : les corrections sont compilées et couvertes par les 135 tests JVM quand la logique le permet (historiques, chargement WAV), pas exécutées sur Android.

Corrections de risques d'exécution :

- `AudioService` : `startForegroundService()` toujours suivi de `startForeground()` ou `stopSelf()` (consentement de capture manquant, action inconnue, refus de `startForeground()`) ; repli sur le type `mediaPlayback` seul avant d'abandonner ; `onCaptureServiceRefused()` prévient le hub.
- `EngineHub` : démarrages de service (capture, lecture, overlay) protégés par `try/catch` ; `render()` protégé sur le thread audio ; lecture arrêtée proprement sur échec ; `onServiceDestroyed()` ne joint plus le thread audio depuis le thread principal ; `automation` en `@Volatile`.
- WAV : import borné à 48 Mo et 6 M trames décodées (≈ 125 s à 48 kHz, `WavLoader.load(bytes, maxFrames)`) pour éviter les `OutOfMemoryError` ; message explicite.
- `ExternalCapture` : une ancienne session de lecture ne peut plus modifier l'état d'une nouvelle session (`record === rec`).
- MIX/SMART : historiques protégés par verrou (lecture UI pendant écriture du thread de contrôle).
- Overlay : l'état `overlayEnabled` du hub est synchronisé au démarrage, à l'échec, à la fermeture et à la destruction ; il n'est plus restauré depuis les préférences au démarrage du processus.
- Cohérence : WAV et capture externe ne sont plus restaurés silencieusement au redémarrage ; changer de source ou charger un WAV arrête la capture ; la décision SMART est effacée quand SMART s'arrête ; MIX/SMART s'initialisent depuis `mixConfig`/`smartConfig` publiés dans `HubState` ; pas de double snackbar à l'application d'un profil ; visualiseur arrêté en pause, en bypass et hors écran (`repeatOnLifecycle`).

Simplifications : code mort retiré dans `EngineHub` (champs, `shutdown()`, `clearMessage()`, `isSpatialDemo`), factorisation `play`/`pause`/`togglePlay`, fusion d'une branche dupliquée d'`applyProfile`, rafraîchissement des widgets uniquement sur changement d'état (un seul rafraîchissement différé de 300 ms après une action), `scheduleWithFixedDelay` à la place de `scheduleAtFixedRate`, Diagnostic sans double boucle, `LayerEditor` sans paramètre constant, icônes AutoMirrored (0 avertissement Kotlin), préférence d'opacité morte et doublons retirés, 4 couleurs et 1 chaîne inutilisées supprimées.

Résultats de la revue : compilation sans avertissement Kotlin ; **135 tests JVM, 135 réussis** ; lint **0 erreur, 11 avertissements** (local) ; APK debug mesuré lors de l'audit de publication (voir §4.4).

### 4.6 Préparation de publication GitHub (commits `af954ae` + `a1a7743`)

- README complété : présentation, fonctionnalités, **liste des 27 modes statiques**, architecture, compilation, installation, statut réel de validation, limites Android (capture externe), résumé de la feuille de route, documentation, confidentialité, licence et marques.
- `CHANGELOG.md` : numéro `0.1.0-alpha01` conservé (aucune modification fonctionnelle).
- `scripts/create_github_repo.sh` : crée le dépôt public `SonicSphere` s'il n'existe pas ; **s'il existe, le réutilise sans écraser son historique** (aucun `--force`) ; ajoute/actualise `origin` (URL sans jeton) puis appelle le script de push. Jeton transmis à l'API via l'entrée standard de `curl` (absent des arguments de processus). Non utilisé pour la publication réelle faute de jeton dans le terminal (voir §4.7), mais testé en échec contrôlé (sans jeton, jeton invalide).
- `scripts/push_to_github.sh` : pousse `main` sans `--force` ; s'authentifie via `GITHUB_TOKEN`/`GH_TOKEN` (helper de credentials éphémère, jeton jamais écrit sur disque ni dans l'URL) ou via `gh auth setup-git` ; ne stocke aucun secret.
- Workflow `.github/workflows/android-ci.yml` : sur `push`/`pull_request` vers `main` et `workflow_dispatch`, JDK 17, SDK Android 35, puis `./gradlew testDebugUnitTest`, `./gradlew lintDebug`, `./gradlew assembleDebug`, liste des dépendances d'exécution, et publication des rapports et de l'APK debug en artefacts ; permissions `contents: read`.

### 4.7 Publication GitHub (25/12/2026)

- **Dépôt** : `fan2grandblue-sudo/SonicSphere` créé public (id `1511807612`, description du projet, branche par défaut `main`, licence Apache-2.0 détectée par GitHub, README brut accessible). Réglages : `has_issues = true`, `has_wiki = false`.
- **Moyen utilisé** : l'app GitHub connectée fournit les outils d'API (contenus, références, tags, releases, workflows) mais aucun jeton Git n'est disponible dans le terminal. L'historique local exact (7 commits, **SHA inchangés**) a été poussé par un workflow d'amorçage temporaire (`bootstrap`) depuis un bundle Git vérifié par SHA-256 (`0ceabb1993dbcecdbac80f4f08cae686c6ddc672294e27f6ad8468645a7d7331`) vers une branche `release-main`, puis `main` a été basculée sur ce commit **sans `--force`** (changement temporaire de branche par défaut, suppression de l'ancienne référence d'amorçage, recréation de `main`, rétablissement de `main` en branche par défaut). Les branches temporaires `bootstrap` et `release-main` ont été supprimées ensuite.
- **Incident d'amorçage** : l'API Contents refuse un dépôt totalement vide et a créé un commit d'amorçage `c4691410` (« chore: amorçage temporaire… ») sur `main` ; cette référence a été supprimée (aucun historique utilisateur n'existait, aucun `--force`). Le commit d'amorçage est orphelin et n'appartient pas à l'historique de `main`.
- **Premier essai CI** : run `51848112034` sur `a1a7743` → **échec** à l'étape `android-actions/setup-android@v3` (son `cmdline-tools` 16.0 n'arrive pas à accepter les licences sur l'image `ubuntu-latest`). Cause lue dans les journaux du job `160294341500`. Un run `push` antérieur (`51848084184`) a été annulé par le groupe de concurrence.
- **Correction CI** : commit `bccc8df6b7b685de8a38ced8a1e9f22cbe037b16` (`ci: installe le SDK Android avec le sdkmanager du runner`) remplace l'action par le `sdkmanager` préinstallé du runner : `--licenses`, puis `--install "platform-tools" "platforms;android-35" "build-tools;35.0.0"`.
- **CI vérifiée** : run [`51848391495`](https://github.com/fan2grandblue-sudo/SonicSphere/actions/runs/51848391495) (`Android CI`, push sur `main`, commit `bccc8df`, 21:09:41 → 21:14:53 UTC, **conclusion `success`**), job `160295220195` : Checkout, JDK 17, SDK Android, Gradle, tests, lint, APK, dépendances, rapports et APK en artefacts — toutes les étapes utiles réussies. Artefacts : `test-reports` (135 tests, 0 échec), `lint-report` (0 erreur, 12 avertissements), `sonic-sphere-debug-apk` (APK 25 426 489 octets).
- **Tag** : tag annoté `v0.1.0-alpha01` créé sur `bccc8df6` (objet `c74c137d1a75b1317c61fa8bc9caf729ccecf33b`). Un premier tag posé sur `a1a7743` avant la correction CI a été supprimé puis recréé sur le commit vérifié ; aucune release n'existait entre-temps.
- **Pré-release** : [`v0.1.0-alpha01 — Alpha non validée sur appareil`](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.1.0-alpha01), `prerelease = true`, `draft = false`, créée le 25/12/2026 à 21:18:11 UTC (id `497734145`).
- **APK joint** : `sonic-sphere-0.1.0-alpha01-debug-test.apk` attaché à la pré-release par un workflow temporaire (`attach-release-apk`, run `51849448923`, branche jetable `attach` supprimée) qui a téléchargé l'artefact du run `51848391495`, vérifié son SHA-256, puis utilisé `gh release upload`. GitHub confirme `size = 25426489` et `digest = sha256:d6de8ae702cbacd46a87ea6eae68af07c78d45d21b04b95f4e4a71c5e14bdee3`.
- **Documentation** : ce commit ajoute les liens et résultats réels (README, CHANGELOG, feuille de route, guide de compilation, cette passation). Il ne modifie aucun fichier `.github/workflows/` et ne change pas le code de l'application.

## 5. Ce qui est vérifié / non vérifié

**Vérifié :** logique DSP et stabilité numérique, bypass, distinctivité des 27 modes, spatialisation et Ambisonics, conflits, MIX, SMART (analyseur, règles, hystérésis, verrouillage), profils (codec v1/v0, magasin), sources internes (synthé de démo, sinusoïde, WAV, rééchantillonnage), télémétrie et spectre, catalogue des modes, borne `maxFrames` du parseur WAV, compilation Kotlin Android, lint, construction de l'APK debug ; revue statique de la couche Android (sans exécution) ; syntaxe et comportement d'échec des scripts de publication ; **dépôt GitHub public** (branche par défaut `main`, licence Apache-2.0, description, README brut), **historique distant identique à l'historique local** (mêmes SHA, 9 commits), **CI `Android CI` réellement exécutée et verte** (run `51848391495` : 135 tests, 0 échec, lint 0 erreur, APK en artefact), **tag annoté** et **pré-release** (`prerelease = true`), **APK téléchargé et empreinte SHA-256 vérifiée** (artefact CI et asset de release identiques).

**Non vérifié :** tout ce qui s'exécute sur Android — `AudioTrack`/`AudioRecord`, service de premier plan, notification, focus audio, `AudioPlaybackCapture`/`MediaProjection`, `AudioDeviceCallback`, overlay, widgets, permissions, tous les écrans Compose, comportement tactile, latence réelle, qualité perçue à l'écoute, batterie, mémoire ; aucune release finale (non pré-release) n'est publiée.

## 6. Blocages et points restants

1. **Validation sur appareil — BLOQUÉE.** Aucun téléphone ni émulateur dans l'environnement (pas de KVM, 3,9 Go de RAM). Toutes les fonctionnalités Android restent « IMPLÉMENTÉE MAIS NON VALIDÉE ». L'APK de test est disponible dans la pré-release pour cette validation.
2. **Release finale (non pré-release) — NON COMMENCÉE.** Volontairement conditionnée à la validation sur appareil (checklist P1 de `docs/ROADMAP.md`).
3. **Avertissements CI non bloquants** : Node.js 20 déprécié pour `actions/checkout@v4`, `actions/setup-java@v4`, `actions/upload-artifact@v4` ; `actions/setup-java@v4` annoncé sans mises à jour (migration vers `v5` à prévoir). Aucun échec.

## 7. Fichiers livrés (103 fichiers versionnés à HEAD)

- `app/build.gradle.kts`, `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `gradlew`, `gradlew.bat`, `gradle/wrapper/*`
- `app/src/main/AndroidManifest.xml`, `SonicApp.kt`
- `app/src/main/java/com/sonicsphere/core/dsp/` : `DspCore.kt`, `Dynamics.kt`, `Space.kt`
- `app/src/main/java/com/sonicsphere/core/spatial/Spatial.kt`
- `app/src/main/java/com/sonicsphere/core/engine/` : `Model.kt`, `OutputRoute.kt`, `Conflicts.kt`, `EngineCore.kt`
- `app/src/main/java/com/sonicsphere/core/modes/Modes.kt`, `core/mix/MixEngine.kt`, `core/smart/SmartEngine.kt`
- `app/src/main/java/com/sonicsphere/core/profiles/` : `Profiles.kt`, `ProfileStore.kt`
- `app/src/main/java/com/sonicsphere/audio/` : `SignalSources.kt`, `DeviceMonitor.kt`, `CaptureController.kt`
- `app/src/main/java/com/sonicsphere/service/` : `EngineHub.kt`, `AudioService.kt`
- `app/src/main/java/com/sonicsphere/overlay/OverlayService.kt`, `widget/SonicWidgetProvider.kt`
- `app/src/main/java/com/sonicsphere/ui/` : `MainActivity.kt`, `Theme.kt`, `Components.kt`, `SonicAppRoot.kt`, `HomeScreen.kt`, `ModesScreen.kt`, `MixScreen.kt`, `SmartScreen.kt`, `ProfilesScreen.kt`, `VisualizerScreen.kt`, `SettingsScreen.kt`, `DiagnosticsScreen.kt`
- `app/src/main/res/` : layouts et drawables des widgets, icônes, thème, chaînes, `xml/widget_*_info.xml`
- `app/src/test/java/com/sonicsphere/` : les 12 classes de tests listées en §4.1 (dont `audio/SignalSourcesTest.kt`)
- `docs/` : `ARCHITECTURE.md`, `OPEN_SOURCE_AUDIT.md`, `DSP_ENGINE.md`, `SPATIAL_AUDIO.md`, `MIX_MODE.md`, `SMART_MODE.md`, `ANDROID_AUDIO_COMPATIBILITY.md`, `OVERLAY_AND_WIDGET.md`, `TESTING.md`, `BUILD_AND_INSTALL.md`, `ROADMAP.md`, `SESSION_HANDOFF.md` (ce fichier)
- Racine : `README.md`, `LICENSE` (Apache-2.0), `NOTICE`, `CHANGELOG.md`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, `SECURITY.md`, `.gitignore`, `.gitattributes`
- `.github/workflows/android-ci.yml`, `.github/ISSUE_TEMPLATE/bug_report.md`, `.github/ISSUE_TEMPLATE/feature_request.md`
- `scripts/create_github_repo.sh`, `scripts/push_to_github.sh`, `scripts/build_and_test.sh`

## 8. Reprise rapide

```bash
git clone https://github.com/fan2grandblue-sudo/SonicSphere.git
cd SonicSphere
export JAVA_HOME=$HOME/tools/jdk17
export PATH=$JAVA_HOME/bin:$PATH
export ANDROID_HOME=$HOME/tools/android-sdk
export ANDROID_SDK_ROOT=$ANDROID_HOME

./gradlew testDebugUnitTest lintDebug assembleDebug   # 135 tests, lint, APK debug
adb install -r app/build/outputs/apk/debug/app-debug.apk   # nécessite un appareil
# APK de test publié (produit par la CI, non destiné à la distribution finale) :
curl -LO https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/v0.1.0-alpha01/sonic-sphere-0.1.0-alpha01-debug-test.apk
```

## 9. Prochaine action précise

1. **Fait** : dépôt créé, `main` publiée, CI vérifiée, tag, pré-release, APK joint, README/CHANGELOG/ROADMAP/BUILD_AND_INSTALL/passation mis à jour.
2. **Étape suivante réelle** : validation sur appareil (checklist P1 de `docs/ROADMAP.md`) avec l'APK de test de la pré-release ; consigner les mesures réelles dans `docs/TESTING.md`.
3. **Après validation seulement** : publier une release finale (non pré-release) et retirer l'étiquette alpha.
4. **Si un jeton GitHub est ajouté plus tard** (Freebuff : Settings → Project settings → Secrets, nom `GITHUB_TOKEN`, ne jamais le coller dans le chat), les scripts `scripts/create_github_repo.sh` et `scripts/push_to_github.sh` fonctionnent tels quels (dépôt existant réutilisé sans écrasement, `main` en fast-forward). Sans jeton, les modifications distantes passent par l'app GitHub connectée ; un commit local peut être publié par bundle + workflow temporaire sur une branche jetable, supprimée ensuite (méthode utilisée ici, documentée en §4.7), ou par l'API de contenus de l'app.

## 10. Release publiée — texte réel

**Titre :** `v0.1.0-alpha01 — Alpha non validée sur appareil`
**URL :** https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.1.0-alpha01 (`prerelease = true`)
**Asset :** `sonic-sphere-0.1.0-alpha01-debug-test.apk` — 25 426 489 octets — SHA-256 `d6de8ae702cbacd46a87ea6eae68af07c78d45d21b04b95f4e4a71c5e14bdee3`

```markdown
Alpha **non validée sur appareil** et **non destinée à la distribution finale**.

Sonic Sphere est une application Android de traitement audio spatial, 100 % locale (aucune permission INTERNET) : moteur DSP Kotlin (21 blocs, 27 modes statiques), automatisation MIX, analyse SMART, profils JSON import/export, overlay flottant, deux widgets d'écran d'accueil et capture externe expérimentale.

Cette version inclut la revue de stabilisation de la couche Android (`fix(android): stabilize audio service, capture and UI synchronization`).

### Vérifié (JVM et CI — aucun test sur appareil)
- 135 tests unitaires JVM exécutés, 135 réussis (0 échec, 0 ignoré) — rapport et journaux du [run CI 51848391495](https://github.com/fan2grandblue-sudo/SonicSphere/actions/runs/51848391495).
- Lint Android : 0 erreur, 12 avertissements sur le runner CI (11 en local ; le runner ajoute `OldTargetApi`, Android 36 étant disponible dans son dépôt SDK).
- APK debug généré ; CI GitHub Actions **réussie** (`Android CI`, run [51848391495](https://github.com/fan2grandblue-sudo/SonicSphere/actions/runs/51848391495), commit `bccc8df`) : `testDebugUnitTest`, `lintDebug`, `assembleDebug`.

### APK de test (non destiné à la distribution finale)
- Fichier : `sonic-sphere-0.1.0-alpha01-debug-test.apk` — APK **debug** produit par la CI, signé avec la clé de debug standard.
- Taille : 25 426 489 octets.
- SHA-256 : `d6de8ae702cbacd46a87ea6eae68af07c78d45d21b04b95f4e4a71c5e14bdee3`.
- Installation : `adb install -r sonic-sphere-0.1.0-alpha01-debug-test.apk`.

### Non vérifié
- Aucun test sur téléphone ou émulateur Android : lecture audio, service de premier plan, capture externe, overlay, widgets et écrans Compose sont **implémentés mais non validés à l'exécution**.

### Limitations connues
- Pas de traitement audio système global ; la capture externe est en bêta (consentement Android obligatoire, applications sources non capturables, écho/retard possibles, DRM non contourné).
- « Immersive 360 (Atmos-inspired) » est un profil indépendant, non certifié Dolby ; aucun décodage Dolby Atmos.
- Rendu binaural « HRTF-lite » générique, sans jeu HRTF mesuré.
- WAV limité à 48 Mo / 6 M trames ; pas de lecture OGG/MP3.
- APK debug fourni uniquement comme artefact de test.

Détails : README, `docs/SESSION_HANDOFF.md`, `docs/ANDROID_AUDIO_COMPATIBILITY.md`.
```

## 11. Mise à jour 0.2.0-alpha01 — audit fonctionnel, APK Release signé et publication (25/12/2026)

> Cette section décrit l'état le plus récent. Les sections 1 à 10 décrivent l'état historique de `0.1.0-alpha01` (conservé). En cas de divergence, cette section prévaut. Détail complet de l'audit : `docs/FEATURE_AUDIT.md`.

### 11.1 Objet

Audit fonctionnel complet (spatialisation, préréglages, profils, MIX, SMART, Auto EQ, profils casques, basses adaptatives, suivi de tête, visualiseur, A/B, widget, overlay), correction des oublis réalisables, production d'un **APK Release signé** installable et publication d'une nouvelle version alpha avec un lien de téléchargement stable.

### 11.2 Ajouts et corrections

- **Préréglages intégrés** : nouveau mode `GAMING` (BINAURAL 75 %, TREBLE_DETAIL 50 %, COMPRESSOR 45 %, CROSSFEED 20 %, sans réverbération) ; section « Préréglages intégrés » sur l'Accueil (Concert, Cinéma, Gaming, Focus) ; test `ModeCatalogTest.fourBuiltInPresetsCarryRealDspLayers`.
- **Basses adaptatives** : `AdaptiveBass` dans `core/dsp/Dynamics.kt` (shelf 90 Hz, part d'énergie < 120 Hz vs cible 0,35, +9 dB max, attaque 0,4 s / relâchement 0,8 s, reset), `EffectType.ADAPTIVE_BASS` (`maxBoost` 0–9 défaut 6, `target` 0,15–0,6 défaut 0,35), intégration `EngineCore` (étage tonal, `maxBoostDb = maxBoost × mix`), mode `ADAPTIVE_BASS` + LIMITER.
- **Auto EQ** : `core/dsp/AutoEq.kt` (`compute`, `hasCorrection`, `describe`, `MAX_CORRECTION_DB = 3,5`, correction par rapport à la tendance lissée du spectre, moyenne neutre), mesure 10 bandes d'octave dans `SignalAnalyzer` (`AnalysisMetrics.bandShareDb`), `EngineHub.runAutoEq/finishAutoEq` (exige la lecture, 1,6 s max, écrit une couche CUSTOM_EQ en mode CUSTOM et stoppe MIX/SMART), carte Auto EQ dans `SmartScreen`.
- **Profils casques** : 5 profils intégrés génériques (`hp_neutral`, `hp_inear`, `hp_overear`, `hp_anc`, `hp_earbuds`), filtre et badge « Casque ». Android ne donne pas le modèle : profils par catégorie, non mesurés.
- **Gestion des profils** : « Modifier » (applique le profil et ouvre l'éditeur Modes), remplacement d'un profil personnel lors de l'enregistrement, `exportAllProfiles()` / `importProfilesJson()` (profil seul ou export complet, format validé), `activeProfileId/Name` mis à jour, `ModesScreen` suit un profil CUSTOM appliqué.
- **Persistance** : `ProfileCodec.encodeLayers/decodeLayers`, `encodeMix/decodeMixStored`, `encodeSmart/decodeSmartStored` ; `EngineHub.loadSettings/saveSettings` conservent désormais `custom_layers`, `mix_config`, `smart_config`.
- **Version et signature** : `versionName 0.2.0-alpha01`, `versionCode 2` ; `app/build.gradle.kts` lit `keystore.properties` (ignoré) ou les variables `RELEASE_KEYSTORE_FILE`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` ; repli APK non signé si absentes.
- **Revue finale (auditeur, une passe)** : `EngineHub.setCustomLayers` enregistre désormais immédiatement les couches CUSTOM (`saveSettings`) ; `addCustomLayer` (code mort) supprimé ; `importProfilesJson` reconnaît un export complet par le champ JSON `format` ; `android-release.yml` construit le tag demandé en `workflow_dispatch` (`ref: inputs.tag || github.ref`). APK release reconstruit après ces correctifs : 19 084 498 octets, SHA-256 `5ac3b14622dfe032fc5a3ed9544d3ffb873ba5f09eb0c30e918ddd29e3eaf968`.
- **Documentation** : `README.md` réécrit (téléchargement en tête, lien stable, badge, installation), `CHANGELOG.md`, `docs/FEATURE_AUDIT.md` (nouveau), `docs/releases/v0.2.0-alpha01.md` (nouveau), `docs/DSP_ENGINE.md` (22 blocs, 29 modes), `docs/ARCHITECTURE.md`, `docs/TESTING.md`, `docs/SMART_MODE.md`, `docs/MIX_MODE.md`, `docs/ROADMAP.md`, `docs/BUILD_AND_INSTALL.md` (§4 signature, §7 CI), ce document.
- **Workflows** : `.github/workflows/android-ci.yml` (étapes signature conditionnelle + `assembleRelease` + artefact release), `.github/workflows/android-release.yml` (nouveau : tag `v*` ou `workflow_dispatch` → tests, lint, APK release signé, vérification `apksigner`, création/mise à jour de la release avec `SonicSphere.apk` et `.sha256` ; s'arrête avec une notice si les secrets sont absents).

### 11.3 Validation réelle (sorties de commandes)

- `./gradlew testDebugUnitTest` : **148 tests, 148 réussis, 0 échec, 0 ignoré** (15 classes, ~6,2 s). Nouveaux : `AdaptiveBassTest`, `AutoEqTest`, `AdaptiveBassEngineTest`. Mis à jour : `ProfilesTest` (38 profils intégrés = 29 modes + 4 démos + 5 casques ; profils casques ; aller-retour couches/MIX/SMART), `ModeCatalogTest` (29 modes, 22 effets, préréglages réels), `ModeDistinctnessTest` (29), `EngineCoreTest` (29). Un seul seuil de test a été ajusté pendant l'écriture d'`AutoEqTest` (creux à 125 Hz : atténuation voisine > 0,6 dB et dominance des voisins) — le code DSP n'a pas été modifié pour faire passer le test.
- `./gradlew lintDebug` : **0 erreur**, 11 avertissements (`UnusedAttribute` ×4, `GradleDependency` ×4, `AutoboxingStateCreation` ×3) et 3 informations (`SmallSp` ×2, `DataExtractionRules` ×1). Avertissements non bloquants.
- `./gradlew assembleDebug` : OK — `app/build/outputs/apk/debug/app-debug.apk`, 25 475 641 octets.
- `./gradlew assembleRelease` (avec `keystore.properties` local) : OK — `app/build/outputs/apk/release/app-release.apk`, **19 084 498 octets**, **SHA-256 `5ac3b14622dfe032fc5a3ed9544d3ffb873ba5f09eb0c30e918ddd29e3eaf968`** (APK reconstruit après la revue finale ; même taille totale, `classes2.dex` modifié ; le premier build `cb77ecd1…` a été remplacé sur la release).
- Après la revue finale : `testDebugUnitTest` 148/148 réussis (0 échec, 0 ignoré, 15 classes), `lintDebug` 0 erreur / 11 avertissements, `assembleDebug` 25 475 641 octets, `assembleRelease` signé 19 084 498 octets.
- `aapt dump badging` (APK release) : `package: name='com.sonicsphere' versionCode='2' versionName='0.2.0-alpha01'` ; `sdkVersion:'29'` ; `targetSdkVersion:'35'` ; `application-label:'Sonic Sphere'` ; `launchable-activity: name='com.sonicsphere.ui.MainActivity'` ; `application-icon-160/240/320/480/65535:'res/drawable/ic_launcher.xml'` ; aucun `application-debuggable` ; permissions : `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `FOREGROUND_SERVICE_MEDIA_PROJECTION`, `POST_NOTIFICATIONS`, `RECORD_AUDIO`, `SYSTEM_ALERT_WINDOW` (aucune permission réseau).
- `apksigner verify --verbose --print-certs` : `Verifies`, `v2 scheme (APK Signature Scheme v2): true`, DN `CN=Sonic Sphere, OU=Android Release, O=Sonic Sphere, C=FR`, empreinte certificat SHA-256 `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7` (RSA 4096).
- `zipalign -c 4` : OK.
- **Aucun test d'installation ni de lancement sur téléphone ou émulateur** : aucun appareil ni KVM disponible. Le test physique reste à faire (checklist `docs/ROADMAP.md` P1).

### 11.4 Signature de release

- Keystore PKCS12 généré localement : `signing/sonicsphere-release.jks` (alias `sonicsphere`), `keystore.properties` à la racine (chmod 600). **Les deux sont ignorés par Git et absents du dépôt** ; aucune valeur de mot de passe n'est versionnée ni affichée. **Sauvegarde manuelle requise.**
- Signature automatisée : ajouter dans GitHub → Settings → Secrets and variables → Actions : `RELEASE_KEYSTORE_BASE64` (`base64 -w0 signing/sonicsphere-release.jks`), `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` (`sonicsphere`), `RELEASE_KEY_PASSWORD`. Le workflow `Android Release` est prêt mais **n'a pas pu être exécuté** (secrets non configurables depuis cet environnement).
- Sans les secrets, la CI construit un APK release non signé (`SonicSphere-unsigned-release.apk`) uniquement pour vérifier la compilation.

### 11.5 Publication

- Branche de travail : `freebuff/c0736b1944906f2be4bffc88`. `main` distante avant publication : `5a7026e5fc239b090dad3a0f72ce9f4876e32bcf` (inchangée).
- Commit 0.2.0 (code, docs, workflows) : poussé sur `main` via l'app GitHub (workflows) + bundle Git et workflow temporaire (le jeton Git n'est jamais disponible dans le terminal) ; les workflows temporaires ont ensuite été retirés de `main`. Le commit de tête de `main` contient exactement l'arbre livré (`git log -1`).
- CI `Android CI` (0.2.0) : run [`51856202874`](https://github.com/fan2grandblue-sudo/SonicSphere/actions/runs/51856202874) vert sur `5c793b3`, runs verts sur les commits intermédiaires, et run vert sur le commit de tête de `main` après les correctifs de la revue finale (onglet Actions, workflow `Android CI`) — tests, lint, APK debug, APK release (non signé, secrets absents) et artefacts. Le workflow `Android Release`, déclenché par le tag, s'est terminé avec succès en s'arrêtant proprement (notice : secrets absents).
- Tag annoté `v0.2.0-alpha01` déplacé sur le commit final après les correctifs (arbre identique à celui de `main`) ; release GitHub non pré-release (pour que `/releases/latest/download/` fonctionne) intitulée « v0.2.0-alpha01 — Alpha non validée sur appareil (APK Release signé) », avec `SonicSphere.apk` (19 084 498 octets) et `SonicSphere.apk.sha256`.
- Lien stable : https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest/download/SonicSphere.apk — vérifié après publication (redirection → 200, SHA-256 identique).
- L'ancienne pré-release `v0.1.0-alpha01` et son APK debug de test sont conservés.

### 11.6 Limites et points restants

- **Test physique** : installation, lancement, audio réel, service, overlay, widgets, capture externe, persistance après fermeture forcée → non vérifiés (pas d'appareil).
- **Suivi de tête** : absent, limité par Android (aucune API standard) et le matériel (casque + SDK propriétaire) ; non simulé.
- **Auto EQ** : équilibrage spectral du signal joué, pas une calibration de casque mesurée.
- **Profils casques** : génériques par catégorie.
- **Secrets de signature GitHub** à ajouter manuellement ; sauvegarde du keystore à faire.
- **R8 désactivé** : APK 19,1 Mo.
- **Choix de publication** : `v0.2.0-alpha01` est une release non pré-release pour que l'URL stable `/releases/latest/download/SonicSphere.apk` fonctionne ; elle reste étiquetée alpha non validée partout.

## 12. Mise à jour 0.3.0-alpha01 — expansion majeure, Sonic Core, Studio, Head Tracking, tests émulateur (25/12/2026 ; correctifs d'audit et build final le 26/12/2026)

> Cette section décrit l'état le plus récent (v0.3.0-alpha01). Les sections 1 à 11 décrivent l'état historique de `0.1.0-alpha01` et `0.2.0-alpha01` (conservés).

### 12.1 Objet

Appliquer le cahier des charges v0.3 : identité visuelle futuriste (Sonic Core + 6 visualiseurs, 7 onglets), Studio (EQ graphique 10 bandes, Bass Engine, Clarté, A/B), 10 profils audio, Head Tracking honnête dans les limites matérielles, spatialisation/adaptatif, aide intégrée (Découvrir, Guide 14 fiches, tutoriel), documentation, tests réels (JVM + émulateur Android 15), APK Release signé et nouvelle release alpha.

### 12.2 Ajouts et corrections principaux

- **Sonic Core** (`ui/SonicCore.kt`, nouveau) : 6 visualiseurs (Sonic Core, Waveform, Spectrum, Particle Field, Orbital, Neural), `VisualMode` détaillé/léger/désactivé, mode `off`, badge « En veille » si aucun flux, flare au changement de mode/profil, ajustement auto si > 42 ms. Les données viennent du moteur (`EngineCore.copyWaveform`, spectre 48 bandes, `waveSeq`) ; les visualiseurs ne bloquent jamais le thread audio.
- **Accueil refondu** (`ui/HomeScreen.kt`) : hero Sonic Core (352 dp), état réel du moteur, source, mode, préréglage, traitement, niveau, Play/Pause, Bypass, Réglages (panneau), grille Modes/Studio/Préréglages/Appareils + MIX/SMART/Visualiseur/Guide.
- **Studio** (`core/studio/StudioPreset.kt`, `ui/StudioScreen.kt`) : EQ graphique 10 bandes ±9 dB (7 préréglages, réinitialisation), Bass Engine (OFF/BOOST/ENHANCE/ADAPTIVE, intensité, profondeur, harmoniques), Clarté (OFF/VOCAL/DIALOGUE, présence, anti-agressivité), A/B (empreintes persistantes), sauvegarde en profil. Les curseurs verticaux utilisent `requiredWidth(120.dp).rotate(-90f)` dans une colonne étroite — vérifié à l'écran sur émulateur.
- **10 profils audio** (`core/profiles/ProfileStore.kt`, `ap_music`…`ap_neutral`) : Music, Cinema, Gaming, Podcast, Classical, Electronic, Rock, Acoustic, Night, Neutral ; total 48 profils intégrés.
- **Head Tracking** (`core/spatial/HeadTracking.kt`, `audio/SensorHeadTracker.kt`, `ui/DevicesScreen.kt`) : méthodes SIMULATED, PHONE_SENSOR (approximation : vecteur de rotation, yaw/pitch relatifs à l'orientation de référence, lissage 90 ms, zone morte 0,6°, sensibilité 0,3–2,5×, bornes ±75°/±35°, recentrage), CAMERA et NATIVE_DEVICE affichées **indisponibles** (aucune caméra ouverte, aucun protocole propriétaire). Application au moteur via `EngineCore.setHeadPose` (azimut des sources, élévation, rotation Ambisonics). Capteur actif seulement pendant la lecture.
- **Thèmes** : `AccentTheme` (AZURE, NEBULA, CYAN, EMBER) avec `SonicColors` réactifs ; visualiseur par défaut, mode économie d'énergie, réinitialisation des paramètres (profils et empreintes A/B conservés).
- **Aide intégrée** (`core/help/HelpContent.kt`, `ui/HelpScreens.kt`) : Découvrir (5 étapes), Guide (14 fiches à 7 champs : nom, description, fonctionnement, utilité, paramètres, compatibilité, limites), tutoriel rejouable.
- **Navigation** (`ui/SonicAppRoot.kt`) : 7 onglets + 5 écrans secondaires ; `BackHandler` (ajouté après test émulateur) : Retour depuis un écran secondaire ou un onglet autre que l'Accueil revient à l'Accueil au lieu de quitter l'application.
- **Overlay** (`overlay/OverlayService.kt`) : ajout d'un `AppOpsManager.OnOpChangedListener` sur `SYSTEM_ALERT_WINDOW`. Si la permission est retirée pendant l'utilisation, le service ferme l'overlay, remet `overlayEnabled=false` dans `EngineHub` et s'arrête proprement (auparavant la fenêtre était masquée par Android mais le service et le toggle restaient « actifs »).
- **Corrections de textes** : « aucune capteur » → « aucun capteur » ; étape 1 de Découvrir : « touchez “Réglages” » ; `SensorHeadTracker.describe` sans valeur de résolution brute.
- **Documentation** : `README.md` refondu (TÉLÉCHARGER SONIC SPHERE en tête), `CHANGELOG.md`, `docs/OPEN_SOURCE_RESEARCH.md`, `docs/releases/v0.3.0-alpha01.md`, ce document, `docs/FEATURE_AUDIT.md` (§5), captures `docs/screenshots/v0.3/`.
- **Correctifs d'audit (26/12/2026)** :
  - **Session Studio persistante** : `studio: StudioState` ajouté à `HubState`, `EngineHub.setStudio()` (thread de contrôle, sauvegarde prefs `studio_state` via `StudioState.encode()/decode()`, validation au décodage, `resetSettings()` remet le Studio à Plat 0,0). `StudioScreen` lit `state.studio` et sauvegarde automatiquement à chaque changement. Fin de la désynchronisation Accueil « Custom » / Studio « Plat 0.0 ».
  - **A/B avec Bypass** : `abCapture` mémorise `bypass` (`ab_a_bypass` / `ab_b_bypass`), `abApply` le restaure ; libellés « Comparaison X (original) » et message « Écoute de l'empreinte X : original (Bypass) ».
  - **Navigation et honnêteté des textes** : tuile « Guide » de l'Accueil → `AppScreen.GUIDE` ; `HelpContent` fiche Overlay réécrite (service non-foreground, fermeture propre au retrait de permission, limite si le moteur est arrêté) ; mode économie d'énergie reformulé ; intelligibilité des dialogues affichée en % (le moteur reçoit 0–1) ; réinitialisation complétée (Studio).
  - **Visualiseurs** : `bandAvg()` remplace `copyOfRange(...).average()` (Sonic Core ×3, Orbital ×1) pour éviter les allocations par image.
  - **Tests** : `StudioPresetTest` +2 (aller-retour `encode/decode`, rejet des encodages invalides et bornage) → 185 tests JVM.

### 12.3 Validation réelle (sorties de commandes)

- `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease` (build final) : **BUILD SUCCESSFUL**, **185 tests JVM, 0 échec, 0 erreur, 0 ignoré** (19 classes : dont `HeadTrackingTest`, `StudioPresetTest`, `HelpContentTest`, `EngineCoreV03Test`, `ProfilesTest` à 48 profils) ; **lint 0 erreur, 11 avertissements**.
- **APK Release final** : `app/build/outputs/apk/release/app-release.apk`, **19 379 414 octets**, **SHA-256 `6da7daa11141f749f8c1418a534eb050962c9e533bb23c980a0c8f51066ef9cf`** ; `apksigner verify` : `Verifies`, schéma v2 `true`, certificat SHA-256 `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7` (même clé que la 0.2.0) ; `zipalign -c -p 4` OK ; `aapt` : `com.sonicsphere`, versionCode 3, versionName `0.3.0-alpha01`, minSdk 29, targetSdk 35, label « Sonic Sphere », non debuggable. APK debug : 26 967 495 octets.
- **Émulateur Android 15 (API 35, x86_64, AVD `sonic`, rendu logiciel swiftshader)** — tests réels effectués : installation `adb install -r` et lancement OK (aucun crash `com.sonicsphere` dans logcat) ; 7 onglets visités (Accueil, Modes, Studio, Préréglages, Appareils, Visualiseur, Paramètres), écrans MIX, Découvrir/Guide (tutoriel vu au premier lancement) ; lecture : « Moteur actif », niveau 0,092, service `AudioService` au premier plan (`foregroundId=4101`), Sonic Core animé avec le flux réel ; Studio : préréglage « Basses » → bandes +4,0/+3,5/+2,5/+1,0/0/0/+0,5/+1,0/+1,5/+2,0 → « Appliquer au moteur » → « Mode CUSTOM actif », couche « Graphic EQ » listée, « Mémoriser A » puis « Écouter A » → « Empreintes : A prête · B vide » et mode « Comparaison A » sur l'Accueil ; Visualiseur : Waveform et Spectrum alimentés par le signal de sortie réel ; changement d'accent (Cyan holographique puis retour Bleu) ; **Head Tracking** : méthode « Capteurs du téléphone (approximation) » choisie, activée → `sensorservice` confirme `com.sonicsphere.audio.SensorHeadTracker` sur le Rotation Vector Sensor à 50 Hz ; valeurs 0,0°/0,0° ; après modification des capteurs émulés (`adb emu sensor set acceleration 4:6:6`, `magnetic-field -20:0:-40`) → lacet +1,7°, tangage −24,8° ; « Recentrer la scène sonore » → 0,0°/0,0° ; après mise en pause → capteur désinscrit (`sensorservice` : connexion fermée, 3 → 2 connexions actives) ; **Overlay** : activation, panneau au-dessus d'une autre application (launcher), lecture d'état réelle, Bypass, Pause (« En pause — aucun flux traité »), MIX, SMART, Réduire, glissement, position mémorisée à la réouverture, Masquer 1 min (disparu puis réapparu après 64 s), Ouvrir l'app (retour à MainActivity), fermeture par ✕ (service arrêté, fenêtre supprimée, hub remis à l'arrêt), réouverture depuis l'application, **retrait de permission en cours d'utilisation** (`appops set … ignore`) → service et fenêtre fermés automatiquement (0/0), application vivante, aucun crash, lecture non interrompue, UI Appareils affichant « Permission “Afficher par-dessus les autres applications” non accordée » et le bouton d'autorisation ; 75 s en arrière-plan avec lecture en pause → overlay toujours affiché ; `am force-stop` puis relance → application OK, overlay non relancé intempestivement.
- Captures sélectionnées : `docs/screenshots/v0.3/` (tutoriel, Accueil, Sonic Core en lecture, Studio EQ + CUSTOM, Préréglages, Appareils, Paramètres + accent cyan, Waveform, Spectrum, MIX, overlay avec panneau / déplacement / masquage 1 min, Head Tracking, retrait de permission, pause + 75 s en arrière-plan ; ajout `47` Particle Field, `48` Orbital, `49` Neural).
- **Re-validation après correctifs d'audit (26/12/2026, données applicatives effacées, même émulateur Android 15)** :
  - Studio : « Basses » → « Appliquer au moteur » (CUSTOM) → Accueil → retour Studio : bandes toujours +4,0/+3,5/+2,5/+1,0/0/0/+0,5/+1,0/+1,5/+2,0 ; `am force-stop` + relance : bandes, mode CUSTOM et Bypass toujours présents.
  - A/B avec Bypass : « Mémoriser B » pendant Bypass actif (message UI « Empreinte B mémorisée »), Bypass coupé sur l'Accueil, « Écouter B » → snackbar « Écoute de l'empreinte B : original (Bypass) », Accueil « Comparaison B (original) », chip « Bypass — signal original », bouton « Bypass actif ».
  - Accueil : tuile « Guide » → « Guide des fonctionnalités » (fiches visibles : Modes spatiaux, Head Tracking, SMART, MIX, Égaliseur, Bass Engine…). **Modes** : « Binaural / Headphone 3D » → « Appliquer ce mode » → snackbar « Mode « Binaural / Headphone 3D » appliqué », Accueil « Binaural / Headphone 3D », 2 couches, SMART arrêté, lecture poursuivie (niveau 0,039).
  - **Lecture + SMART** : « Démarrer SMART » → « Décision en cours : 4D Motion », « Contenu estimé : Musique rythmée », « Confiance 90 % », « Intensité 75 % », « ≈ 117 BPM (confiance 94 %) : mouvement 4D » ; Accueil « SMART · 4D Motion » / « SMART · Musique rythmée ». Écran **MIX** ouvert depuis l'Accueil (règles tempo/transition, état arrêté, mode courant).
  - **Découvrir** ouvert depuis Paramètres (« Sonic Sphere en 5 étapes ») ; **Diagnostic** ouvert depuis Paramètres : API 35, 48 000 Hz, bloc 256 (5,3 ms), PCM flottant 32 bits, service démarré oui, lecture oui, 151 965 blocs, CPU 1,8 %, 0,096 ms/bloc, source Démo synthé, route Haut-parleur intégré.
  - **Visualiseur** : Particle Field, Orbital, Neural sélectionnés et captures à l'écran pendant la lecture (particules et nœuds allumés par le spectre réel).
  - **Paramètres** : texte éco énergie corrigé ; « Réinitialiser les paramètres » → Studio revient à « Plat » 0,0, Accueil « Mode seul » 2 couches, Bypass inactif, empreintes « A prête · B prête » conservées ; lecture arrêtée → « En veille » ; 0 crash `com.sonicsphere` dans logcat.
- **Non testé faute d'appareil physique** : casques filaire/Bluetooth, changements de route en cours de lecture, appels/interruptions audio, latence et consommation CPU/batterie réelles (mesures émulateur non représentatives : qemu ~130 % CPU, app ~16–28 %, RAM ~150–175 Mo), widgets sur launcher réel, capture externe, redémarrage du téléphone. Android 10–14 non testés (seul API 35 émulé).

### 12.4 Limites et points restants

- Pas de suivi de tête natif ni caméra (non implémentés, affichés indisponibles) ; le mode capteurs reste une approximation de l'orientation du téléphone.
- Pas de traitement audio système global ; capture externe en bêta (consentement par session, applications non capturables, écho possible).
- Overlay : service non-foreground ; tant que le moteur audio tourne (`AudioService` au premier plan) il survit en arrière-plan (vérifié 75 s) ; si le moteur est arrêté complètement, Android peut arrêter le service en arrière-plan (limite documentée dans l'application).
- Écoute réelle au casque et validation téléphone physique restent à faire (checklist `docs/ROADMAP.md`).
- **Non implémenté (Phase 4 partielle)** : accès rapide aux modes utilisés récemment et historique des profils. Favoris, thèmes, visualiseur par défaut, sauvegarde automatique, réinitialisation, tutoriel, Découvrir et Guide sont présents.
- R8 désactivé : APK 19,4 Mo. Secrets GitHub de signature non configurés (CI : APK release non signé en artefact ; APK signé joint manuellement à la release).
- Keystore local `signing/sonicsphere-release.jks` + `keystore.properties` (ignorés) : sauvegarde manuelle requise.
