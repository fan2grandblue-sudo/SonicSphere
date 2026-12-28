# Protocole de test manuel — Sonic Sphere V0.20 vs V0.21 (Pixel 6a, Android 16)

**But :** comparer **V0.20.0-alpha01** et **V0.21.0-alpha01** sur **Pixel 6a physique (Android 16)** : écoute réelle, confort, absence de bruit de vagues/grésillement, équilibre entre les oreilles, profondeur, mise en scène, stabilité, autonomie. C'est le seul niveau de validation que les tests JVM, l'émulateur API 35 et le banc hors temps réel ne peuvent pas fournir.

> **État :** **aucune étape de ce protocole n'a été exécutée sur appareil physique** lors de la préparation de la release. Il n'y a eu **aucune écoute humaine** de la v0.21. La v0.21.0-alpha01 reste une pré-release de test tant que ce protocole n'est pas rempli et validé par l'utilisateur.

## 0. Niveaux de preuve (à ne pas confondre)

| Niveau | Ce que la v0.21 a | Ce que la v0.21 n'a pas |
|---|---|---|
| Tests unitaires JVM | 559 tests, 0 échec (§ `TEST_REPORT_V021.md`) | — |
| Tests instrumentés Android | 13/13 sur **émulateur API 35** sans audio | Aucun sur appareil physique |
| Mesures hors temps réel | Banc A/B JVM, 8 extraits libres × 3 styles (CSV) | Pas de mesure sur appareil |
| Écoute humaine | — | **Aucune** |
| Tests physiques Pixel 6a | — | **Aucun** |

## 1. Matériel et préparation

- **Pixel 6a physique**, Android 16 (ou version la plus récente disponible), écran 1080×2400.
- **Casque filaire ou Bluetooth** (garder le même pour V0.20 et V0.21), volume système fixé à **60 %** pour toute la comparaison ; noter le casque et le volume.
- Télécharger les deux APK officiels :
  - **V0.20.0-alpha01** : `SonicSphere.apk` (versionCode 27, 144 223 919 octets, SHA-256 `0b24abdf1e4366d8478e2e17adc1d2cc7b4b998b0d515a93dee51a9f428fce66`) depuis la release `v0.20.0-alpha01`.
  - **V0.21.0-alpha01** : `SonicSphere.apk` (versionCode 28, 144 295 697 octets, SHA-256 `0b1e3c233e3a910dc6dd35cbcc1c87114643710338e5420999b87cf5fee03371`) depuis la release `v0.21.0-alpha01`.
  - Vérifier chaque empreinte (`sha256sum`) avant installation. Même clé de signature : la v0.21 s'installe par-dessus la v0.20, et la v0.20 se réinstalle par-dessus la v0.21 (même clé, versionCode plus petit : désinstaller puis réinstaller la v0.20 si Android refuse la régression).
- **3 morceaux de référence** (fichiers locaux fournis par l'utilisateur, importés dans l'application ; **jamais** partagés dans le dépôt, les captures ou les rapports) :
  1. **I Really Want to Stay at Your House** — référence **DIRECTOR** (v0.20 jugée excellente).
  2. **Inertia — My Hero Academia OP** — référence **CINEMATIC** (v0.20 : bruit de vagues/grésillement, déséquilibre oreille droite, profondeur insuffisante).
  3. **Spice and Wolf OP1** — référence **DREAMSCAPE** (v0.20 : mêmes problèmes + manque de mise en scène musicale).
- Prévoir aussi 2–3 morceaux libres/non commerciaux : un calme avec voix, un dense (électro/rock), un avec changement dynamique net (montée puis chute), et un morceau mono ou très centré si disponible. **Ne pas joindre d'extrait de morceau commercial** à un rapport ou une capture.
- Grille de notes papier ou tableur : date, modèle, Android, casque, volume, version (20/21), morceau, style, durée écoutée, notes.

## 2. Protocole d'écoute comparatif (cœur du test)

Pour chaque morceau, faire **d'abord la v0.20** (référence), puis **la v0.21** dans les mêmes conditions (même position, même volume, mêmes passages). Écouter au moins **90 s par style**, dont un passage traversant une transition ou un changement d'énergie ; pour DREAMSCAPE, tenir **3 à 5 minutes** pour juger la durée et le repos.

### 2.1 Grille de notation (1 = mauvais, 5 = excellent ; O/N pour oui/non)

| Critère | Question | V0.20 | V0.21 |
|---|---|---|---|
| Bruit de vagues / grésillement | Entend-on un souffle permanent, un chuintement ou un bruit de vagues artificiel ? (attendu : **N**) | | |
| Équilibre oreille droite | Le son semble-t-il tirer vers l'oreille droite ? (attendu : **N** ; 5 = parfaitement centré) | | |
| Profondeur | Le morceau gagne-t-il une sensation de profondeur, d'espace ? (1–5) | | |
| Mise en scène | L'ambiance évolue-t-elle avec le morceau (calme, montée, rupture, transition) ? (1–5) | | |
| Naturel | L'ajout semble-t-il appartenir au morceau, sans « nappe collée » ? (1–5) | | |
| Non-tonalité | Perçoit-on une note fixe, un bourdon, un accord ? (attendu : **N**) | | |
| Musique prioritaire | Voix et instruments restent-ils au premier plan, niveau intact ? (1–5) | | |
| Silence / repos | Le moteur sait-il ne rien jouer pendant plusieurs dizaines de secondes ? (O/N) | | |
| Discrétion du style | DIRECTOR quasi inaudible ; CINEMATIC ample et discret ; DREAMSCAPE expressif sans excès | | |
| Absence de clic | Aucun « pop » à l'activation, au changement de style, à la désactivation, au changement de piste (O/N) | | |
| Stabilité | Pas de crash, ANR, coupure, grésillement lors d'un pompage (O/N) | | |
| Verdict global | 1–5 ; commentaire libre | | |

### 2.2 Question clé par style et par morceau

1. **DIRECTOR — I Really Want to Stay at Your House** : la v0.21 doit rester **au niveau de la v0.20** (le style est inchangé côté directeur : golden 126 ticks identiques). Vérifier en A/B direct (bascule SMART Immersive activé/désactivé, ou comparaison v0.20/v0.21) : différence jugée nulle ou imperceptible, aucune dégradation.
2. **CINEMATIC — Inertia** : le bruit de vagues/grésillement a-t-il **disparu** ? Le tirage à droite a-t-il **disparu** ? La profondeur est-elle **suffisante** ? La v0.21 doit faire mieux que la v0.20 sur ces trois points ; noter chaque point séparément (mieux / pareil / moins bien).
3. **DREAMSCAPE — Spice and Wolf OP1** : mêmes trois questions, plus la **mise en scène** : l'ambiance change-t-elle entre les passages du morceau ? Le moteur s'arrête-t-il pendant le repos ? Aucun effet permanent ?
4. **Diversité** : sur les 3 morceaux, entend-on **des ambiances différentes** adaptées à chacun plutôt que le même bruitage ?

## 3. Vérifications de la correction DREAMSCAPE (longue durée et latéralité)

1. **Test de centrage à l'aveugle** : casque, morceau centré (voix seule ou morceau mono), DREAMSCAPE actif. Fermer les yeux 30 s ; le son doit rester **entre les oreilles**, sans dérive vers la droite. Refaire sur 3 minutes (le mouvement lent de la v0.21 ne bascule plus l'énergie vers la droite).
2. **Test « oreille droite seule »** : sur un morceau stéréo large (le cas échéant), mettre un seul écouteur à droite 20 s, puis à gauche 20 s, DREAMSCAPE actif : aucun des deux côtés ne doit dominer constamment.
3. **Test des extraits réels** : le banc JVM a mesuré la balance sur 8 extraits libres (écart max 0,51 dB en DREAMSCAPE, 0,36 dB en CINEMATIC, 0,17 dB en DIRECTOR) ; vérifier que l'impression subjective suit ces chiffres (pas de décalage perçu).

## 4. Vérifications de la mise en scène et du silence

1. **Repos artistique** : lancer DREAMSCAPE puis CINEMATIC sur un morceau de 3 min ; observer (et noter le minutage) des plages de **≥ 15–30 s sans aucun ajout d'ambiance** (le morceau reste totalement intact). Utiliser l'onglet SMART (section Mise en scène : « Repos artistique : aucun effet pendant encore N s… ») pour corréler ce qui est affiché et ce qui est entendu.
2. **Observation initiale** : sur un morceau dont le contexte est incertain au départ, l'onglet SMART doit afficher une observation silencieuse (10–14,5 s) sans aucun effet.
3. **NO_OP** : sur une plage sans enrichissement pertinent, l'onglet SMART affiche « Aucun enrichissement nécessaire » et rien n'est ajouté ; vérifier qu'aucun son n'est entendu pendant cet état.
4. **Transitions** : sur un morceau avec montée puis chute, vérifier que la scène évolue (nouvelle palette, éventuel événement ou bloom) au bon moment, avec fondu progressif.
5. **Événements et propagation sphérique** : rares, non tonals, jamais répétés en boucle. Pour un bloom (section « Spatialisation sphérique »), décrire l'impression : naissance au centre, élargissement, éloignement, disparition (illusion stéréo, pas de 3D binaurale réelle).

## 5. Cas limites et robustesse (spatialisation et lecture)

Cocher chaque cas après essai :

- ☐ **Source mono** (ou très centrée) : aucune bascule gauche/droite.
- ☐ **Source stéréo** large : pas d'exagération de largeur, pas de son « dans la tête » désagréable.
- ☐ **Musique à forte séparation gauche/droite** : la séparation d'origine reste perçue, sans bascule vers la droite.
- ☐ **Propagation complète** : un bloom va au bout (centre → élargissement → éloignement → disparition) sans coupure ni clic.
- ☐ **Interruption en cours d'effet** : couper/réactiver SMART Immersive pendant un bloom → arrêt net sans clic, reprise propre.
- ☐ **Désactivation SMART** : l'ambiance cesse **immédiatement** (aucun effet ne continue), la musique reste intacte, aucun clic.
- ☐ **Transition entre deux styles** (DIRECTOR → DREAMSCAPE, CINEMATIC → DREAMSCAPE…) : fondu progressif, badge « transition progressive » tant que le style appliqué diffère, aucun clic.
- ☐ **Changement de morceau** en cours d'ambiance : pas de clic, pas de reste du morceau précédent, nouveau plan après analyse.
- ☐ **Pause / reprise**, écran verrouillé, notification média, appel entrant ou perte de focus audio : reprise propre, sans double lecture ni décalage.
- ☐ **Volume système à 100 %** sur un morceau dense (crête source > −2 dBFS) : pas de distorsion, pas de pompage permanent.
- ☐ **5 bascules de style en 15 s** : pas de clic, pas de pic, UI fluide.
- ☐ **SMART arrêté / relancé** pendant la lecture ; **autre mode (MIX)** puis retour SMART : sélection conservée, état cohérent.
- ☐ **Bluetooth** : connexion/déconnexion en cours de lecture : pas de crash, ambiance cohérente.

## 6. Interface (nouvel onglet SMART et navigation)

1. **Navigation principale** : 5 onglets **Home · Modes · Studio · Presets · SMART** ; SMART est accessible en un seul appui, sans appui long ni écran caché. L'ancien onglet « Visualiseur » n'y figure plus.
2. **Onglet SMART** : en haut la carte **SMART IMMERSIVE 2.0** (3 grandes cartes DIRECTOR / CINEMATIC / DREAMSCAPE, badge d'état, bouton explicite) ; plus bas SMART MUSIC DIRECTOR : **ANALYSE MUSICALE**, **MISE EN SCÈNE**, **ÉTAT RÉEL DES EFFETS**, **SPATIALISATION SPHÉRIQUE**, **RÉGLAGES DES STYLES**, diagnostic audio replié.
3. **Sélection ≠ activation** : toucher un style ne démarre rien ; le badge « SÉLECTIONNÉ » et la ligne « Sélectionné — SMART arrêté, non appliqué » restent affichés tant que le bouton n'est pas pressé ; « ACTIF · APPLIQUÉ » et « Rendu audio : oui » n'apparaissent que moteur actif.
4. **Visualiseur** : retrouver le Visualiseur dans **Réglages → VISUALISATION → Visualiseur** ; vérifier que les 6 visualiseurs fonctionnent toujours.
5. **Modes** : l'onglet Modes ne contient plus les fonctionnalités SMART ; tous les modes et traitements classiques restent accessibles et fonctionnels.
6. **Lisibilité** : essayer avec la **taille de police système par défaut**, puis **agrandie** (Paramètres Android > Affichage > Taille de police) ; noter ce qui déborde ou devient illisible. Portrait 1080×2400 prioritaire ; paysage non prioritaire.
7. **Accessibilité** (optionnel) : TalkBack sur les 5 onglets et la carte SMART ; contraste ; zones tactiles.
8. **Captures** : capturer l'onglet SMART (état arrêté puis actif) et l'entrée Visualiseur des Réglages ; **aucune capture de contenu commercial**.

## 7. Stabilité, batterie, mémoire

- Deux sessions de **15–20 min** en lecture avec SMART Immersive actif (une en CINEMATIC, une en DREAMSCAPE), puis une session témoin de 15 min sans SMART Immersive (même morceau, même volume, écran éteint).
- Relever pour chaque session : batterie avant/après (`adb shell dumpsys battery` ou Paramètres > Batterie), mémoire (`adb shell dumpsys meminfo com.sonicsphere | grep TOTAL`), CPU indicatif (`adb shell top -b -n 1 | grep sonicsphere`), température ressentie, crash/ANR éventuels (`adb logcat -s SonicSphere AndroidRuntime`).
- L'émulateur API 35 (sans audio) a validé 13/13 tests instrumentés ; il ne dit rien de la batterie, de la chauffe ni de la latence réelle. Les mesures CPU JVM (≈ 32–37 µs/bloc d'analyse, 93–156 µs/bloc de rendu, facteur ≥ 70× en moyenne) sont **hors temps réel et sur JVM**, pas sur Pixel 6a.

## 8. Tableau comparatif V0.20 / V0.21 à remplir

| Morceau | Style | Critère | V0.20 (note/obs.) | V0.21 (note/obs.) | Mieux / pareil / moins bien |
|---|---|---|---|---|---|
| I Really Want to Stay at Your House | DIRECTOR | Bruit de vagues N/O · équilibre · naturel · musique prioritaire | | | |
| Inertia — My Hero Academia OP | CINEMATIC | Bruit de vagues N/O · tirage droite N/O · profondeur · mise en scène | | | |
| Spice and Wolf OP1 | DREAMSCAPE | Bruit de vagues N/O · tirage droite N/O · profondeur · mise en scène · repos | | | |
| Morceau libre calme | DREAMSCAPE | Naturel · silence · stabilité | | | |
| Morceau libre dense | CINEMATIC | Musique prioritaire · limiteur (pas de pompage) · stabilité | | | |
| Morceau libre dynamique | DREAMSCAPE | Transition · scène · événement/bloom | | | |

## 9. Collecte en cas de problème

Décrire : version (20/21), morceau (sans l'envoyer), style, minutage exact, action, durée, oreille concernée, casque, volume. Joindre : capture de l'onglet SMART (section diagnostic dépliée), `adb logcat -d -s SonicSphere` si possible. Ne joindre **aucun extrait audio** d'un morceau commercial.

## 10. Critères d'acceptation pour une release stable

- Sections 2 à 6 exécutées sur **Pixel 6a / Android 16 physique**, grilles remplies pour les 3 morceaux de référence.
- **CINEMATIC (Inertia)** : bruit de vagues/grésillement = **N** ; tirage oreille droite = **N** ; profondeur et mise en scène jugées ≥ 4/5 (ou « mieux » que la v0.20).
- **DREAMSCAPE (Spice and Wolf OP1)** : bruit de vagues = **N** ; tirage oreille droite = **N** ; mise en scène ≥ 4/5 ; plages de repos constatées (aucun effet permanent).
- **DIRECTOR** : non-régression confirmée (jugé au moins aussi bon que la v0.20 ; aucune dégradation).
- Musique prioritaire ≥ 4/5 sur les 3 styles ; non-tonalité = **N** ; aucun clic sur les transitions/désactivation ; aucun effet après désactivation.
- Diversité : ambiances perçues différentes entre les 3 morceaux.
- Navigation : SMART accessible en un appui, Visualiseur retrouvé dans Réglages ; aucun débordement bloquant avec la police système par défaut.
- Aucun crash/ANR sur les sessions ; surconsommation batterie acceptable par rapport à la session témoin.
- Retour écrit de l'utilisateur donnant son accord explicite pour une release stable.

**Tant que ce protocole n'a pas été exécuté sur un Pixel 6a physique, la v0.21.0-alpha01 reste une pré-release de test.**
