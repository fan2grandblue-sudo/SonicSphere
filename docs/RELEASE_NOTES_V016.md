# NOTES DE VERSION — SONIC SPHERE v0.16.0-alpha01

**Statut : version alpha de test, non publiée.** Branche `v0.9.0-alpha01`, commit local (non poussé), versionCode 23. Aucune validation sur Pixel 6a / Android 16 physique.

## Points clés

### 1. IA musicale locale réellement intégrée à Android (nouveau)

- Encodeur **CLAP2-M** (`laion/clap2-medium-audioxl-s1B`, Apache-2.0) en ONNX int8 (68,6 Mo) + têtes **emotion42** (`laion/clap2m-music-emotion40-arousal-valence`, CC-BY-4.0) en binaire int8 (3,9 Mo) : 40 émotions, arousal, valence, z-score.
- Exécution **dans l'application** via ONNX Runtime Android 1.32.0 (asset mmapé, hors thread audio), front-end audio et têtes réécrits en Kotlin pur avec tests de parité.
- `MusicAiAnalyzer` : worker asynchrone, cadence adaptative (6 s / 3,5 s / 12 s), cache 20 s, timeout 20 s, annulation, reprise après échec, EMA, hystérésis d'humeur, détection de transition, confiance non calibrée explicite, états d'erreur explicites.
- Écran SMART : carte « IA musicale locale — CLAP2-M + emotion42 » (V/A, humeur, top émotions, confiance, latence, état du moteur, bouton Réessayer).
- Preuve sur émulateur API 35 : embedding Android vs PC cos 0,99990, latence chaude médiane 0,97–1,35 s, 3/3 tests instrumentés verts. **Pas de mesure Pixel 6a.**

### 2. Artistic Atmosphere reliée au modèle (prévisualisation uniquement)

- `EmotionAtmosphereBridge` (40 émotions → 7 atmosphères, heuristique bornée ×0,75) et `AtmosphereConductor` (montée τ 2,5 s, retrait τ 3,0 s, arrêt immédiat silence/clipping/stop, abstention, styles).
- `ArtisticDirector` : hypothèses issues de l'analyse réelle, modulation bornée ±0,05.
- **Toujours pas appliqué à l'audio** (`appliedToAudio=false`) faute de validation d'écoute.

### 3. Capture et remplacement du son externe : expérience réelle

- Prototype isolé `capturelab/` + source `capturelab-source/` (hors APK Sonic Sphere, aucun root, aucune API cachée, aucun AppOps modifié).
- **Démontré en laboratoire (émulateur API 35)** : capture PCM 48 kHz stéréo sans erreur, DSP + restitution sans perte, sourdine temporaire de `STREAM_MUSIC` sans effet sur la capture (−14,41 → −14,42 dBFS), restitution sur flux alarme non recapturée, restauration exacte du volume (y compris après `am force-stop`).
- **PARTIEL pour Sonic Sphere** : sourdine globale, pas de remplacement par application, pas d'écoute réelle, YouTube/Musicolet non testés, non intégré à l'app. Conclusion et protocole Pixel 6a dans `docs/EXTERNAL_CAPTURE_PROTOTYPE_V016.md`.

### 4. Stabilité SMART Immersive

- Aucun nouveau correctif DSP nécessaire : revue des lissages (stereoKeep, HRTF, immersion, reverb, Haas, widener, crossfeed, bass) et audit du thread audio (aucune allocation/lock/I/O ajouté).
- 3 nouveaux tests de non-régression JVM (sauts extrêmes, silence ↔ burst, entrée écrêtée + impulsions) ; protocole d'écoute A/B Pixel 6a préparé.

## Corrections / compatibilité

- Aucune régression : 481 tests JVM / 0 échec (446 en v0.15). Lecteur musical, file, contrôles, notifications et plasma HTML/JS inchangés.
- Aucune donnée, migration, configuration ou réglage supprimé.

## Builds

| Artefact | Taille | SHA-256 |
|---|---|---|
| `app-debug.apk` (test, arm64 + x86_64) | 201 883 697 o | `d90dfbde3814fde8fe6ffceaddf0592dfd3efdaf3ac7732f0de931b21f4bb9f9` |
| `app-release.apk` (test local signé, arm64 seul) | 144 072 963 o | `0ee8652e25f8ddf9c6e7e6ebf7894200a9b80304f9104c5e3a14315f098d0ab5` |

Lint : 0 erreur, 19 avertissements. Release non publiée.

## Licences

Encodeur Apache-2.0 ; têtes CC-BY-4.0 (attribution LAION obligatoire, reprise dans `NOTICE` et `assets/models/NOTICE.txt`) ; ONNX Runtime MIT ; YAMNet Apache-2.0. Aucun poids non commercial embarqué (MERT exclu). Détail : `docs/AI_LICENSES_V016.md`.

## Limites connues

- Aucune validation sur Pixel 6a / Android 16 physique ; aucune écoute réelle ; aucune mesure d'énergie, de chauffe ou de RAM ARM64.
- `targetSdk` 35 (pas de migration API 36 dans cette version).
- YouTube / Musicolet non testés.
- Confiance du modèle non calibrée ; prédictions perfectibles (voir corpus).

## Documentation

`docs/AUDIT_V016.md`, `AI_MUSIC_V016.md`, `AI_LICENSES_V016.md`, `MODEL_COMPARISON_V016.md`, `EXTERNAL_CAPTURE_PROTOTYPE_V016.md`, `SMART_STABILITY_V016.md`, `ARTISTIC_ATMOSPHERE_V016.md`, `TEST_REPORT_V016.md`, `RELEASE_NOTES_V016.md`, `docs/evidence/v016/*`.
