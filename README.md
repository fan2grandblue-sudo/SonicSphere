# Sonic Sphere

## ⬇️ [**TÉLÉCHARGER SONIC SPHERE**](https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest/download/SonicSphere.apk)

[![Dernière version](https://img.shields.io/github/v/release/fan2grandblue-sudo/SonicSphere?label=version&color=38bdf8)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest)
[![Android CI](https://github.com/fan2grandblue-sudo/SonicSphere/actions/workflows/android-ci.yml/badge.svg?branch=main)](https://github.com/fan2grandblue-sudo/SonicSphere/actions/workflows/android-ci.yml)

**Téléchargement direct (APK Release signé) :**  
👉 **[https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest/download/SonicSphere.apk](https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest/download/SonicSphere.apk)** 👈

APK **Release signé** (schéma v2, non debuggable) · Android 10 à 15 (API 29–35) · `19 379 414` octets · paquet `com.sonicsphere` · version **`0.3.0-alpha01`** (versionCode 3)  
SHA-256 : `6da7daa11141f749f8c1418a534eb050962c9e533bb23c980a0c8f51066ef9cf` (fichier `SonicSphere.apk.sha256` joint à la release)

**Sonic Sphere** est une application Android d'amélioration et de spatialisation audio : un **moteur DSP réel** en Kotlin (22 blocs, 29 modes, MIX, SMART, Auto EQ), un **Studio** (égaliseur 10 bandes, Bass Engine, Clarté, comparaison A/B), **10 profils audio**, le **Sonic Core** et **6 visualiseurs**, un **Head Tracking honnête** (capteurs du téléphone = approximation, natif/caméra non disponibles), un overlay flottant et deux widgets. Traitement **100 % local** : aucune permission `INTERNET`.

**Dépôt :** [github.com/fan2grandblue-sudo/SonicSphere](https://github.com/fan2grandblue-sudo/SonicSphere) · **Release :** [v0.3.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest) · **Toutes les releases :** [Releases](https://github.com/fan2grandblue-sudo/SonicSphere/releases) (les anciennes versions sont conservées).

## Installer sur Android

1. Touchez **[TÉLÉCHARGER SONIC SPHERE](https://github.com/fan2grandblue-sudo/SonicSphere/releases/latest/download/SonicSphere.apk)** : le téléchargement de `SonicSphere.apk` démarre directement.
2. Ouvrez le fichier téléchargé. Si Android le demande, autorisez l'installation depuis cette source.
3. Touchez **Installer**, puis ouvrez **Sonic Sphere**.
4. Au premier lancement, suivez le tutoriel, puis appuyez sur **Play** sur l'écran d'accueil pour lancer la démo interne (aucune permission nécessaire).

Mise à jour : installez le nouvel APK par-dessus l'ancien (même clé de signature). Vérification de l'intégrité : `sha256sum SonicSphere.apk` doit égaler `6da7daa11141f749f8c1418a534eb050962c9e533bb23c980a0c8f51066ef9cf`.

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

- **Validation réelle (26/12/2026, build final après correctifs d'audit)** : `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease` → **185 tests JVM, 0 échec**, lint 0 erreur (11 avertissements), APK Release signé 19 379 414 octets (SHA-256 ci-dessus, signature v2, zipalign OK). **Émulateur Android 15** : installation, lancement, 7 onglets, lecture réelle (« Moteur actif »), Studio (EQ 10 bandes réelles, préréglage Basses appliqué → mode CUSTOM, réglages conservés après changement d'onglet et après fermeture/relance), A/B avec Bypass mémorisé/restauré, Modes (Binaural / Headphone 3D appliqué), SMART en lecture réelle (4D Motion, « Musique rythmée », confiance 90 %, ≈117 BPM), écran MIX, visualiseurs Waveform, Spectrum, Particle Field, Orbital et Neural alimentés par le signal réel, Head Tracking par capteurs (capteur de rotation actif à 50 Hz, lacet/tangage réels, recentrage, capteur arrêté en pause), Découvrir, Guide, Diagnostic (API 35, 48 kHz, bloc 256, CPU 1,8 %), réinitialisation (Studio → Plat 0,0 ; empreintes A/B conservées), overlay (activation, panneau, Pause, ✕, position mémorisée, retrait de permission → fermeture propre, 75 s en arrière-plan). Téléchargement anonyme du lien stable, SHA-256 et installation vérifiés après publication.
- **Non testé faute d'appareil physique** : casques filaire/Bluetooth, changements de route, appels et interruptions, latence et consommation réelles, redémarrage du téléphone. Head Tracking natif et caméra : non implémentés (affichés indisponibles). Détails : [docs/releases/v0.3.0-alpha01.md](docs/releases/v0.3.0-alpha01.md).

Détails : [docs/releases/v0.3.0-alpha01.md](docs/releases/v0.3.0-alpha01.md) · [docs/FEATURE_AUDIT.md](docs/FEATURE_AUDIT.md) · [docs/SESSION_HANDOFF.md](docs/SESSION_HANDOFF.md) · [CHANGELOG.md](CHANGELOG.md).

## Statut honnête par fonctionnalité

| Fonctionnalité | Statut | Remarque |
|---|---|---|
| Moteur DSP (22 blocs, 29 modes, MIX, SMART, Auto EQ) | TERMINÉE ET TESTÉE (JVM) | Tests sur signaux synthétiques ; écoute réelle non faite |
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

## Documentation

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
