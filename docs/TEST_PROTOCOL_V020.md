# Protocole de test — Sonic Sphere v0.20.0-alpha01

**But :** valider sur **Pixel 6a physique (Android 16)** ce que les tests automatiques (JVM + émulateur API 35) ne peuvent pas prouver : écoute réelle, confort, absence de clics/gens subjectifs, latence, stabilité et autonomie. **Aucune étape de ce protocole n'a été exécutée sur appareil physique** lors de la préparation de la release.

## 0. Matériel et préparation

- Pixel 6a sous Android 16 (ou version la plus récente disponible), écouteurs filaires ou Bluetooth, niveau de volume système fixé à 60 %.
- Installer l'APK `SonicSphere.apk` de la pré-release `v0.20.0-alpha01` (versionCode 27). Vérifier le SHA-256 :
  `0b24abdf1e4366d8478e2e17adc1d2cc7b4b998b0d515a93dee51a9f428fce66`.
- Importer 3 morceaux locaux non commerciaux ou libres : un dense (électro/rock), un calme (nappe/classique), un avec transition nette (montée puis chute). **Ne pas utiliser de morceau commercial** pour les captures ou le partage.
- Créer une note avec : date, modèle, version Android, volume, casque, morceau, style, observations.

## 1. Contrôle visuel (portrait, 1080×2400)

1. Ouvrir **SMART** (écran détaillé) : la section **SMART IMMERSIVE 2.0** doit être en haut, avec 3 grandes cartes DIRECTOR / CINEMATIC / DREAMSCAPE et les descriptions exactes.
2. Vérifier que les 3 cartes sont lisibles sans défiler (ou noter ce qui dépasse) ; tester avec la taille de police système par défaut puis agrandie.
3. Ouvrir **Modes** (WebView) : même section en tête de page, même contenu, clics réactifs.
4. Cocher : ☐ Compose ☐ WebView ☐ Portrait ☐ Paysage (non prioritaire) ☐ Police agrandie.

## 2. Sélection vs activation

Pour chaque combinaison ci-dessous, noter l'état affiché (carte, badge, bannière, bouton) et vérifier qu'**aucun ajout sonore n'est revendiqué à tort** :

| Étape | Action | Attendu |
|---|---|---|
| A | SMART arrêté, toucher DREAMSCAPE | Carte DREAMSCAPE sélectionnée, badge « EN ATTENTE » ; SMART reste arrêté ; bouton ACTIVER visible ; aucun son d'ambiance |
| B | Toucher ACTIVER SMART IMMERSIVE | SMART démarre, DREAMSCAPE passe « ACTIF · APPLIQUÉ » après transition progressive ; bannière honnête |
| C | Toucher CINEMATIC pendant la lecture | CINEMATIC sélectionné immédiatement, badge « EN ATTENTE » / « transition progressive » tant que DREAMSCAPE reste appliqué ; aucun clic audible ; bascule douce vers CINEMATIC |
| D | Toucher DÉSACTIVER | Ambiance coupée sans clic ; ducking relâché sans à-coup ; musique intacte ; état « désactivé » |
| E | SMART actif mais ambiance désactivée | Bannière explique l'état, style non affiché comme appliqué, bouton ACTIVER proposé |
| F | Piste silencieuse / sans enrichissement utile | État NO_OP : « Aucun enrichissement nécessaire », aucun ajout revendiqué, musique inchangée |

## 3. Écoute critique par style (casque, 3 morceaux × 3 styles)

Pour chaque style, écouter au moins 60 s par morceau, comparer A/B (bouton A/B du Studio ou bascule SMART Immersive) et noter de 1 (mauvais) à 5 (excellent) :

- **Naturel** : l'ajout semble-t-il issu du morceau, sans « nappe synthétique » collée ?
- **Non tonal** : perçoit-on une note fixe, un bourdon ou un accord ? (doit être non)
- **Musique prioritaire** : la voix/les instruments restent-ils au premier plan ? Le morceau paraît-il inchangé en niveau ?
- **Balance** : le son semble-t-il centré ou équilibré entre les deux oreilles (pas de tirage à droite) ?
- **Réverbération** : profondeur subtile, pas de brouillard ni de traîne gênante ?
- **Événements** : rares, synchronisés avec les transitions, jamais répétitifs ou tonals ?
- **Absence de clic** : aucun « pop » à l'activation, au changement de style, à la désactivation, au changement de piste.
- **DIRECTOR** : quasi inaudible en A/B direct, aucune dégradation du morceau.
- **CINEMATIC** : ampleur et profondeur perceptibles mais discrètes, pas de dureté.
- **DREAMSCAPE** : atmosphère aérienne et spatialisée, sans effet « qui tourne dans la tête » désagréable ; sur 30 s le mouvement gauche/droite reste doux.

Noter pour chaque style : naturel /5, non-tonal O-N, musique prioritaire /5, balance /5, réverbération /5, événements /5, clics O-N, commentaire libre.

## 4. Cas limites et robustesse

1. **Changement de piste** en cours d'ambiance : pas de clic, nouveau plan après analyse, style conservé.
2. **Pause / reprise**, écran verrouillé, notification média : l'ambiance reprend proprement, pas de double lecture ni de décalage.
3. **Volume système** : monter à 100 % sur un morceau dense (crête source > −2 dBFS) → pas de distorsion audible, pas de pompage permanent (le limiteur doit rester une protection brève).
4. **Changement de style répété** (5 bascules en 15 s) : pas de clic, pas de pic, pas de blocage UI.
5. **SMART arrêté / relancé** pendant lecture ; **mode différent** (MIX, autre mode) puis retour SMART : sélection conservée, état cohérent.
6. **Appel entrant / perte de focus audio** (si testable) : reprise sans clic.
7. **Sélecteur d'appareil Bluetooth** : connexion/déconnexion en cours de lecture → pas de crash, ambiance cohérente.
8. **Captures** : capturer l'écran SMART (3 cartes visibles) et l'état actif, puis vérifier la lisibilité.

## 5. Stabilité, batterie, mémoire

- Utiliser l'application 15 min en lecture avec SMART Immersive actif (DREAMSCAPE puis CINEMATIC) ; relever :
  - batterie avant/après (Paramètres > Batterie, ou `adb shell dumpsys battery`),
  - mémoire de l'app (`adb shell dumpsys meminfo com.sonicsphere | grep TOTAL`),
  - absence de crash / ANR.
- Optionnel : `adb logcat -s SonicSphere AndroidRuntime` pendant la session et vérifier l'absence d'exception.
- Relever CPU approximatif via `adb shell top -b -n 1 | grep sonicsphere` (valeur indicative, pas un benchmark).

## 6. Diagnostic et collecte

- Relever les valeurs affichées dans le panneau diagnostic SMART Immersive : style appliqué, état SMART, état du bus, textures rendues, événements (sélectionnés/rendus), note d'activité du limiteur.
- En cas de problème audio : décrire le moment exact (style, action, morceau, position), joindre capture et extrait `adb logcat -d -s SonicSphere` si possible.

## 7. Critères d'acceptation pour une release stable

- Tous les points des sections 1, 2 et 4 validés sur Pixel 6a / Android 16 physique.
- Aucun clic, pop ou pompage permanent perçu sur les 3 styles.
- Aucun tirage subjectif à droite ; DREAMSCAPE jugé confortable sur 60 s.
- Scores d'écoute : musique prioritaire ≥ 4/5 sur les 3 styles ; naturel ≥ 4/5 pour DIRECTOR et CINEMATIC ; non-tonal = O pour les 3 styles.
- Aucun crash/ANR en 15 min ; surconsommation batterie acceptable (à comparer à la lecture sans SMART Immersive).
- Retour écrit de l'utilisateur donnant son accord explicite pour une release stable.

**Tant que ce protocole n'a pas été exécuté sur appareil physique, la v0.20.0-alpha01 reste une pré-release de test.**
