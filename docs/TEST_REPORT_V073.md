# Rapport de tests — v0.7.3-alpha01

## Environnement

- Date : 26 décembre 2026.
- Build : JDK 17, Android SDK/build-tools 35.0.0, Gradle offline.
- Aucun appareil physique Pixel 6a, aucun émulateur, aucune sortie audio.
- Machine : environnement cloud Linux sans audio.

## Tests JVM

Commande : `./gradlew testDebugUnitTest lintDebug --offline`.

- **352 tests exécutés, 0 échec, 0 ignoré** (346 tests V0.7.2 + 6 nouveaux tests `V073FeaturesTest` ; 5 tests existants mis à jour pour le 30e mode et le cas de fondu).
- `V073FeaturesTest` (6) : HORIZON sans orbite + réverb amortie ; AMBIENT sans orbite + FOCUS mid/side ; 360° sous 0,9701 de crête et sans gonflement excessif sur signal dense mono et stéréo ; SMART expose Voice Anchor/confiance/Dynamic Environment/motif ; télémétrie de capture (2 canaux, 48 kHz, app source non identifiée) ; plafond limiteur 0,97.
- Mises à jour : `ModeCatalogTest` 30 modes, `ModeDistinctnessTest` 30 modes (toutes les paires restent distinctes, tous les `EffectType` couverts), `EngineCoreTest` 30 modes, `ProfilesTest` 49 profils système, `V051RegressionTest` : le cas « 8D → 360 » est remplacé par « 8D → 8D + EQ boost » car 360° n'a plus de saut de niveau artificiel ; le mécanisme de fondu reste testé (0,44 FS brut → 0,03 FS fondu).

### Non-régression vérifiée par les tests

Bypass bit-exact, MIX, SMART (hystérésis/historique), normalisation EBU R128, volume 0–150 %, limiteur, persistance/profils, lecteur interne, visualisations, navigation (assets), 7 morceaux réels `RealMusicDspTest`, spatialisation.

## Lint

`lintDebug` : BUILD SUCCESSFUL, **0 erreur, 14 avertissements** (mêmes avertissements que V0.7.2 : tailles de texte, ressources, etc.).

## Builds

- Debug : `app-debug.apk` (voir rapport final pour taille/SHA).
- Release : `app-release.apk`, signé localement avec la clé de release de l'environnement (schéma v2, non debuggable). GitHub Actions ne signe pas l'APK (secrets de signature absents).
- Builds exécutés hors CI, sur la machine de l'agent.

## Tests instrumentés / appareil

NON EXÉCUTÉS : aucun émulateur ni appareil branché. Navigation tactile, capture réelle, AudioPlaybackCapture avec applications tierces, écoute, latence, CPU/batterie, rotation, veille/reprise : NON VÉRIFIÉS.

## Tests auditifs

Protocole préparé (voir `docs/PIXEL6A_VALIDATION_CHECKLIST.md`) avec le morceau de référence « I Really Want to Stay at Your House — Cyberpunk 2077 OST » et des catégories calme/dynamique/voix/instrumental/basses/dense/mono/stéréo. Aucune écoute réelle effectuée.
