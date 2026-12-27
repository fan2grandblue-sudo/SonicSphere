# Notes de version — Sonic Sphere v0.9.0-alpha01

**Date :** 27 décembre 2026 · **Branche / tag :** `v0.9.0-alpha01` (non fusionnée dans `main`)
**versionCode :** 16 · **versionName :** `0.9.0-alpha01` · **paquet :** `com.sonicsphere`
**APK Release signé :** `SonicSphere.apk`, **27 740 185 octets**, SHA-256
`31fd2696d03a2da98ec4d7cb4ad3557c296c303999b558b1887e9ebe40e8ea25`

> **Alpha, tests JVM uniquement.** Aucun appareil physique, aucun émulateur, aucune sortie audio
> n'était disponible : la capture externe réelle, les tests Android/Pixel 6a, l'écoute
> comparative, le rendu WebView et les performances **ne sont pas vérifiés**. Voir
> [TEST_REPORT_V090.md](TEST_REPORT_V090.md) et
> [LISTENING_PROTOCOL_V090.md](LISTENING_PROTOCOL_V090.md).

## Mission

Fiabiliser la capture audio externe (priorité 1), créer une direction artistique assistée
(priorité 2), préserver le catalogue de modes et les presets spatiaux, supprimer les neuf presets
techniques, auditer le DSP, livrer tests, documentation et APK Release vérifiée. Aucune nouvelle
permission, aucune dépendance ajoutée, aucun serveur, aucun modèle ML embarqué.

## 1. Capture audio externe (priorité 1)

**Défauts corrigés dans le code (détail : [AUDIT_CAPTURE_V090.md](AUDIT_CAPTURE_V090.md)) :**

- consentement MediaProjection vérifié (`RESULT_OK` obligatoire) et intent « écran par défaut »
  sur Android 14+ (`MediaProjectionConfig.createConfigForDefaultDisplay()`) ;
- le service de capture refuse explicitement de démarrer sans type `mediaProjection` (plus de
  secours `mediaPlayback` silencieux) et remonte l'exception exacte ;
- callback `MediaProjection` enregistré **avant** la création d'`AudioRecord` ;
- **plus de vol de focus audio en capture** (Sonic Sphere ne met plus en pause YouTube/Musicolet
  qu'il capture) ;
- arrêter la capture arrête la lecture (plus de relance de la démo) ;
- flux silencieux distingué du flux traité (`DSP_SILENT` vs `DSP_PROCESSING`).

**Diagnostic en 9 étapes** (`core/audio/CaptureDiagnostics.kt`) : consentement, service,
initialisation `AudioRecord`, capture active, PCM reçu, signal non silencieux, PCM transmis au DSP,
signal traité, sortie audio. 12 verdicts explicites (dont « Capture autorisée — aucun échantillon
PCM reçu », « Flux PCM silencieux », « PCM reçu mais non traité », « Capture interrompue »,
« Sortie muette »). Un horodatage périmé n'est jamais compté comme traité. **« ACTIF » n'est
affiché que pour le verdict `DSP_ACTIVE`.**

**Lecteurs anonymes** (`audio/PlaybackMonitor.kt`) : `AudioManager.activePlaybackConfigurations`
(API publique, sans permission) pour distinguer « aucun lecteur ne joue » de « un lecteur joue
mais refuse la capture ». Aucune identification d'application, aucun Notification Listener, aucun
Usage Access, aucun contournement DRM.

**Journal technique** : anneau mémoire de 160 lignes (états, compteurs, erreurs), jamais persisté,
aucun échantillon audio. UI : Appareils, Outils → Capture externe, Diagnostic (9 étapes, verdict,
lecteurs, journal, rapport copiable).

## 2. Direction artistique (`core/smart/ArtisticDirector.kt`)

- **Niveau A** : mesures existantes réutilisées (aucun recalcul inutile).
- **Niveau B — compréhension probabiliste honnête** : 7 atmosphères (Contemplative, Aérienne,
  Intense, Intime, Ludique, Ample, Chaleureuse), softmax adouci + plancher 30 %, confiance
  plafonnée 0,78, incertitude par entropie. **Aucun modèle ML** : estimation DSP locale ;
  `AiMusicModel` point d'extension désactivé (`aiAvailable = false`).
- **Niveau C — `ArtisticDirector`** : construit une intention (profondeur, largeur, proximité,
  diffusion, ambiance, enveloppement, relief, air, chaleur, dynamique, mouvement) et une
  **combinaison de couches DSP** (`art_space`, `art_envelop`, `art_ambience`, `art_relief`,
  `art_motion`, `art_proximity`, `art_voice`, `art_air`, `art_warmth`) sous plafonds :
  spatial ≤ 0,85, `SPATIAL_3D` ≤ 0,46, `IMMERSIVE` ≤ 0,32, `REVERB` ≤ 0,10, `ORBIT_4D` ≤ 0,18,
  mouvement ≤ 0,10 Hz, voix ≤ 2,4 dB, air ≤ 3 dB, chaleur ≤ 3 dB. Aucun compresseur, loudness,
  normalisation ou élargissement stéréo.
- **« Savoir ne rien faire »** : n'intervient pas si l'analyse est incertaine, si le SMART
  Director ne juge aucune intervention justifiée, en silence ou en clipping.
- **Niveau D — sûreté** : lissage (0,12/s Immersive, 0,05/s Balanced, `dt ≤ 0,25 s`), zone morte,
  hystérésis par couche, conservation de la configuration précédente sur analyse invalide,
  cibles × 0,35 et mouvement 0 en clipping, Voice Anchor protégé, aucune inférence dans le thread
  audio.
- **SMART Immersive** : plan `artisticPlan` construit par le directeur (plus un simple changement
  de presets) ; **SMART Balanced** : plan v0.8 conservé, × 0,42, sans mouvement, SPATIAL_3D ≤ 0,12,
  REVERB ≤ 0,03 — personnalités distinctes. Détail : [SMART_IMMERSIVE_V090.md](SMART_IMMERSIVE_V090.md).
- **UI** : carte « Direction artistique » (hypothèses %, confiance, incertitude, intervention ou
  veille, cibles, couches, « IA absente ») ; champs JSON Plasma (`smartAtmosphere`,
  `smartArtisticActive`, `smartArtisticHeld`, `smartArtisticLayers`, `smartAiAvailable`, …).

## 3. Catalogue et presets

- **24 modes préservés** (32 modes statiques + 2 modes Intelligence), **mode Instrumental
  conservé**.
- **9 presets techniques supprimés** des profils intégrés : Binaural, Ambisonics, Instrumental,
  Bass Enhancement, Crossfeed, Graphic EQ, Treble, Compressor, Loudness
  (`ProfileStore.REMOVED_TECHNICAL_PRESET_IDS`) → **42 profils intégrés** (23 modes restants +
  10 audio + 4 démos + 5 casque). Les presets spatiaux sont **inchangés**. Les profils utilisateur
  existants sont conservés, y compris ceux portant un ancien identifiant supprimé.

## 4. Audit DSP

Revue de code et tests JVM : piles artistiques bornées, deux canaux audibles, pas de perte de
canal, crêtes ≤ 0,9702 sous le limiteur, sortie bornée, commutation de plans sans discontinuité ni
effondrement, un seul plan compilé par bloc, pas de couches contradictoires. Détail :
[DSP_AUDIT_V090.md](DSP_AUDIT_V090.md). Écoute réelle **non faite**.

## 5. Tests, build et limites

- **415 tests JVM, 0 échec, 0 ignoré** (49 suites ; +29 : `V090CaptureDiagnosticsTest` 11,
  `V090ArtisticDirectorTest` 14, `V090PresetCatalogTest` 4) ; lint 0 erreur / 15 avertissements ;
  Debug 35 777 596 o ; Release **27 740 185 o**, signé v2, zipalign OK, versionCode 16 ;
  `node --check bridge.js` OK.
- APK construite **localement** (pas par GitHub Actions).
- **Non vérifié** : capture réelle YouTube/Musicolet/navigateur/jeu sur Pixel 6a, Android 16,
  overlay, Display, WebView, latence, CPU/RAM/température/énergie, écoute comparative.
- Étude IA et licences : [AI_RESEARCH_V090.md](AI_RESEARCH_V090.md) (Essentia AGPL-3.0 + modèles
  CC BY-NC-SA, openSMILE non commercial, Music2Emotion lourd, MOSS-Music 9,1 B paramètres, YAMNet,
  PANNs, EfficientAT ; aucun modèle intégré).

## Documentation

[AUDIT_CAPTURE_V090.md](AUDIT_CAPTURE_V090.md) · [CAPTURE_PIPELINE_V090.md](CAPTURE_PIPELINE_V090.md)
· [AI_RESEARCH_V090.md](AI_RESEARCH_V090.md) · [ARTISTIC_DIRECTOR_V090.md](ARTISTIC_DIRECTOR_V090.md)
· [SMART_IMMERSIVE_V090.md](SMART_IMMERSIVE_V090.md) · [DSP_AUDIT_V090.md](DSP_AUDIT_V090.md)
· [TEST_REPORT_V090.md](TEST_REPORT_V090.md) · [LISTENING_PROTOCOL_V090.md](LISTENING_PROTOCOL_V090.md)
· [releases/v0.9.0-alpha01.md](releases/v0.9.0-alpha01.md)
