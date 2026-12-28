# Changelog

Toutes les modifications notables de Sonic Sphere sont documentées dans ce fichier.
Format inspiré de [Keep a Changelog](https://keepachangelog.com/fr/1.1.0/) ; versions selon [SemVer](https://semver.org/lang/fr/).

## [0.19.0-alpha01] - 2026-12-28

Pré-release de test GitHub (`v0.19.0-alpha01`, versionCode 26). **Aucune écoute réelle, aucune validation Pixel 6a / Android 16.**

### Ajouté — SMART Immersive 2.0
- Carte **« SMART Immersive 2.0 — Direction sonore »** en haut de l'écran SMART avec trois boutons visibles **DIRECTOR / CINEMATIC / DREAMSCAPE**, descriptions, badges d'état réel et détail de décision ; ancienne carte de styles supprimée.
- Un clic sur un style active SMART Immersive, démarre SMART si besoin, persiste le choix et l'applique progressivement.
- Statuts explicites : « Analyse en cours… », « Direction sonore appliquée », « Mode local de secours utilisé », « Aucun enrichissement nécessaire ».
- `SmartImmersiveSystem.kt` : `LocalMusicAnalyzer` (niveau 1 DSP), fusion optionnelle CLAP2-M/emotion42 (niveau 2), `SoundDirectionEngine` (niveau 3 : décisions complètes, NO_OP, hystérésis, Voice Anchor, cooldowns 8–10 s, anti-répétition), lissage par style, arrêt immédiat silence/saturation/invalide.
- **Repli local obligatoire** quand SMART Immersive est activé sans prédiction IA avancée : plus de silence dû à l'absence de modèle ; sans activation, prévisualisation modèle seul conservée.
- Détection d'événements musicaux : INTRO, VERSE, CHORUS, BUILD, BREAK, DROP, BRIDGE, OUTRO, TRANSITION, SILENCE, RESUME, PHRASE_END, TRACK_START ; événements d'ambiance uniquement liés à la musique.
- Bibliothèque **100 % procédurale originale** étendue à **12 textures** et **10 événements** (Apache-2.0), catégorisés, avec métadonnées licence/provenance/tags ; palettes dédiées par style.
- Rendus distincts : DIRECTOR 10 % FS / 1 texture / sec / NO_OP si morceau riche ; CINEMATIC 22 % / 2 textures / cordes, cuivres, tension, impacts / espace court 0,21 s ; DREAMSCAPE 27 % / 3 textures / cristaux, chœur éthéré, souffle / espace long 0,43 s + mouvement panoramique 0,045 Hz à énergie symétrique.
- Événements : impact doux, montée cinématographique, riser, marque cinématographique, pluie de cristaux, balayage onirique, éclosion organique + 3 historiques ; enveloppes sans clic, centrage, traîne nulle.
- Plafond de style lissé, limiteur doux, garde-fou 0,985 FS inchangé ; biais L/R plein cycle des lits −0,006 / −0,114 / +0,086 dB.

### Tests et mesures
- **516 tests JVM, 0 échec** : 500 antérieurs + `V019SmartImmersiveTest` (15) + `V019AbComparisonTest` (1).
- Lits (musique 0,85 FS) : DIRECTOR −38,7 dBFS RMS, CINEMATIC −24,1, DREAMSCAPE −27,2 ; pics musique + lit 0,811 / 0,831 / 0,917 FS.
- Banc A/B : 5 extraits synthétiques originaux, 15 rendus, sorties brute et égalisée RMS ; CSV `app/build/reports/v019_ab/ab_measurements.csv`.
- APK Release signé v2, `com.sonicsphere`, versionCode 26, versionName `0.19.0-alpha01`, minSdk 29, targetSdk 35, arm64-v8a, **144 171 179 octets**, SHA-256 `2980e8ad338be3321c47ad6b5a04950b0ac235084712e7554a17820fdc220d3b`.

### Documentation
- `docs/AUDIT_V019.md`, `docs/RELEASE_NOTES_V019.md`, `docs/OPEN_SOURCE_V019.md`, `docs/SOUND_LIBRARY_V019.md`, `docs/AB_COMPARISONS_V019.md`, `docs/TEST_REPORT_V019.md`, `docs/TEST_PROTOCOL_V019.md`, `docs/releases/v0.19.0-alpha01.md` ; README, CHANGELOG et section « Installer sur Android » synchronisés.

### Limites
- Aucune écoute réelle ni validation Pixel 6a / Android 16 ; CPU/RAM/batterie/latence non mesurés ; pas de tests instrumentés Android v0.19 ; `lintDebug` non relancé.
- Pas de détection d'accords, tonalité ou instruments ; sections/événements heuristiques ; repli local heuristique non émotionnel.
- Aucun son, modèle ou code tiers ajouté (voir `docs/OPEN_SOURCE_V019.md`).

## [0.16.0-alpha01] - 2026-12-27
