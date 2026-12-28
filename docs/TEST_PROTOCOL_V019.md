# Protocole de validation utilisateur — Sonic Sphere v0.19.0-alpha01 (Pixel 6a / Android 16)

**Statut de ce protocole : NON EXÉCUTÉ.** Aucun Pixel 6a, aucun Android 16 et aucune sortie audio ne sont disponibles dans l'environnement de développement. Les cases restent à cocher par le testeur physique. Ne pas considérer la v0.19 comme validée à l'écoute avant ce protocole.

**Matériel cible :** Google Pixel 6a sous Android 16 (API 36), écouteurs filaires ou Bluetooth, puis haut-parleur du téléphone.
**APK :** `SonicSphere.apk` (v0.19.0-alpha01, versionCode 26, SHA-256 `2980e8ad338be3321c47ad6b5a04950b0ac235084712e7554a17820fdc220d3b`), Android 10 minimum (minSdk 29), cible API 35.

## 0. Installation et contrôle

- [ ] Copier l'APK sur le Pixel 6a et vérifier le SHA-256 (`sha256sum` ou application de hachage) : identique à celui ci-dessus.
- [ ] Installer (autoriser les sources inconnues si demandé). Package `com.sonicsphere`, version `0.19.0-alpha01` (26).
- [ ] Lancer l'application, vérifier l'absence de crash au démarrage et la migration des réglages existants.
- [ ] Importer 3 à 5 morceaux locaux de styles différents : voix dense, électronique rythmé, acoustique calme, morceau avec montées/drops marqués, morceau très chargé.

## 1. Visibilité et compréhension des styles (SMART Immersive)

- [ ] Ouvrir l'écran **SMART** : la carte **« SMART Immersive 2.0 — Direction sonore »** est visible en haut, juste sous le bouton Démarrer/Arrêter SMART, avec les trois boutons **DIRECTOR**, **CINEMATIC**, **DREAMSCAPE** lisibles sans défiler.
- [ ] Chaque bouton affiche un libellé en majuscules et une description courte.
- [ ] Lire les descriptions : Director = discret/respect du morceau ; Cinematic = cordes, cuivres, tension, impacts ; Dreamscape = cristaux, chœur éthéré, souffle, mouvement.
- [ ] Vérifier que l'ancienne carte de styles en bas de page n'existe plus (pas de doublon).

## 2. Activation par clic sur un style

- [ ] SMART arrêté, ambiance désactivée : appuyer sur **CINEMATIC**. SMART démarre, l'ambiance s'active, le badge « ACTIF dans le moteur » apparaît (ou « Analyse en cours… » puis actif après quelques secondes de musique).
- [ ] Le statut affiché n'est jamais « Direction sonore appliquée » si aucun son d'ambiance n'est audible.
- [ ] Pendant les 5 premières secondes : statut **« Analyse en cours… »** puis **« Mode local de secours utilisé »** (si les modèles IA sont désactivés ou froids) ou **« Direction sonore appliquée »** (si CLAP2-M/emotion42 ont fourni une prédiction fraîche).
- [ ] Appuyer sur **DIRECTOR** pendant la lecture : le changement est progressif (le lit décroît en ~1–2 s, pas de coupure sèche), le badge « ACTIF dans le moteur » reste cohérent, le style sélectionné est bien DIRECTOR.
- [ ] Appuyer sur **DREAMSCAPE** : même vérification ; le lit devient cristallin/onirique, avec une ondulation panoramique douce.
- [ ] Quitter l'écran SMART puis y revenir : le style sélectionné est conservé.
- [ ] Fermer complètement l'application, la relancer : le style et l'activation sont persistés et de nouveau affichés.

## 3. Écoute comparée des trois styles (A/B à l'oreille)

Pour chaque morceau, écouter 30 à 45 s par style, au même volume, casque puis haut-parleur, et noter :

| Morceau | DIRECTOR ressenti (0–5) | CINEMATIC ressenti (0–5) | DREAMSCAPE ressenti (0–5) | Meilleur style | Gêne / défaut |
|---|---|---|---|---|---|
| Voix dense | | | | | |
| Électronique rythmé | | | | | |
| Acoustique calme | | | | | |
| Montées / drops | | | | | |
| Morceau très chargé | | | | | |

Points à écouter :
- [ ] **DIRECTOR** : discret, ne masque pas les voix, pas de basses envahissantes, pas de brillance agressive ; sur morceau déjà riche, statut **« Aucun enrichissement nécessaire »** et aucune ambiance ajoutée.
- [ ] **CINEMATIC** : cordes/cuivres perceptibles, profondeur stéréo plus large, montée/impact aux moments de tension. Vérifier que l'impact n'arrive pas au hasard du silence et ne casse pas le rythme.
- [ ] **DREAMSCAPE** : timbre cristallin/aérien, chœur éthéré, respiration organique, sensation flottante avec lent balancement gauche/droite (pas de gêne ni de vertige ; vérifier que le volume ne « pompe » pas d'une oreille à l'autre).
- [ ] **Différence** : les trois styles sont-ils clairement distincts sans regarder l'écran ? Lesquels se ressemblent trop ?
- [ ] **Volume** : pas de saut de volume lors du passage d'un style à l'autre ; pas de saturation ou de distorsion audible (limiteur doux).
- [ ] **Voix** : sur les morceaux chantés, aucun chœur/corde ne brouille la voix (Voice Anchor).
- [ ] **Silence / fin de morceau** : le lit s'arrête immédiatement dans le silence ; aucun résidu, clic ou traîne après la fin.
- [ ] **Changement de piste** : l'ambiance se réinitialise et redémarre proprement sur le nouveau morceau.

## 4. Événements liés à la musique

- [ ] Sur un morceau avec refrain ou drop marqué en CINEMATIC : un impact doux ou une montée est audible **au moment du drop/refrain**, pas pendant un couplet calme.
- [ ] Deux événements ne se suivent pas brutalement : respect du cooldown (≥ 8 s CINEMATIC, ≥ 10 s DREAMSCAPE) et pas deux fois le même accent de suite.
- [ ] En DREAMSCAPE : pluie de cristaux/balayage/éclosion, jamais l'impact cinématographique.
- [ ] En DIRECTOR : aucun événement ponctuel.
- [ ] En cas de doute, noter le minutage exact (mm:ss) de chaque événement perçu et le passage musical correspondant.

## 5. Repli local et modes de statut

- [ ] Désactiver les modèles IA dans les réglages SMART (ou attendre avant la première prédiction) et lire un morceau : SMART Immersive continue de fonctionner, statut **« Mode local de secours utilisé »**, jamais de silence total.
- [ ] Désactiver complètement SMART Immersive (interrupteur) : le lit s'arrête, le statut n'affirme plus « appliqué ».
- [ ] Faire apparaître les quatre statuts attendus : « Analyse en cours… », « Direction sonore appliquée », « Mode local de secours utilisé », « Aucun enrichissement nécessaire » (ce dernier surtout en DIRECTOR sur morceau très riche). Noter si l'un d'eux est impossible à obtenir.

## 6. Stabilité, performances et Android 16

- [ ] Laisser jouer 30 minutes en DREAMSCAPE (style le plus lourd : 3 couches + espace long) : aucun crash, aucune coupure, pas de clic.
- [ ] Relever dans les options développeur / batterie : usage CPU, mémoire (PSS), température, consommation approximative, latence audio perçue (changement de style, démarrage/arrêt). Comparer avec l'ambiance désactivée.
- [ ] Verrouiller l'écran, recevoir une notification, passer un appel ou débrancher le casque Bluetooth : le moteur reprend proprement, sans double lecture ni silence permanent.
- [ ] Vérifier la compatibilité Android 16 (API 36, application ciblant API 35) : autorisations, service de premier plan, lecture en arrière-plan, fichier local, WebView des visualiseurs.
- [ ] Vérifier l'absence de régression v0.18 : centrage stéréo (pas d'oreille droite plus forte en 3D/Horizon), orbites, Ambisonics, modes MIX/SMART classiques, égaliseur.

## 7. Rapport à renvoyer

Indiquer : modèle et build Android exacts, type d'écouteurs, morceaux testés (titre/style), tableau d'écoute §3, minutages des événements §4, statuts observés §5, mesures §6, captures d'écran de la carte SMART Immersive (les 3 boutons + statut), et tout crash (logcat). Sans ce retour, la v0.19.0-alpha01 reste **validée en JVM uniquement**.
