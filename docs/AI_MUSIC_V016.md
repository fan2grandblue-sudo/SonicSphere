# IA MUSICALE LOCALE — V0.16

Pour la première fois, Sonic Sphere exécute **une véritable inférence de compréhension musicale dans l'application Android**, hors ligne, sans service cloud.

## 1. Chaîne complète (exécutée dans l'app)

```
PCM 48 kHz stéréo (SmartEngine, ring 10 s) ──► copie fenêtre 320 000 éch. (10 s à 32 kHz)
   │  (thread audio : écriture ring seulement, aucune allocation/lock/I/O)
   ▼
MusicAiAnalyzer (worker daemon unique, priorité basse)
   ├─ Clap2Frontend (Kotlin pur) : resample Hann-sinc 48k→32k, STFT Hann 1024/hop 320 (center reflect),
   │  mel HTK 128 (50–16 000 Hz), 1001 trames, 8×63 patches 16×16 → FloatBuffer [1,504,256]
   ├─ Clap2EmotionEngine : ONNX Runtime 1.32.0, asset mmapé, createSession(ByteBuffer, opts ALL_OPT)
   │  → embedding [1,640]
   └─ EmotionHeads (Kotlin pur) : LayerNorm(eps 1e-5) → GELU → 3 couches int8 (transposées [out,in],
      quantif par ligne) → 42 sorties : 40 émotions (0..5), Arousal (0..5), Valence (−2..+2)
   ▼
Fusion temporelle (MusicAiAnalyzer) : EMA α=0,45, hystérésis d'humeur, détection de changement,
   confiance 0,50·stabilité + 0,30·netteté + 0,20·qualité, historique 32 entrées
   ▼
MusicEmotionAnalysis (V, A, humeur, Top-K, z-scores, confiance, incertitude, latence, état)
   ├─ SmartDecision.emotion + SmartDecision.atmospherePlan (prévisualisation)
   ├─ ArtisticDirector.compose(..., emotion) : hypothèses bornées, modulation ±0,05 max
   └─ EmotionAtmosphereBridge → AtmosphereConductor → AtmospherePlanSummary (appliedToAudio=false)
```

## 2. Fichiers

| Fichier | Rôle |
|---|---|
| `core/musicai/Clap2Frontend.kt` | Prétraitement audio identique au pipeline d'entraînement (parité testée) |
| `core/musicai/EmotionHeads.kt` | Têtes 42 sorties en Kotlin pur (format `SSA1`) |
| `core/musicai/MusicEmotionModels.kt` | Modèles de données : `MusicEmotionAnalysis`, `MusicAiState`, `MusicAiSnapshot`, `MusicAiConfig` |
| `core/musicai/Clap2EmotionEngine.kt` | Chargement mmap + session ORT + `predict(window)` (frontend + embedding + têtes) |
| `core/musicai/MusicAiAnalyzer.kt` | Orchestration asynchrone, cache, timeout, annulation, reprise, fusion, hystérésis, confiance |
| `core/atmosphere/EmotionAtmosphereBridge.kt` | 40 émotions → 7 atmosphères (table heuristique bornée ×0,75) + `AtmosphereCue` |
| `core/atmosphere/AtmosphereConductor.kt` | Montée/retrait progressifs, arrêt immédiat, abstention, styles |
| `core/smart/SmartEngine.kt` | Ring 10 s, soumission dans `tick`, `emotion`/`atmospherePlan` dans `SmartDecision` |
| `core/smart/ArtisticDirector.kt` | `estimate` + branche émotion modèle (modulation bornée ±0,05) |
| `service/EngineHub.kt` | `attach(Clap2EmotionEngine(appContext))`, publication `HubState.musicAi` |
| `ui/SmartScreen.kt` | Carte « IA musicale locale — CLAP2-M + emotion42 » (états, V/A, humeur, top émotions, confiance, plan d'ambiance en prévisualisation, Réessayer) |

## 3. Modèles embarqués

- Encodeur : `clap2m_audio_10s_int8.onnx` (68 614 608 o, SHA-256 `0c0559b7…0adbfb`), entrée `patches [1,504,256]`, sortie `embedding [1,640]` (non normalisée L2, norme ≈ 15,5).
- Têtes : `emotion42_heads_int8.bin` (3 884 371 o, SHA-256 `1cae8efb…d5424`), format `SSA1`, lecture Kotlin pure.
- Runtime : `com.microsoft.onnxruntime:onnxruntime-android:1.32.0`. `onnxruntime-mobile:1.18.0` a été rejeté (pas de `createSession(ByteBuffer, …)`, donc pas de mmap).
- `abiFilters` : debug `arm64-v8a` + `x86_64` (émulateur), release `arm64-v8a` seul ; `noCompress += "onnx"`.

## 4. Pipeline d'exécution (`MusicAiAnalyzer`)

- **Jamais sur le thread audio** : `submit()` copie la fenêtre uniquement quand elle est due (sinon réutilise le cache, TTL 20 s) ; un seul worker daemon basse priorité, une inférence à la fois.
- **Cadence adaptative** : 6 s normale, 3,5 s après changement détecté, 12 s en mode économie.
- **Timeout** 20 s : une inférence trop longue est rejetée a posteriori et n'entre pas dans l'historique.
- **Annulation** par génération (`reset`, `attach`, `close`) : un résultat d'une génération précédente est ignoré.
- **Erreurs** : 3 échecs consécutifs → `engine.reset()` + cooldown 30 s, puis nouvelle tentative ; échec → état explicite, aucune émotion inventée.
- **Lissage** : EMA α = 0,45 sur les 42 sorties brutes (bornées à leurs échelles).
- **Hystérésis d'humeur** : émotion retenue si valeur brute ≥ 1,0 et z ≥ 0,25 ; maintien si ≥ 0,9 ; marge 0,20 ; changement confirmé sur 2 fenêtres.
- **Changement musical** : `ΔVA` normalisé (V/4, A/5) ≥ 0,08 ou variation émotion ≥ 0,05 → `transition=true`, cadence rapide.
- **Confiance non calibrée** : 0,50·stabilité + 0,30·netteté (marge top-2) + 0,20·qualité du signal (RMS/écrêtage/silence) ; affichée comme indice, pas comme probabilité.
- **Analyse invalide** : fenêtre silencieuse/écrêtée → qualité 0, aucun résultat publié comme valide.

## 5. Résultats structurés

`MusicEmotionAnalysis` distingue : valence (−2..+2), arousal (0..5), humeur (parmi 40 émotions, avec hystérésis), top-3 émotions, z-scores, confiance, incertitude (1−confiance), état, latence, transition, horodatage. Aucune catégorie non prédite par le modèle n'est inventée (pas de genre, pas d'instrumentation, pas d'énergie séparée).

## 6. Preuves d'inférence Android (émulateur API 35 x86_64, pas Pixel 6a)

Test instrumenté `Clap2AndroidInferenceTest` (3/3 PASSENT, 25,3 s) :
- `electronic` : cos(embedding Android, embedding PC) = **0,99990** ; écart max têtes = 0,0315 ; froid (chargement + 2 passes) = 2 410 ms ; RSS 345 472 Ko → 538 976 Ko après chargement.
- 5 passes chaudes : médiane **971 ms** (min 884, max 1 599) ; `dynamic` : médiane **1 008 ms** (849–1 789) ; écart max têtes 0,0347 ; V/A PC ≈ V/A Android à < 0,01.
- `MusicAiAnalyzer` : `submit` 0,24 ms ; 1re analyse V=0,4896 A=2,7327 (latence 2 223 ms, Concentration, conf 0,58) ; 2e V=0,3684 A=2,3306, `transition=true`, latence 1 443 ms.
- `SmartEngine` : `emotion` (V=0,565, A=2,555, humeur Concentration) + plan d'ambiance `air_sheen` en prévisualisation (`appliedToAudio=false`) ; estimateur « Analyse hybride locale (CLAP2-M + emotion42 + DSP probabiliste) ».

Détails et réserves : `docs/TEST_REPORT_V016.md`.

## 7. Limites

- **Aucun test sur Pixel 6a / Android 16 physique** : latence ARM64 réelle, RAM réelle, énergie, échauffement, underruns et écoute ne sont pas mesurés. Les chiffres ci-dessus viennent d'un émulateur x86_64 (avec surcoût d'instrumentation).
- La confiance n'est pas calibrée ; les seuils d'hystérésis sont des choix d'ingénierie.
- Le plan d'ambiance est une **prévisualisation** : il n'est pas appliqué à la lecture audio (décision v0.15 conservée, aucune validation d'écoute).
- Le classifieur d'émotions peut se tromper (ex. « Fear » sur des morceaux funk/percussifs du corpus) ; voir `corpus_results_v016.json`.
