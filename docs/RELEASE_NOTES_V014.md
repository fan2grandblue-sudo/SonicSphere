# NOTES DE VERSION — V0.14.0-alpha01

## Résumé

Version de correction et d'étude. Aucune release publiée (dernière release vérifiée : v0.10.0-alpha01). Non validée sur appareil.

## Corrigé — SMART Immersive

- Cause des coupures/grésillements : `needsSwapFade` déclenchait un fondu vers zéro + reset du limiteur à chaque changement de type/spatial d'effet ; SMART Immersive activait/coupait ses couches en boucle.
- Correction : fondu de chemin de sortie réservé à bypass/loudness match ; mixes lissés par rampe d'échantillons ; plans précédents conservés pendant la décroissance ; états internes conservés ; compteurs `planSwaps`, `swapFades`, `limiterResets`, `maxBlockNanos`.
- Mesure JVM : pas max 360 → 8D+widener 0,07 FS → 0,01 FS ; aucune bascule de couche ne déclenche de fondu au silence.

## IA musicale

- YAMNet conservé (couche acoustique, Apache 2.0). Aucun modèle d'émotion musicale embarqué ; aucun entraînement exécuté (pas de GPU, pas de datasets licenciés, enseignant Music2Emo non commercial). Détail : docs/AI_MUSIC_V014.md.

## Capture audio externe

- Étude AudioPipe/RootlessJamesDSP/Shizuku ; aucune modification AppOps livrée ; capture = copie additive bêta ; aucun test réel. Détail : docs/EXTERNAL_AUDIO_CAPTURE_V014.md.

## Fichiers et tests

- `EngineCore.kt` (correctif), `V014SmartStabilityTest.kt`, docs v0.14.
- 431 tests JVM, 0 échec ; assembleDebug, assembleRelease, lintDebug OK ; SHA-256 APK Release `28cf03cf678b173ad3369c7f7577be7521b0dadcc3f93ebbfa56d7591e14f74c`.

## Limites honnêtes

Aucune validation Pixel 6a, aucune écoute, aucune mesure matérielle, aucun modèle IA musical entraîné, aucun remplacement audio externe.
