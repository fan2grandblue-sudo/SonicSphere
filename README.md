# Sonic Sphere

## ⬇️ [**TÉLÉCHARGER SONIC SPHERE**](https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest/download/SonicSphere.apk)

[![Dernière version](https://img.shields.io/github/v/release/fan2grandblue-sudo/SonicSphere?label=version&color=38bdf8)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest)
[![Android CI](https://github.com/fan2grandblue-sudo/SonicSphere/actions/workflows/android-ci.yml/badge.svg?branch=main)](https://github.com/fan2grandblue-sudo/SonicSphere/actions/workflows/android-ci.yml)

**Téléchargement direct (APK Release signé) :**  
👉 **[https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest/download/SonicSphere.apk](https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest/download/SonicSphere.apk)** 👈

APK **Release signé** (schéma v2, non debuggable) · Android 10 à 15 (API 29–35) · `27 124 937` octets · paquet `com.sonicsphere` · version **`0.5.0-alpha01`** (versionCode 5)  
SHA-256 : `79b49781a320d2c1597c3a54415045363f3ed995e80eda491a7c8288de20d03f` (fichier `SonicSphere.apk.sha256` joint à la release)

**Sonic Sphere** est une application Android d'amélioration et de spatialisation audio : un **moteur DSP réel** en Kotlin (22 blocs, 29 modes, MIX, SMART, Auto EQ), un **lecteur de musique local** (import sans copie, file d'attente, lecture en arrière-plan avec MediaSession et notification, A/B fiable, SMART sur PCM réel), un **Studio** (égaliseur 10 bandes, Bass Engine, Clarté, comparaison A/B), **10 profils audio**, le **Sonic Core** et **6 visualiseurs**, un **Head Tracking honnête** (capteurs du téléphone = approximation, natif/caméra non disponibles), un overlay flottant et deux widgets. Traitement **100 % local** : aucune permission `INTERNET`.

**Dépôt :** [github.com/fan2grandblue-sudo/SonicSphere](https://github.com/fan2grandblue-sudo/SonicSphere) · **Release :** [v0.5.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest) · **Toutes les releases :** [Releases](https://github.com/fan2grandblue-sudo/SonicSphere/releases) (les anciennes versions sont conservées).

## Installer sur Android

1. Touchez **[TÉLÉCHARGER SONIC SPHERE](https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest/download/SonicSphere.apk)** : le téléchargement de `SonicSphere.apk` démarre directement.
2. Ouvrez le fichier téléchargé. Si Android le demande, autorisez l'installation depuis cette source.
3. Touchez **Installer**, puis ouvrez **Sonic Sphere**.
4. Au premier lancement, suivez le tutoriel, puis appuyez sur **Play** sur l'écran d'accueil pour lancer la démo interne (aucune permission nécessaire). Pour jouer vos fichiers : appui long sur le logo → **Musique locale (lecteur)** → **Importer** (aucune copie des fichiers).

Mise à jour : installez le nouvel APK par-dessus l'ancien (même clé de signature). Vérification de l'intégrité : `sha256sum SonicSphere.apk` doit égaler `79b49781a320d2c1597c3a54415045363f3ed995e80eda491a7c8288de20d03f`.

## Nouveautés v0.5

- **Vrai lecteur de musique local** : import multi-fichiers par le Storage Access Framework **sans copie** (URI + permission persistable), métadonnées réelles et pochettes, bibliothèque (tri Titre/Artiste/Album/Durée/Récents/Ajoutés, recherche), play/pause/précédent/suivant/seek/progression, répétition (non/fichier/morceau), aléa, file d'attente (ajouter/retirer/vider), persistance de la bibliothèque et de la session. Le tout dans un panneau Compose existant (tiroir Outils → « Musique locale ») et un mini-lecteur injecté sur `home.html` ; **aucune nouvelle page HTML, activité ni fenêtre**.
- **Chaîne audio réelle** : fichier → décodeur Android (**Media3 ExoPlayer 1.5.1**, nouvelle dépendance Apache-2.0) → PCM → `DspAudioProcessor` → `PcmDspStage` (rééchantillonnage sinc 48 taps vers 48 kHz stéréo) → `EngineCore` (tous les effets existants : EQ 5/10 bandes, basses, sub-harmonic, clarté, widener, warmth, 3D/4D/8D/16D/360, MIX, presets, A/B, limiteur) → PCM 16 bits 48 kHz stéréo. Le DSP reste 100 % `EngineCore`.
- **Arrière-plan** : `MusicService` (`MediaSessionService`, `mediaPlayback`), notification média avec actions, MediaSession (écran verrouillé, boutons casque via l'API standard), focus audio, pause au débranchement casque/Bluetooth, `WAKE_LOCK`.
- **A/B fiable** : A = PCM décodé bit-exact **retardé de 64 trames** pour être aligné sur B (avance du limiteur) ; un seul flux, bascule en fondu court (saut max mesuré 0,01 FS) ; mode séparé « A/B égalisé » (RMS apparié, erreur ≤ 0,27 dB, ancien ratio de puissances corrigé en `sqrt`).
- **SMART sur PCM réel** : analyse du PCM pré-DSP (spectre 10 bandes, flux, onsets interpolés au sous-hop, tempo raffiné par cohérence de phase, silence/faible/écrêtage) ; BPM affiché seulement si la confiance ≥ 0,60 ; les réglages manuels ne sont pas écrasés. Mesures : 128,02 / 100,02 / 119,97 / 120,40 BPM sur pistes électronique/basses/large/dynamique, orchestral masqué (confiance 0,27).
- **Performance** : WebView 30 FPS max en lecture, 8 au repos, 0 en arrière-plan ; télémétrie audio 15 Hz en lecture, 0 en arrière-plan ; aucun rendu quand l'état n'a pas changé ; chemin audio sans allocation. Débit JVM : 0,14 % (bypass) à 3,20 % (16D+) d'un cœur.
- **Validation** : **231 tests JVM (0 échec)**, dont 32 nouveaux sur 7 pistes réelles (`RealMusicDspTest`, `MusicDspPipelineTest`, `MusicLibraryTest`, `PlaybackQueueTest`) ; émulateur Android 15 : import SAF, lecture réelle, file, aléa, répétition, A/B, seek, 3D→8D en lecture, notification, lecture en arrière-plan, relance, fichier supprimé géré proprement. Détails : [docs/releases/v0.5.0-alpha01.md](docs/releases/v0.5.0-alpha01.md) · [docs/MUSIC_PLAYER.md](docs/MUSIC_PLAYER.md) · [docs/DSP_MUSIC_VALIDATION_V05.md](docs/DSP_MUSIC_VALIDATION_V05.md) · [docs/OPEN_SOURCE_RESEARCH_V05.md](docs/OPEN_SOURCE_RESEARCH_V05.md).

## Nouveautés v0.4

- **Interface Plasma** : les 7 pages HTML fournies (Accueil orbe, Modes, Studio, Presets, Visualiseur, Paramètres, Widget 4×2) sont intégrées telles quelles dans **un seul WebView** (une seule fenêtre) et fonctionnent **hors-ligne** (Tailwind et polices embarqués, aucune permission `INTERNET`).
- **Contrôles réels** : chaque contrôle pilote le vrai moteur (modes 3D/4D/8D/16D/360, Power, Bass/Clarity/Space, SMART, presets audio, EQ 5 bandes, DSP, A/B, visualiseur, langue/thème/couleurs). Les valeurs codées en dur (124 BPM, 60 FPS, cartes fictives) sont remplacées par l'état et les mesures réelles (spectre, niveaux, onsets, tempo, FPS).
- **Outils** : appui long sur le logo → tiroir « Outils Sonic Sphere » (lecture, widget HTML, anciens écrans Compose : MIX, SMART, Appareils, Diagnostic, Guide…).
- **Moteur** : analyseur de flux toujours actif en lecture (tempo/onsets réels pour tous les modes), nouvelles commandes atomiques, détection casque Bluetooth optionnelle.
- **Preuves DSP** : 8 tests mesurés (`DspProofTest`) + 6 tests de mappage (`PlasmaControlTest`), soit **199 tests JVM**. Détails : [docs/releases/v0.5.0-alpha01.md](docs/releases/v0.5.0-alpha01.md) · [docs/MUSIC_PLAYER.md](docs/MUSIC_PLAYER.md) · [docs/DSP_MUSIC_VALIDATION_V05.md](docs/DSP_MUSIC_VALIDATION_V05.md) · [docs/OPEN_SOURCE_RESEARCH_V05.md](docs/OPEN_SOURCE_RESEARCH_V05.md) · [docs/releases/v0.4.0-alpha01.md](docs/releases/v0.4.0-alpha01.md) · [docs/PLASMA_INTERFACE.md](docs/PLASMA_INTERFACE.md) · [docs/OPEN_SOURCE_RESEARCH_V04.md](docs/OPEN_SOURCE_RESEARCH_V04.md).

## Nouveautés v0.3

- **Sonic Core** : sphère noire liquide qui réagit au flux réellement traité (basses, médiums, aigus, niveau de sortie, sources spatiales). Réagit aux changements de mode/profil, mode détaillé / léger / désactivé, adaptation automatique aux performances.
- **6 visualiseurs** : Sonic Core, Waveform (forme d'onde réelle), Spectrum (48 bandes), Particle Field, Orbital (sources spatiales réelles), Neural. Lecture sans verrou des tampons du moteur : le thread audio n'est jamais bloqué.
- **7 sections** : Accueil, Modes, Studio, Préréglages, Appareils, Visualiseur, Paramètres.
- **Studio** : égaliseur graphique 10 bandes (±9 dB, 7 préréglages), Bass Engine (Boost, Enhancement, Adaptive Bass), Clarté (Voix, Dialogues), comparaison A/B, sauvegarde en profil.
- **10 profils audio** : Music, Cinema, Gaming, Podcast, Classical, Electronic, Rock, Acoustic, Night, Neutral.
- **Head Tracking** : activation, méthode (simulée ou capteurs du téléphone), sensibilité, recentrage, compatibilité. Les capteurs du téléphone sont une **approximation de l'orientation de l'appareil**, pas un suivi de la tête. Le suivi natif (casque compatible) et la caméra ne sont **pas implémentés** et sont affichés comme indisponibles. La caméra n'est jamais ouverte ; le capteur s'arrête en pause.
- **Découvrir Sonic Sphere**, **Guide des fonctionnalités** (14 fiches : nom, description, fonctionnement, utilité, paramètres, compatibilité, limites) et **tutoriel** rejouable.
- **Personnalisation** : 4 couleurs d'accent, visualiseur par défaut, réinitialisation des paramètres (profils conservés).

## Validation de cette version

- **Validation v0.5 (26/12/2026, build final)** : `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease` → **231 tests JVM, 0 échec, 0 ignoré**, lint 0 erreur (14 avertissements bénins), APK Release signé 27 124 937 octets (SHA-256 ci-dessus, signature v2, zipalign OK, non debuggable). **Émulateur Android 15** (audio désactivé) avec APK debug puis APK Release : import SAF de 8 morceaux (MP3/M4A/OGG/FLAC) sans copie, métadonnées réelles, lecture décodée (`c2.android.mp3.decoder`) affichée « DSP : 48000 Hz · 2 canaux · PCM 16 bits », auto-avance dans la file, pause/reprise, précédent/suivant, aléa, répétition file, A/B égalisé, seek, 3D→8D pendant la lecture, BPM réel 119, mini-lecteur sur Home, notification média (id 4102, 3 actions) visible, **lecture en arrière-plan 25 s** (session PLAYING, service au premier plan, ~19 % d'un cœur, 319 Mo RSS), relance avec état restauré, fichier supprimé → erreur journalisée sans crash et passage au morceau suivant. **Non testé faute de Pixel 6a physique** : latence, écoute au casque, batterie réelle, boutons casque/Bluetooth, écran verrouillé, appels. Détails : [docs/releases/v0.5.0-alpha01.md](docs/releases/v0.5.0-alpha01.md).
- **Validation v0.4 (26/12/2026, build final)** : `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease` → **199 tests JVM, 0 échec**, lint 0 erreur (11 avertissements), APK Release signé 21 031 070 octets (SHA-256 ci-dessus, signature v2, zipalign OK). **Émulateur Android 15** (APK debug puis APK Release 0.4.0-alpha01 installé et lancé, 0 crash) : Accueil hors-ligne (`48 KHZ · STANDBY`, `3D Spatial`, `+0.0 dB`, `2 WAVES`), Power ON → lecture réelle et **117 BPM mesuré** (générateur interne), BASS +2 dB → `LOW END +2.0 dB` / `5 WAVES`, PRESET → `Music`, page Modes (état réel `CUSTOM`), Studio (EQ 60 Hz `+1`, Sub-Harmonic Bass `ON`, A/B → `A · ORIGINAL`), Presets (Cinema → `ACTIVE`, `CINEMA`, cartes fictives retirées), Visualiseur (`Harmonic Plasma`, FPS mesuré 7–11 sur émulateur logiciel), Paramètres (Ambre → `AMBER TITANIUM`, English → libellés traduits, retour → Accueil ambre conservé), Widget 4×2 dans le même WebView, tiroir Outils par appui long sur le logo. **Non testé** : appareil physique, Musicolet, casques Bluetooth, latence/CPU réels ; bascule visuelle d'un style du visualiseur non confirmée par capture. Détails : [docs/releases/v0.4.0-alpha01.md](docs/releases/v0.4.0-alpha01.md).
- **Validation v0.3 (conservée)** : **Validation réelle (26/12/2026, build final après correctifs d'audit)** : `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease` → **185 tests JVM, 0 échec**, lint 0 erreur (11 avertissements), APK Release signé 19 379 414 octets (SHA-256 ci-dessus, signature v2, zipalign OK). **Émulateur Android 15** : installation, lancement, 7 onglets, lecture réelle (« Moteur actif »), Studio (EQ 10 bandes réelles, préréglage Basses appliqué → mode CUSTOM, réglages conservés après changement d'onglet et après fermeture/relance), A/B avec Bypass mémorisé/restauré, Modes (Binaural / Headphone 3D appliqué), SMART en lecture réelle (4D Motion, « Musique rythmée », confiance 90 %, ≈117 BPM), écran MIX, visualiseurs Waveform, Spectrum, Particle Field, Orbital et Neural alimentés par le signal réel, Head Tracking par capteurs (capteur de rotation actif à 50 Hz, lacet/tangage réels, recentrage, capteur arrêté en pause), Découvrir, Guide, Diagnostic (API 35, 48 kHz, bloc 256, CPU 1,8 %), réinitialisation (Studio → Plat 0,0 ; empreintes A/B conservées), overlay (activation, panneau, Pause, ✕, position mémorisée, retrait de permission → fermeture propre, 75 s en arrière-plan). Téléchargement anonyme du lien stable, SHA-256 et installation vérifiés après publication.
- **Non testé faute d'appareil physique** : casques filaire/Bluetooth, changements de route, appels et interruptions, latence et consommation réelles, redémarrage du téléphone. Head Tracking natif et caméra : non implémentés (affichés indisponibles). Détails : [docs/releases/v0.3.0-alpha01.md](docs/releases/v0.3.0-alpha01.md).

Détails : [docs/releases/v0.4.0-alpha01.md](docs/releases/v0.4.0-alpha01.md) · [docs/PLASMA_INTERFACE.md](docs/PLASMA_INTERFACE.md) · [docs/OPEN_SOURCE_RESEARCH_V04.md](docs/OPEN_SOURCE_RESEARCH_V04.md) · [docs/releases/v0.3.0-alpha01.md](docs/releases/v0.3.0-alpha01.md) · [docs/FEATURE_AUDIT.md](docs/FEATURE_AUDIT.md) · [docs/SESSION_HANDOFF.md](docs/SESSION_HANDOFF.md) · [CHANGELOG.md](CHANGELOG.md).

## Statut honnête par fonctionnalité

| Fonctionnalité | Statut | Remarque |
|---|---|---|
| Lecteur de musique local (import SAF sans copie, bibliothèque, file, seek, aléa, répétition, persistance) | TESTÉE JVM + ÉMULATEUR | 8 morceaux importés et lus sur émulateur Android 15 ; erreurs de fichier gérées ; pas d'écoute réelle (émulateur sans audio) |
| Chaîne DSP sur musique réelle (décodeur → PCM → EngineCore → 48 kHz stéréo PCM16) | TESTÉE JVM + ÉMULATEUR | 231 tests JVM dont 32 nouveaux et 9 sur 7 pistes réelles mesurées (`docs/DSP_MUSIC_VALIDATION_V05.md`) ; format négocié vérifié sur émulateur |
| Lecture en arrière-plan, MediaSession, notification | TESTÉE SUR ÉMULATEUR | Session PLAYING 25 s après touche Accueil, service au premier plan, notification visible ; écran verrouillé, casque et interruptions non testés (pas de matériel) |
| A/B fiable (A bit-exact aligné 64 trames, mode égalisé séparé) | TESTÉE JVM + ÉMULATEUR | Bascule en flux, saut max 0,01 FS, écart égalisé ≤ 0,27 dB ; bascule A/B et badge « ⚖ » vérifiés sur émulateur |
| SMART sur PCM réel (tempo, confiance, décision) | TESTÉE JVM + ÉMULATEUR | BPM affiché seulement si confiance ≥ 0,60 (119 réel sur émulateur) ; limites d'octave documentées |
| Interface Plasma (7 pages HTML, 1 WebView, hors-ligne) | TESTÉE SUR ÉMULATEUR + JVM | 7 pages chargées et contrôles principaux vérifiés (Accueil, Modes, Studio, Presets, Visualiseur, Paramètres, Widget) ; fluidité sur téléphone non mesurée |
| Traitement de Musicolet / audio système | NON SUPPORTÉ (API publique) | AudioEffect sur session tierce et effet global impossibles ; AudioPlaybackCapture = copie seulement ; voir `docs/OPEN_SOURCE_RESEARCH_V04.md` |
| Moteur DSP (22 blocs, 29 modes, MIX, SMART, Auto EQ) | TERMINÉE ET TESTÉE (JVM) | Tests sur signaux synthétiques dont `DspProofTest` (EQ, basses, clarté, widener, bypass bit-à-bit, non-clipping, 5 modes spatiaux) ; écoute réelle non faite |
| Sonic Core + 5 autres visualiseurs | TESTÉE SUR ÉMULATEUR | Les 6 rendus vus à l'écran avec le signal réel ; fluidité sur téléphone non mesurée |
| Studio (EQ, Bass Engine, Clarté, A/B) | TERMINÉE ET TESTÉE (JVM + ÉMULATEUR) | Couches réelles appliquées en mode CUSTOM ; session Studio sauvegardée automatiquement (onglet + relance) ; A/B avec Bypass vérifié sur émulateur Android 15 |
| 10 profils audio (Music…Neutral) | TERMINÉE ET TESTÉE (JVM) | 48 profils intégrés au total (29 modes + 10 audio + 4 démos + 5 casque) |
| MIX / SMART (écrans, automatisation) | TESTÉE JVM + ÉMULATEUR | SMART lancé pendant la lecture : décision 4D Motion, contenu « Musique rythmée », confiance 90 %, ≈117 BPM ; écran MIX ouvert (règles, tempo, transitions) |
| Modes (catalogue, application) | TESTÉE JVM + ÉMULATEUR | Mode « Binaural / Headphone 3D » appliqué depuis l'onglet Modes → Accueil « Binaural / Headphone 3D », 2 couches ; DSP couvert par les tests JVM |
| Découvrir, Guide 14 fiches, Diagnostic | TESTÉE JVM + ÉMULATEUR (écrans ouverts) | Guide ouvert depuis la tuile « Guide » de l'Accueil ; Découvrir et Diagnostic (valeurs réelles) ouverts depuis Paramètres ; contenu des 14 fiches vérifié par `HelpContentTest` |
| Accès rapide aux modes récents / historique des profils | NON IMPLÉMENTÉ | Absents de cette version (Phase 4 partielle) |
| Head Tracking par capteurs du téléphone | PARTIELLE, HONNÊTE, TESTÉE SUR ÉMULATEUR | Approximation de l'orientation (vecteur de rotation, lissage, recentrage) ; pas un suivi de tête. Lacet/tangage réels vérifiés par injection de capteurs émulés |
| Head Tracking natif / caméra | NON RÉALISABLE ICI | Non implémenté ; listé indisponible dans l'application |
| Overlay flottant | TESTÉ SUR ÉMULATEUR | Voir rapport ; restrictions Android documentées |
| Profils, import/export, persistance | TERMINÉE ET TESTÉE (JVM) | Format JSON versionné |
| Widgets, service de premier plan | COMPILÉS | Non testés sur launcher réel |
| Capture externe (AudioPlaybackCapture) | IMPLÉMENTÉE (bêta) | Consentement requis ; dépend des applications sources |
| APK Release signé | CONSTRUIT ET VÉRIFIÉ | Signature v2, zipalign, hash vérifié après téléchargement anonyme |

## Limites connues

- Pas de traitement audio système global : Android ne le permet pas sans root ni contournement. Sonic Sphere traite ses propres sources et, en bêta, les flux d'applications qui autorisent la capture.
- La spatialisation est un rendu binaire stéréo (HRTF-lite local) : ce n'est pas un système multicanal physique.
- Le suivi de tête par capteurs est une approximation ; le vrai suivi natif nécessite un périphérique compatible et une API dédiée, absent de cette version.
- Les profils casque sont génériques par catégorie (Android ne révèle pas le modèle).
- L'égaliseur du Studio est graphique (pas de Q/fréquence libres).
- Pas de Pixel 6a physique : latence, qualité d'écoute au casque, autonomie réelle, boutons casque/Bluetooth et écran verrouillé ne sont pas mesurés ; l'émulateur est sans sortie audio.
- SMART peut confondre double temps et temps simple (piste acoustique 179,90 au lieu de 90) et voit un rythme syllabique dans une voix seule ; le tempo n'est affiché que si la confiance est suffisante.

## Documentation

- [docs/releases/v0.5.0-alpha01.md](docs/releases/v0.5.0-alpha01.md) — notes de release v0.5 (lecteur, A/B, SMART, validation)
- [docs/MUSIC_PLAYER.md](docs/MUSIC_PLAYER.md) — architecture du lecteur, pipeline DSP, A/B, SMART, performances
- [docs/DSP_MUSIC_VALIDATION_V05.md](docs/DSP_MUSIC_VALIDATION_V05.md) — mesures sur 7 pistes réelles
- [docs/OPEN_SOURCE_RESEARCH_V05.md](docs/OPEN_SOURCE_RESEARCH_V05.md) — recherche open source v0.5 (Media3 intégré, lecteurs GPL étude seule)
- [docs/SESSION_HANDOFF.md](docs/SESSION_HANDOFF.md) — état du projet et passation
- [docs/FEATURE_AUDIT.md](docs/FEATURE_AUDIT.md) — audit des fonctionnalités
- [docs/BUILD_AND_INSTALL.md](docs/BUILD_AND_INSTALL.md) — compiler, signer, installer
- [docs/TESTING.md](docs/TESTING.md) — tests JVM, lint, CI
- [docs/DSP_ENGINE.md](docs/DSP_ENGINE.md), [docs/SPATIAL_AUDIO.md](docs/SPATIAL_AUDIO.md), [docs/OVERLAY_AND_WIDGET.md](docs/OVERLAY_AND_WIDGET.md)
- [docs/OPEN_SOURCE_RESEARCH.md](docs/OPEN_SOURCE_RESEARCH.md) — recherche open source v0.3 (aucun code tiers intégré)
- [docs/ROADMAP.md](docs/ROADMAP.md)

## Développement

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
```

Sous Windows : `gradlew.bat testDebugUnitTest lintDebug assembleDebug assembleRelease`.  
JDK 17, Android SDK API 35. La signature de release utilise `keystore.properties` ou les variables `RELEASE_KEYSTORE_*` (voir [docs/BUILD_AND_INSTALL.md](docs/BUILD_AND_INSTALL.md)) ; aucun secret n'est stocké dans le dépôt.
