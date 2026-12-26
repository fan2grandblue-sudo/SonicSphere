# Recherche open source — Sonic Sphere v0.3

Date : 25/12/2026. Objectif : identifier des projets open source pertinents pour le head tracking,
la spatialisation, la visualisation temps réel, les effets audio Android et les overlays flottants,
vérifier licence / activité / compatibilité / performances, puis décider quoi intégrer.

**Décision globale : aucun code tiers n'a été copié ni intégré dans Sonic Sphere v0.3.**
Le moteur DSP Kotlin existant (22 blocs, zéro allocation dans le rendu audio), le visualiseur Compose
Canvas et le service d'overlay natif répondent déjà au besoin sans nouvelle dépendance. Les projets
ci-dessous ont été étudiés comme références et sont documentés pour la suite (roadmap).

## Projets évalués

| Projet | Domaine | Licence | Activité (constatée) | Compatibilité Android | Décision / raison |
|---|---|---|---|---|---|
| [google/oboe](https://github.com/google/oboe) | Audio basse latence C++ (AAudio/OpenSL ES) | Apache-2.0 | Projet Google maintenu, CI active | API 16+, NDK | **Non intégré.** Sonic Sphere utilise `AudioTrack` en Kotlin (48 kHz, blocs 256). Passer à Oboe imposerait un pont JNI et un moteur C++ complet, pour un gain de latence non démontré ici et un risque de régression du DSP testé. Candidat pour une future version si la latence `AudioTrack` s'avère insuffisante sur appareil réel. |
| [ResonanceFX](https://github.com/xeloria/ResonanceFX) | Effets audio système (Magisk/KernelSU), HRTF MIT KEMAR, head tracking 3DoF | GPL-3.0-or-later | Actif (2026) | **Root requis** (module Magisk/KernelSU/APatch) | **Non intégré.** Le traitement système global et le root sont hors périmètre (interdits par les consignes). La licence GPL-3 aurait de plus des implications fortes. Sert de référence pour les mesures publiées et le HRTF. |
| [wf1000xm5-spatial-audio-android](https://github.com/w0nderful666/wf1000xm5-spatial-audio-android) | Lecture du capteur de head tracker réel des écouteurs Sony WF-1000XM5 (HID 1.0 via hidraw) | Voir dépôt (expérimental) | Expérimental (2026) | **Root requis**, matériel Sony spécifique | **Non intégré.** Confirme qu'un suivi natif réel exige soit un périphérique exposant `TYPE_HEAD_TRACKER` (Android 13+), soit un accès bas niveau root. Sans matériel ni root, Sonic Sphere l'indique honnêtement comme indisponible. |
| [SpatialAudio-HeadTracker-Test](https://github.com/3130585774/SpatialAudio-HeadTracker-Test) | Démo Android `Spatializer` + head tracker système | MIT | Faible (3 commits, 2025) | Android 13+, appareil compatible audio spatial | **Non intégré.** `android.media.Spatializer` dépend du matériel et du système ; il ne s'applique pas au rendu binaural maison. Piste pour détecter un périphérique spatial natif dans une version future. |
| [ArbitalStar](https://github.com/SniperOfTDM/ArbitalStar) | Lecteur spatial C++20, HRTF MIT KEMAR, Oboe, Compose | Voir dépôt | Actif (2026) | Android, NDK | **Non intégré.** Architecture très proche (Compose + DSP natif) mais réécrire le moteur en C++ serait une refonte majeure. Référence utile pour un futur HRTF mesuré (SOFA/KEMAR). |
| [android-dynamic-binaural-synthesis](https://github.com/ptrbrtz/android-dynamic-binaural-synthesis) | Synthèse binaurale dynamique (AHRS Razor) | Voir dépôt | Ancien (projet académique) | Ancien Android | **Non intégré.** Dépend d'un matériel AHRS externe et d'une base ancienne. |
| [OpenALSoftGlobalHRTF](https://github.com/ThreeDeeJay/OpenALSoftGlobalHRTF) | HRTF OpenAL Soft pour apps utilisant OpenAL | MIT | Faible | **Root requis** | **Non intégré** (root, et ne concerne que les apps OpenAL). |
| [SOVIS-TEAM/SoundVisualizer-Android](https://github.com/SOVIS-TEAM/SoundVisualizer-Android) | Visualisation audio + classification YAMNet/ONNX en overlay | Apache-2.0 | Actif (2026) | Android | **Non intégré.** Le rendu Canvas maison couvre le besoin sans modèle IA ni dépendance ONNX ; la classification locale heuristique de SMART suffit et reste légère. |
| [SRE-0/Audio-Visualizer](https://github.com/SRE-0/Audio-Visualizer) | Librairie de visualisation C++/FFT | MIT | Très faible (1 étoile) | Android (Jitpack) | **Non intégré.** Moins mature que le rendu Compose existant ; le FFT maison (1024 points) fonctionne déjà. |
| [velo-visualiser](https://github.com/rorygallagher2024/velo-visualiser) | Visualiseur basse latence C++/Oboe/OpenGL | Voir dépôt | Actif (2026) | Android | **Non intégré.** Utile comme référence de budget latence ; notre visualiseur lit des tampons publiés sans verrou et ne bloque jamais le thread audio. |

## Ce que la recherche a changé dans la conception

1. **Head Tracking** : aucun projet sans root ne fournit un vrai suivi de tête du téléphone. Les capteurs
   du téléphone donnent l'orientation de l'appareil : Sonic Sphere l'expose comme une **approximation**
   (vecteur de rotation, rotation monde yaw/pitch, lissage, zone morte, recentrage) et marque le suivi
   natif et la caméra comme **non disponibles**. Le `TYPE_HEAD_TRACKER` d'Android 13+ et les API
   `Spatializer` sont documentés comme piste future, pas comme fonctionnalité présente.
2. **Spatialisation** : le HRTF-lite maison reste utilisé (pas de copie de KEMAR/SOFA sous licence
   à vérifier) ; un HRTF mesuré serait un ajout futur avec empreinte mémoire et licence à auditer.
3. **Visualisation** : le rendu Compose Canvas existant + tampons réels (spectre, forme d'onde décimée,
   sources, niveaux) est conservé ; aucune dépendance graphique ajoutée.
4. **Overlay** : le service natif `TYPE_APPLICATION_OVERLAY` existant est conservé ; les projets
   d'overlay tiers ne sont pas nécessaires.

## Vérification des licences

Aucun composant tiers n'étant intégré, aucune nouvelle obligation de licence n'est créée en v0.3.
Les dépendances existantes (Jetpack Compose, AndroidX, Kotlin, kotlinx-coroutines) restent sous
Apache-2.0 ; voir `docs/OPEN_SOURCE_AUDIT.md` pour l'audit précédent.
