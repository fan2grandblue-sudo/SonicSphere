# Préanalyse et formats audio V0.38

## Périmètre réellement exécuté

- **JVM uniquement** : WAV (PCM 16/24 bits), MP3 via **JLayer** (JVM), M4A AAC-LC via **JAAD** (JVM).
- **Non exécuté** : décodeurs Android `MediaExtractor` / `MediaCodec` (aucun appareil, aucun émulateur
  Android 16) ; aucun test réel Pixel 6a. Les affirmations ci-dessous ne portent que sur le banc JVM.
- La prélecture n'analyse que des données déjà capturées ; aucun échantillon futur n'est utilisé.

## Résultats `V038PreanalysisTest` (2 tests, `preanalysis_v038.csv`)

| Fichier | Format / décodeur | Taux | Canaux | PCM | Événements | Score | Confiance | Analyse | Cache après 1er passage |
|---|---|---|---|---|---|---|---|---|---|
| `mix_stereo_44100_16.wav` | WAV / PCM 16-bit | 44 100 | 2 | 8,000 s | 39 | 39 | 0,365 | 82 ms | 44100 / 2 / PCM 16-bit |
| `mix_mono_48000_24.wav` | WAV / PCM 24-bit | 48 000 | 1 | 3,675 s | 19 | 19 | 0,370 | 22 ms | 48000 / 1 / PCM 24-bit |
| `short_stereo_48000_cbr96.mp3` | MP3 / JLayer JVM | 48 000 | 2 | 6,048 s | 31 | 31 | 0,386 | 89 ms | 48000 / 2 / MPEG Layer III |
| `mix_stereo_48000_aaclc.m4a` | M4A AAC-LC / JAAD JVM | 48 000 | 2 | 30,037 s | 116 | 116 | 0,395 | 347 ms | 48000 / 2 / AAC-LC |

Empreintes cache (`fp16`) : `8e7f676d744d344d`, `9352277f063a7b2c`, `587017d9573de4f0`,
`24407582b297e2d4`.

## Défaut corrigé (D9) et cohérence

- **Cache** : le format méta comporte 5 lignes (empreinte, version, clé de piste, horodatage, info) ;
  `MultiformatPreanalysisV035.load` lisait `m[3]` (horodatage) au lieu de `m[4]` (info), d'où
  `sample_rate=0, channels=0, codec=null` au rechargement. Corrigé : le cache restitue le vrai format.
  Rétrocompatibilité : un ancien méta sans ligne info renvoie `CACHE sr=0 ch=0` au lieu de planter.
- **Score ↔ temps réel** : `PRE38_INJECT scoreLoaded=124 inSync=124 ticks=125 usable=125` ; le score
  chargé est aligné sur les ticks de traitement ; `clearScore()` remet raison « aucun score chargé » et
  source de prélecture « none » ; un score mismatch efface l'indice.
- **Erreurs / corrompus / annulation** : fixtures `corrupt.mp3`, `corrupt.m4a`, `unsupported_alac.m4a`
  et fichiers 120 s présents dans `app/src/test/resources/v035/` ; la suite V0.35 existante (conservée)
  couvre rejets, fallback et annulation. Voir le rapport de suite complet.

## Limites

- Les timings JVM (22–347 ms) ne représentent pas MediaCodec sur Pixel 6a.
- Les décodeurs Android ne sont **pas validés** ; toute affirmation contraire serait fausse.
- Les fixtures sont synthétiques ; aucun fichier original Grand Blue / Cyberpunk / Black Sorrow.
- Les performances de prélecture (underruns, pertes de capture, changements de route) reposent sur les
  tests V0.35/V0.36 existants, non ré-exécutés sur appareil.

## Fichiers

- `MultiformatPreanalysisV035.kt` (correction `m[4]`), `SmartSpatialSystemV038.kt` (`clearScore`),
  `V038PreanalysisTest.kt`, `preanalysis_v038.csv`.
