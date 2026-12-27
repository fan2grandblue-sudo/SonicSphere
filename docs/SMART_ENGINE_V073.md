# SMART Engine — v0.7.3-alpha01

## Architecture

`SignalAnalyzer` (thread audio, sans allocation par hop) publie toutes les ~43 ms (2048 échantillons à 48 kHz) un instantané `AnalysisMetrics` : RMS, crête, écart dynamique, ratios graves/médiums/aigus, ratio bande vocale 300–3400 Hz, score vocal heuristique, taux syllabique, BPM + confiance, transitoire, silence, clipping, parts des 10 bandes d'octave. `SmartEngine.tick()` (thread de contrôle, 20 Hz) applique les règles pondérées, l'hystérésis, le dwell et l'anti-oscillation.

## Ajouts v0.7.3

### Voice Anchor

- Sur le thread de contrôle uniquement : moyenne et variance exponentielles (`alpha = 0,12`) de `voiceScore`.
- `voiceStability = clamp(1 − 3,5·σ, 0, 1)` ; `voiceConfidence` lissé = 0,8·ancien + 0,2·(voix × stabilité).
- Ancre active si `voiceScore ≥ 0,42` et stabilité ≥ 0,5, maintenue tant que `voiceScore ≥ 0,30`.
- Effets : `freezeMotion = true` (transmis à `AutomationStack.smartPlan`), blocage des transitions vers `MOTION_4D` et `ORBIT_8D` sauf urgence (clipping, sortie de silence), raison « Voice Anchor : changement vers un profil en mouvement différé ».
- En confiance faible, aucun verrouillage : comportement prudent d'origine.
- Aucune séparation de sources, aucun ML.

### Dynamic Environment

Champ texte explicatif `dynamicEnvironment` calculé à partir de l'énergie (`rmsDb` : Calme / Modérée / Élevée) et de la dynamique (`dynamicSpreadDb` : régulière / équilibrée / dynamique, ou « transition » si variation > 6 dB depuis le tick précédent). Il alimente les motifs de changement et l'écran Analyseur. Il ne pilote pas directement l'audio en V0.7.3 (les changements restent décidés par les règles de profil).

### Explicabilité

`SmartDecision` contient désormais : `voiceAnchor`, `voiceConfidence`, `dynamicEnvironment`, `previousProfile`, `lastChangeReason`. `lastChangeReason` décrit la cause du dernier changement accepté (crêtes élevées, phrase vocale stable, silence, montée d'énergie, passage calme, évolution du contenu). `SmartEvent` horodate toujours les événements ; l'écran **Analyseur** affiche BPM, confiance, énergie, densité spectrale, confiance vocale, Voice Anchor, Dynamic Environment, profil actif, profil précédent, motif et raison courante. Si aucune mesure valide : « Analyse insuffisante ».

## Hystérésis et stabilité (conservées)

- Hold 1200 ms avant acceptation d'un candidat, dwell minimal 4500 ms entre deux profils.
- Anti-oscillation : ≥ 3 changements en 20 s → hold doublé et confiance minimale relevée (+0,08 par changement excédentaire).
- Urgence clipping/silence : acceptation après 250 ms.
- Gel du mouvement sur silence.
- L'intensité cible est lissée (facteur 0,25 par tick) quand `adaptiveIntensity` est actif.

## Limites

- La détection vocale est une heuristique énergétique (bande 300–3400 Hz + modulation syllabique), pas une identification de source. Un instrument solo dans cette bande peut être pris pour une voix.
- Le BPM reste une estimation ; la confiance est affichée.
- Les tests JVM vérifient la présence et les bornes des nouveaux champs, le catalogue et les transitions ; aucune validation auditive réelle n'a été faite.
