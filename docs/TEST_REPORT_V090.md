# Rapport de tests — Sonic Sphere v0.9.0-alpha01

**Date :** 27 décembre 2026 · **Base :** `v0.8.0-alpha01` (`688adfc`) · **Branche :** `v0.9.0-alpha01`
· **Environnement :** machine de l'agent (Linux, JDK 17, Android SDK API 35, build-tools 35.0.0,
Gradle hors ligne). **Aucun téléphone, aucun émulateur, aucune sortie audio.**

## 1. Résumé des commandes exécutées

| Vérification | Commande | Résultat |
|---|---|---|
| Tests JVM | `./gradlew testDebugUnitTest --offline` | **415 tests, 0 échec, 0 ignoré, 0 erreur** (49 suites) |
| Lint | `./gradlew lintDebug --offline` | **0 erreur**, 15 avertissements (bénins, préexistants), 5 informations |
| APK debug | `./gradlew assembleDebug --offline` | OK, `app-debug.apk` 35 777 596 octets |
| APK release | `./gradlew assembleRelease --offline` | OK, `app-release.apk` **27 740 185 octets**, signé |
| JavaScript du pont | `node --check app/src/main/assets/plasma/bridge.js` | OK |
| Signature | `apksigner verify --verbose --print-certs` | **Verifies**, schéma v2, 1 signataire, certificat `CN=Sonic Sphere, OU=Android Release, O=Sonic Sphere, C=FR`, SHA-256 `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7` |
| Alignement | `zipalign -c 4` | OK (code de sortie 0) |
| Manifeste | `aapt2 dump badging` | `com.sonicsphere`, versionCode **16**, versionName **0.9.0-alpha01**, minSdk 29, targetSdk 35, non debuggable |
| Contenu APK | inspection `classes*.dex` | classes `ArtisticDirector`, `CaptureDiagnostics`, `CaptureJournal`, `PlaybackMonitor`, `REMOVED_TECHNICAL_PRESET_IDS` présentes |
| SHA-256 APK | `sha256sum` | `31fd2696d03a2da98ec4d7cb4ad3557c296c303999b558b1887e9ebe40e8ea25` |

## 2. Tests JVM (415, +29 par rapport à v0.8)

Nouvelles suites :

- `V090CaptureDiagnosticsTest` (**11 tests**) : les 9 étapes sont ordonnées et distinctes ;
  verdicts permission / refus de service / non pris en charge / inactif ; service et `AudioRecord`
  existants ne suffisent pas pour être « actif » ; PCM silencieux rapporté comme silencieux et non
  comme traité ; horodatages périmés jamais comptés comme traités ; attente de PCM avec
  explication politique / absence de lecteur ; PCM reçu non consommé ; consommé mais DSP arrêté ;
  sortie muette ; flux arrêté / interrompu ; lecture anonyme agrégée ; journal borné sans audio.
- `V090ArtisticDirectorTest` (**14 tests**) : compréhension probabiliste bornée et honnête ;
  hypothèses suivant les signaux musicaux ; combinaisons bornées non-preset ; Voice Anchor ;
  clipping ; Balanced discret et distinct ; capacité à ne rien faire ; lissage/hystérésis ;
  repli sur analyse invalide ; robustesse aux NaN ; intégration `SmartEngine` + repli ;
  plan d'automatisation (couches rapides, bypass, mouvement gelé) ; deux tests d'audit DSP.
- `V090PresetCatalogTest` (**4 tests**) : les 9 presets techniques sont supprimés des profils
  intégrés ; les presets spatiaux sont préservés sans modification ; le catalogue des modes est
  préservé (dont Instrumental) ; les profils utilisateur survivent.

Suites existantes adaptées :

- `ProfilesTest` : 42 profils intégrés (23 modes restants + 10 audio + 4 démos + 5 casque) ; les
  9 identifiants supprimés doivent être absents.
- `V0731StabilizationTest` : attend `DSP_SILENT` pour un flux silencieux.
- `V080SmartDirectorTest`, `AutomationStackTest`, `V080DspSignalTest`, etc. : inchangés, verts.

Total : **386 → 415 tests** (+29) ; 49 suites ; 0 échec ; 0 ignoré.

## 3. Lint

0 erreur, 15 avertissements (`SmallSp` sur les widgets, préexistants), 5 informations. Aucun
avertissement lié aux fichiers V0.9 ajoutés.

## 4. APK Release vérifiée

| Champ | Valeur |
|---|---|
| Fichier | `SonicSphere.apk` (copie de `app-release.apk`) |
| Taille | **27 740 185 octets** |
| SHA-256 | `31fd2696d03a2da98ec4d7cb4ad3557c296c303999b558b1887e9ebe40e8ea25` |
| Version | `0.9.0-alpha01`, versionCode 16 |
| Signature | v2 valide, certificat identique à v0.8 (`0d06d943…`) — mise à jour par-dessus possible |
| Provenance | build Release **local** sur la machine de l'agent ; pas par GitHub Actions (secrets de signature non configurés) |

## 5. Statuts honnêtes

| Élément | Statut |
|---|---|
| Code capture, diagnostic 9 étapes, ArtisticDirector, presets | IMPLÉMENTÉ, COMPILÉ, TESTÉ JVM |
| APK Release | CONSTRUITE, VÉRIFIÉE (signature, alignement, version, SHA-256) |
| Tests Android / MediaProjection / AudioRecord réels | **NON EXÉCUTÉS** (aucun appareil, aucun émulateur) |
| Tests sur Pixel 6a (YouTube, Musicolet, navigateur, jeu, PCM réel, overlay, Display) | **NON EXÉCUTÉS** |
| Écoute comparative (4 conditions) | **NON EXÉCUTÉE** |
| CPU, RAM, latence, température, énergie sur Pixel 6a | **NON MESURÉS** |
| Rendu WebView réel, overlay, Display | **NON VUS** en v0.9 |
| SHA-256 après téléchargement anonyme de l'asset de release | vérifié après publication (`check_readme_release.py --download-apk`) |

Voir [LISTENING_PROTOCOL_V090.md](LISTENING_PROTOCOL_V090.md),
[AUDIT_CAPTURE_V090.md](AUDIT_CAPTURE_V090.md), [DSP_AUDIT_V090.md](DSP_AUDIT_V090.md).
