# NOTES DE VERSION V0.12.0-ALPHA01 (NON PUBLIÉE)

## Changements réellement effectués

- Ajout de `TemporalFusion` : fusion multi-échelle, lissage confiance, détection de transition, résolution de conflits.
- Ajout de `MusicStructureAnalyzer` : enveloppe d'énergie, densité, tendance, probabilité de transition.
- Intégration dans `SmartEngine` : hypothèses fusionnées transmises à `MusicalUnderstandingEngine`.
- YAMNet conservé (couche acoustique, Apache 2.0).
- Documentation : audit, comparatif, architecture, performances, capture, licences, tests, notes.
- Aucun nouveau modèle ML embarqué.

## Fonctionnalités validées

- Compilation Debug/Release, tests JVM, lint.

## Limitations connues

- Pas de test sur appareil Pixel 6a.
- Pas de mesure de performance réelle.
- Pas de test de capture externe.
- Pas de test d'écoute.
- Aucun modèle d'émotion musicale intégré : la compréhension musicale complémentaire reste déterministe, pas ML.
- Capture externe = copie additive (bêta), son original toujours audible.