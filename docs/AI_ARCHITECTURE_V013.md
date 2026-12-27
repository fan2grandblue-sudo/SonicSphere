# ARCHITECTURE IA (V0.13)

## Flux réel

Audio réel → Prétraitement (mono 48 kHz, fenêtre glissante) → Rééchantillonnage 16 kHz (15600 échantillons) → YAMNet (TFLite, thread worker) → Tags acoustiques → Fusion avec l'analyse DSP probabiliste (MusicalUnderstandingEngine) → TemporalFusion (multi-échelle) → MusicStructureAnalyzer (DSP) → ArtisticDirector → Décisions DSP (EngineCore).

Aucune étape n'est fictive : YAMNet reçoit le signal audio réel capturé dans `SmartEngine.analyze` via le tampon glissant `audioRing`.

## Couches

1. Analyse acoustique : YAMNet (couche 1, ML réel, Apache 2.0). Classifieur AudioSet à 521 classes, dont des tags d'humeur musicale (Happy/Sad/Tender/Exciting/Angry/Scary music) et des tags de genre/texture. Ce n'est PAS un modèle valence/arousal.
2. Compréhension musicale : MusicalUnderstandingEngine (DSP probabiliste) + hypothèses YAMNet (additives, bornées, jamais dominantes).
3. Fusion temporelle : TemporalFusion (déterministe, multi-échelle, lissage, détection de transition, résolution de conflits).
4. Analyse de structure : MusicStructureAnalyzer (déterministe, DSP).
5. Artistic Director : compose et lisse les intentions, construit les couches DSP bornées.

## Contraintes respectées

- Inférence asynchrone, jamais sur le thread audio.
- Throttling (2,5 s normal, 7 s économie), TTL des résultats (4,5 s).
- Erreurs contenues : état ERROR, DSP continue.
- Pas de permission INTERNET.
- Mode économique et possibilité de désactivation (`SmartConfig.aiEnabled`, `aiEconomyMode`).
- Aucune modification excessive : analyse incertaine → comportement prudent.

## État honnête de l'IA musicale

- YAMNet est la seule IA embarquée. C'est un classificateur acoustique, pas un modèle d'émotion.
- Aucun modèle valence/arousal, aucune distillation, aucun entraînement n'a été réalisé (pas de calculateur adapté : pas de GPU, pas de bibliothèques ML installées).
- La compréhension musicale complémentaire (atmosphères, tension, nouveauté, structure) est déterministe (DSP + fusion temporelle), explicitement étiquetée comme telle.
- La piste de distillation (Music2Emo enseignant → étudiant compact) est préparée et documentée, avec scripts reproductibles dans `training/`. Voir AI_TRAINING_REPORT_V013.md.

## Évolution v0.12 → v0.13

- Agrégation YAMNet élargie : plus de tags AudioSet utilisés comme priors faibles (Lullaby, Dance music, Soundtrack, New-age), toujours bornés et jamais dominants.
- Aucun changement de contrat : les hypothèses restent additives, bornées, probabilistes, lissées par TemporalFusion.
- Aucune revendication d'émotion réelle ajoutée.
