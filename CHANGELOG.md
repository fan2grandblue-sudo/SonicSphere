# Changelog

Toutes les modifications notables de Sonic Sphere sont documentées dans ce fichier.
Format inspiré de [Keep a Changelog](https://keepachangelog.com/fr/1.1.0/) ; versions selon [SemVer](https://semver.org/lang/fr/).

## [0.1.0-alpha01] - 2026-12-25

**Alpha non validée sur appareil.** Compile et testée en JVM : **135 tests unitaires, 135 réussis, 0 échec, 0 ignoré** ; lint 0 erreur (21 avertissements) ; APK debug généré (voir `docs/SESSION_HANDOFF.md` pour les résultats d'exécution réels et le chemin de l'APK) ; aucun test sur téléphone ou émulateur Android n'a été réalisé.

### Ajouté

- **Moteur DSP Kotlin** (`core/dsp`, `core/spatial`, `core/engine`) : filtres biquad RBJ, EQ graphique 10 bandes, tone stack 8 biquads, Bass Enhancement (shelf 90 Hz + harmoniques), compresseur à knee doux, limiteur à préécoute 64 échantillons, Loudness Balance borné, Adaptive Dynamics, réverbe 8 combs / 4 allpass, Haas, crossfeed casque, élargisseur mid/side avec graves mono et protection de corrélation.
- **Spatial** : panneur binaural « HRTF-lite » (ITD ≤ 0,68 ms, ombre de tête, absorption dans l'air, élévation), trajectoires 4D/8D/16D, Ambisonics du premier ordre (W/X/Y, ACN/SN3D, rotation, décodage binaural ou stéréo), profil Immersive 360 (Atmos-inspired, non certifié Dolby).
- **21 types de couches** combinables librement, **27 modes statiques** (Original/Bypass, 3D, 4D, 8D, 16D, Immersive 360, Binaural, Ambisonics, EQ, Bass, Treble, Vocal, Dialogue, Compressor, Limiter, Loudness, Crossfeed, Widening, Reverb, Concert, Cinema, Ambient, Focus, Night, Headphone Adapt, Adaptive, Custom).
- **Détecteur de conflits** : 11 familles de règles (cumul spatial, doublons, réverbe forte, risque de phase/mono, compression cumulée, gain cumulé, risque de saturation des basses, conflit Ambisonics, trajectoires concurrentes) avec corrections proposées à la demande.
- **MIX** : moteur d'automatisation par scènes (4 scènes par défaut), 4 tempos, courbes de transition, intensités min/max, imprévisibilité, transitions autorisées/interdites, pause, verrouillage, retour manuel, historique.
- **SMART** : analyseur local (FFT 4096, hop 2048) publiant RMS, crête, dynamique, bandes, centroïde, flux, transitoires, tempo estimé, silence, modulation syllabique, heuristique de voix, clipping, signal faible ; moteur de décision pondéré avec hystérésis, anti-oscillation, confiance, explications, verrouillage et catégories désactivables.
- **Profils** : format JSON versionné v1 (migration v0), validation stricte (bornes, types, tailles), favoris, création, duplication, renommage, suppression (profils intégrés protégés), import/export.
- **Couche Android** : `EngineHub` (état `StateFlow`, thread de contrôle 20 Hz, thread audio), `AudioService` (service de premier plan `mediaPlayback|mediaProjection`, notification avec actions), sources internes (synthé de démo 120 BPM, sinusoïde de test, WAV PCM/flottant avec rééchantillonnage), surveillance des sorties (`AudioDeviceCallback`), capture externe `AudioPlaybackCapture` (bêta), focus audio.
- **Overlay flottant** : permission `SYSTEM_ALERT_WINDOW`, bulle compacte / panneau étendu, déplacement mémorisé, opacité, bypass, MIX/SMART, favoris, intensité globale, ouverture de l'application.
- **Widgets** : compact (`SonicWidgetProvider`) et étendu (`SonicWidgetWideProvider`) en `RemoteViews`, actions directes, rafraîchissement immédiat limité.
- **Interface Compose** : 8 écrans (Accueil, Modes, MIX, SMART, Profils, Visuel, Réglages, Diagnostic), thème graphite/bleu électrique/violet/cyan, visualiseur Canvas relié au moteur.
- **Documentation** : README, architecture, moteur DSP, spatial, MIX, SMART, compatibilité Android, overlay/widget, tests, build, audit open source, feuille de route, passation de session.
- **CI** : workflow GitHub Actions (tests, lint, APK debug, artefact, liste des dépendances).
- **Scripts** : `scripts/create_github_repo.sh`, `scripts/push_to_github.sh`, `scripts/build_and_test.sh`.

### Connu / non validé

- Aucune exécution sur appareil Android réel ni émulateur : audio, service, overlay, widgets et écrans ne sont pas validés à l'exécution.
- Latence, consommation CPU et mémoire réelles sur téléphone non mesurées.
- La capture externe reste expérimentale : écho/retard possibles avec le son original, applications sources non capturables, DRM non vérifié.
- Le dépôt GitHub n'a pas pu être créé dans l'environnement de développement (aucune autorisation GitHub disponible) ; voir `docs/SESSION_HANDOFF.md`.
- Pas de jeu HRTF mesuré (SOFA) : modèle binaural générique.
