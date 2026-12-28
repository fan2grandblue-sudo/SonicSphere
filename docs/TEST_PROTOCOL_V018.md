# Protocole de validation utilisateur — Sonic Sphere v0.18.0-alpha01 (Pixel 6a)

Ce protocole sert à valider à l'écoute l'APK Release **v0.18.0-alpha01** sur le Pixel 6a.
Il ne remplace pas les tests JVM déjà réussis : il vérifie ce que seules les oreilles et le
matériel réel peuvent confirmer.

## 0. Version testée

| Information | Valeur |
|---|---|
| Version | `0.18.0-alpha01` |
| versionCode | `25` |
| Paquet | `com.sonicsphere` |
| Commit | `592e66f3703880a555c9605948e132f86e764533` (code) · tag `v0.18.0-alpha01` = `2ac3fe2` (code + protocole et fiche) |
| Taille de l'APK | `144 089 347 octets` |
| SHA-256 | `727ae6168082474e85e95cc1ac994dd6f35afa74467d0b567ff0fb449ae0b04a` |
| Architecture | `arm64-v8a` |
| Signature | APK Release, schéma v2, RSA 4096 (`CN=Sonic Sphere`) |
| Android | Android 10 minimum (API 29), cible Android 15 (API 35) |

L'APK est celui du code au commit `592e66f` (le tag `v0.18.0-alpha01` pointe sur `2ac3fe2`, qui ajoute
seulement ce protocole et la fiche de version) : la somme SHA-256 ci-dessus a été vérifiée sur le fichier,
et l'APK contient bien les chaînes de la v0.18 (`Artistic Atmosphere (3 modes)`,
`Cinematic : jusqu'à…`, `triggerAtmosphereEvent`, `DECODE_WIDTH`).

**Important :** aucun journal de mesure supplémentaire n'a été ajouté dans l'APK, pour qu'il
corresponde exactement au SHA-256 ci-dessus. Les mesures gauche/droite chiffrées sont fournies
par les tests JVM (section 8). Sur l'appareil, vous disposez déjà de :
- la **corrélation L/R**, la crête, le RMS et le CPU par bloc sur l'écran **Accueil** ;
- le bouton **« Tester bypass A/B »** dans l'écran **Diagnostic** ;
- la prévisualisation du **plan d'ambiance** et l'état de l'**IA musicale locale** dans **SMART**.

## 1. Matériel et conditions

- Pixel 6a sous Android 16, chargé, température normale.
- **Un seul casque**, utilisé pour tous les tests, avec le même positionnement (branche gauche à
  gauche). Éviter de changer de casque en cours de protocole. Un casque filaire évite les
  variations de volume/codec Bluetooth ; sinon, noter le codec Bluetooth utilisé.
- Dans **Paramètres Android → Son et vibration** : désactiver « Son adaptatif » (Adaptive Sound).
  Dans l'application de musique du casque, désactiver tout mode spatial, égaliseur ou « volume
  égalisé ». Garder le même volume média (par exemple 50–60 %) pendant tous les tests.
- Fermer les autres applications audio (sauf pour le test 0).
- **Un même morceau de référence** pour toutes les comparaisons : stéréo, avec une voix ou un
  instrument central, 3 à 5 minutes. Choisir un morceau que vous connaissez bien. Pour les
  bruitages (test 6), ajouter si possible un morceau avec un changement de section net
  (couplet → refrain) ou un second morceau.
- Noter le nom du morceau, le casque, la version d'Android et le volume. Ne pas changer de
  réglage entre deux lignes du tableau.

## 2. Installation

1. Télécharger l'APK de la pré-release `v0.18.0-alpha01` : asset **`SonicSphere.apk`**
   (`https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/v0.18.0-alpha01/SonicSphere.apk`).
   La copie fournie dans le chat s'appelle `SonicSphere_v0.18.0-alpha01.apk` : mêmes octets.
   Copier l'APK sur le téléphone ou utiliser `adb` :
   ```bash
   adb install -r SonicSphere.apk
   ```
2. Vérifier le SHA-256 avant installation (PC) :
   - Linux : `sha256sum SonicSphere.apk`
   - Windows : `certutil -hashfile SonicSphere.apk SHA256`
   - macOS : `shasum -a 256 SonicSphere.apk`

   Le résultat doit être :
   `727ae6168082474e85e95cc1ac994dd6f35afa74467d0b567ff0fb449ae0b04a`
3. Installation manuelle : ouvrir le fichier APK dans l'application Fichiers, puis autoriser
   « Installer des applications inconnues » pour cette application si Android le demande.
4. L'APK est signé avec la même clé Release que la v0.17 : l'installation par-dessus la v0.17
   doit fonctionner sans perte de données (versionCode 25 > 24). Si Android refuse, désinstaller
   l'ancienne version puis réinstaller, et le signaler.
5. Ouvrir Sonic Sphere, importer le morceau de référence dans la bibliothèque, le lancer.
6. Vérifier dans **Diagnostic** : appareil, Android, fréquence d'échantillonnage, route de
   sortie, et « Service démarré : Oui ».

## 3. Repères de l'application

- **Accueil** : bouton **Bypass** (`Bypass` / `Bypass actif — signal original`), commandes
  rapides, mesures (crête, RMS, corrélation L/R, CPU par bloc, sortie).
- **Modes** : liste des préréglages, classés en catégories : *Origine* (Stereo Reference),
  *Spatial* (7 modes), *Espace & ambiance* (8 modes), etc. « Appliquer ce mode » active le
  préréglage.
- **SMART** : bouton **Démarrer SMART / Arrêter SMART**, personnalités **SMART Balanced** et
  **SMART Immersive**, modèles IA locaux, carte **« SMART Immersive — Artistic Atmosphere
  (3 modes) »** avec l'interrupteur **« Activer l'ambiance artistique »** et les boutons
  **Director / Cinematic / Dreamscape**.
- **Diagnostic** : bouton **« Tester bypass A/B »**, état du moteur, route de sortie, couches
  actives, conflits.

**Point très important :** tant que **SMART est démarré**, c'est SMART qui choisit le profil et
les couches ; changer le préréglage d'espace de base ne change pas le rendu. Pour tester les
préréglages d'espace (test 2), **arrêter SMART d'abord** (écran SMART → « Arrêter SMART »).
Vérifier sur l'écran Accueil que « Bypass » n'est pas actif (sinon appuyer dessus).

## 4. Déroulé des tests

Prévoir environ 60 à 75 minutes au total. Cocher au fur et à mesure dans la grille (section 5).
Écrire l'heure et la durée de chaque écoute : c'est plus utile qu'une note globale.

### Test 0 — Le déplacement à droite existe-t-il sans Sonic Sphere ?

But : distinguer un problème du téléphone/casque d'un problème de l'application.

1. Dans une **autre application de musique** (lecteur local ou streaming), lire le morceau de
   référence 60 s avec le même casque et le même volume. Écouter si le son est attiré à droite.
2. Ouvrir Sonic Sphere, activer **Bypass** (« Bypass actif — signal original ») ou le mode
   **Stereo Reference (Original)**, lire les mêmes 60 s.
3. Comparer les deux écoutes.

Noter : attirance à droite dans l'autre lecteur (oui/non), dans le bypass Sonic Sphere
(oui/non), et si les deux sont identiques.

### Test 1 — Lecture originale sans DSP

1. Bypass actif (ou Stereo Reference). Bruit de fond coupé, volume inchangé.
2. Écouter 60 s.
3. Sur Accueil, noter la **corrélation L/R** (proche de 1 pour un morceau mono, variable pour
   un morceau stéréo).

Attendu : le son est celui du morceau, centré comme dans tout autre lecteur, sans mouvement,
sans réverbération ajoutée.

### Test 2 — Chaque préréglage d'espace (SMART arrêté, Bypass inactif)

Pour chaque ligne : Modes → catégorie → mode → « Appliquer ce mode », puis écouter au moins
**60 à 90 secondes** (assez pour couvrir plusieurs cycles des orbites). Ne pas changer de
morceau. Noter pour chaque mode : centré / attiré à droite / attiré à gauche / mouvement
naturel / gênant.

Repères attendus (mesures JVM sur bruit centré) :

| Mode | Attendu |
|---|---|
| **3D Spatial** | Statique, **centré** ; léger enveloppement et réverbération courte. Avant la v0.18, il était bloqué à droite (+5,6 dB) : ce défaut ne doit plus être présent. |
| **Binaural / Headphone 3D** | Centré, image nette au casque. |
| **360° Immersive** | Large et enveloppant, centré, pas d'attirance persistante d'un côté. |
| **Ambisonics FOA** | Rotation douce (±2,2 dB au maximum, un tour en 20 s) ; ne doit jamais coller durablement à une oreille. |
| **4D Motion** | Orbite lente (±12 dB), alternance gauche/droite à chaque demi-tour (~4,5 s), moyenne centrée. |
| **8D Orbit** | Orbite plus rapide (±12 dB, période ~5,6 s), alternance symétrique gauche/droite. |
| **16D Multilayer** | Quatre trajectoires superposées ; le son se déplace mais la moyenne reste centrée. |
| **Horizon** | Centré, sensation de distance. Avant la v0.18 : +3,6 dB à droite. |
| **Concert / Live**, **Cinema**, **Ambient / Enveloppant**, **Focus**, **Gaming**, **Reverb / Room** | Centrés, traitements discrets ; aucune attirance durable d'un côté. |

Noter en particulier, pour 4D/8D/16D : le mouvement est-il agréable, fluide, sans à-coups ni
gêne ? Pour Ambisonics : reste-t-il bloqué d'un côté plus de 5 secondes ?

### Test 3 — SMART Balanced

1. Arrêter Bypass. Écran SMART → « Démarrer SMART », choisir **SMART Balanced**.
2. Attendre 10 à 15 s (premier diagnostic), puis écouter 2 à 3 minutes.
3. Noter le profil choisi (carte « Décision en cours »), l'intensité, et si le son est centré.
4. Écouter un passage calme et un passage fort.

Attendu : amélioration discrète et fidèle, aucun mouvement ajouté, aucune attirance à droite
(le profil de départ est 3D Spatial corrigé), aucun craquement.

### Test 4 — SMART Immersive

1. Écran SMART → choisir **SMART Immersive**, laisser SMART démarré.
2. Écouter 3 minutes (même morceau).
3. Observer la carte « Combinaison d'effets construite par le directeur » (couches `art_space`,
   `art_envelop`, `art_motion`, `art_ambience`…) et la stabilité du son.

Attendu : profondeur, largeur, mouvement lent (≤ 0,10 Hz), réverbération ≤ 10 %, **aucune
interférence, coupure ni craquement**. L'image reste centrée en moyenne ; les couches bougent
lentement.

### Test 5 — Les trois modes Director, Cinematic et Dreamscape

Prérequis :
1. SMART démarré (peu importe la personnalité, mais **SMART Immersive** est le mode prévu).
2. Dans SMART, section **« Modèles IA locaux (option) »** : « Autoriser les modèles IA locaux »
   activé. Le mode économie de ressources peut rester désactivé.
3. Lire le morceau 15 à 30 s et attendre que la section **« IA musicale locale — CLAP2-M +
   emotion42 »** affiche une prédiction réelle (valence, arousal, confiance, émotions). Sans
   cette prédiction fraîche, le directeur s'abstient volontairement (voir section 6).
4. Dans la carte **« SMART Immersive — Artistic Atmosphere (3 modes) »**, activer
   **« Activer l'ambiance artistique »**.

Pour chaque style : appuyer sur le bouton, lire 2 à 3 minutes, vérifier la ligne
**« Plan d'ambiance artistique — prévisualisation »** (textures, %, mention « appliqué au bus
d'ambiance ») et écouter.

| Style | Attendu |
|---|---|
| **Director** | Une seule texture, niveau discret (plafond 10 %), **aucun bruitage**. Le morceau reste au premier plan. |
| **Cinematic** | Jusqu'à deux textures, plus présentes (plafond 18 %), et **bruitages doux** lors des transitions détectées. |
| **Dreamscape** | Jusqu'à trois textures (plafond 26 %), ambiance la plus présente, avec bruitages. |

Noter : le style est-il perceptiblement différent des deux autres ? L'ambiance est-elle
distincte de la musique sans la masquer ? Le son reste-t-il centré ? Le plan affiché change-t-il
quand vous changez de style ?

### Test 6 — Bruitages et ambiances

Conditions : SMART démarré, « Activer l'ambiance artistique » activé, style **Cinematic** ou
**Dreamscape**, IA locale ayant une prédiction valide. Le style **Director** ne produit aucun
bruitage, par conception.

1. Lire un morceau avec un changement net (couplet → refrain) ou enchaîner deux morceaux
   contrastés. Attendre au moins 15 s après l'activation.
2. Écouter un **bruitage** : carillon doux, nappe montante ou étincelle, d'environ 2,6 s, ajouté
   à la musique sans la couper. Deux bruitages sont espacés d'au moins 8 s.
3. Vérifier qu'il est **réellement audible** (pas seulement affiché), qu'il ne sature pas, qu'il
   ne tire pas d'un côté, et qu'il ne ressemble pas à un clic ou à un défaut.
4. Répéter avec l'autre style (Cinematic puis Dreamscape).

Si aucun bruitage n'apparaît : noter la confiance IA, la valence/arousal, la présence de
« transition » dans l'historique IA, le style actif et la durée d'écoute (voir section 6).

### Test 7 — Transitions entre modes

1. Pendant la lecture, enchaîner : 3D Spatial → 8D Orbit → 16D Multilayer → 360° Immersive →
   Ambisonics FOA → 3D Spatial.
2. Puis : SMART Balanced → SMART Immersive → 3D Spatial → arrêter SMART.
3. Tester aussi le bouton Bypass (actif / inactif) plusieurs fois.
4. Répéter la série 5 à 10 fois, avec des changements rapides (1 s) et lents (10 s).

Attendu : pas de clic, pas de coupure, pas de son qui reste bloqué à droite après le retour à un
mode centré (le retour au centre doit prendre moins d'une seconde), pas d'interférence.

### Test 8 — Lecture prolongée (15 à 20 minutes)

1. Lire une playlist ou le morceau de référence en boucle pendant 15 à 20 minutes, SMART
   Immersive actif, Artistic Atmosphere activée avec Cinematic ou Dreamscape.
2. Toutes les 2 à 3 minutes, changer de morceau ou de style, sans arrêter la lecture.
3. Surveiller : craquements, coupures, interférences, éventuels clics, échauffement du téléphone,
   autonomie, et sur Accueil/Diagnostic : **CPU (temps de rendu)** et **ms/bloc**.
4. Noter l'heure de tout incident.

Attendu : aucune coupure, aucun craquement, CPU stable (relevé indicatif à noter).

## 5. Grille de notation à remplir

Copier ce tableau dans votre réponse. Exemple de ligne remplie :
`| 2 | 3D Spatial | 90 s | Oui | Non | — | — | Non | centré, réverbération légère |`

| # | Mode / test | Durée | Centré ? | Bloqué à droite ? (durée) | Mouvement naturel ? | Bruitage entendu ? | Clics / coupures ? | Remarques |
|---|---|---|---|---|---|---|---|---|
| 0 | Autre lecteur (hors application) | 60 s | | | — | — | | |
| 0 | Sonic Sphere Bypass | 60 s | | | — | — | | |
| 1 | Original / Stereo Reference | 60 s | | | — | — | | |
| 2 | 3D Spatial | 90 s | | | | — | | |
| 2 | Binaural / Headphone 3D | 90 s | | | | — | | |
| 2 | 360° Immersive | 90 s | | | | — | | |
| 2 | Ambisonics FOA | 90 s | | | | — | | |
| 2 | 4D Motion | 90 s | | | | — | | |
| 2 | 8D Orbit | 90 s | | | | — | | |
| 2 | 16D Multilayer | 90 s | | | | — | | |
| 2 | Horizon | 90 s | | | | — | | |
| 2 | Concert / Live | 60 s | | | — | — | | |
| 2 | Cinema | 60 s | | | — | — | | |
| 2 | Ambient / Enveloppant | 60 s | | | — | — | | |
| 2 | Focus | 60 s | | | — | — | | |
| 2 | Gaming | 60 s | | | | — | | |
| 2 | Reverb / Room | 60 s | | | — | — | | |
| 3 | SMART Balanced | 2–3 min | | | — | — | | profil : |
| 4 | SMART Immersive | 3 min | | | | — | | |
| 5 | Director | 2–3 min | | | — | (attendu : non) | | |
| 5 | Cinematic | 2–3 min | | | — | | | |
| 5 | Dreamscape | 2–3 min | | | — | | | |
| 6 | Bruitage Cinematic | — | | | — | | | |
| 6 | Bruitage Dreamscape | — | | | — | | | |
| 7 | Transitions (mode → mode) | 5–10 essais | | | | — | | |
| 7 | Transitions Bypass | 5–10 essais | | | — | — | | |
| 8 | Lecture prolongée | 15–20 min | | | | | | CPU : |

Informations à joindre : morceau, casque (modèle, filaire/Bluetooth), volume, version Android,
et pour chaque problème : mode, heure, durée, description (centré / droite / gauche / gêne).

## 6. Limites liées à l'absence de prédiction IA

- L'ambiance artistique (les 3 styles) **ne produit rien sans prédiction fraîche** du modèle
  local CLAP2-M + emotion42 : valence et arousal finis, confiance ≥ 0,25. C'est voulu (« ne
  jamais deviner »).
- Le modèle analyse une fenêtre glissante de **10 s** : la première prédiction arrive après
  ~10 à 20 s de lecture (davantage en « mode économie de ressources » : inférence toutes les
  12 s). Si « Autoriser les modèles IA locaux » est désactivé, ou si l'inférence échoue, le
  directeur s'abstient et aucune ambiance ni bruitage n'est joué.
- Si la musique est silencieuse, saturée ou si le signal est trop faible, le plan s'arrête.
- Les **bruitages** n'existent qu'en **Cinematic** et **Dreamscape**, et seulement quand le
  modèle signale une **transition** (changement de section/émotion), au plus un toutes les 8 s.
  Un morceau sans transition détectée ne déclenche aucun bruitage : ce n'est pas un défaut.
- **Director** ne joue jamais de bruitage, par conception.
- L'ambiance n'est active que si **SMART est démarré** et que l'interrupteur « Activer l'ambiance
  artistique » est activé.
- La valence/arousal n'est pas affichée en temps réel par le moteur audio ; le plan est
  consultable dans SMART (textures, pourcentages, phase : montée, maintien, retrait, abstention).

## 7. Points nécessitant une écoute réelle (non validés par les tests JVM)

- Le **ressenti** de centrage sur chaque préréglage et sur SMART (les tests JVM mesurent un biais
  moyen ≤ 0,03 dB sur les modes statiques, mais ne remplacent pas l'écoute au casque).
- Le caractère agréable des **orbites 4D/8D/16D** (±12–13 dB, voulu par le mouvement).
- La **rotation Ambisonics** (±2,2 dB, période 20 s).
- Le nouveau contenu du **3D Spatial** (étage IMMERSIVE + réverbération 10 %).
- La **perception réelle** des ambiances Director / Cinematic / Dreamscape et des bruitages.
- L'**absence de craquements/coupures** en SMART sur plusieurs minutes.
- La **charge CPU**, la chauffe et l'autonomie sur Pixel 6a.
- Le **comportement du casque/câble** de l'utilisateur (test 0).

## 8. Résultats techniques déjà établis (JVM, avant écoute)

- **500 tests JVM, 0 échec** (`testDebugUnitTest`) ; `assembleDebug` et `assembleRelease` réussis.
- Équilibre L/R (bruit blanc centré, RMS par fenêtre de 1 s) :
  - Bypass : bit-à-bit identique à l'entrée, biais 0,00 dB.
  - 3D Spatial : **−0,00 dB** (avant : +5,57 dB) ; Horizon : **+0,01 dB** (avant : +3,57 dB).
  - Tous les préréglages statiques testés : ≤ 0,03 dB de biais moyen.
  - Ambisonics : −2,20 à +2,20 dB, moyenne +0,04 dB sur 22 s (avant : ±16–18 dB).
  - 4D / 8D / 16D : moyenne +0,37 / +0,32 / −0,08 dB sur 20/18/30 s (orbites symétriques).
  - Transition 8D → 3D : biais résiduel −0,00 dB.
- Atmosphère : audible sur musique à 0,95 FS sans dépasser 0,985 FS ; Director/Cinematic/
  Dreamscape = 1/2/3 textures, plafonds 10/18/26 % respectés ; niveau de sortie croissant entre
  les trois styles (mesures : ≈ −34,5 / −24,4 / −17,3 dBFS RMS en différence face à la musique) ;
  bruitages : 2,6 s, pic 0,16 FS, centrés (biais < 0,5 dB), silence après 3 s ; mixeur arrêté
  automatiquement après extinction.
- Tests dédiés : `V018StereoBalanceTest` (7), `V018AtmosphereAudibleTest` (4),
  `V018SmartImmersiveStylesTest` (2) ; rapport complet : `docs/AUDIT_V018.md`.

Ces mesures sont des mesures numériques du moteur, pas une validation d'écoute.
