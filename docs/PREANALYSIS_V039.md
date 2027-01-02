# Préanalyse et formats audio V0.39 — audit et non-régression

## 1. Périmètre réellement exécuté

- **JVM uniquement** : WAV (PCM 16/24 bits), MP3 via **JLayer** (JVM), M4A AAC-LC via **JAAD** (JVM),
  fixtures `app/src/test/resources/v035/`.
- **Non exécuté** : décodeurs Android `MediaExtractor` / `MediaCodec` (aucun Pixel 6a, aucun Android 16,
  aucun émulateur) ; aucun test Android réel.
- **Aucun code de préanalyse modifié en V0.39** : le pipeline V0.35/V0.38 est conservé ; les corrections
  V0.38 (`m[4]`, `clearScore()`) sont vérifiées par un test V0.39 dédié.
- La prélecture n'analyse que des échantillons déjà capturés. Les sources externes non accessibles
  comme fichier complet restent en **temps réel uniquement** (pas de prédiction d'échantillons futurs).

## 2. Résultats `V039PreanalysisTest` (`preanalysis_v039.csv`, 2 tests)

| Fichier | Format / décodeur | Taux | Canaux | PCM | Événements | Score | Confiance | Analyse | Cache après 1er passage |
|---|---|---|---:|---:|---:|---:|---:|---:|---|
| `mix_stereo_44100_16.wav` | WAV / PCM 16-bit | 44 100 | 2 | 8,000 s | 39 | 39 | 0,365 | 82 ms | 44100 / 2 / PCM 16-bit |
| `mix_mono_48000_24.wav` | WAV / PCM 24-bit | 48 000 | 1 | 3,675 s | 19 | 19 | 0,370 | 22 ms | 48000 / 1 / PCM 24-bit |
| `short_stereo_48000_cbr96.mp3` | MP3 / JLayer JVM | 48 000 | 2 | 6,048 s | 31 | 31 | 0,386 | 89 ms | 48000 / 2 / MPEG Layer III |
| `mix_stereo_48000_aaclc.m4a` | M4A AAC-LC / JAAD JVM | 48 000 | 2 | 30,037 s | 116 | 116 | 0,395 | 347 ms | 48000 / 2 / AAC-LC |

## 3. Points audités

- **Décodage / timing** : durée PCM ≈ durée attendue (±0,40 s) pour les 4 formats ; taux/canaux réels
  restitués depuis l'info de cache ; nombre d'événements timeline = score ; aller-retour
  encode/décode timeline et `SpatialScoreV030.parse(toText())` identique.
- **Métadonnées / cache** : format méta 5 lignes ; `MultiformatPreanalysisV035.load` lit bien `m[4]`
  (correction V0.38 vérifiée) → cache réel 44100/2/PCM 16-bit, 48000/1/PCM 24-bit, MP3, M4A ; ancien
  méta sans ligne info → `CACHE` avec `sr=0, ch=0` (aucune valeur inventée).
- **Invalidation** : `cache.load(clé, empreinte changée)` retourne `null` → pas de faux cache-hit.
- **Annulation** : fichier MP3 120 s annulé après quelques blocs (`PreanalysisCancelledV035`, appels ≥ 3
  et < 50) ; arrêt précoce, pas d'analyse fantôme.
- **Erreurs / corrompus / ALAC** : `corrupt.mp3`, `corrupt.m4a` → 0 échantillon décodé ou erreur claire
  sans événements inventés ; `unsupported_alac.m4a` rejeté avec codec ALAC nommé (décodeur AAC-LC).
- **Score / synchronisation lecture** : injection dans `SmartEngine(enableSpatialV039 = true)` ;
  score chargé vu par le moteur, timeline synchronisée, ticks en phase ; `clearSpatialScoreV035()` remet
  `loaded=false`, raison « aucun… », source « none ».
- **UI / source externe** : `LookaheadUiStateV035(externalSource=true)` affiche « temps réel uniquement »,
  le repli automatique est nommé, l'état « Préanalyse terminée » n'apparaît qu'avec `preanalysisDone=true`.
- **Réinitialisation d'analyse** : couverte par `clearScore()` et `seekResetV035()` (V0.39) ; aucun cue
  de prélecture ne survit à un seek/changement de piste.

## 4. Limites

- Les timings JVM (22–347 ms) ne représentent pas `MediaCodec` sur Pixel 6a.
- Les décodeurs Android MediaExtractor/MediaCodec ne sont **pas validés** ; une compilation réussie
  n'est pas une validation de décodage.
- Fixtures synthétiques ; aucun fichier original Grand Blue OP1 (« Grand Blue » de Shōnan no Kaze),
  Cyberpunk OST (« I Really Want to Stay at Your House ») ou Black Sorrow.
- Les underruns, changements de route audio et pertes de capture réels ne sont pas mesurés ici.

## Fichiers

`V039PreanalysisTest.kt` (copie adaptée du test V0.38, système V0.39), `preanalysis_v039.csv`,
`MultiformatPreanalysisV035.kt` (inchangé), `SmartSpatialSystemV039.clearScore()`.
