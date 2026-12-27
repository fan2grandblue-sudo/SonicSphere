# Audit initial — Sonic Sphere v0.10.0-alpha01

**Date :** 27 décembre 2026 · **Point de départ :** `v0.9.0-alpha01` (`2986f6b`, arbre identique
à `7acb38f`) · **Branche de travail :** `v0.10.0-alpha01` · **Périmètre :** code réel, documents,
release publiée, dépendances. Aucun rapport antérieur n'est pris comme preuve sans revérification.

## 1. État vérifié du dépôt et de la release v0.9.0-alpha01

| Élément | Constat du 27/12/2026 |
|---|---|
| Branche locale | `v0.9.0-alpha01` sur `7acb38f` (branche de travail, non poussée sur `main`) ; `ops_tmp/` non suivi |
| Remote `main` | `4a54f85` : README, CHANGELOG et docs synchronisés avec la release ; **aucun code v0.9** (pas de `ArtisticDirector.kt` ni `CaptureDiagnostics.kt`) |
| Tag / branche publiée | `v0.9.0-alpha01` = `2986f6b11d112e80b962cb607d08cc62582806a5` |
| Release GitHub | `v0.9.0-alpha01`, **pré-release**, publiée le `2026-12-27T05:59:24Z` ; assets : `SonicSphere.apk` (27 740 185 o), `SonicSphere.apk.sha256`, `RELEASE_NOTES_V090.md`, `LISTENING_PROTOCOL_V090.md` |
| Workflow temporaire de publication | absent de `main` (retiré après publication) |
| Derniers workflows | `README Release Check` (main) et `Ops publish v0.9.0-alpha01` : **success** |

## 2. Fonctionnalités : réellement implémentées, partielles, documentées seules

| Domaine | État réel dans le code v0.9 | Classement | Écart pour la mission v0.10 |
|---|---|---|---|
| Capture externe + diagnostic 9 étapes | `CaptureDiagnostics.kt`, `PlaybackMonitor.kt`, `CaptureController.kt`, `EngineHub`, `AudioService`, UI Outils/Appareils/Diagnostic, 11 tests | **Implémenté, JVM** — aucun test appareil | Aucun code à refaire ; documenter le remplacement audio |
| Remplacement du son original | Aucune API publique ne le permet ; capture = copie additive | **Documenté** (`EXTERNAL_AUDIO_COMPATIBILITY_V073.md`, `ANDROID_AUDIO_CAPTURE_RESEARCH_V073.md`) | Besoin d'un document v0.10 avec tableau solutions / limites |
| Lecteur local | Media3 ExoPlayer 1.9.5 + MediaSession, `PcmDspStage` → `EngineCore`, import SAF sans copie, file, aléa, Répétition, pochettes, reprise, gestion d'erreurs, service premier plan, notification, écouteurs | **Implémenté** (validé sur émulateur en v0.5, **pas sur Pixel 6a**) | Manquait l'accès direct aux modes/réglages depuis le lecteur → ajouté en v0.10 |
| Architecture DSP unifiée | Joueur : `PcmDspStage` → `EngineCore`. Capture : `EngineHub` → `EngineCore`. Générateur legacy mutuellement exclusif | **Implémenté** | Documenter l'architecture finale |
| IA musicale locale | `AiMusicModel` (point d'extension, `null`), estimation DSP probabiliste (7 atmosphères) ; **aucun modèle ML** | **Partiel** : pas d'hôte asynchrone, ni cache/économie/désactivation/persistance | **Implémenté en v0.10** : `AiAnalysisHost` + préférences `aiEnabled` / `aiEconomyMode` |
| SMART Immersive | `ArtisticDirector` : intention, 9 couches, plafonds, Voice Anchor, lissage, hystérésis, repli | **Implémenté, JVM** | **v0.10** : anticipation de montée, Balanced avec objectif propre (non scalé) |
| Modes / presets | 24 modes préservés (dont Instrumental), 9 presets techniques absents, 42 profils intégrés, presets spatiaux intacts | **Implémenté, testé** | Aucun changement |
| UI SMART | Carte Direction artistique, hypothèses, incertitude, couches, mention IA absente | **Implémenté** | **v0.10** : statut IA explicite, réglages IA, anticipation, texte Balanced corrigé |
| Performance Pixel 6a | Aucune mesure (pas d'appareil) | **Non mesuré** | Documenter explicitement (`PERFORMANCE_V010.md`) |
| Tests instrumentés | Aucun dossier `androidTest` | **Absent** | Non exécutables ici ; limites déclarées |

## 3. Dépendances et compatibilité

Versions **inchangées** par rapport à v0.9 (aucune dépendance ajoutée, aucune requête réseau dans
l'application) :

| Dépendance | Version | Licence | Rôle | Remarque |
|---|---|---|---|---|
| AGP / Kotlin / plugin Compose | 8.6.1 / 2.0.21 / 2.0.21 | Apache-2.0 | Build | Compatible JDK 17 ; build hors ligne non disponible après restauration du cache → build en ligne utilisé |
| `androidx.media3:media3-exoplayer` / `media3-session` | 1.9.5 | Apache-2.0 | Décodage, session, notification | Projet AndroidX Media maintenu ; pas de mise à jour de version dans cette alpha |
| Compose BOM / Material3 | 2024.10.01 | Apache-2.0 | UI | Inchangé |
| activity-compose / core-ktx / lifecycle / coroutines | 1.9.3 / 1.15.0 / 2.8.7 / 1.9.0 | Apache-2.0 | UI, cycle de vie, tâches | Inchangé |
| JUnit / org.json | 4.13.2 / 20240303 | EPL-1.0 (test) / JSON (test) | Tests JVM uniquement | Non embarqués dans l'APK |

**Android 16 (API 36)** : `compileSdk = 35`, `targetSdk = 35`, `minSdk = 29`. Aucun test sur
Android 16 ni sur Pixel 6a n'a été exécuté : **la compatibilité Android 16 n'est pas déclarée
vérifiée**. Permissions : aucune modification (pas d'`INTERNET`, pas de Notification Listener ni
Usage Access).

## 4. Régressions constatées depuis v0.8

Aucune régression connue : les 415 tests v0.9 restent verts après les changements v0.10
(**429 tests, 0 échec**). Les 9 presets techniques restent absents et les 24 modes préservés.

## 5. Plan d'implémentation v0.10 (réalisé)

1. Hôte IA local asynchrone, explicite, désactivable, avec économie de ressources et cache —
   **sans modèle embarqué** (aucun candidat ne satisfait taille/licence/pertinence).
2. Directeur artistique : anticipation bornée des montées ; objectif propre de Balanced (fidélité,
   naturel, stéréo stable) au lieu d'un simple facteur d'Immersive.
3. Lecteur : accès direct « Modes & son » depuis le panneau Musique locale.
4. Documentation : audit, architecture IA, licences, architecture audio, remplacement audio,
   directeur artistique, performance, tests, écoute, notes de version.
5. Validation JVM, lint, builds Debug/Release, vérification APK, publication alpha et README.
