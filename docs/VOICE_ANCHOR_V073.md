# Voice Anchor — v0.7.3-alpha01

## Rôle

Éviter que la voix change de position, de provenance apparente ou d'intensité spatiale pendant les passages vocaux, sans prétendre séparer la voix des instruments.

## Fonctionnement (thread de contrôle, 20 Hz)

1. Lit `voiceScore` (0–1) publié par `SignalAnalyzer` : part d'énergie 300–3400 Hz pondérée par la modulation syllabique.
2. Moyenne et variance exponentielles (`alpha = 0,12`) ; stabilité = `clamp(1 − 3,5·σ, 0, 1)` ; confiance lissée = `0,8·précédente + 0,2·(voix × stabilité)`.
3. Ancre active si la voix estimée ≥ 0,42 et la stabilité ≥ 0,5 ; maintenue avec hystérésis tant que la voix ≥ 0,30. En dessous, retour au comportement normal.
4. Actions : `freezeMotion` (les modulations de mouvement sont gelées dans `AutomationStack.smartPlan`), blocage des transitions vers `MOTION_4D` et `ORBIT_8D` sauf urgence, motif explicite dans `lastChangeReason`/`dynamicEnvironment`.
5. `SmartDecision.voiceAnchor` et `voiceConfidence` sont exposés à l'UI (Analyseur, écran SMART via l'état).

## Choix de conception

- **Aucune séparation de source** : le PCM stéréo ne permet pas une séparation fiable ; les modèles ML (DeepFilterNet, GTCRN) sont écartés pour coût CPU/latence/licence.
- **Aucun calcul sur le thread audio** : toute la logique Voice Anchor tourne dans `SmartEngine.tick()`.
- **Prudence** : seuils conservateurs, hystérésis de sortie, confiance affichée ; si la détection est incertaine, le moteur ne verrouille rien.

## Limites

- Un instrument mélodique seul dans la bande vocale peut déclencher l'ancre.
- Une voix très panoramisée ou un mix mono ne sont pas distingués.
- L'efficacité subjective sur « I Really Want to Stay at Your House » reste à valider sur Pixel 6a (NON VÉRIFIÉ).
- Validation actuelle : JVM uniquement (bornes de confiance, champs explicatifs, non-régression SMART).
