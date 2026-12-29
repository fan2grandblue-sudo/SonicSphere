# Audit v0.25 — « la musique elle-même » (pré-release `v0.25.0-alpha01`)

**Date :** 29 décembre 2026 (UTC) · **Branche :** `v0.25.0-alpha01` (depuis `main` `e7090f27a05e6fefd9f32e0e243cfde879dae5bb`) · **Statut :** pré-release de test.

## 1. Objet

La mission v0.25 demande que SMART traite **la musique elle-même** (largeur, profondeur, focus, transitions, basses, dynamique, structure) dans les trois modes, **sans ajouter aucun son** (ni bruitage, ni texture, ni nappe, ni cue). Cet audit fixe ce qui existait en v0.24, ce qui est réutilisé, ce qui est déconnecté du chemin SMART, et les limites connues.

## 2. État v0.24 (point de départ)

- La bibliothèque compte **59 sons / 20 moteurs** ; en v0.24 le directeur artistique déclenchait des **cues** (sons spatialisés) sur le bus SMART Immersive (398 cues sur le banc A/B v0.24).
- La spatialisation « réelle » v0.24 (`SpatialPannerV024`, `SpatialStageV024`) ne s'appliquait qu'aux **sons ajoutés**, jamais à la musique.
- Le style « DIRECTOR » v0.22 était une référence sans effet ; les styles CINÉMATIQUE et DREAMSCAPE ne différaient que par le choix des cues.
- Rien ne traitait la largeur, la profondeur, le focus, les basses ou la dynamique du signal musical lui-même.

## 3. Décisions d'architecture v0.25

| Décision | Justification |
|---|---|
| Nouvel étage audio **`MusicSpatialStageV025`** (stéréo → stéréo, en place, sans allocation, sans verrou) inséré dans `EngineCore.render` à l'étape « 2b », **après** les couches du preset utilisateur et **avant** le limiteur final. | Un seul chemin musical, commun aux 3 modes et à tous les lecteurs ; l'utilisateur garde la main sur ses couches (EQ, tonal, voix) ; le limiteur global reste le dernier rempart. |
| **Passthrough bit-exact** quand le directeur est inactif ou neutre. | Aucune régression possible quand SMART Immersive est éteint, ou pendant l'observation / le silence / un veto. |
| Un **directeur** (`SmartSpatialDirectorV025`) sur le thread de contrôle (~20 Hz) produit une **directive immuable** (`SpatialDirectiveV025`, ~16 champs utiles) ; l'étage audio ne lit que cette directive. | Aucun travail lourd sur le thread audio ; état partagé par une seule référence `@Volatile`. |
| Réutilisation de l'existant : détecteur d'événements v0.23 (`StageEvent`, `DetectorSnapshot`), analyseur de profil v0.24 (`MusicalContextV024`), sections (`SectionType`), `ReverbUnit`, `OnePole`. | Pas de deuxième analyseur ni de deuxième détecteur. |
| **La bibliothèque de sons et le bus de cues sont déconnectés du chemin SMART** (`legacyAddedSoundBuses = false` dans `EngineHub`) ; le code est conservé intact (aucune suppression). | Respecte « aucun son ajouté » tout en laissant le code historique compilable et testable (contrats v0.20/v0.21 inchangés). |
| `AutomationStack.stripForV025` retire les couches de l'auto-stack qui feraient doublon avec l'étage (spatial 3D/4D/8D/16D, immersif, binaural, ambisonics, réverb, Haas, crossfeed, widening, basses, compresseur, loudness, limiteur, adaptatif, mode nuit). Les couches tonales / EQ / clarté vocale et les raccourcis `quick_*` sont conservés. | Une seule source de spatialisation, de basses et de dynamique sur le chemin SMART ; pas de double traitement. |
| Le panneau SMART (`SmartImmersivePanel`) garde ses chaînes v0.23/v0.24 et ajoute une section « Identités musicales (v0.25) » ; les diagnostics v0.25 sont dans `AtmosphereDiagnostics` (section technique) et dans le JSON `smartV025*` de `PlasmaScreen`. | UI actuelle conservée, contrôle des contrats UI existants. |
| Version : `versionCode 32`, `versionName 0.25.0-alpha01`. | Une pré-release = un versionCode de plus. |

## 4. Fichiers ajoutés / modifiés

| Fichier | Rôle |
|---|---|
| `core/stage/FocusEngineV025.kt` | Estimation de l'élément de focus (7 classes), niveaux 1/2, niveau 3 non implémenté. |
| `core/stage/BassIntelligenceV025.kt` | Évaluation des basses commune aux 3 modes, verrou « basses chargées », gains bornés ±1,5 dB. |
| `core/stage/MusicSpatialStageV025.kt` | Étage audio : split M/S 3 bandes, largeur par bande, focus equal-power global ou bande > 2,5 kHz, basses (mid seul), réflexions précoces, air, distance, réverb partagée, garde audio (RMS, crête, largeur, excès de crête). |
| `core/stage/SmartSpatialDirectorV025.kt` | Directives, moments, directeurs par identité, système complet (`SmartSpatialSystemV025`). |
| `core/stage/AudioQualityGuardianV025.kt` | Gardien qualité (thread de contrôle) : veto dur + maintien 900 ms, drapeaux souples (focus / largeur / basses), true-peak estimé (Hermite ×4). |
| `core/engine/EngineCore.kt` | Étape « 2b » (`musicStage.process`), `setMusicSpatial`, télémétrie, `clear()` dans `silenceStageForBypass`. |
| `core/smart/SmartEngine.kt` | Drapeau `enableSpatialV025`, `spatialSystem`, `spatialDirective`, `spatialTelemetry`. |
| `core/engine/AutomationStack.kt` | `stripForV025` / `strippedTypesForV025`. |
| `service/EngineHub.kt` | Branche v0.25 de `tick()`, `legacyAddedSoundBuses = false`, `updateV025Diagnostics`. |
| `core/atmosphere/AtmosphereDiagnostics.kt`, `ui/SmartImmersivePanel.kt`, `ui/PlasmaScreen.kt` | Champs de diagnostic, section « Identités musicales (v0.25) », clés JSON. |

## 5. Risques et limites (déclarés)

1. **Pas de séparation de sources** : le Focus Engine estime des priorités (voix, mélodie, instruments, batterie, basses, ambiances) à partir des métriques existantes ; le niveau 3 (séparation) reste une **étude**, non intégré. Le niveau 2 ne cible qu'une **bande > 2,5 kHz**, jamais un instrument.
2. **Split à un pôle** (180 Hz et 2,5 kHz) : les bandes sont douces (6 dB/octave). Un ton de 60 Hz laisse ~31 % d'amplitude de résidu en quadrature au-dessus du split ; mesuré : focus maximal sur une basse seule à 60 Hz → équilibre déplacé de **−0,14 dB** (limite testée < 0,25 dB), side 60 Hz extrême (L = −R) avec largeur +1 et sphérique 1 → **+0,6 dB**. La bande basse (mid) n'est jamais panoramisée, l'equal-power ne touche pas l'énergie totale, et aucun side de basse n'est créé à partir d'un mid centré.
3. **Largeur extrême** : jusqu'à ×1,7 sur le side aigu à largeur +1 (×2,2 avec sphérique 1), atténué par la compensation de mid (mid ×0,89 à ×0,93) et par le gardien de largeur (énergie latérale > 38 % → réduction).
4. **Réverbération et réflexions** : ce sont des effets sur le signal musical (wet ≤ 0,20, jamais une source ajoutée), donc dans le périmètre « traitement de la musique » ; la réverbération partagée est celle de `ReverbUnit` (8 combs + 4 allpass par canal).
5. **Garde-fous** : l'étage audio borne la crête (cible 0,985 FS, plafond dur 0,999) et le niveau (rider RMS 0,80–1,25). Le gardien de contrôle peut imposer un traitement neutre 900 ms (violation dure) ou 500 ms (3 ticks souples consécutifs).
6. **Mesures** : banc JVM hors ligne sur VM cloud partagée (pas un Pixel 6a, pas Android 16, pas de temps réel dur) ; true-peak estimé (Hermite ×4), sous-estimé d'environ 1 dB à fs/4 ; **aucune écoute humaine**.
7. **Publication** : la création de PR a échoué en v0.24 (HTTP 403, jeton sans `pull_requests: write`) ; même méthode appliquée (merge `--no-ff`, tag, pré-release).

## 6. Vérifications dues à la publication

- `./gradlew --offline --no-daemon testDebugUnitTest` : voir [TEST_REPORT_V025.md](TEST_REPORT_V025.md).
- `./gradlew --offline --no-daemon assembleRelease` : APK Release signé, vérifié (`apksigner`, `aapt2`, `sha256sum`).
- `GITHUB_TOKEN=$GH_TOKEN python3 scripts/check_readme_release.py --apk-file app/build/outputs/apk/release/app-release.apk` après publication.
