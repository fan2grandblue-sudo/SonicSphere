# Voice Anchor — validation et cohérence (v0.7.3.1-alpha01)

## Défaut corrigé

En V0.7.3, le calcul de l'ancre (`voiceAnchorActive`, `voiceConfidence`, `dynamicEnvironment`) était fait dans `SmartEngine.tick()`, mais plusieurs chemins retournaient une décision recopiée sans ces champs : première décision, analyse invalide, profil verrouillé, profil identique, nouveau profil candidat, changement accepté. `freezeMotion` et `lastChangeReason` pouvaient donc être périmés.

## Source de vérité unique

Toutes les sorties de `tick()` passent par `decorate(d, m, environment, reasonOverride)` qui réécrit systématiquement : `voiceAnchor`, `voiceConfidence`, `dynamicEnvironment`, `previousProfile`, `lastChangeReason`, `freezeMotion` (`d.freezeMotion || voiceAnchorActive`), `timestampMs`, `metrics`, `environmentDepth/Width/Diffusion`, `pendingProfile`. `currentDecision` et la décision retournée sont le même objet. `commit()` met à jour `previousProfile` et `lastChangeReason` avant `decorate`.

Chemins couverts :
- **Analyse invalide** : `voiceAnchor = false`, `voiceConfidence = 0`, `dynamicEnvironment = "Analyse insuffisante"`, `previousProfile`/`lastChangeReason` conservés, cibles d'environnement remises à zéro.
- **Première décision** : `commit` initialise `lastChangeReason = "Première décision"`, `previousProfile = null`.
- **Profil verrouillé** : profil forcé ou conservé, `freezeMotion`/`voiceAnchor`/environnement actualisés ; un changement manuel de profil met à jour `previousProfile` et ajoute un événement « Verrouillage ».
- **Profil identique** : explication, intensité, environnement et ancre actualisés sans bruit d'historique.
- **Nouveau candidat (hystérésis)** : `pendingProfile` renseigné, décision courante entièrement décorée.
- **Changement accepté** : `previousProfile` = ancien profil, `lastChangeReason` = cause, `pendingProfile = null`.
- **Changement différé (Voice Anchor)** : profil conservé, `freezeMotion = true`, `dynamicEnvironment = "Voice Anchor : mouvement spatial suspendu"`, `lastChangeReason` explicite.

## Fonctionnement exact de l'ancre

- `SignalAnalyzer` publie `voiceScore` (part d'énergie 300–3400 Hz pondérée par la modulation syllabique), heuristique sans séparation de sources.
- Thread de contrôle uniquement : moyenne et variance exponentielles (`alpha = 0,12`) ; stabilité = `clamp(1 − 3,5·σ, 0, 1)` ; confiance lissée = `0,8·ancienne + 0,2·(voix × stabilité)`.
- Ancre active si `voiceScore ≥ 0,42` et stabilité ≥ 0,5, maintenue tant que `voiceScore ≥ 0,30`.
- Effets : `freezeMotion`, blocage des transitions vers `MOTION_4D`/`ORBIT_8D` sauf urgence (clipping/silence), largeur d'environnement ×0,35, profondeur ×0,65, diffusion ×0,6 (le centre reste protégé ; profondeur/ambiance continuent d'évoluer).
- Limites : un instrument seul dans la bande vocale peut déclencher l'ancre ; aucune séparation voix/instruments ; pas de validation auditive réelle.

## Validation (`V0731StabilizationTest`, JVM)

- `everyTickPathReturnsCoherentDecision` : analyse invalide initiale, première décision valide, voix stable (ancre activée), mode verrouillé, silence, reset d'analyse — compare à chaque tick la décision retournée à `current()` et vérifie bornes, gel, cohérence de l'environnement et absence d'ancre sur analyse invalide.
- `anchorAttenuatesWidthAndDoesNotBlockEveryAdaptation` : largeur ≤ profondeur sous ancre, profondeur/diffusion non nulles.
- `anchorReleasesAfterVoiceAndStaysOffForInstrumental` : relâchement après voix puis signal instrumental.
- Statut : **JVM ONLY** ; validation Pixel 6a **NOT VERIFIED**.
