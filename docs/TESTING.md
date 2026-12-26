# Tests et validation

> **Mise à jour v0.6.0-alpha01 (26/12/2026)** : `./gradlew --no-daemon :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease` → **259 tests JVM, 0 échec, 0 ignoré, 29 suites** (nouveaux : `AutomationStackTest` 6, `MusicSnapshotTest` 6, `SmartEngineTest` +2) ; lint **0 erreur, 14 avertissements, 5 informations** ; APK Release signé `27 339 117` octets, SHA-256 `f285900bb85a58d3ea1a3384513462e7bc1f0ad424d18a65f7bb1a62ad2ec5c3`. Validation émulateur Android 15 (sans audio) : voir `docs/PRODUCT_AUDIT_V06.md` §6.2. **Non vérifié** : écoute réelle, appareil physique, casque/Bluetooth. Les sections ci-dessous décrivent la stratégie générale et l'historique.


## 1. Stratégie

Le projet sépare deux niveaux :

1. **Tests unitaires JVM** (`app/src/test/java/com/sonicsphere/`), exécutés sans appareil avec `./gradlew testDebugUnitTest` (JUnit 4). Ils couvrent tout le noyau `com.sonicsphere.core.*`, qui n'a aucune dépendance Android.
2. **Validation sur appareil** (instrumentation, audio réel, overlay, widgets, capture) : **non réalisée** dans l'environnement de développement (aucun appareil, aucun émulateur, pas de KVM). Aucun test instrumenté n'a été écrit à ce stade.

> Les **résultats réels** (nombre de tests exécutés, réussites, échecs, tests ignorés, avertissements lint, APK généré ou non) sont consignés dans [docs/SESSION_HANDOFF.md](SESSION_HANDOFF.md), rempli à partir des sorties de commandes. Ce document décrit ce qui est testé et comment ; il ne remplace pas les résultats.

## 2. Comment lancer les tests

```bash
export JAVA_HOME=/chemin/vers/jdk-17
./gradlew testDebugUnitTest        # tests unitaires JVM
./gradlew testDebugUnitTest --tests "com.sonicsphere.core.*"   # ciblé
./gradlew lintDebug assembleDebug assembleRelease  # lint + APK debug + APK release
```

Le rapport HTML est généré dans `app/build/reports/tests/testDebugUnitTest/index.html`. `scripts/build_and_test.sh` enchaîne tests, lint, APK debug et APK release.

## 3. Ce que couvrent les tests JVM

### 3.1 Blocs DSP (`core/dsp`)

- **Biquads / EQ** : stabilité, réponse en fréquence (gain d'une cloche, d'un shelf, d'un passe-haut), bandes inactives inertes, bornes ±12 dB.
- **Compresseur** : réduction de gain effective au-dessus du seuil, pas de réduction sous le seuil, ratio plus fort → réduction plus forte, sortie finie.
- **Limiteur** : pour une entrée sinusoïdale ou bruitée à +18 dB (amplitude > 1), la sortie ne dépasse **jamais** le plafond ; plafond personnalisé respecté ; pas de NaN.
- **Loudness Balance / Adaptive Dynamics** : gain borné (jamais plus de `maxBoost`), pas de divergence sur silence, sortie finie.
- **Réverbe** : décroissance de la queue après l'arrêt de l'entrée, sortie finie et bornée, stabilité sur signaux longs, pré-délai.
- **Widener** : augmentation du ratio side/mid, graves du côté supprimés (composante basse atténuée), stabilité en mono (L = R → sortie inchangée), protection de corrélation sur signal hors phase.
- **Crossfeed** : fuite du canal gauche vers le droit (et inversement), niveau nul → identité.
- **Bass Enhancer** : gain dans les graves, apparition d'harmoniques au-dessus de la coupure, sortie finie.
- **Haas** : retard borné, pas de réinjection.
- **AdaptiveBass** (`AdaptiveBassTest`) : renfort progressif (pas un saut) sur programme pauvre en basses, shelf réellement appliqué (énergie basse > ×1,3), aucun renfort sur programme déjà riche en basses, silence neutre, `reset()` remet le gain à zéro, `maxBoost` borné à 9 dB.
- **AutoEq** (`AutoEqTest`) : spectre plat → aucune correction ; bosse à 1 kHz → atténuation dominante ; creux à 125 Hz → relèvement dominant ; corrections bornées à ±3,5 dB et de moyenne neutre ; silence, entrée invalide, NaN et taille insuffisante → zéros ; mesure des 10 bandes d'octave par `SignalAnalyzer` (sinus 1 kHz, programme à 80 Hz, silence).

### 3.2 Spatial (`core/spatial`)

- **SpatialUnit** : panoramique (plus d'énergie à droite pour un azimut positif), ITD (le retard de l'oreille opposée varie avec l'azimut), atténuation avec la distance, sortie finie.
- **OrbitTrajectory** : continuité, période correcte, distance et élévation dans [0, 1] / [−1, 1], vitesse nulle → position constante.
- **AmbisonicsUnit** : rotation non triviale (la sortie change quand l'angle change), niveau cohérent, décodage stéréo direct et binaural.
- **ImmersiveUnit** : côté plus énergique dans les médiums/aigus qu'en entrée, graves du côté atténués, sortie finie.

### 3.3 Graphe complet (`core/engine`)

- **Bypass** : sortie identique à l'entrée (à 1e-6 près) après le fondu de 4 ms ; le retour depuis/vers un mode traité se fait sans NaN ni dépassement.
- **Sécurité** : toutes les couches actives avec une entrée proche de la pleine échelle (0,99) → aucune sortie > 0,98 (plafond), aucun NaN/Infini ; entrée NaN/Infini → sortie finie ; blocs de tailles variées (64, 256, 1000, 2048).
- **Modes distincts** : pour chacun des 29 modes, rendu d'un signal de test stéréo (bruit rose + sinusoïdes + impulsions) et calcul de descripteurs : écart de niveau L/R, variance de la balance L/R dans le temps, ratio side/mid, RMS, réduction dynamique. Vérifications ciblées :
  - 4D et 8D ont une variance de balance L/R nettement supérieure à 3D (mouvement réel) ;
  - 8D (0,18 Hz) bouge plus vite que 4D (0,11 Hz) sur une fenêtre donnée ;
  - 16D (4 couches) diffère de 3D et de 8D ;
  - Immersive 360 augmente le ratio side/mid par rapport à Original ;
  - Binaural et 3D diffèrent ;
  - Ambisonics diffère de Binaural (rotation) ;
  - Bass augmente l'énergie basse ; Treble augmente l'énergie haute ; Vocal/Dialogue modifient la bande 2–4 kHz ; Compressor/Limiter/Loudness/Night modifient la dynamique ; Crossfeed augmente la corrélation ; Widening augmente le côté.
- **Basses adaptatives dans le moteur** (`AdaptiveBassEngineTest`) : la couche `ADAPTIVE_BASS` augmente l'énergie basse d'un programme pauvre en basses (ratio > 1,35) et laisse unchanged un programme déjà riche en basses (ratio < 1,12).
- **Performance** : rendu de plusieurs secondes de signal en 8D et 16D ; mesure du temps de traitement par trame et vérification d'une marge temps réel confortable sur JVM (le chiffre exact est dans `SESSION_HANDOFF.md`).
- **Télémétrie et visualiseur** (`TelemetryAndSourcesTest`) : niveaux d'entrée/sortie, RMS, blocs comptés, corrélation L/R (canal unique → 0, canaux identiques → ~+1), spectre normalisé dans [0, 1] qui réagit à un ton de 1 kHz, sources spatiales exposées (0 en bypass, 4 en 16D) et déplacement des sources dans le temps ; aussi couvert par `SignalSourcesTest` (source → moteur en 8D).

### 3.4 Modes, conflits, MIX, SMART, profils

- **Catalogue** (`ModeCatalogTest`) : 29 modes uniques, 22 types d'effets ; les quatre préréglages Concert, Cinéma, Gaming et Focus appliquent de vraies couches DSP (binaural + détail + compression sans réverbération pour Gaming, etc.) ; tous les modes ont un nom, une description, un fonctionnement et des limites non vides ; paramètres des couches connus et dans les bornes ; aucun profil intégré ne déclenche de conflit d'avertissement ou de risque ; `Immersive 360` porte la mention « non certifié Dolby » ; `HEADPHONE_ADAPT` adapté au haut-parleur (pas de couche binaurale, crossfeed quasi nul, basses ajoutées) et inchangé sur les autres routes ; `paramsFor` propage l'intensité, le bypass et le plafond du limiteur ; `addLayer` génère des identifiants uniques.
- **Conflits** : chaque règle déclenchée par un cas construit ; `applyFix` corrige sans muter l'entrée ; aucune correction silencieuse.
- **MIX** : séjour minimal respecté, transition de durée correcte, fondu continu (pas de saut brutal entre deux images à 50 ms d'intervalle), jamais deux fois la même scène, pas de retour immédiat, pause gelée, verrou, retour manuel, tempos qui changent les durées, déterminisme avec graine fixe, types interdits retirés, transitions autorisées respectées.
- **SMART** : analyseur sur signaux synthétiques (silence, sinus, bruit, clics à 120 BPM, « parole » synthétique = bruit modulé en amplitude à 4 Hz avec formants, signal écrêté) ; tempo estimé proche de 120 BPM ; silence détecté ; clipping détecté ; voix → profil vocal/dialogue ; règle de saturation → intensité réduite ; hystérésis (pas de changement avant `holdMs`), `minDwellMs`, verrouillage, profils désactivés respectés, explication non vide, confiance dans [0, 1], historique, anti-oscillation.
- **Profils** : profils casques intégrés (5 profils `hp_*` génériques, non supprimables, duplicables, paramètres dans les bornes) ; aller-retour des couches CUSTOM, de la config MIX et de la config SMART (`encodeLayers/decodeLayers`, `encodeMix/decodeMixStored`, `encodeSmart/decodeSmartStored`) ; aller-retour encode/décode, rejet JSON invalide, format inconnu, version future, mode inconnu, nom vide, liste de couches trop longue (tronquée avec avertissement), type inconnu ignoré, paramètres inconnus supprimés, valeurs hors bornes ramenées dans les plages, migration v0, magasin (profils intégrés, favoris, duplication, renommage, suppression interdite des profils intégrés, import avec collision d'identifiant/nom, export/import de tous les profils), persistance via une implémentation mémoire de `ProfilePersistence`.
- **Sources audio** (`SignalSourcesTest`, JVM, sans dépendance Android) : synthé de démo déterministe, stéréo, fini et borné (reset inclus) ; sinusoïde de test 440 Hz (RMS et passages par zéro) ; parseur WAV (PCM 16 et 24 bits, PCM 32 bits, flottant 32 bits, mono dupliqué en stéréo, WAV tronqué chargé partiellement, données invalides rejetées sans exception) ; rééchantillonnage (durée conservée, sortie bornée) ; `WavSource` (boucle, arrêt en douceur, reset) ; intégration source → `EngineCore` en 8D et dans les six modes spatiaux centraux.

## 4. Ce qui n'est pas couvert (et ne doit pas être présenté comme validé)

- **Aucun test d'instrumentation Android** (`androidTest`), aucun test UI Compose automatique.
- **Aucun test sur appareil** : `AudioTrack`, `AudioRecord`, `AudioPlaybackCapture`, `MediaProjection`, service de premier plan, notification, focus audio, `AudioDeviceCallback`, overlay, widgets, permissions.
- **Aucune écoute réelle** : absence de clics, qualité perçue, naturel de la réverbération, localisation binaurale ne sont pas évalués à l'oreille.
- **Aucune mesure de latence, CPU, batterie ou mémoire sur téléphone**. Les tests de performance JVM ne sont pas représentatifs d'un téléphone (ART, charge thermique, coeurs lents).
- **Aucun test de fuite mémoire** sur session longue sur appareil.
- La capture externe et le DRM ne sont pas testés.

## 5. Types de signaux de test utilisés

Sinusoïdes (60 Hz, 440 Hz, 1 kHz, 8 kHz, balayages), bruit blanc déterministe, bruit rose (filtre 1/f), impulsions isolées, clics périodiques (120 BPM), mélange musical synthétique (basses + médiums + aigus), « parole » synthétique (bruit à bande limitée 300–3 400 Hz modulé à 4 Hz), signal écrêté, signal faible (−46 dBFS), diagonale L = R (mono), L = −R (hors phase), silence, entrées NaN/Infini.

## 6. Bonnes pratiques pour la suite

- Ne jamais supprimer ni affaiblir un test pour obtenir un résultat vert : corriger la cause ou documenter l'échec.
- Ajouter un test DSP pour chaque nouveau bloc (stabilité, sortie finie, effet mesurable).
- Ajouter des tests instrumentés (service, lecture `AudioTrack`, capture) dès qu'un appareil ou un émulateur est disponible, et une validation manuelle guidée (checklist dans `docs/SESSION_HANDOFF.md`).
- Consigner séparément échecs préexistants, nouveaux échecs et tests non exécutés.

## 7. v0.3.0-alpha01 — tests ajoutés et tests sur émulateur (25/12/2026, re-validé le 26/12/2026)

### 7.1 Tests JVM (19 classes, 185 tests, 0 échec)

- `core/spatial/HeadTrackingTest` : zone morte, sensibilité, lissage, bornes ±75°/±35°, recentrage, wrap ±180°, disponibilité des méthodes, `effectiveMethod` (PHONE_SENSOR seulement si capteur décrit, jamais CAMERA/NATIVE).
- `core/studio/StudioPresetTest` : EQ 10 bandes, bornes ±9 dB, préréglages, Bass Engine (Boost/Enhance/Adaptive + saturation bornée), Clarté (Voix/Dialogues), `toLayers()`, `sanitized()`, `summary()`, encodage/décodage de la session Studio (aller-retour, séparateur décimal indépendant de la locale, repli sur Studio neutre pour toute donnée invalide, bornage au décodage).
- `core/help/HelpContentTest` : 14 fiches, 7 champs non vides, étapes Découvrir.
- `core/engine/EngineCoreV03Test` : `setHeadPose` modifie réellement le rendu spatial (azimut/élévation, rotation Ambisonics), `copyWaveform` sans allocation sur le thread audio, `waveSeq`.
- `core/profiles/ProfilesTest` : 48 profils intégrés (29 modes + 10 audio + 4 démos + 5 casques), formules DSP des profils audio, `audioProfiles()`.

### 7.2 Tests réels sur émulateur Android 15 (API 35)

Voir le détail dans `docs/SESSION_HANDOFF.md` §12.3 et les captures `docs/screenshots/v0.3/`. Couverts : installation/lancement, 7 onglets, lecture réelle, Studio (EQ, CUSTOM, A/B), visualiseurs Waveform/Spectrum, Head Tracking par capteur de rotation (injection `adb emu sensor set`), recentrage, arrêt du capteur en pause, overlay (panneau, Pause, ✕, glissement, position, masquage 1 min, retour app, retrait de permission, arrière-plan 75 s).

Non couverts (pas d'appareil physique) : casques filaire/Bluetooth, routes audio et interruptions d'appel, latence/CPU/batterie réelles, widgets, capture externe, redémarrage du téléphone, Android 10–14.

### 7.3 Correctifs d'audit — re-validation sur émulateur (26/12/2026)

Build final : 185 tests JVM, 0 échec ; lint 0 erreur, 11 avertissements ; APK Release 19 379 414 octets, SHA-256 `6da7daa11141f749f8c1418a534eb050962c9e533bb23c980a0c8f51066ef9cf`, v2, zipalign OK. Scénarios rejoués sur l'émulateur Android 15 (données applicatives effacées au départ) :

- Studio : « Basses » → Appliquer (CUSTOM) → Accueil → Studio : bandes toujours à +4,0/+3,5/+2,5/+1,0/0/0/+0,5/+1,0/+1,5/+2,0 ; fermeture forcée + relance : bandes et Bypass toujours là.
- A/B : « Mémoriser B » avec Bypass actif → Bypass coupé → « Écouter B » : message « Écoute de l'empreinte B : original (Bypass) », Accueil « Comparaison B (original) » et « Bypass actif ».
- Accueil : la tuile « Guide » ouvre « Guide des fonctionnalités » (liste de fiches).
- Modes : « Binaural / Headphone 3D » → « Appliquer ce mode » → Accueil « Binaural / Headphone 3D », 2 couches, SMART arrêté, lecture poursuivie.
- Lecture + SMART : « Démarrer SMART » pendant la lecture → « Décision en cours : 4D Motion », « Contenu estimé : Musique rythmée », confiance 90 %, intensité 75 %, « ≈ 117 BPM (confiance 94 %) » ; Accueil « SMART · 4D Motion ».
- Écran MIX ouvert (règles, tempo, courbe, durées) ; écran Découvrir ouvert ; écran Diagnostic ouvert (API 35, 48 kHz, bloc 256, PCM flottant 32 bits, service démarré, lecture en cours, 151 965 blocs, CPU 1,8 %, 0,096 ms/bloc, source Démo synthé, sortie Haut-parleur intégré).
- Visualiseur : Particle Field, Orbital et Neural vus à l'écran en lecture (captures `47` à `49`).
- Paramètres : texte du mode économie d'énergie corrigé ; réinitialisation → Studio revient à « Plat » 0,0, Accueil « Mode seul » 2 couches, Bypass inactif, empreintes « A prête · B prête » conservées ; lecture arrêtée (« En veille ») ; aucun crash `com.sonicsphere` dans logcat.
