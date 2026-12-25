# Changelog

Toutes les modifications notables de Sonic Sphere sont documentées dans ce fichier.
Format inspiré de [Keep a Changelog](https://keepachangelog.com/fr/1.1.0/) ; versions selon [SemVer](https://semver.org/lang/fr/).

## [0.1.0-alpha01] - 2026-12-25

**Alpha non validée sur appareil.** Compile et testée en JVM : **135 tests unitaires, 135 réussis, 0 échec, 0 ignoré** ; lint 0 erreur (11 avertissements en local, 12 sur le runner CI) ; APK debug généré (voir `docs/SESSION_HANDOFF.md` pour les résultats d'exécution réels et le chemin de l'APK) ; aucun test sur téléphone ou émulateur Android n'a été réalisé. Numéro conservé : la revue de stabilisation n'ajoute aucune fonctionnalité (corrections et simplifications seulement). **Publiée le 25/12/2026** : dépôt GitHub public, CI verte et pré-release de test (voir la section Publication ci-dessous).

### Ajouté

- **Moteur DSP Kotlin** (`core/dsp`, `core/spatial`, `core/engine`) : filtres biquad RBJ, EQ graphique 10 bandes, tone stack 8 biquads, Bass Enhancement (shelf 90 Hz + harmoniques), compresseur à knee doux, limiteur à préécoute 64 échantillons, Loudness Balance borné, Adaptive Dynamics, réverbe 8 combs / 4 allpass, Haas, crossfeed casque, élargisseur mid/side avec graves mono et protection de corrélation.
- **Spatial** : panneur binaural « HRTF-lite » (ITD ≤ 0,68 ms, ombre de tête, absorption dans l'air, élévation), trajectoires 4D/8D/16D, Ambisonics du premier ordre (W/X/Y, ACN/SN3D, rotation, décodage binaural ou stéréo), profil Immersive 360 (Atmos-inspired, non certifié Dolby).
- **21 types de couches** combinables librement, **27 modes statiques** (Original/Bypass, 3D, 4D, 8D, 16D, Immersive 360, Binaural, Ambisonics, EQ, Bass, Treble, Vocal, Dialogue, Compressor, Limiter, Loudness, Crossfeed, Widening, Reverb, Concert, Cinema, Ambient, Focus, Night, Headphone Adapt, Adaptive, Custom).
- **Détecteur de conflits** : 11 familles de règles (cumul spatial, doublons, réverbe forte, risque de phase/mono, compression cumulée, gain cumulé, risque de saturation des basses, conflit Ambisonics, trajectoires concurrentes) avec corrections proposées à la demande.
- **MIX** : moteur d'automatisation par scènes (4 scènes par défaut), 4 tempos, courbes de transition, intensités min/max, imprévisibilité, transitions autorisées/interdites, pause, verrouillage, retour manuel, historique.
- **SMART** : analyseur local (FFT 4096, hop 2048) publiant RMS, crête, dynamique, bandes, centroïde, flux, transitoires, tempo estimé, silence, modulation syllabique, heuristique de voix, clipping, signal faible ; moteur de décision pondéré avec hystérésis, anti-oscillation, confiance, explications, verrouillage et catégories désactivables.
- **Profils** : format JSON versionné v1 (migration v0), validation stricte (bornes, types, tailles), favoris, création, duplication, renommage, suppression (profils intégrés protégés), import/export.
- **Couche Android** : `EngineHub` (état `StateFlow`, thread de contrôle 20 Hz, thread audio), `AudioService` (service de premier plan `mediaPlayback|mediaProjection`, notification avec actions), sources internes (synthé de démo 120 BPM, sinusoïde de test, WAV PCM/flottant avec rééchantillonnage), surveillance des sorties (`AudioDeviceCallback`), capture externe `AudioPlaybackCapture` (bêta), focus audio.
- **Overlay flottant** : permission `SYSTEM_ALERT_WINDOW`, bulle compacte / panneau étendu, position et repli mémorisés, bypass, MIX/SMART, favoris, intensité globale, ouverture de l'application.
- **Widgets** : compact (`SonicWidgetProvider`) et étendu (`SonicWidgetWideProvider`) en `RemoteViews`, actions directes, rafraîchissement différé et limité.
- **Interface Compose** : 8 écrans (Accueil, Modes, MIX, SMART, Profils, Visuel, Réglages, Diagnostic), thème graphite/bleu électrique/violet/cyan, visualiseur Canvas relié au moteur.
- **Documentation** : README, architecture, moteur DSP, spatial, MIX, SMART, compatibilité Android, overlay/widget, tests, build, audit open source, feuille de route, passation de session.
- **CI** : workflow GitHub Actions (tests, lint, APK debug, artefact, liste des dépendances).
- **Scripts** : `scripts/create_github_repo.sh`, `scripts/push_to_github.sh`, `scripts/build_and_test.sh`.

### Corrigé (revue de code du 25/12/2026)

- **Couche Android (jamais exécutée)** : risques de crash retirés — `startForegroundService()` toujours suivi de `startForeground()` ou `stopSelf()` (consentement de capture manquant, action inconnue, refus de `startForeground()`), démarrage des services de capture et d'overlay protégé par `try/catch`, erreur de `EngineCore.render()` traitée sur le thread audio, import WAV borné en mémoire (48 Mo et 6 M trames décodées, ≈ 125 s à 48 kHz) pour éviter les `OutOfMemoryError`, `ExternalCapture` ne mélange plus deux sessions, historiques MIX/SMART lus par l'UI sous verrou (risque de `ConcurrentModificationException`), état `overlayEnabled` synchronisé (démarrage, échec, fermeture, destruction), `scheduleAtFixedRate` remplacé par `scheduleWithFixedDelay`.
- **Cohérence d'état** : la source WAV et l'overlay ne sont plus restaurés silencieusement après un redémarrage du processus ; quitter la capture externe ou charger un WAV arrête la capture ; la décision SMART est effacée quand SMART s'arrête ; MIX et SMART repartent de la configuration réellement portée par le hub (`mixConfig`/`smartConfig` dans `HubState`) ; un profil appliqué n'affiche plus deux messages ; le visualiseur ne tourne plus en pause, en bypass ni hors écran.

### Simplifié (revue de code du 25/12/2026)

- `EngineHub` : code mort retiré (`lastMixSig`, `lastDecision`, `lastAnalyzerRms`, `lastTransientSeen`, `wavSource`, `wavData`, `KEY_STATE`, `shutdown()`, `clearMessage()`, `isSpatialDemo`), `play()`/`pausePlayback()`/`togglePlay()` factorisés, branche dupliquée de `applyProfile()` fusionnée, rafraîchissement des widgets limité aux vrais changements d'état, `onServiceDestroyed()` ne bloque plus le thread principal, `automation` en `@Volatile` (lu par le thread audio).
- `AudioService` : `ensureForeground()` simplifié, `onTaskRemoved` vide retiré, tests de version inutiles retirés (minSdk 29), canal de notification sans condition de version.
- Écrans Compose : visualiseur limité à l'écran visible et à la lecture réelle, Diagnostic sans double boucle de rafraîchissement, historique MIX/SMART en une seule boucle, `LayerEditor` sans paramètre `editable` constant, icônes AutoMirrored (0 avertissement de compilation).
- Overlay, capture, ressources : préférence d'opacité morte retirée, double sauvegarde de position retirée, `ExternalCapture.describeAvailability` en double retiré, 4 couleurs et 1 chaîne inutilisées retirées.

### Publication (25/12/2026)

- Dépôt GitHub public : [fan2grandblue-sudo/SonicSphere](https://github.com/fan2grandblue-sudo/SonicSphere) (branche par défaut `main`, licence Apache-2.0).
- CI `Android CI` exécutée sur `main` et **verte** : run [`51848391495`](https://github.com/fan2grandblue-sudo/SonicSphere/actions/runs/51848391495) (commit `bccc8df`, 135 tests / 135 réussis, lint 0 erreur / 12 avertissements, APK debug en artefact). Premier essai en échec sur `android-actions/setup-android@v3` (acceptation des licences SDK) ; corrigé en utilisant le `sdkmanager` préinstallé du runner (`ci: installe le SDK Android avec le sdkmanager du runner`).
- Tag annoté `v0.1.0-alpha01` et [pré-release](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.1.0-alpha01) (`prerelease = true`) : APK debug de test [`sonic-sphere-0.1.0-alpha01-debug-test.apk`](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/v0.1.0-alpha01/sonic-sphere-0.1.0-alpha01-debug-test.apk), 25 426 489 octets, SHA-256 `d6de8ae702cbacd46a87ea6eae68af07c78d45d21b04b95f4e4a71c5e14bdee3`, non destiné à la distribution finale.

### Connu / non validé

- Aucune exécution sur appareil Android réel ni émulateur : audio, service, overlay, widgets et écrans ne sont pas validés à l'exécution, y compris après la revue de code (corrections compilées et testées en JVM seulement).
- Latence, consommation CPU et mémoire réelles sur téléphone non mesurées.
- La capture externe reste expérimentale : écho/retard possibles avec le son original, applications sources non capturables, DRM non vérifié.
- Publication GitHub faite le 25/12/2026 : dépôt public, CI verte, tag et pré-release de test avec l'APK debug (voir la section Publication ci-dessus et `docs/SESSION_HANDOFF.md`). La release finale reste conditionnée à la validation sur appareil.
- Pas de jeu HRTF mesuré (SOFA) : modèle binaural générique.
