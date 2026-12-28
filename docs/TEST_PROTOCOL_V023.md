# Protocole de test manuel — Sonic Sphere v0.23.0-alpha01 « SMART Cinematic Director » (Pixel 6a, Android 16)

**But :** vérifier **à l'écoute** que la refonte de la mise en scène musicale de SMART (événements musicaux → scènes, textures et mouvements spatiaux réels) tient ses promesses : pas de grésillement permanent, pas de nappe continue, pas de basse gonflée, pas de voix métallique, pas de saturation, pas de panoramique permanent, pas de déséquilibre gauche/droite, musique prioritaire, silence et repos réels, latence de mise en scène perçue comme synchronisée. C'est le seul niveau de validation que les tests JVM et le banc hors temps réel ne peuvent pas fournir.

> **État : aucune étape de ce protocole n'a été exécutée.** Aucune écoute humaine, aucun test sur Pixel 6a, aucun test instrumenté ni sur émulateur n'a été réalisé pour la v0.23.0-alpha01. Les mesures citées ici sont des mesures **JVM hors temps réel** (24 kHz, offline) ; le true-peak est une **estimation** Hermite 4×. La v0.23.0-alpha01 reste une pré-release de test tant que ce protocole n'est pas rempli et validé par l'utilisateur.

## 0. Niveaux de preuve (à ne pas confondre)

| Niveau | Ce que la v0.23 a | Ce que la v0.23 n'a pas |
|---|---|---|
| Tests unitaires JVM | `V023StageTest` (10 tests) : bibliothèque, mouvements, bus, polyphonie, détecteur, directeur, moteur | — |
| Banc A/B JVM hors temps réel | `V023AbComparisonTest` : 4 scénarios à vérité terrain + 8 extraits réels libres × 6 configurations, WAV + CSV (`docs/measurements/v023/`) | Pas de mesure sur appareil, pas d'écoute |
| Écoute humaine | — | **Aucune** |
| Tests physiques Pixel 6a / Android 16 | — | **Aucun** |
| Tests instrumentés / émulateur | — | Aucun pour la v0.23 |

## 1. Préparation

- **Pixel 6a physique**, Android 16 (ou version la plus récente disponible), écran 1080×2400.
- **APK Release signé** `SonicSphere.apk` de la pré-release `v0.23.0-alpha01` (paquet `com.sonicsphere`, versionName `0.23.0-alpha01`, versionCode 30) : téléchargé depuis la release GitHub `v0.23.0-alpha01`. Vérifier l'empreinte (`sha256sum SonicSphere.apk`) avant installation : elle doit être identique au SHA-256 du README, de la fiche `docs/releases/v0.23.0-alpha01.md` et du fichier `SonicSphere.apk.sha256` joint. Même clé de signature que les versions précédentes : l'APK s'installe par-dessus la v0.22 (versionCode 30 > 29).
- **Casque filaire ou Bluetooth**, un seul casque pour toute la session ; volume système fixé à **60 %** ; noter casque, volume et éventuel mode audio Bluetooth.
- **Mode avion** activé (élimine les interruptions réseau ; les fichiers de test sont locaux, l'application n'a aucune permission `INTERNET`).
- **Effets système désactivés** : égaliseur du téléphone, Dolby/audio spatial du système, effets du casque, « Volume média intelligent » ou protection auditive adaptative ; noter tout ce qui ne peut pas être désactivé.
- **Même position, même pièce, mêmes passages** pour comparaison A/B ; écoute à un niveau modéré (jamais à 100 %, qui masque les défauts fins).

## 2. Matériel audio de test

Deux sources de fichiers, toutes deux générées par le **même banc** (`V023AbComparisonTest`, voir `docs/measurements/v023/README.md`) :

1. **Versionnés** — `docs/measurements/v023/wav/` : **38 extraits de 4 s** (24 kHz, stéréo, PCM 16 bits, 384 044 octets chacun, ~14 Mo au total) :
   - `sc_<scénario>_source.wav` (original, PCM de référence) ;
   - `sc_<scénario>_director.wav`, `_cinematic.wav`, `_dreamscape.wav`, `_preset_spatial.wav` (preset 4D seul), `_combined.wav` (SMART CINEMATIC combiné au preset spatial) ;
   - `sc_<scénario>_bus_cinematic.wav` et `_bus_dreamscape.wav` : **bus d'effets isolé** (la musique est rendue muette à la sortie, le bus garde exactement son niveau et son AGC dans le mix réel ; mêmes analyse et déclenchements) ;
   - `excerpt_calm_piano_<config>.wav` : les 6 configurations du premier extrait réel (mêmes suffixes, `original` pour la source).
2. **Régénérés localement** — `app/build/reports/v023_ab/wav/` : **84 WAV complets** (16–20 s, non versionnés) : `scenario_<scénario>_source.wav`, `scenario_<scénario>_<config>.wav`, `scenario_<scénario>_bus_<cinematic|dreamscape>.wav` et, pour les **8 extraits réels libres**, `excerpt_<extrait>_<config>.wav` (12 s). Commande de régénération : voir `docs/measurements/v023/README.md` (§ Régénérer).

| Scénario | Durée | Vérité terrain (musique) |
|---|---|---|
| `build_drop` | 16 s | montée de 8 s puis drop percussif à 10,0 s (+9 dB) |
| `break_resume` | 18 s | break instrumental 8,5–14 s (musique toujours présente), reprise à 14,0 s |
| `cuts` | 12 s | 7 blocs alternés (clair / feutré), frontières à 1,5 · 3,0 · 4,5 · 6,0 · 7,5 · 9,0 · 10,5 s |
| `calm` | 16 s | passage calme, aucun événement structurel attendu |

Les 8 extraits réels (Chopin, Beethoven, chœur, électro, stéréo large ; licences dans `app/src/test/resources/v021/manifest.json` et `docs/OPEN_SOURCE_V021.md`) sont les mêmes que le banc v0.21.

## 3. Ordre d'écoute recommandé

Pour **chaque** scénario puis **chaque** extrait réel, écouter dans cet ordre, au casque, sans changer le volume :

1. **Original** (`source` / `original`) — référence PCM intacte.
2. **DIRECTOR** — référence v0.22 inchangée (lit d'atmosphère discret, aucun cue de scène).
3. **CINEMATIC** — mise en scène cinématographique.
4. **DREAMSCAPE** — scènes oniriques et repos explicites.
5. **Preset spatial seul** (`preset_spatial`) — traitement spatial brut, sans SMART.
6. **SMART combiné** (`combined`) — CINEMATIC + même preset spatial.
7. **Bus isolé** `_bus_cinematic` puis `_bus_dreamscape` — pour entendre **uniquement** les sons de scène (sources, mouvements, réverbération partagée), sans musique : vérifier qu'aucun lit continu ne subsiste entre les cues et que le bus retombe au silence.

Notes :
- Les fichiers versionnés sont des extraits de 4 s : ils servent à comparer rapidement 1→6 et à écouter le bus isolé ; pour juger une scène complète (surtout DREAMSCAPE : scène de 8,6 s + repos de 11 s), utiliser les WAV complets `sc_calm_*` (16 s) et `scenario_break_resume_*` (18 s).
- Le bus isolé est rendu au niveau exact du mix : il est **volontairement discret** (−25 à −40 dBFS RMS mesurés) ; monter le volume pour l'écouter, puis **revenir à 60 %**.
- Écouter d'abord `calm` (CINEMATIC doit être **totalement silencieux** : seul l'original s'entend ; DREAMSCAPE doit jouer une scène « Pierre dans l'eau calme » puis se taire).

## 4. Grille d'observation par piste (1 = mauvais, 5 = excellent ; O/N pour oui/non)

| Critère | Question | Note / O-N |
|---|---|---|
| Grésillement / souffle | Entend-on un chuintement, un souffle aigu ou un bruit de vagues permanent ? (attendu : **N**) | |
| Bruit blanc | Entend-on un bruit blanc en pseudo-ambiance, entre les cues ou pendant le repos ? (attendu : **N**) | |
| Oscillateur continu | Entend-on une note tenue, un bourdon, une nappe permanente ? (attendu : **N**) | |
| Basse gonflée | Le grave est-il renforcé, baveux, envahissant ? (attendu : **N**) | |
| Voix métalliques | Les voix ou instruments sonnent-ils métalliques, filtrés, « téléphone » ? (attendu : **N**) | |
| Saturation / clipping | Entend-on de la distorsion, des craquements, un écrasement ? (attendu : **N**) | |
| Panoramique permanent | Le son reste-t-il collé à gauche ou à droite ? (attendu : **N** ; les traversées de cut passent puis reviennent) | |
| Déséquilibre L/R | Le morceau semble-t-il tirer d'un côté ? (attendu : **N**, 5 = parfaitement centré) | |
| Masquage de la musique | Voix, percussions, détails sont-ils masqués par les effets ? (5 = musique intacte au premier plan) | |
| Réverbération excessive | La réverbération est-elle trop longue, trop dense, « cathédrale » ? (attendu : **N**) | |
| Synchronisation / latence | Un son arrive-t-il visiblement après l'événement musical (drop, cut, reprise) ? (attendu : **N** ; noter la latence perçue) | |
| Silence / repos | Le moteur sait-il ne rien jouer entre les scènes et pendant le repos ? (O/N) | |
| Naturel des sons | Les sons (goutte, verre, souffle, voile, impact) semblent-ils appartenir au morceau ? (1–5) | |
| Scène DREAMSCAPE | La scène évolue-t-elle (goutte → anneau → verre → souffle) puis s'arrête-t-elle ? (O/N ; 1–5) | |
| Effet réellement perçu | Ce que l'onglet SMART annonce (son, mouvement, scène) correspond-il à ce qui est entendu ? (O/N) | |
| Défauts libres | Décrire : minutage, oreille, son concerné, durée | |

## 5. Questions A/B par matériau

1. **`build_drop` — RISE** : pendant la montée (2–10 s), entend-on une texture qui monte en ampleur et en hauteur (CINEMATIC : voile + riser ; DREAMSCAPE : cordes frottées puis vagues harmoniques) sans jamais couvrir le pad ni la basse ? La montée **suit-elle** la musique (elle n'apparaît pas sur un passage plat) ?
2. **`build_drop` — DROP** : le son d'impact (CINEMATIC : impact + sub-drop + voile, anneau en expansion ; DREAMSCAPE : goutte d'eau + goutte de cristal + notes éthérées + brume, sans sub-drop) tombe-t-il **sur** le kick de 10,0 s, pas 1 s après ? Reste-t-il discret et non « boom » ?
3. **`break_resume` — BREAK** : à 8,5–9,5 s (chute d'énergie, musique toujours présente), la scène se dissipe-t-elle (CINEMATIC : brume en diffusion radiale + verre en écho ; DREAMSCAPE : goutte qui s'efface + souffle + brume) **sans** devenir un bruit de fond ?
4. **`break_resume` — RESUME** : à 14,0 s (retour des percussions et de la basse), la scène **converge-t-elle** vers l'auditeur (CINEMATIC : reverse rise + swell `FAR_TO_NEAR` ; DREAMSCAPE : cristal + verre + souffle en spirale) dans la demi-seconde, sans clic ni retard ?
5. **`cuts`** : sur les frontières de blocs (1,5 · 3,0 · 4,5 · 6,0 · 7,5 · 9,0 · 10,5 s), CINEMATIC émet-il un whoosh **qui traverse réellement** (gauche→droite puis droite→gauche en alternance stricte) au moment de la coupe, et non un panoramique fixe ? Le whoosh s'arrête-t-il après son passage ?
6. **`calm`** : CINEMATIC ne doit **rien** ajouter (NO_OP total, silence numérique du bus) ; DREAMSCAPE doit ouvrir un repos d'au moins 3 s, jouer la scène « Pierre dans l'eau calme » (goutte au centre, anneau, verre en spirale, souffle en profondeur), puis se taire jusqu'à la fin de l'extrait — pas de deuxième scène enchaînée.
7. **Preset seul vs SMART combiné** : le preset spatial seul modifie la largeur et la balance (mesuré : jusqu'à −2,4 dB RMS et jusqu'à 3,18 dB de balance sur les extraits réels) ; en combiné, SMART **ne doit pas** ajouter de modification de balance au-delà de celle du preset (écart mesuré ≤ 0,8 dB) ni changer la musique autrement que par le preset.
8. **DIRECTOR** : doit rester la référence v0.22 (lit d'atmosphère très discret, aucun son de scène, aucun changement de repère par rapport à la v0.22).
9. **CINEMATIC vs DREAMSCAPE** : sur le même extrait, les deux identités doivent s'entendre **différemment** (CINEMATIC : impact, voile, whoosh, sub ; DREAMSCAPE : eau, cristal, verre, souffle, brume, avec des temps de repos).

## 6. Critères d'échec et d'arrêt

Arrêter l'écoute et consigner le défaut (version, extrait, style, minutage, oreille, casque, volume) si l'un des cas suivants est constaté :

- grésillement, souffle ou bruit blanc permanent ou récurrent **dans le bus isolé** (hors musique) ;
- note tenue, oscillateur, nappe ou bourdon permanent dans le bus isolé ou dans le mix ;
- basse gonflée ou distorsion sur la musique (comparer à l'original) ;
- voix ou instruments métalliques imputables au traitement ;
- saturation, craquement ou écrêtage (en particulier volume système à 80–100 % sur un extrait dense) ;
- panoramique permanent (un côté dominant renforcé pendant > 5 s) ou balance décalée de façon audible par rapport à l'original ;
- effet perçu **hors tempo** (retard ≥ 1 s sur un drop, un cut ou une reprise) ;
- effet audible pendant le repos annoncé ou après désactivation de SMART ;
- crash, ANR, coupure, clic à l'activation/désactivation/changement de style.

Un critère noté « N » attendu mais observé « O » est un **échec bloquant** pour une release stable.

## 7. Relevé à consigner (tableau à remplir)

| Date | Appareil / Android | Casque | Volume | Fichier (config) | Note 1–5 | Défauts (O/N + description) | Latence perçue (ms ou « aucune ») | Commentaire |
|---|---|---|---|---|---|---|---|---|
| | | | | | | | | |
| | | | | | | | | |
| | | | | | | | | |

Reporter aussi, pour chaque scénario : le **sens** du whoosh (G→D / D→G) perçu sur `cuts`, la **présence** du son sur le drop à 10,0 s, la **reprise** perçue à 14,0 s, et la **durée du repos** perçue sur `calm` DREAMSCAPE.

## 8. Vérifications sur l'appareil (interface et comportement)

1. **Onglet SMART** : accessible en un appui depuis la navigation principale ; la carte SMART Immersive propose toujours les trois styles **DIRECTOR / CINEMATIC / DREAMSCAPE**.
2. **Sélection ≠ activation** : toucher un style ne démarre rien ; badge « SÉLECTIONNÉ » et mention « non appliqué » tant que le bouton n'est pas pressé ; « ACTIF · APPLIQUÉ » et rendu audio « oui » seulement moteur actif.
3. **Ce que l'UI doit montrer pendant la lecture** (relever pour chaque style, captures à l'appui) :
   - le **mode sélectionné** et le **mode actif** (et l'état de transition s'il diffère) ;
   - l'**analyse** musicale (contexte, énergie, confiance) ;
   - l'**événement détecté** (nom lisible : Montée, Drop / climax, Break, Reprise, Cut, Fin de phrase, Accent rythmique, Transition, Entrée/Sortie de voix, Changement de largeur, Silence — et sa latence mesurée si affichée) ;
   - la **scène** en cours et son temps écoulé ;
   - la **texture** / le **son** et le **mouvement** de chaque cue ;
   - le **son réellement rendu** et l'**état du bus** (voix actives, bus actif / silencieux) ;
   - l'état **NO_OP / repos** (« aucun enrichissement », « repos artistique — aucun effet pendant encore N s ») ;
   - **jamais** la mention « spatialisation active » (ou équivalent) sans mouvement réellement rendu : sur le passage `calm` en CINEMATIC, l'UI doit afficher NO_OP / repos, bus silencieux, et aucune activité de scène.
4. **Cohérence UI ↔ oreille** : à chaque fois que l'UI annonce un son/mouvement rendu, vérifier qu'il est audible dans le mix ; inversement, aucun son ne doit être entendu quand l'UI affiche repos / NO_OP / bus silencieux.
5. **A/B intégré** : basculer original ↔ traité via la comparaison A/B de l'application sur un morceau importé ; le niveau et la balance ne doivent pas sauter ; aucun clic.
6. **Cas limites** : source mono ou très centrée ; source stéréo large ; coupure/réactivation de SMART en cours de cue (arrêt net sans clic, aucun reste) ; changement de style en cours de scène ; changement de morceau en cours de cue ; pause/reprise, écran verrouillé, notification média, appel entrant ; Bluetooth connecté/déconnecté ; 5 bascules de style en 15 s.
7. **Stabilité, échauffement, autonomie** : deux sessions de 15–20 min (une CINEMATIC, une DREAMSCAPE) et une session témoin de 15 min sans SMART, même morceau, même volume, écran éteint. Relever : batterie avant/après (`adb shell dumpsys battery`), mémoire (`adb shell dumpsys meminfo com.sonicsphere | grep TOTAL`), CPU indicatif (`adb shell top -b -n 1 | grep sonicsphere`), température ressentie, crash/ANR (`adb logcat -s SonicSphere AndroidRuntime`).
8. **Captures** : onglet SMART arrêté puis actif en CINEMATIC et en DREAMSCAPE, état repos, un événement détecté ; **aucune capture ni extrait audio de morceau commercial** dans un rapport.

## 9. Ce que ce protocole seul peut valider — et ce qu'il ne peut pas

- **Validé par le banc JVM seulement (hors temps réel, 24 kHz)** : niveaux, crêtes, RMS, balance, énergie du bus, absence d'écrêtage (`out_peak` ≤ −0,26 dBFS), limiteur (0,00 dB de réduction sur les 4 scénarios ; 0,26 dB sur deux extraits réels déjà présents dans la source), comptage des cues (0 cue perdu), horodatage des événements dans les scénarios à vérité terrain. Voir `docs/AB_COMPARISONS_V023.md`.
- **Non validable sans appareil** : le rendu réel du moteur audio Android (AudioTrack, périphérique, sample rate système), la latence de bout en bout, la qualité perçue, l'agrément d'écoute, l'échauffement, l'autonomie, le comportement Bluetooth, la charge CPU réelle sur Pixel 6a.
- **Non prouvé par une mesure** : qu'un cue « rendu » soit audible ou beau. La présence d'un son dans le bus n'est pas une preuve d'écoute réussie.

## 10. Critères d'acceptation pour une release stable

- Sections 3 à 8 exécutées sur **Pixel 6a / Android 16 physique**, grilles remplies pour les 4 scénarios et au moins 3 extraits réels (dont un calme, un dense, un dynamique).
- Tous les critères « attendu : N » de la grille sont **N** (grésillement, bruit blanc, oscillateur continu, basse gonflée, voix métalliques, saturation, panoramique permanent, déséquilibre L/R, réverbération excessive, latence perçue).
- `calm` : CINEMATIC **muet** (aucun ajout) ; DREAMSCAPE joue une scène puis se tait (repos perçu ≥ 5 s sur l'extrait de 16 s).
- `build_drop` : le drop est perçu **sur** le kick de 10,0 s ; la montée suit la musique.
- `break_resume` : break perçu à 8,5–9,5 s, reprise perçue à 14,0 s (± 0,5 s perçu).
- `cuts` : whoosh perçu sur les coupes, avec alternance gauche→droite / droite→gauche et retour au centre.
- Musique prioritaire ≥ 4/5 sur CINEMATIC et DREAMSCAPE ; aucun clic ; aucun effet après désactivation ; aucun crash/ANR.
- UI : aucun affichage de « spatialisation active » sans mouvement réellement rendu ; états NO_OP / repos corrects ; aucune régression de navigation.
- Retour écrit de l'utilisateur donnant son accord explicite pour une release stable.

**Tant que ce protocole n'a pas été exécuté sur un Pixel 6a physique, la v0.23.0-alpha01 reste une pré-release de test.**
