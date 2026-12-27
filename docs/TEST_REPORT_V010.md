# Rapport de tests — Sonic Sphere v0.10.0-alpha01

**Date :** 27 décembre 2026 · **Base :** `v0.9.0-alpha01` (`2986f6b`) · **Branche :**
`v0.10.0-alpha01` · **Environnement :** machine de l'agent (Linux, JDK 17, Android SDK API 35,
build-tools 34.0.0, Gradle 8.7). **Aucun téléphone, aucun émulateur, aucune sortie audio.**
Le cache Gradle n'étant pas disponible hors ligne après restauration, les builds ont été lancés
**en ligne** (dépendances résolues depuis Google Maven / Maven Central, aucune dépendance ajoutée).

## 1. Résumé des vérifications

| Vérification | Commande | Résultat |
|---|---|---|
| Tests JVM | `./gradlew testDebugUnitTest` | **429 tests, 0 échec, 0 erreur, 0 ignoré** (51 suites) |
| Lint | `./gradlew lintDebug` | **0 erreur**, 15 avertissements (préexistants), 5 informations |
| APK debug | `./gradlew assembleDebug` | OK, 35 793 976 octets |
| APK release | `./gradlew assembleRelease` | OK, **27 756 565 octets**, signé |
| Signature | `apksigner verify --verbose --print-certs` (build-tools 34.0.0) | **Verifies**, schéma v2, 1 signataire, certificat `CN=Sonic Sphere, OU=Android Release, O=Sonic Sphere, C=FR`, SHA-256 `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7` (identique à v0.9) |
| Alignement | `zipalign -c 4` | OK |
| Manifeste | `aapt2 dump badging` | `com.sonicsphere`, versionCode **17**, versionName **0.10.0-alpha01**, minSdk 29, targetSdk 35 |
| Contenu APK | inspection `classes*.dex` | classes `AiAnalysisHost`, `AiAvailability` présentes |
| SHA-256 APK | `sha256sum` | `43ddb3caf3e204a66055cd69052fdec1b6071ef038666215e8e93c112e13d7d4` |

## 2. Tests JVM (429, +14 par rapport à v0.9)

Nouvelles suites :

- `V010AiAnalysisTest` (**10 tests**) : sans modèle, l'IA est explicitement absente et aucun
  libellé IA n'est produit ; IA désactivée → jamais appelée ; modèle indisponible signalé ;
  inférence asynchrone non bloquante (file d'exécution), unique à la fois, mise en cache et
  expiration ; cadence 2,5 s et mode économie 7 s ; erreur de modèle contenue et DSP toujours
  valide ; hypothèses asynchrones filtrées (UNKNOWN, NaN, hors [0,1]) et fusion bornée avec
  l'estimation DSP ; `close()` ; copie de snapshot isolée du thread audio ; persistance
  aller-retour et valeurs par défaut des préférences IA (ancien JSON sans clés).
- `V010ArtisticDirectorTest` (**4 tests**) : Balanced avec objectif propre (relief/air/chaleur/
  mouvement nuls, dynamique identique, espace < 60 % d'Immersive, voix rapprochée) ; anticipation
  de montée bornée (profondeur/largeur/diffusion/enveloppement accrus, plafonds, Voice Anchor,
  clipping, silence) ; lissage de l'anticipation limité en vitesse, `hold()` conservé, reset ;
  hypothèses asynchrones de modèle bornées, libellées et honnêtes (`aiAvailable`).

Suites existantes : **415 tests v0.9 inchangés et verts** (dont `V090CaptureDiagnosticsTest`,
`V090ArtisticDirectorTest`, `V090PresetCatalogTest`, `ProfilesTest`, `V080*`, `RealMusicDspTest`).

Total : **415 → 429 tests** (+14), **51 suites**, 0 échec, 0 ignoré.

## 3. Ce qui n'a pas été testé (statuts honnêtes)

| Élément | Statut |
|---|---|
| Code v0.10 (hôte IA, Balanced, anticipation, UI, bouton lecteur) | **IMPLÉMENTÉ, COMPILÉ, TESTÉ JVM** |
| APK Release | **CONSTRUITE, VÉRIFIÉE** (signature v2, alignement, version, SHA-256) |
| SHA-256 après téléchargement anonyme de l'asset de release | vérifié après publication (`check_readme_release.py --download-apk`) |
| Tests instrumentés (`androidTest`) | **AUCUN** (pas de dossier, pas de cible ni d'appareil) |
| Tests Android/Pixel 6a : lecture locale, Media3, sortie audio, casque/Bluetooth, écran verrouillé | **NON EXÉCUTÉS** |
| Capture réelle YouTube/Musicolet/navigateur/jeu, MediaProjection, AudioRecord, overlay, Display, WebView | **NON EXÉCUTÉS en v0.10** (inchangés depuis v0.9 non testée sur appareil) |
| Écoute comparative (original, Balanced, Immersive, v0.10) | **NON EXÉCUTÉE** |
| CPU, RAM, latence, température, énergie, temps d'inférence IA | **NON MESURÉS** |
| Compatibilité Android 16 (API 36) | **NON VÉRIFIÉE** (`targetSdk 35`) |

Voir [LISTENING_PROTOCOL_V010.md](LISTENING_PROTOCOL_V010.md),
[PERFORMANCE_V010.md](PERFORMANCE_V010.md), [AUDIT_INITIAL_V010.md](AUDIT_INITIAL_V010.md).
