# ARCHITECTURE IA (V0.12)

## Flux réel

Audio réel → Prétraitement (mono 48 kHz, fenêtre glissante) → Rééchantillonnage 16 kHz (15600 échantillons) → YAMNet (TFLite, thread worker) → Tags acoustiques → Fusion avec l'analyse DSP probabiliste (MusicalUnderstandingEngine) → TemporalFusion (multi-échelle) → ArtisticDirector → Décisions DSP (EngineCore).

Aucune étape n'est fictive : YAMNet reçoit le signal audio réel capturé dans `SmartEngine.analyze` via le tampon glissant `audioRing`.

## Couches

1. Analyse acoustique : YAMNet (couche 1, ML réel, Apache 2.0).
2. Compréhension musicale : MusicalUnderstandingEngine (DSP probabiliste) + hypothèses YAMNet (additives, bornées).
3. Analyse temporelle : TemporalFusion (déterministe, multi-échelle) + MusicStructureAnalyzer (DSP).
4. Artistic Director : compose et lisse les intentions, construit les couches DSP bornées.

## TemporalFusion

- Historique borné (~15 s).
- Lissage exponentiel à deux échelles (court ~3 s, long ~15 s), pondéré par la confiance.
- Détection de transition : désaccord entre échelles + seuil + refroidissement.
- Résolution de conflits : réduction de confiance en cas de désaccord fort.
- Sortie : hypothèses lissées, drapeau de transition, force, confiance, échelles.

## MusicStructureAnalyzer

- Enveloppe d'énergie, densité spectrale, tendance (dB), probabilité de transition, drapeaux rising/falling.
- Déterministe, explicable, hors thread audio.

## Contraintes respectées

- Inférence asynchrone, jamais sur le thread audio.
- Throttling (2.5 s normal, 7 s économie), TTL des résultats (4.5 s).
- Erreurs contenues : état ERROR, DSP continue.
- Pas de permission INTERNET.

## Distillation (préparée, non exécutée)

1. Enseignant : Music2Emo (MERT + features) — valence/arousal + catégories.
2. Données : jeux publics (MTG-Jamendo, DEAM, PMEmo, EmoMusic) — vérifier licences.
3. Étudiant compact : petit réseau (CNN/TCN) sur spectrogramme mel, entrée 16 kHz, fenêtre ~1 s.
4. Sorties apprises : valence, arousal, énergie, 7 atmosphères.
5. Quantification INT8, conversion LiteRT/ONNX.
6. Mesure : corrélation avec l'enseignant, latence sur Pixel 6a.

Ce pipeline n'a pas été exécuté (pas de calculateur). Aucun modèle étudiant n'est livré.