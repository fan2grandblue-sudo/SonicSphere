# Feuille de route

Cette feuille de route est priorisée par risque décroissant. Elle distingue ce qui est fait, ce qui reste à valider et ce qui pourrait être ajouté plus tard. Aucune date n'est promise.

## P0 — Rendre le dépôt publiable — TERMINÉE (25/12/2026)

1. **Dépôt GitHub `SonicSphere` créé** (public) avec la description « Android spatial audio enhancement engine with dynamic DSP profiles, intelligent audio analysis, floating controls and immersive visualization. » : [github.com/fan2grandblue-sudo/SonicSphere](https://github.com/fan2grandblue-sudo/SonicSphere). La CI `Android CI` est **verte** sur `main` (run [`51848391495`](https://github.com/fan2grandblue-sudo/SonicSphere/actions/runs/51848391495) : 135 tests, 0 échec, lint 0 erreur, APK debug en artefact) ; le badge CI est affiché dans le README.
2. `main` poussée, tag annoté `v0.1.0-alpha01` créé et [*pre-release* de test](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.1.0-alpha01) publiée (`prerelease = true`) avec l'APK debug clairement étiqueté « test, non destiné à la distribution finale ». **La release finale (non pré-release) reste conditionnée à la validation sur appareil** (critères ci-dessous).

## P1 — Valider sur appareil réel (obligatoire avant toute release)

1. Installer l'APK sur au moins un téléphone Android 13–15 (ARM64) et un émulateur API 29/35.
2. Checklist manuelle :
   - lecture du synthé de démo, de la sinusoïde et d'un WAV (48 kHz et 44,1 kHz) ; absence de clic au démarrage/arrêt ;
   - bypass A/B : identité audible et mesurée (enregistrement de la sortie via `AudioPlaybackCapture` d'une app de test) ;
   - chaque mode : différence audible, pas de saturation, limiteur actif ; 16D et Cinéma : charge CPU ;
   - MIX : 30 min de fonctionnement, transitions sans clic, anti-oscillation, pause/verrou/retour manuel ;
   - SMART : musique calme, électronique rythmée, parole/podcast, silence, signal saturé ; cohérence des explications ;
   - changement casque filaire ↔ haut-parleur ↔ Bluetooth en cours de lecture ;
   - appel entrant / perte de focus / verrouillage d'écran / sortie de veille ;
   - overlay : permission, déplacement, rotation, masquage, fermeture, non-interception des touches ;
   - widgets : ajout, suppression, recréation, redémarrage, arrêt forcé du processus ;
   - capture externe : lecteur local, YouTube, Spotify (résultat attendu variable), écho/latence, DRM ;
   - batterie et mémoire sur 1 h de lecture (dumpsys batterystats / meminfo).
3. Consigner les mesures réelles (latence `AudioTrack`, blocs/s, CPU, mémoire) dans `docs/TESTING.md`. Remplacer toute mention « non mesuré » par les chiffres obtenus.
4. Ajouter des tests instrumentés (service, `AudioTrack`, `AudioPlaybackCapture` avec une application de test).

## P2 — Renforcer le moteur et l'expérience

1. **Reconfiguration de route propre** : écouter `AudioRouting.addOnRoutingChangedListener`, recréer la piste sur le thread de contrôle, conserver les préférences, signaler le changement.
2. **HRTF mesuré** : intégrer un jeu SOFA libre (ex. MIT KEMAR avec attribution) via un convolueur à blocs (FFT partitionnée) en Kotlin, ou via `libmysofa` + NDK si les mesures le justifient ; comparer objectivement avec le modèle « HRTF-lite ».
3. **Éditeur MIX complet** : édition visuelle des couches de chaque scène (ajout/retrait/réglage), sauvegarde dans les profils, scènes personnalisées dans l'interface.
4. **Éditeur de profils** : édition des paramètres de couches hors mode CUSTOM, import par fichier (SAF `OpenDocument`), partage.
5. **Visualiseur** : trajectoires historiques, spectre par couche, mode économie automatique quand l'écran est masqué.
6. **SMART** : fenêtre d'analyse configurable, classe « film/vidéo » mieux discriminant, journal exportable, réglage fin des seuils.
7. **Audio** : file de lecture WAV (avance/retour), lecture de fichiers OGG/MP3 via `MediaCodec` (sans dépendre de Media3), boucle A/B avec position mémorisée.

## P3 — Évolutions plus lourdes (à évaluer)

1. **NDK / Oboe** : portage du graphe en C++ si les mesures montrent un gain réel de latence ou de CPU sur appareil ; Oboe 1.11.2 (Apache-2.0) comme couche d'E/S.
2. **Ambisonics d'ordre supérieur** (HOA 3) et décodage multicanal ; lecture AmbiX.
3. **Suivi de tête** (capteurs) pour le rendu binaural.
4. **Client desktop** réutilisant `core.*` (JVM) avec un backend audio différent.
5. **Modules Gradle séparés** (`:core:dsp`, `:core:spatial`, …) si la taille du projet le justifie.

## Non prévu

- Traitement audio système global sur Android sans mécanisme officiel.
- Décodage Dolby Atmos ou tout format propriétaire sans licence.
- Séparation réelle d'instruments depuis un mix stéréo.
- Envoi d'audio vers un serveur, compte en ligne, télémétrie.
- Root, contournement de DRM, de sandbox ou de permissions.
