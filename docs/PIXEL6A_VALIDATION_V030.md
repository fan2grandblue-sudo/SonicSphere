# Validation Pixel 6a / Android 16 — v0.30

## Statut
**NON RÉALISÉE.** Aucun Pixel 6a, aucun Android 16, aucun émulateur, aucun test instrumenté n'était
disponible pendant cette session. Aucune écoute humaine n'a été faite. Les chiffres JVM desktop ne
sont pas des mesures appareil.

## Protocole à exécuter
1. Installer `SonicSphere.apk` (versionCode 37, `com.sonicsphere`, signature Release v2) sur Pixel 6a
   Android 16 ; vérifier SHA-256 avant installation.
2. Tester avec fichiers locaux WAV/MP3 importés, puis YouTube et Musicolet en capture externe.
3. Pour chaque mode SMART (DIRECTOR, CINÉMATIQUE, DREAMSCAPE) et les presets 3D/4D/8D/16D/360,
   écouter sur haut-parleur du téléphone **et** casque filaire ; noter :
   - scène centrée ou non, dérive gauche/droite, changement de côté pendant le morceau ;
   - perception de largeur, profondeur, mouvement, hauteur ;
   - différences DIRECTOR / CINÉMATIQUE / DREAMSCAPE ;
   - présence de Reverb Room (off/on, pas imposée, pas coupée brutalement) ;
   - basses, voix, pompage, craquements, coupures sur morceaux chargés en basses ;
   - transitions, pauses, reprises, changement de morceau, changement de mode.
4. Tester les morceaux de référence s'ils sont disponibles : « I Really Want to Stay at Your House »,
   « Hikaru Nara » (Your Lie in April OP1), « Grand Blue » de Shōnan no Kaze (Grand Blue OP1) (Hikaru Nara), « Black Sorrow — Alien Stage ». **Non testés ici.**
5. Mesurer : stabilité audio (aucun underrun), latence perceptible, CPU/chauffe/consommation
   (`adb shell dumpsys batterystats`, `top`, `dumpsys meminfo com.sonicsphere`), mémoire (PSS/RSS),
   comportement en arrière-plan, verrouillage d'écran, notifications.
6. Consigner les résultats par matériau et par mode ; ne pas convertir une impression en chiffre.

## Critères de sortie de phase (non validés ici)
- Aucune orientation accidentelle ni dérive non intentionnelle.
- Spatialisation perceptible au-delà du simple L/R dans les trois modes, avec différences audibles.
- Aucun pompage voix/basses audible, aucun craquement, aucune coupure de transition.
- Reverb Room non permanente, fondue sans coupure, A/B convaincant.
- Intelligence musicale utile sans classifications fantaisistes ; abstention crédible.
- Score pré-calculé suivi sans coupure, repli temps réel fluide.
