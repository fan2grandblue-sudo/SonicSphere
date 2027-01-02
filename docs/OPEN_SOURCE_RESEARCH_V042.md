# Recherche open source — Sonic Sphere v0.42.0-alpha01

**Date de la vérification :** 2027-01-02 (UTC). **Portée :** réexamen des projets cités par la mission,
recherche ciblée sur la séparation de sources et l'analyse musicale embarquées, et vérification de
l'utilité réelle pour le moteur Kotlin existant. **Aucune nouvelle dépendance applicative n'est ajoutée
en v0.42** : chaque candidat ci-dessous apporte moins que son coût d'intégration, de taille, de CPU,
de licence ou de risque de régression, au vu des mesures JVM et de l'architecture actuelle.

## Réexamen V0.42 (2027-01-02)

La vérification V0.41 est reconduite sans changement de conclusion : la correction du focus V0.42
est purement interne au DSP Kotlin (suppression de `azBias`, suppression de la morphée M/S
post-limiteur sur le mix entier, side lift wet essayé puis retiré). Aucune bibliothèque tierce ne
corrige l'origine du biais ; aucune n'est donc ajoutée. Les versions, licences et conclusions ci-dessous
datent de la vérification du 2027-01-02 et n'ont pas été re-mesurées sur appareil.

## Méthode et limites

- Les informations de version, licence, maintenance et plateformes viennent des pages officielles /
  dépôts publics consultés le 2027-01-02 (voir liens en fin de document). Elles peuvent évoluer.
- Aucun projet n'a été compilé, lié ou benchmarké sur le Pixel 6a (absent) ni sur Android ART.
  Les tailles et coûts Android cités sont ceux publiés par les éditeurs ou la documentation, pas des
  mesures Sonic Sphere. Les mesures Sonic Sphere sont JVM desktop uniquement (`CPU_PERFORMANCE_V042.md`).
- Le moteur actuel est Kotlin/JVM, sans NDK, sans JNI, sans permission Internet, avec un budget
  audio-thread mesuré (voir `CPU_PERFORMANCE_V042.md`). Toute bibliothèque C/C++ ajouterait NDK,
  ABI arm64, règles de licence, taille d'APK et risque de latence de chargement.

## Tableau de synthèse

| Projet | Version / activité (2027-01-02) | Licence | Android / ARM64 | Hors ligne | Taille / RAM / CPU (ordre de grandeur) | Gain réel pour Sonic Sphere v0.42 | Décision |
|---|---|---|---|---|---|---|---|
| **Oboe** | 1.11.2 (23 nov. 2026), actif (Google) | Apache-2.0 | API 16+, AAudio/OpenSL, arm64 | oui | AAR léger ; dépend du backend AAudio/OpenSL | Meilleure latence de sortie et routage, mais Sonic Sphere utilise déjà `AudioTrack` dans le service ; aucun problème de latence de sortie n'est démontré dans cette mission. Le focus stéréo et les voix/basses sont des défauts DSP, pas de couche audio. | **Non intégré.** À réévaluer si une réduction de latence de sortie ou le routage MMAP devient un objectif mesuré. |
| **Android Audio (AAudio / AudioTrack)** | API publique, SDK 35 | Apache-2.0 (SDK) | oui, natif | oui | système | Aucun coût d'emballage. | **Déjà utilisé** via l'API Android AudioTrack du service ; pas de changement nécessaire. |
| **SpeexDSP** | 1.2.1 (stable), maintenance lente | BSD-3 révisée | NDK possible, arm64 | oui | petit ; écho/annulation, resampling, préprocess | Sonic Sphere n'a pas besoin d'annulation d'écho ni de resampling temps réel dans le moteur. Le lissage du gate d'onset et les filtres Biquad/OnePole Kotlin suffisent ; un resampler ne corrigerait pas le focus. | **Non intégré.** |
| **SoundTouch** | 2.4.1 (dépôt Codeberg, 2024) | LGPL-2.1 | NDK, arm64 | oui | petit-moyen | Change tempo/hauteur ; Sonic Sphere ne fait ni time-stretch ni pitch-shift. Le BPM estimé existe déjà dans l'analyse. | **Non intégré** (hors périmètre). |
| **FFmpeg** | 9.1 « Gauss » (20 nov. 2026) ; 9.0.3 | LGPL-2.1+ (GPL si options GPL activées) | NDK, arm64, ABI multiples | oui | plusieurs Mo à dizaines de Mo selon les codecs ; RAM/latence variables | Décodage audio universel, mais Android fournit déjà MediaExtractor/MediaCodec et le projet décode WAV/MP3/M4A via ses propres chemins. Remplacer le décodeur changerait la taille, les licences (LGPL, redistribution dynamique, sources) et les tests de préanalyse sans gain démontré sur le focus ou les voix. | **Non intégré.** |
| **libebur128** | 1.2.6 (dernière stable listée), actif | MIT | C portable, NDK possible | oui | petit ; vraie mesure EBU R128 et true peak par FIR | Le seul apport sérieux serait un true-peak de référence conforme, pas un limiteur. Le garde V0.42 utilise un estimateur 4× documenté non certifié. Une intégration changerait la mesure/le coût CPU et exigerait une validation sur appareil ; elle n'est pas nécessaire pour corriger le focus. | **Non intégré en v0.42.** Candidat prioritaire pour une future référence de mesure true-peak hors ligne (MIT, portable), avec comparaison mesurée avant tout remplacement du garde. |
| **OpenAL Soft** | 1.25.2 (2025), actif | LGPL-2.1 (composants additionnels BSD/Apache) | Android/OpenSL, arm64 | oui | moteur 3D complet, plusieurs Mo ; mixage et HRTF | Moteur de scène 3D (objets, HRTF `.mhr`, EFX) ; Sonic Sphere traite une source stéréo déjà mixée et doit préserver son panoramique. Remplacer le spatialiseur par OpenAL Soft ajouterait LGPL, latence, CPU et une sémantique objet inadaptée. | **Non intégré.** |
| **Steam Audio** | 4.8.1 (activité 2026), Valve | Apache-2.0 | Android armv7/arm64/x86/x64, C API | oui | SDK natif + données HRTF ; CPU de propagation/convolution | Référence HRTF/occlusion/réflexions pour jeux/VR. Sonic Sphere n'a pas de scène géométrique et son test de spatialisation mesure des gains/identités SMART, pas une pièce 3D. Le coût CPU/RAM et la taille des données ne sont pas justifiés par les mesures actuelles. | **Non intégré.** Candidat si une future version veut un HRTF mesuré ou une scène objet. |
| **Resonance Audio** | dépôt public (dernière activité 2018), peu maintenu | Apache-2.0 | Android (NDK historique), arm64 possible | oui | SDK + HRTF | Même limite qu'OpenAL Soft/Steam Audio : orienté sources objet et ambisonics. Le dépôt n'est plus activement maintenu ; risque de compatibilité NDK/Android moderne. | **Non intégré.** |
| **libmysofa** | 1.3.5 (19 juil. 2026), releases 2026 | BSD-3 (voir dépôt) | C portable, NDK possible | oui | petit parseur SOFA + données | Lecture de fichiers SOFA (HRTF mesurés). Aucun HRTF mesuré n'est embarqué et aucune mesure d'écoute n'est possible sans appareil ; ajouter un parseur sans données utiles n'apporte rien. | **Non intégré.** Utile seulement avec Steam Audio/libspatialaudio et un HRTF licencié. |
| **libspatialaudio** | 0.4.x (0.4.0 déc. 2025, 0.4.1 2026), VideoLAN | LGPL-2.1+ (ou commercial) | C++ portable, Android possible | oui | renderer HOA/objets/binaural, HRTF intégrés | Bac à sable de recherche pour ambisonics/binaural ; pas de correction de panoramique source ni de gestion voix/basses. Licence LGPL et intégration NDK lourdes pour un gain non démontré sur les critères v0.42. | **Non intégré.** |
| **ONNX Runtime** | 1.30.x (sept. 2026), actif | MIT | AAR Android arm64 ; AAR prébuilt ~24 Mo en 1.18, bibliothèque native réduite possible (~4–8 Mo selon build) | oui (modèle local) | RAM importante pour un modèle de séparation (0,6–2 Go cités par des retours Android 2026) ; CPU/GPU | Seule voie réaliste pour une vraie séparation voix/basses/drums par modèle (HTDemucs, MDX). Mais les retours 2026 montrent des fenêtres de 7,8 s, une latence incompatible avec un traitement temps réel par blocs de 256 échantillons et une consommation mémoire/CPU majeure ; le téléchargement d'un modèle de 100–300 Mo et l'incertitude de latence sur Pixel 6a sont hors du périmètre d'une correction temps réel sûre. | **Non intégré.** La v0.42 ne prétend donc pas faire de séparation de sources ; elle mesure et corrige les interactions du traitement spatial/protection. À étudier hors temps réel (préanalyse par stems avec cache) dans une future version. |
| **LiteRT (TensorFlow Lite)** | 2.5.0 (16 déc. 2026), actif (Google) | Apache-2.0 (attention aux notices tierces) | Android API 24+, CPU/GPU/NPU, arm64 | oui | runtime sélectif léger ; modèles 15–250 Mo (MDX/HTDemucs quantifiés) | Même conclusion qu'ONNX Runtime : les modèles de séparation tiennent difficilement le temps réel sur mobile (facteurs temps réel >1 sur CPU cités pour des modèles complets, ~0,35 sur GPU S23 Ultra pour un clip hors ligne). Dépendance native + modèles + permissions de stockage non justifiés pour v0.42. | **Non intégré.** Candidat pour une fonction de séparation hors ligne optionnelle, jamais pour le chemin audio temps réel. |
| **Séparation de sources (Demucs / HTDemucs / MDX-Net)** | Modèles MIT (Demucs) et divers ; projets Android 2025–2026 | selon modèle | via ONNX Runtime/LiteRT/ExecuTorch | oui si modèle local | 15–300 Mo de poids ; RAM élevée ; GPU recommandé | Aucune architecture de séparation n'existe dans Sonic Sphere ; l'ajouter imposerait un coût mémoire/CPU, une latence de fenêtre et des licences de poids à auditer. Les tests v0.42 restent explicites : les couches « voix » sont des copies spatialisées du mid/side, pas des stems séparés. | **Non intégré.** Documenté comme limite (`LIMITS_V042.md`). |
| **Analyse musicale / structure** (Essentia, librosa, madmom, BeatNet, etc.) | Actifs pour certains (Essentia AGPL/Proprietary pour certaines parties ; autres licences à vérifier) | variable, souvent AGPL | NDK/SOFA possible ; poids et complexité variables | oui | modèles + CPU | Sonic Sphere a déjà une analyse causale par blocs (énergie, basses, voix, onset, direction SMART). Les entrées réelles WAV/MP3/M4A ne sont pas disponibles pour valider un détecteur de sections sur musique réelle ; ajouter un modèle embarqué sans validation honnête créerait des promesses non tenues. | **Non intégré.** Les gestes SMART restent pilotés par les descripteurs causaux mesurés ; les « sections » ne sont pas revendiquées comme comprises. |

## Pourquoi aucune dépendance n'est ajoutée

1. **Le défaut prioritaire est interne au DSP** : le focus venait d'un cœur sec élargi M/S, d'un
   contrepoids wet, d'un panner wet qui écrasait le panoramique source et d'un servo redondant.
   Aucune bibliothèque tierce ne corrige cette architecture à la place du code.
2. **Les protections et la stabilité voix/basses sont déjà instrumentées** ; un limiteur/true-peak
   externe changerait les seuils et interactions sans preuve de supériorité sur les fixtures.
3. **Le budget est serré** : les mesures JVM v0.42 (voir `CPU_PERFORMANCE_V042.md`) doivent rester
   dans l'ordre de grandeur V0.40 ; ajouter un runtime natif ou une I/O JNI dégraderait le pire cas et
   la taille de l'APK sans bénéfice démontré.
4. **Licences et distribution** : LGPL (OpenAL Soft, libspatialaudio, FFmpeg, SoundTouch), AGPL
   (certaines briques d'analyse) et poids de modèles ajouteraient des obligations de redistribution
   et des risques de conformité ; les projets Apache/MIT pertinents (Oboe, Steam Audio, libebur128,
   ONNX Runtime, LiteRT) ne apportent pas de gain mesuré dans le périmètre temps réel actuel.

## Recommandations futures (non implémentées)

- **Court terme (mesure)** : comparer l'estimateur true-peak 4× à libebur128 (MIT) sur les mêmes WAV
  hors ligne, puis décider si le garde doit évoluer. Aucun changement à chaud du garde sans validation.
- **Moyen terme (latence)** : évaluer Oboe uniquement si un bench AAudio/OpenSL sur appareil montre
  un gain de latence ou de stabilité de routage par rapport à AudioTrack.
- **Long terme (séparation)** : séparation de sources **hors ligne** (préanalyse par stems avec cache
  et consentement utilisateur) via ONNX Runtime ou LiteRT, avec une licence de poids vérifiée, une
  taille d'APK/modèles maîtrisée et des mesures mémoire/CPU sur appareil. Tant que ce n'est pas fait,
  Sonic Sphere ne doit pas revendiquer de séparation de sources.

## Sources consultées (2027-01-02)

- Oboe : https://github.com/google/oboe/releases (1.11.2, 23 nov. 2026), https://developer.android.com/games/sdk/oboe
- SpeexDSP : https://speex.org/downloads (1.2.1)
- SoundTouch : https://codeberg.org/soundtouch/soundtouch (2.4.1)
- FFmpeg : https://ffmpeg.org/download.html (9.1 Gauss, 20 nov. 2026), https://www.ffmpeg.org/legal.html
- libebur128 : https://github.com/jiixyj/libebur128 (MIT, 1.2.6)
- OpenAL Soft : https://openal-soft.org/ (1.25.2, LGPL-2)
- Steam Audio : https://github.com/ValveSoftware/steam-audio (4.8.1, Apache-2.0)
- Resonance Audio : https://github.com/resonance-audio/resonance-audio (Apache-2.0, dépôt ancien)
- libmysofa : https://github.com/hoene/libmysofa/releases (1.3.5, 19 juil. 2026)
- libspatialaudio : https://github.com/videolan/libspatialaudio (LGPL-2.1+, 0.4.x 2026)
- ONNX Runtime mobile : https://onnxruntime.ai/docs/tutorials/mobile (tailles AAR 1.18), https://mvnrepository.com/artifact/com.microsoft.onnxruntime/onnxruntime-android (1.30.0, sept. 2026)
- LiteRT : https://developers.google.com/edge/litert/android (2.5.0, 16 déc. 2026, Apache-2.0)
- Séparation mobile : https://github.com/jPaauwe/demucs-android, https://huggingface.co/soniqo/HTDemucs-Android, https://huggingface.co/gyoom-sa/UVR-MDX-LiteRT (tailles/RTF indicatifs 2026)
