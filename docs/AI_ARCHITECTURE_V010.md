# Architecture IA locale — Sonic Sphere v0.10.0-alpha01

**Date :** 27 décembre 2026 · **Fichiers :** `core/smart/AiAnalysis.kt` (nouveau),
`core/smart/ArtisticDirector.kt`, `core/smart/SmartEngine.kt`, `core/profiles/Profiles.kt`,
`ui/SmartScreen.kt` · **Tests :** `V010AiAnalysisTest` (10), `V010ArtisticDirectorTest` (4,
volet IA), `V090ArtisticDirectorTest` (14, inchangés).

## 1. Décision : aucun modèle ML embarqué

La recherche v0.9 ([AI_RESEARCH_V090.md](AI_RESEARCH_V090.md)) n'est pas infirmée par l'audit v0.10 :
Essentia (AGPL-3.0 + poids CC BY-NC-SA), openSMILE (licence non commerciale), Music2Emotion
(PyTorch/MERT lourd), MOSS-Music (~9,1 Md de paramètres), YAMNet / PANNs / EfficientAT (événements
AudioSet, pas atmosphère musicale) ne satisfont pas le contrat « compact, local, licite, utile ».
**Aucune dépendance TFLite/LiteRT/ONNX n'est ajoutée et aucun poids n'entre dans l'APK.**
L'application indique partout « aucun modèle ML embarqué » et `aiAvailable = false` tant qu'aucun
modèle n'est attaché.

## 2. Architecture hybride prête à recevoir un modèle

```
Signal PCM (thread audio, déjà analysé par SignalAnalyzer — aucune inférence ici)
  → SmartEngine.tick() [thread contrôle]
       → AiAnalysisHost.submit(copie des métriques, mémoire, section, nowMs, aiEnabled, aiEconomy)
       → MusicalUnderstandingEngine.estimate(..., aiHypotheses = résultat frais, aiLabel)
            = logits DSP + hypothèses du modèle (additives, bornées, softmax tempéré)
       → ArtisticDirector.compose() → ArtisticState.step() → plan DSP → EngineCore [thread audio]
```

### 2.1 `AiAnalysisHost`

| Aspect | Implémentation |
|---|---|
| Thread | Un seul worker daemon « sonicsphere-ai » (priorité basse) ; `submit()` copie la snapshot (`AnalysisMetrics.copy()`) et rend la main immédiatement |
| Non-réentrance | `AtomicBoolean busy` : une seule inférence à la fois, demande suivante ignorée pendant ce temps |
| Cadence | ≤ 1 inférence / 2 500 ms ; mode économie : ≤ 1 / 7 000 ms |
| Cache | Dernier résultat conservé avec horodatage ; `fresh(now)` ne le retourne que s'il a moins de 4 500 ms |
| États explicites (`AiAvailability`) | `NO_MODEL` (état livré), `UNAVAILABLE` (modèle attaché mais `isAvailable() == false`), `DISABLED` (utilisateur), `READY`, `BUSY`, `ERROR`, `CLOSED` |
| Erreur du modèle | Exception capturée → état `ERROR`, aucun résultat inventé, le DSP continue |
| Désactivation | `SmartConfig.aiEnabled = false` : le modèle n'est **jamais appelé**, état `DISABLED` |
| Économie | `SmartConfig.aiEconomyMode = true` : intervalle porté à 7 s |
| Cycle de vie | `attach(model)` / `attach(null)`, `reset()` (SMART reset), `close()` (libère le worker, état `CLOSED`) |
| Filtrage | Seules les hypothèses `atmosphere ≠ UNKNOWN` et `probability ∈ [0, 1]` finies sont acceptées |

### 2.2 Fusion avec l'estimation DSP (niveau B)

- Chaque hypothèse valide ajoute `1.0 × probability` (bornée 0..1) au logit de son atmosphère —
  exactement la même borne que l'ancien appel synchrone via `AiMusicModel`.
- Le softmax tempéré (0,70 × softmax + 0,30 × plancher uniforme, `SHARPNESS = 1,8`) et le plafond
  `MAX_CONFIDENCE = 0,78` s'appliquent après fusion : **un modèle ne peut jamais produire de certitude**.
- Libellé : `aiModel = "<nom> <version>"` uniquement si au moins une hypothèse a réellement été
  utilisée ; `estimator = "Analyse hybride locale (<modèle> + DSP probabiliste)"`. Un libellé sans
  hypothèse n'est jamais présenté comme un modèle actif.
- Le directeur artistique reçoit `aiAvailable = (aiModel != null)` et le même jeu de garde-fous
  (Voice Anchor, clipping, silence, plafonds de couches).

### 2.3 Préférences et persistance

`SmartConfig.aiEnabled` (défaut `true`) et `SmartConfig.aiEconomyMode` (défaut `false`) sont
persistés dans `ProfileCodec.encodeSmart` / `decodeSmartStored`. Les anciennes configurations sans
ces clés reçoivent les valeurs par défaut sûres. Aucun réglage existant n'est réinitialisé.

## 3. Interface

- Carte « Direction artistique » : bandeau distinguant « aucun modèle ML embarqué » de « analyse IA
  locale active », ligne « Modèle IA local (option) » avec deux interrupteurs (autoriser, économie)
  et texte explicite « aucun modèle n'est intégré dans cette version ».
- `PlasmaScreen` : `smartAiAvailable` (déjà présent) et `smartEstimator` reflètent l'état réel.
- Aucun jargon inutile : l'utilisateur voit l'atmosphère estimée, la confiance, l'incertitude et
  les couches actives.

## 4. Tests JVM (`V010AiAnalysisTest`, 10)

Absence explicite sans modèle et aucun faux libellé IA ; IA désactivée jamais appelée ; modèle
indisponible signalé ; inférence asynchrone non bloquante, unique à la fois, mise en cache et
expiration ; cadence normale et mode économie ; erreur de modèle contenue et DSP toujours valide ;
hypothèses asynchrones filtrées et fusion bornée ; `close()` ; copie de snapshot isolée du thread
audio ; persistance et valeurs par défaut des préférences IA.

## 5. Limites honnêtes

- Aucun modèle réel n'a été chargé, exécuté ni mesuré (temps d'inférence, RAM, CPU sur Pixel 6a :
  **non mesurés**). L'hôte est validé avec des modèles factices JVM.
- Aucun test Android/instrumenté ; le worker réel n'a pas été observé sur appareil.
- L'architecture ne constitue **pas** une IA opérationnelle : c'est un point d'accueil prêt,
  désactivé par défaut faute de modèle, sans prétention sur la compréhension émotionnelle.
