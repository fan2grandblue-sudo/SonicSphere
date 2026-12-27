# RAPPORT DE TEST — CAPTURE AUDIO EXTERNE (V0.13)

## Statut

Aucun test physique n'a été réalisé. Pas d'appareil Pixel 6a / Android 16 disponible. Aucun résultat n'est inventé.

## Ce qui est testé automatiquement (JVM)

- CaptureDiagnostics : 11 tests (V090CaptureDiagnosticsTest) — verdicts, horodatages, fraîcheur.
- Aucun test de capture réelle (AudioPlaybackCapture nécessite un appareil et une autre application).

## Ce qui n'est pas testé

- Capture réelle sur YouTube.
- Capture réelle sur Musicolet.
- PCM non silencieux récupéré.
- Sortie AudioTrack effective sans doublage.
- Suppression du son original (aucune API publique ; piste AppOps non implémentée).
- Restauration exacte de l'état initial.
- Latence et stabilité prolongée.

## Protocole prévu (à exécuter sur appareil)

1. Lecture normale de la source (YouTube puis Musicolet), volume audible.
2. Démarrer la capture Sonic Sphere (consentement MediaProjection).
3. Vérifier PCM reçu non silencieux (RMS/pic dans le diagnostic).
4. Vérifier traitement par Sonic Sphere et sortie AudioTrack effective.
5. Vérifier absence de doublage (écoute + comparaison RMS).
6. Tenter la suppression du son original uniquement si une méthode autorisée et réversible est disponible (non le cas en v0.13).
7. Arrêter la capture, vérifier restauration exacte de l'état initial.
8. Répéter avec erreur simulée (fermeture forcée) pour vérifier la restauration.

## Résultats YouTube / Musicolet

Non disponibles. À documenter après tests physiques.

## Conclusion honnête

Aucune validation physique. La capture reste une copie additive (bêta). Aucun remplacement audio n'est revendiqué.
