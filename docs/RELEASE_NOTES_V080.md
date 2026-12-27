# Notes de version — Sonic Sphere v0.8.0-alpha01

**Date :** 27 décembre 2026 · **Branche / tag :** `v0.8.0-alpha01` (non fusionnée dans `main`)
**versionCode :** 15 · **versionName :** `0.8.0-alpha01` · **paquet :** `com.sonicsphere`
**APK Release signé :** `SonicSphere.apk`, **27 608 937 octets**, SHA-256
`fd74b8aa16170c8df7250d239fffbc92e655f9864f1ef5e1c5f7ca43e040eda7`

> **Alpha, tests JVM uniquement.** Aucun appareil physique, aucun émulateur, aucune sortie audio
> n'était disponible : l'écoute réelle, le rendu WebView, l'overlay, la capture externe et les
> performances sur Pixel 6a **ne sont pas vérifiés**. Voir
> [TEST_REPORT_V080.md](TEST_REPORT_V080.md).

## Mission

Refonte audio, SMART Music Director et expérience utilisateur selon le guide « SONIC SPHERE —
REFONTE AUDIO, SMART MUSIC DIRECTOR & EXPÉRIENCE UTILISATEUR ». Aucune nouvelle dépendance,
aucune permission ajoutée, aucun audio envoyé à l'extérieur.

## Catalogue : 24 modes spécifiés + 10 outils, 2 modes Intelligence

- **32 modes statiques réels** : les 30 modes existants conservés + **Music (#15)** et
  **Instrumental (#17)** ajoutés (EQ + élargissement stéréo + crossfeed/loudness pour Music ;
  coupe bas-médium + présence + compression transparente pour Instrumental).
- **Familles du guide** dans l'interface : Spatial (#1–5), Immersion (#6), Ambient / Space
  (#7–14), Music (#15–18), Adaptive (#19–20), Custom (#21), Protection (#22), Intelligence
  (#23–24). Les 10 outils complémentaires restent disponibles.
- **Fiches techniques enrichies** : chaque mode porte famille, n° du guide, cas d'usage, gestion
  de la voix, comportement dynamique, en plus de l'objectif, du fonctionnement et des limites.
- Renommages v0.7.4 conservés : **Stereo Reference**, **360° Immersive (Atmos-inspired)** (non
  certifié Dolby), **Peak Guard** (protection indépendante).
- **#23 SMART Balanced** et **#24 SMART Immersive** sont les deux personnalités du directeur
  SMART (cartes dédiées dans Modes, panneau Automatisation et écran SMART).

## SMART Music Director

- **Analyse continue enrichie** : rolloff spectral 85 %, flatness, sous-basses / présence / air,
  corrélation stéréo, ratio side/mid, percussivité, débit d'onsets, plage dynamique p10–p90,
  taux de passages par zéro — en plus des mesures existantes.
- **Mémoire temporelle multi-fenêtres** : 720 entrées max (≈ 30,7 s à 48 kHz), fenêtres ≈ 1,3 s /
  8 s / 20,5 s ; tendance d'énergie, saut d'énergie, nouveauté, tension, variation.
- **Structure musicale estimée** (heuristique, sans ML) : introduction, couplet, refrain, pont,
  break, montée, climax, conclusion ; maintien anti-scintillement (1,4 s ; 0,7 s pour un break),
  confiance affichée, historique de 16 segments. Toujours présentée comme une **estimation**.
- **Trajectoire** : évolution d'énergie, contrastes, montées, relâchements, tension/détente.
- **Élément dominant estimé** : voix, basses, percussions, instruments, mix, indéterminé.
- **Deux personnalités distinctes et reproductibles** :
  - **SMART Balanced** : profils calmes, intensité ≤ 85 %, espace borné, **aucune réverbération
    d'ambiance**, intervention minimale ; sait ne rien faire (`intervene=false`).
  - **SMART Immersive** : 360/8D/4D selon énergie et section, intensité jusqu'à 95 % en
    montée/climax, espace élargi, **couche d'ambiance réverbérante ≤ 8 %** pilotée par la
    diffusion, supprimée sous Voice Anchor, clipping ou silence.
- **« Savoir ne rien faire »** : si profil, contenu et section calmes sont stables, le directeur
  ne déclenche aucune nouvelle intervention et l'explique dans la décision.
- **Clipping** : intensité ≤ 0,40, environnement fermé, nouvelles interventions suspendues.
- **Local, déterministe, hors ligne** : aucun modèle ML, aucun réseau. `evaluate()` et
  l'hystérésis v0.7.4 (maintien 1,5 s, durée min 6 s, anti-oscillation) restent intacts.

## Presets : mise à jour, réinitialisation, comparaison

- **Mettre à jour** : écrase un preset personnel avec le mode, les couches, l'intensité et le
  gain courants (les presets système restent protégés).
- **Réinitialiser** : remet un preset personnel sur les réglages par défaut de son mode (nom
  conservé, MIX/SMART retirés), avec confirmation en deux temps.
- **Comparer deux configurations** : panneau sur la page Presets avec deux sélecteurs et un
  tableau comparatif (mode, nombre et types de couches, intensité, MIX, SMART, statut) ; les
  différences sont surlignées. Données issues de `profilesSummary` de l'état réel.
- Création, renommage, duplication, suppression et persistance conservées.

## Overlay plus honnête

- Nouvel état **`overlayStarting`** : l'interface affiche « DÉMARRAGE… », jamais « ACTIF » avant
  confirmation réelle du service.
- `OverlayService` ne signale le succès qu'après `showOverlay()` et le démarrage des collecteurs ;
  en cas de permission absente, de refus système ou de restriction Android 16, il renvoie un
  message explicite et l'état reste inactif.
- L'overlay reste facultatif, sans dépendance avec le moteur audio ; aucun contournement de la
  restriction Android 16.

## Interface

- **Page Modes** : catalogue groupé par familles du guide, numéros #1–#22, fiches techniques
  dépliables (cas d'usage, voix, dynamique), cartes #23/#24 Intelligence ; panneau Automatisation
  avec choix SMART Balanced / SMART Immersive et affichage de l'état du directeur (section
  estimée, élément, intervention ou non).
- **Écran SMART détaillé** : personnalité, boutons de choix, section estimée + confiance, élément
  dominant, tendance (dB), tension, nouveauté, mention « aucune nouvelle intervention ».
- **Accueil** : inchangé (épuré en v0.7.4) — pas d'ajout de boutons.
- **Page Presets** : nouvelles actions et panneau de comparaison.
- **Carte Overlay** : états PERMISSION REQUISE / DÉMARRAGE… / ACTIF / INACTIF et texte sur
  Android 16.

## Documentation

Nouveaux documents : `AUDIT_V080.md`, `ARCHITECTURE_V080.md`, `MODES_V080.md`,
`SMART_DIRECTOR_V080.md`, `OPEN_SOURCE_RESEARCH_V080.md`, `TEST_REPORT_V080.md`,
`LISTENING_PROTOCOL_V080.md`, `CAPTURE_OVERLAY_V080.md`, `RELEASE_NOTES_V080.md`,
`docs/releases/v0.8.0-alpha01.md`.

Recherche open source : 13 projets étudiés (LinkSeg, YAMNet, MOSS-Music, Demucs ONNX, Charon
Audio, MWEngine, TarsosDSP, Essentia, PANNs, BEATs, Steam Audio, libmysofa, Oboe). **Aucune
dépendance ajoutée** ; LinkSeg (MIT + poids CC BY 4.0) et Steam Audio (Apache-2.0) restent des
pistes futures.

## Tests et build

- **386 tests JVM, 0 échec, 0 ignoré** (46 suites) dont **20 nouveaux tests V0.8** :
  - `V080SmartDirectorTest` (6) : personnalités distinctes/reproductibles, « ne rien faire »,
    structure couplet → montée → climax → break, absence de frénésie, clipping, entrées extrêmes.
  - `V080DspSignalTest` (11) : latence nulle du bypass, crêtes/headroom sur les 32 modes, Peak
    Guard, réponse fréquentielle et gain, phase/latence/mono, largeur et séparation, modes Music
    distincts, silences/transitoires, commutation sans clic, couche d'ambiance bornée, 44,1 kHz.
  - `V080ModeCatalogueTest` (3) : 24 modes documentés, nouveaux modes réels et distincts,
    personnalités persistées.
- **Lint** : 0 erreur, 15 avertissements (hérités).
- **Build** : Debug 35 629 924 octets ; **Release signé 27 608 937 octets** (v2, zipalign OK,
  versionCode 15, certificat `0d06d943…` identique à v0.7.4).
- **Non réalisé** : tests instrumentés, tests sur Pixel 6a, écoute réelle.

## Limites et non-vérifié

- Sections, élément dominant et voix sont des heuristiques locales : pas de vérité musicale
  garantie, pas de ML embarqué, pas de validation sur corpus réel ni à l'écoute.
- Aucun test sur appareil : écoute, WebView réelle, overlay, capture Spotify/YouTube/jeux,
  Bluetooth/filaire, interruptions, latence totale, CPU, RAM, batterie et température restent
  **NON VÉRIFIÉS**.
- Overlay : sur Pixel 6a sous Android 16, l'autorisation peut rester bloquée pour une
  installation hors magasin (paramètres sensibles) ; aucun contournement.
- Spatialisation stéréo binaire (HRTF-lite), pas de multicanal ni de Dolby Atmos certifié.
- Protocole d'écoute prêt : `docs/LISTENING_PROTOCOL_V080.md`.

## Installation

Télécharger `SonicSphere.apk` (asset de la release `v0.8.0-alpha01`), vérifier
`sha256sum SonicSphere.apk` = `fd74b8aa16170c8df7250d239fffbc92e655f9864f1ef5e1c5f7ca43e040eda7`,
puis installer par-dessus la v0.7.4 (même clé de signature, versionCode 15 > 14). Android 10–15
(API 29–35).
