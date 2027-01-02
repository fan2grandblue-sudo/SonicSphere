# Préanalyse et formats audio V0.40 — audit et non-régression

## 1. Périmètre réellement exécuté

- **JVM uniquement** : WAV (PCM 16/24 bits), MP3 via **JLayer** (JVM), M4A AAC-LC via **JAAD** (JVM),
  fixtures `app/src/test/resources/v035/`.
- **Non exécuté** : décodeurs Android `MediaExtractor` / `MediaCodec` (**aucun Pixel 6a, aucun
  Android 16, aucun émulateur**) ; aucun test instrumenté Android.
- **Aucun code de préanalyse modifié en V0.40** : pipeline V0.35/V0.38 conservé (corrections V0.38
  `m[4]`, `clearScore()`, V0.39 reset d'accent). `V040PreanalysisTest` vérifie l'injection dans le
  système V0.40.
- La prélecture n'analyse que des échantillons déjà capturés ; les sources externes non accessibles
  comme fichier complet restent en **temps réel uniquement** (pas de prédiction d'échantillons futurs).

## 2. Résultats `V040PreanalysisTest` (`preanalysis_v040.csv`, 2 tests)

| Fichier | Format / décodeur | Taux | Canaux | PCM | Événements | Score | Confiance | Analyse | Cache après 1er passage |
|---|---|---|---:|---:|---:|---:|---:|---:|---|
| `mix_stereo_44100_16.wav` | WAV / PCM 16-bit | 44 100 | 2 | 8,000 s | 39 | 39 | 0,365 | 90 ms | 44100 / 2 / PCM 16-bit |
| `mix_mono_48000_24.wav` | WAV / PCM 24-bit | 48 000 | 1 | 3,675 s | 19 | 19 | 0,370 | 18 ms | 48000 / 1 / PCM 24-bit |
| `short_stereo_48000_cbr96.mp3` | MP3 / JLayer JVM | 48 000 | 2 | 6,048 s | 31 | 31 | 0,386 | 128 ms | 48000 / 2 / MPEG Layer III (JLayer JVM) |
| `mix_stereo_48000_aaclc.m4a` | M4A AAC-LC / JAAD JVM | 48 000 | 2 | 30,037 s | 116 | 116 | 0,395 | 549 ms | 48000 / 2 / AAC-LC (JAAD JVM) |

**Mesuré (JVM)** : durées PCM conformes, nombre d'événements timeline = score, aller-retour
encode/décode de timeline et `SpatialScoreV030.parse(toText())` identique. Les temps d'analyse JVM
(18–549 ms) ne sont **pas** des mesures `MediaCodec` sur téléphone.

## 3. Points audités

- **Métadonnées / cache** : format méta 5 lignes ; `MultiformatPreanalysisV035.load` lit `m[4]`
  (correction V0.38 conservée) ; ancien méta sans ligne info → `CACHE` avec `sr=0, ch=0` (aucune
  valeur inventée).
- **Invalidation** : `cache.load(clé, empreinte changée)` retourne `null` → pas de faux cache-hit.
- **Annulation** : fichier MP3 120 s annulé après quelques blocs (`PreanalysisCancelledV035`, appels
  ≥ 3 et < 50) ; arrêt précoce, pas d'analyse fantôme.
- **Erreurs / corrompus / ALAC** : `corrupt.mp3`, `corrupt.m4a` → 0 échantillon décodé ou erreur claire
  sans événements inventés ; `unsupported_alac.m4a` rejeté avec codec ALAC nommé (décodeur AAC-LC).
- **Injection V0.40** : `V036Chain.run(V036Chain.Version.V40, ..., wavScore, wavTimeline)` et
  `SmartEngine(enableSpatialV040 = true)` chargent score et timeline ; `scoreLoadedTicks` et
  `scoreInSyncTicks` > 0, score majoritairement en phase.
- **Invalidation score / seek** : `clearSpatialScoreV035()` remet `lastScoreHint.loaded=false`, raison
  « aucun… », source « none » ; `seekResetV040()` efface les cues V0.40.
- **UI / source externe** : `LookaheadUiStateV035(externalSource=true)` affiche « temps réel
  uniquement », le repli automatique est nommé, l'état « Préanalyse terminée » n'apparaît qu'avec
  `preanalysisDone=true`. **UI non vue.**
- **Changement de source / route** : couvert par les tests d'état JVM de `V040SmartStartupTest` ;
  aucune route audio Android réelle testée.

## 4. Limites

- **JLayer/JAAD JVM ≠ MediaExtractor/MediaCodec Android** ; les décodeurs Android ne sont **pas
  validés** par ces tests, même si l'APK compile.
- Aucun Pixel 6a / Android 16 / émulateur ; aucun test Android instrumenté.
- Fixtures synthétiques ; aucun fichier original Grand Blue OP1 (« Grand Blue » de Shōnan no Kaze),
  Cyberpunk OST (« I Really Want to Stay at Your House ») ou Black Sorrow.
- Les underruns, changements de route audio, appels et pertes de capture réels ne sont pas mesurés ici.

## Fichiers

`V040PreanalysisTest.kt`, `preanalysis_v040.csv`, `MultiformatPreanalysisV035.kt` (inchangé),
`SmartSpatialSystemV040.clearScore()` / `seekReset()`, `SmartEngine.kt`.
