# Sonic Sphere v0.10.0-alpha01 — notes de version

**Version :** `0.10.0-alpha01` · **versionCode :** 17 · **Date :** 27 décembre 2026 ·
**Base :** `v0.9.0-alpha01` (`2986f6b`) · **Statut : pré-release alpha**, validations sur appareil
et écoute **non effectuées** (voir Limites).

## Résumé

Version de progression sur trois piliers : **hôte IA local asynchrone prêt à recevoir un modèle**
(aucun modèle embarqué, honnêteté maintenue), **directeur artistique de nouvelle génération**
(Balanced avec objectif propre de fidélité, anticipation bornée des montées), **lecteur intégré**
avec accès direct aux modes et réglages. L'architecture audio n'est pas dupliquée : un seul moteur
DSP pour le lecteur local, la capture externe et la démo. Documentation complète de l'architecture,
des licences et de la recherche sur le remplacement audio externe (impossible par API publique).

## Nouveautés

### IA locale (architecture, sans modèle embarqué)
- **`AiAnalysisHost`** (`core/smart/AiAnalysis.kt`) : hôte asynchrone pour un modèle local optionnel.
  Worker daemon unique à priorité basse, `submit()` non bloquant (copie du snapshot), une seule
  inférence à la fois, cadence ≤ 1 / 2,5 s (≤ 1 / 7 s en mode économie), cache TTL 4,5 s, états
  explicites (`NO_MODEL`, `UNAVAILABLE`, `DISABLED`, `READY`, `BUSY`, `ERROR`, `CLOSED`), erreurs
  contenues, `attach`/`reset`/`close`.
- **Fusion bornée** avec l'estimation DSP : hypothèses filtrées, softmax tempéré et plafond de
  confiance 0,78 inchangés ; libellé « Analyse hybride locale » uniquement si un résultat réel est
  utilisé ; **aucune IA revendiquée sans modèle** (`aiAvailable = false` dans l'état livré).
- **Préférences** : `SmartConfig.aiEnabled` (défaut vrai) et `aiEconomyMode` (défaut faux),
  persistées, rétrocompatibles ; interrupteurs dans l'écran SMART avec texte explicite « aucun
  modèle n'est intégré dans cette version ».
- **Recherche et licences** : aucun modèle ne satisfait le contrat (Essentia AGPL, openSMILE non
  commercial, MOSS-Music ~9,1 Md paramètres, YAMNet/PANNs/EfficientAT = événements) — voir
  [AI_ARCHITECTURE_V010.md](AI_ARCHITECTURE_V010.md) et [AI_LICENSES_V010.md](AI_LICENSES_V010.md).
  Aucune dépendance ajoutée.

### Directeur artistique (SMART)
- **Balanced : objectif propre.** Les cibles sont calculées par des formules distinctes de
  Immersive : fidélité, naturel, stéréo stable, dynamique préservée ; relief, air, chaleur et
  mouvement **nuls** ; espace < 60 % d'Immersive. Ce n'est plus un facteur × 0,42.
- **Anticipation des montées** (Immersive) : `ArtisticIntent.anticipation` pilotée par la tendance
  d'énergie, la tension et la nouveauté, nulle en silence/clipping, réduite sous Voice Anchor,
  lissée à vitesse limitée ; ouvre progressivement profondeur, largeur, diffusion et enveloppement
  sous les plafonds v0.9 (spatial ≤ 0,85, `IMMERSIVE` ≤ 0,32, `REVERB` ≤ 0,10, mouvement ≤ 0,18 /
  ≤ 0,10 Hz, voix ≤ 2,4 dB, air/chaleur ≤ 3 dB).
- Lissage, hystérésis, repli sur analyse invalide, « savoir ne rien faire », protection de la voix
  et audit DSP **inchangés et revalidés**.

### Lecteur et architecture audio
- **Bouton « Modes & son »** dans le panneau Musique locale → ouvre l'écran Modes (catalogue,
  couches, réglages audio) sans quitter le contexte d'écoute.
- **Architecture audio documentée** : lecteur local = Media3 ExoPlayer 1.9.5 → `DspAudioProcessor`
  → `PcmDspStage` → `EngineCore` → `AudioTrack` ; capture externe = MediaProjection/AudioRecord →
  `EngineHub` → `EngineCore` → `AudioTrack` ; une seule chaîne par source, aucune double restitution.
- **Remplacement du son externe** : conclusion documentée — aucune API publique ne permet de
  couper le son original d'une application tierce ; la capture reste une copie additive bêta, sans
  vol de focus, et l'interface ne dit jamais « son remplacé ». Le lecteur intégré est la voie fiable.
  Voir [AUDIO_ARCHITECTURE_V010.md](AUDIO_ARCHITECTURE_V010.md) et
  [AUDIO_REPLACEMENT_V010.md](AUDIO_REPLACEMENT_V010.md).

### Préservé sans changement
- 24 modes (dont Instrumental), 32 modes statiques + 2 modes Intelligence, 9 presets techniques
  toujours supprimés, 42 profils intégrés, presets spatiaux intacts, profils utilisateur et
  migrations rétrocompatibles, capture externe et diagnostic 9 étapes, aucune nouvelle permission,
  aucune permission `INTERNET`.

## Validation

- **429 tests JVM, 0 échec, 0 ignoré** (51 suites ; +14 : `V010AiAnalysisTest` 10,
  `V010ArtisticDirectorTest` 4).
- Lint : 0 erreur, 15 avertissements, 5 informations.
- APK debug 35 793 976 o ; APK Release **27 756 565 o**, SHA-256
  `43ddb3caf3e204a66055cd69052fdec1b6071ef038666215e8e93c112e13d7d4`, signé v2 (même certificat
  que v0.9), zipalign OK, `com.sonicsphere` versionCode 17 / `0.10.0-alpha01`.
- Vérification après publication : téléchargement anonyme de l'APK et contrôle du SHA-256
  (`scripts/check_readme_release.py --download-apk`).

## Limites de cette alpha (honnêtes)

- **Aucun appareil réel ni émulateur, aucune sortie audio** : aucun test Android/Pixel 6a
  (lecture locale, Media3, sortie audio, casque/Bluetooth, écran verrouillé, capture réelle
  YouTube/Musicolet/navigateur/jeu, overlay, Display, WebView), aucun test instrumenté.
- **Aucune écoute réelle** : la qualité perçue et la pertinence artistique (anticipation, équilibre
  Balanced/Immersive) restent à valider ([LISTENING_PROTOCOL_V010.md](LISTENING_PROTOCOL_V010.md)).
- **Aucune mesure de performance** : RAM, CPU, GPU, latence, température, énergie non mesurées ;
  temps d'inférence IA sans objet (aucun modèle embarqué) ([PERFORMANCE_V010.md](PERFORMANCE_V010.md)).
- **Compatibilité Android 16 non vérifiée** (`targetSdk 35`) ; tests v0.5 du lecteur sur émulateur
  Android 15 uniquement.
- **Pas de modèle IA embarqué** : l'analyse reste DSP probabiliste ; l'hôte IA n'est validé
  qu'avec des modèles factices JVM.
- **Remplacement du son externe impossible** par API publique : la capture ajoute un flux traité
  à côté de l'original (bêta).

## Documentation

[AUDIT_INITIAL_V010.md](AUDIT_INITIAL_V010.md) · [AI_ARCHITECTURE_V010.md](AI_ARCHITECTURE_V010.md) ·
[AI_LICENSES_V010.md](AI_LICENSES_V010.md) · [AUDIO_ARCHITECTURE_V010.md](AUDIO_ARCHITECTURE_V010.md) ·
[AUDIO_REPLACEMENT_V010.md](AUDIO_REPLACEMENT_V010.md) · [ARTISTIC_DIRECTOR_V010.md](ARTISTIC_DIRECTOR_V010.md) ·
[PERFORMANCE_V010.md](PERFORMANCE_V010.md) · [TEST_REPORT_V010.md](TEST_REPORT_V010.md) ·
[LISTENING_PROTOCOL_V010.md](LISTENING_PROTOCOL_V010.md) · documents v0.9 conservés
([ARTISTIC_DIRECTOR_V090.md](ARTISTIC_DIRECTOR_V090.md), [AUDIT_CAPTURE_V090.md](AUDIT_CAPTURE_V090.md),
[CAPTURE_PIPELINE_V090.md](CAPTURE_PIPELINE_V090.md), [AI_RESEARCH_V090.md](AI_RESEARCH_V090.md),
[DSP_AUDIT_V090.md](DSP_AUDIT_V090.md), [SMART_IMMERSIVE_V090.md](SMART_IMMERSIVE_V090.md)).
