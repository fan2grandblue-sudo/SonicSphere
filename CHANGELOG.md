# Changelog

Toutes les modifications notables de Sonic Sphere sont documentées dans ce fichier.
Format inspiré de [Keep a Changelog](https://keepachangelog.com/fr/1.1.0/) ; versions selon [SemVer](https://semver.org/lang/fr/).

## [0.20.0-alpha01] - 2026-12-28

Pré-release de test GitHub (`v0.20.0-alpha01`, versionCode 27). **Aucune écoute réelle, aucune validation Pixel 6a / Android 16.** Correctif majeur de la mission SMART Immersive 2.0 après audit de la v0.19.

### Modifié — Interface SMART Immersive 2.0 (Compose + WebView)
- Section **SMART IMMERSIVE 2.0** en haut de l'écran SMART, **3 grandes cartes** DIRECTOR / CINEMATIC / DREAMSCAPE avec les descriptions imposées au caractère près, badge d'état et état sélectionné.
- **Séparation stricte** : style sélectionné ≠ SMART activé ≠ moteur actif ≠ style réellement appliqué. Choisir un style ne l'active jamais ; badge « EN ATTENTE » et « Sélectionné — transition progressive en cours » pendant un changement de style.
- **Bouton d'activation explicite** ACTIVER / DÉSACTIVER SMART IMMERSIVE et bannière honnête (arrêté, actif sans ambiance, NO_OP, analyse en cours).
- **Correctif WebView** : `IMMERSIVE2_STYLES` déclaré avant usage (le panneau n'était jamais créé en v0.19 à cause d'un `TypeError`) et routage du clic `smartImmersive` ajouté.

### Modifié — Audio SMART Immersive 2.0
- 12 textures procédurales **non tonales** (bruit filtré, formants, modulations lentes ; aucun oscillateur ni accord fixe), normalisation RMS automatique (0,82), **7 nouveaux événements** non tonaux (10 au total), synchronisés et rares (cooldown 8–10 s), centrés.
- **Ambiance réellement rendue** : télémétrie réelle (bus RMS, ducking, crête, limiteur, textures et événements rendus), diagnostics hors temps réel, NO_OP possible sans revendication d'ajout.
- **Musique prioritaire** : lit mixé **avant** le limiteur dans les deux chemins ; plafond RMS relatif 0,35 / 0,45 / 0,50 ; ducking borné 0,8 / 1,2 / 1,5 dB ; headroom pré-limiteur 0,955 qui réduit le lit (jamais la musique) ; limiteur en protection (≤ 0,7 % des blocs mesurés, 0 % sur 14/15 cas).
- **Réverbération subtile symétrique** : double banque FDN 4 lignes gauche/droite (remplace la banque unique dégénérée, biais gauche −4,63 dB), wet 0,16 CINEMATIC / 0,26 DREAMSCAPE, 0 DIRECTOR.
- **Pas de biais oreille droite** : largeur CINEMATIC ramenée de 10 % à +5 % ; DREAMSCAPE en rotation d'énergie conservée ±0,18 rad à 0,045 Hz (cycle 22,2 s ; plein cycle < 0,05 dB, extrait partiel ≤ 2,18 dB).
- **Transitions sans coupure** : fondu de style progressif ; désactivation immédiate du lit (silence numérique au bloc suivant), relâchement du ducking en 220 ms, fondu du caractère source 100–120 ms.
- **Repli legacy** (appelants sans style) : plafond RMS dérivé du plafond de lit et ducking générique borné 1,2 dB ; préserve la hiérarchie DIRECTOR < CINEMATIC < DREAMSCAPE des tests v0.18.

### Ajouté — Tests, mesures, documentation
- Tests JVM : 531 tests, 0 échec (dont `V020ImmersiveAudioTest` 7, `V020UiContractTest` 7, `V020AbComparisonTest` 1, `V019SmartImmersiveTest` 15, suite v0.18 conservée).
- Tests instrumentés Android réels sur émulateur API 35 : `SmartImmersivePanelUiTest` 8/8, `ImmersiveWebViewInstrumentedTest` 1/1, `EngineHubImmersiveInstrumentedTest` 1/1.
- Captures réelles `docs/screenshots/v020/` ; banc A/B hors temps réel 20 lignes CSV `docs/measurements/v020/ab_measurements.csv`.
- `lintDebug` : 0 erreur, 19 avertissements ; APK Release signé v2, `arm64-v8a`, 144 223 919 octets, SHA-256 `0b24abdf1e4366d8478e2e17adc1d2cc7b4b998b0d515a93dee51a9f428fce66`.
- Documentation : `docs/AUDIT_V020_CORRECTIVE.md`, `AUDIO_PIPELINE_V020.md`, `AB_COMPARISONS_V020.md`, `UI_VALIDATION_V020.md`, `TEST_REPORT_V020.md`, `TEST_PROTOCOL_V020.md`, `OPEN_SOURCE_V020.md`, `RELEASE_NOTES_V020.md`, `releases/v0.20.0-alpha01.md`.
- Aucune nouvelle dépendance audio ; dépendances de test Compose UI uniquement (`androidTestImplementation` / `debugImplementation`).

### Non fait / limites
- Aucune écoute humaine ni test Pixel 6a / Android 16 physique (émulateur API 35 uniquement pour les tests instrumentés) ; pas de mesure CPU/RAM/batterie/latence ; tests instrumentés non rejoués après le dernier micro-ajustement audio de repli legacy ; workflows GitHub vérifiés après push ; pas de release stable.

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
