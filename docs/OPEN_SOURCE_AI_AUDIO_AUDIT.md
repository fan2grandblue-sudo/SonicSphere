# AUDIT OPEN SOURCE — IA AUDIO

## Projets étudiés

- Music2Emotion (AMAAI-Lab) : architecture multitâche émotion musicale, dépend de MERT (CC BY-NC) et BTC. Non intégrable tel quel sur Android ni sous licence commerciale.
- MERT (m-a-p) : modèle de référence non commercial et trop lourd.
- EfficientAT : pistes acoustiques complémentaires, artefact ONNX à vérifier ; non intégré.
- CLAP : représentation sémantique, coût élevé, non retenu.
- YAMNet : retenu (voir AI_MODEL_COMPARISON / AI_LICENSES).
- PANNs : alternative crédible, non intégrée.
- Essentia / MTG : non commercial, non intégré.
- RootlessJamesDSP / allEQ / Tryptify : étudiés pour la capture externe (voir EXTERNAL_AUDIO_CAPTURE_RESEARCH).
- AudioPipe : étudié pour la mise en sourdine temporaire (voir EXTERNAL_AUDIO_CAPTURE_RESEARCH).

## Activité et maintenance

- YAMNet : projet Google maintenu, artefact TFLite officiel, documentation MediaPipe.
- Music2Emotion : dépôt actif (2025), démo Hugging Face, mais pas de portage mobile.
- EfficientAT : dépôt actif, issues ouvertes sur la licence des poids.

## Conclusion

Le seul modèle intégré est YAMNet, pour ses qualités de licence, de taille et de disponibilité d'artefact Android. Aucune revendication d'émotion musicale n'est faite : YAMNet fournit des tags acoustiques.