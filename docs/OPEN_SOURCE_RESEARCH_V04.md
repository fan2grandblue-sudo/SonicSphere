# Recherche open source et modèle de routage audio — Sonic Sphere v0.4

Date : 26/12/2026. Périmètre : intégration de l'interface HTML plasma (7 fichiers), audit du moteur DSP,
recherche de bibliothèques audio/DSP réutilisables, et modèle honnête de ce qu'Android autorise
réellement en matière de traitement du son d'une autre application.

Statistiques GitHub relevées le 26/12/2026 via l'API publique non authentifiée (`api.github.com`,
`/repos/{owner}/{repo}` et `/search/repositories`). Les chiffres (étoiles, dates) évoluent ; ils sont
donnés à titre indicatif. Ce document n'est pas un avis juridique.

**Conclusion principale : aucun code tiers n'est copié ni ajouté en v0.4.** Le moteur reste le DSP Kotlin
original de Sonic Sphere. Les projets ci-dessous sont classés : réutilisable (licence permissive,
compatible Apache-2.0), étude seule (GPL ou propriétaire), ou écarté (hors besoin).

---

## 1. Projets évalués

| Projet | URL | Licence (SPDX) | Étoiles | Dernier commit / activité | Langage | Rôle réel | Compatibilité Apache-2.0 | Décision |
|---|---|---|---|---|---|---|---|---|
| **Eigentone** | https://github.com/Dragjon/eigentone | **GPL-3.0** | 24 | 24/12/2026 (dépôt créé le 03/11/2026, 105 commits, release 0.46.0 du 19/12/2026) | Kotlin (Android 11+) | Égaliseur « système » Android : graphique 10/15/31 bandes, paramétrique jusqu'à 20 filtres, correction AutoEq, contrôle auditif par oreille, compresseur multibande, EQ dynamique, limiteur, réverb/width/crossfeed via « shell access » (débogage sans fil, sans root) | **Non** : GPL-3.0 est copyleft fort, incompatible avec une redistribution Apache-2.0 | **Étude seule.** Aucune ligne de code reprise sans accord explicite de l'auteur et sans changement de licence du projet. Sert de référence pour comprendre les limites d'Android (§4). |
| **fxdsp** (kdrag0n) | https://github.com/kdrag0n/fxdsp | **MIT** (vérifiée sur le dépôt) | 21 | 21/08/2023 (7 commits, inactif depuis) | C++ (JNI, Oboe, kissfft, Boost math) | Moteur DSP d'origine pour PhantomAmp (effets système rootless, app propriétaire) : EQ paramétrique biquad, EQ graphique FIR/IIR, convolver, sortie Oboe | Oui (MIT) | **Non intégré.** Licence compatible mais projet inactif, sans spatialisation/HRTF, et le « rootless system-wide » de PhantomAmp ne s'applique pas ici. Utile comme référence de conception des filtres. |
| FxDSP (hamiltonkibbe) — homonyme | https://github.com/hamiltonkibbe/FxDSP | MIT | 68 | 30/09/2020 (inactif) | C | Bibliothèque DSP générique (filtres, délais) | Oui (MIT) | **Écarté** : homonyme sans rapport avec Android, inactif. À ne pas confondre avec kdrag0n/fxdsp. |
| **MWEngine** | https://github.com/igorski/MWEngine | **MIT** | 283 | 14/03/2026 (420 commits, créé en 2014) | C++ (noyau), API Java/Kotlin, NDK, CMake, SWIG, OpenSL/AAudio | Moteur audio **musical** pour Android : séquenceur tempo, synthèse, chaînes d'effets par canal, lecture d'échantillons, enregistrement | Oui (MIT) | **Non intégré.** Acceptable en licence, mais surdimensionné (SWIG + NDK + AAR) et orienté production musicale, pas spatialisation d'un flux de lecture. Candidat seulement si le DSP était porté en C++. |
| **Oboe** | https://github.com/google/oboe | Apache-2.0 | 4153 | 18/12/2026 | C++ (NDK) | Couche d'E/S audio basse latence (AAudio API 27+, OpenSL ES), **pas** un moteur DSP | Oui | **Non intégré.** `AudioTrack` en Kotlin (48 kHz, blocs 256) suffit pour l'alpha ; Oboe exigerait un pont JNI et un moteur natif complet. Candidat n°1 si la latence mesurée sur appareil réel s'avère insuffisante. |
| **TarsosDSP** | https://github.com/JorenSix/TarsosDSP | **GPL-3.0** | 2195 | 20/12/2026 | Java | Analyse audio : pitch, onsets, FFT, filtres | **Non** (GPL-3.0) | **Exclu.** Le FFT, le flux spectral et le suivi de tempo/beat sont déjà implémentés en Kotlin dans le projet. |
| **miniaudio** | https://github.com/mackron/miniaudio | Domaine public **ou** MIT-0 (au choix) | 7834 | 24/11/2026 | C (single-header) | E/S audio + DSP intégré, backends AAudio/OpenSL ES | Oui | **Non intégré.** Aucun besoin : pas de couche native, pas de décodeur ni d'enregistrement dans le périmètre. |
| **webrtc-audio-processing** | https://github.com/tonarino/webrtc-audio-processing (et https://github.com/thesofproject/webrtc-audio-processing) | BSD-3-Clause | 332 (tonarino) ; 0 (thesofproject, créé 11/10/2026) | 16/07/2026 (tonarino, release v2.1.0) ; 21/12/2026 (thesofproject) | C++ (module APM de WebRTC), enveloppe Rust pour tonarino | Traitement **de capture micro** : annulation d'écho (AEC), réduction de bruit (NS), contrôle de gain (AGC) | Oui (BSD-3) | **Écarté.** Conçu pour la voix entrante (micro), pas pour la lecture musicale / la spatialisation ; dépendance lourde (abseil). |
| **SpeexDSP** | https://github.com/xiph/speexdsp | BSD-3-Clause (texte `COPYING` ; GitHub affiche « NOASSERTION ») | 753 | 01/12/2026 | C | Rééchantillonneur, préprocesseur écho/bruit, AGC | Oui (BSD-3) | **Non intégré.** Le moteur rend à taux fixe 48 kHz ; aucun rééchantillonnage nécessaire. |
| **libsamplerate** | https://github.com/libsndfile/libsamplerate | BSD-2-Clause | 756 | 13/08/2026 | C | Rééchantillonnage haute qualité | Oui | **Non intégré.** Même raison. |
| **Superpowered SDK** | https://github.com/superpoweredSDK/Low-Latency-Android-iOS-Linux-Windows-tvOS-macOS-Interactive-Audio-Platform | Licence commerciale (dépôt public, pas de licence open source déclarée) | 1452 | 15/12/2026 | C++ (NDK) | SDK audio basse latence et effets, payant ; arrêt annoncé (fin prévue 31/07/2027 selon l'audit v0.3) | **Non** | **Exclu** (non open source, produit en fin de vie). |
| **AutoEq** | https://github.com/jaakkopasanen/AutoEq | MIT (données et cibles) | 16618 | 23/12/2026 | Python + données | Mesures de casques et courbes cibles (Harman, etc.), génération d'EQ | Oui pour les données (attribution) | **Non intégré en v0.4.** Piste documentaire pour de futures corrections de casques ; rien n'est embarqué. |

### APIs système Android (pas des dépendances OSS)

| API | Documentation officielle | Ce qu'elle permet | Ce qu'elle ne permet pas |
|---|---|---|---|
| `AudioEffect` / `Equalizer` / `BassBoost` / `Virtualizer` / `PresetReverb` | https://developer.android.com/reference/android/media/audiofx/AudioEffect | Attacher un effet à une session audio dont on connaît l'identifiant (`AudioTrack.getAudioSessionId()`, `MediaPlayer.getAudioSessionId()`) | Attacher un effet à la session d'une **autre** application : l'identifiant de session n'est pas exposé publiquement aux tiers. L'usage de la session 0 (mix global) est déprécié. |
| `DynamicsProcessing` | https://developer.android.com/reference/android/media/audiofx/DynamicsProcessing | EQ multi-bandes, compresseur, limiteur, pré-amplification, par session (API 28+) | Même limite : il faut fournir `audioSession`, donc posséder le lecteur ou partager volontairement sa session. |
| `AudioPlaybackCaptureConfiguration` + `AudioRecord` | https://developer.android.com/reference/android/media/AudioPlaybackCaptureConfiguration | **Copier** le son d'autres apps (usages `USAGE_MEDIA`, `USAGE_GAME`, `USAGE_UNKNOWN`) vers un `AudioRecord`, après consentement `MediaProjection` | Ce n'est pas un remplacement de sortie : l'app source continue de jouer son son non traité ; la capture peut être refusée (politique `setAllowedCapturePolicy`, manifeste `allowAudioPlaybackCapture`, apps ciblant < Android 10, autre profil). |
| `AudioTrack` | https://developer.android.com/reference/android/media/AudioTrack | Créer son propre lecteur avec sa session (`getAudioSessionId()`), y attacher nos effets, choisir la route | Ne donne aucun accès au flux des autres apps. |
| `AudioManager` / `AudioAttributes` | https://developer.android.com/reference/android/media/AudioManager , https://developer.android.com/reference/android/media/AudioAttributes | Politique de capture (`setAllowedCapturePolicy`), usages, routage de **sa** sortie | Pas de traitement global du mix ; `CAPTURE_AUDIO_OUTPUT` est réservé au système (« Not for use by third-party applications »). |
| `MediaProjection` | https://developer.android.com/media/platform/av-capture , https://developer.android.com/media/grow/media-projection | Consentement utilisateur **à chaque session** de capture écran/audio | Consentement obligatoire, non persistant ; la capture est une copie, pas un effet « en place ». |
| `Visualizer` | https://developer.android.com/reference/android/media/audiofx/Visualizer | Spectre/forme d'onde d'une session (souvent limité en taille FFT) | Ne s'applique pas au flux d'une app tierce en pratique ; Sonic Sphere calcule son propre FFT sur sa sortie. |
| `Spatializer` | https://developer.android.com/reference/android/media/Spatializer | Audio spatial **du système** sur appareils compatibles (Android 13+), pour la sortie de l'app | Dépend du matériel et de l'implémentation constructeur ; ne remplace pas notre rendu binaural ; pas de head tracking générique accessible sans périphérique `TYPE_HEAD_TRACKER`. |
| `Manifest.permission` | https://developer.android.com/reference/android/Manifest.permission | Liste des protections | `CAPTURE_AUDIO_OUTPUT` : « Not for use by third-party applications ». `MODIFY_AUDIO_SETTINGS` (niveau normal) modifie des réglages globaux (mode, route, volumes) mais **n'ajoute pas** d'effet DSP au mix d'une autre app. |

---

## 2. Vérification des licences — points exigés

1. **Eigentone (Dragjon/eigentone) = GPL-3.0.** Statut : **étude seule**. Aucun fichier, extrait,
   algorithme copié ni « adapté » depuis ce dépôt. Toute réutilisation exigerait l'accord du titulaire
   et changerait la licence du projet (copyleft fort). Le dépôt reste une référence externe.
2. **fxdsp : licence vérifiée.** Le dépôt réel est **kdrag0n/fxdsp** (C++, moteur DSP pour PhantomAmp),
   sous **MIT** (fichier `LICENSE` MIT, confirmé par l'API GitHub et la page du dépôt). Il existe un
   homonyme sans rapport, `hamiltonkibbe/FxDSP`, également MIT. Aucun des deux n'est intégré.
3. **MWEngine** (igorski/MWEngine) est sous **MIT** : réutilisable en théorie avec attribution. Non
   intégré en v0.4 (voir §1).
4. Règle appliquée : **préférer MIT / Apache-2.0 / BSD** ; GPL, AGPL, LGPL et licences commerciales
   hors du binaire. Les seules dépendances du projet restent AndroidX, Compose, Kotlin et
   kotlinx-coroutines (Apache-2.0), plus `org.json` en test uniquement (licence JSON).
5. Les polices et scripts d'interface embarqués pour le mode hors-ligne de l'interface HTML
   (Tailwind CSS Play CDN, polices Wix Madefor Display, Ubuntu, Red Hat Mono, Material Symbols
   Outlined) sont des ressources d'interface, pas du code DSP : voir §6 pour leurs licences.

---

## 3. Ce que Sonic Sphere utilise réellement aujourd'hui

Vérifications effectuées dans le dépôt à la date du 26/12/2026 :

- `app/build.gradle.kts` : seules dépendances `implementation` = Compose BOM (ui, graphics,
  tooling-preview, foundation, material3, material-icons-core), activity-compose, core-ktx,
  lifecycle-runtime-compose, lifecycle-service, kotlinx-coroutines-android. Tests : JUnit 4.13.2,
  `org.json:json:20240303`. **Aucune bibliothèque audio/DSP tierce.**
- `app/src/` ne contient **aucun** fichier `.c`, `.cpp`, `.h`, `.so`, `.aar` ou `.jar` ; pas de
  répertoire `jniLibs` ni `app/libs`.
- `NOTICE` déclare explicitement qu'aucun code tiers n'est embarqué et crédite les descriptions
  d'algorithmes publiques (biquads RBJ, topologie Freeverb, compresseur/limiteur, mid/side, basses
  avec harmoniques, Haas, crossfeed, Ambisonics FOA, panner binaural ITD/head-shadow).
- Les 17 fichiers Kotlin de `com.sonicsphere.core` (`dsp/`, `engine/`, `modes/`, `spatial/`, `smart/`,
  `studio/`, `profiles/`, `mix/`) sont des implémentations originales écrites pour le projet, sans
  en-tête de licence tiers ni code repris.

**Recommandation : aucune nouvelle dépendance en v0.4.** Le moteur Kotlin couvre déjà les besoins
(EQ, basses, clarté, spatialisation, dynamique, réverbération, analyse FFT/beat) sans allocation dans
le rendu ; ajouter une bibliothèque C++/NDK maintenant imposerait JNI, CMake, ABI multiples et une
réécriture du graphe DSP, pour un gain non démontré. Les seuls ajouts futurs raisonnables seraient :
Oboe (si la latence `AudioTrack` mesurée sur appareil réel est insuffisante) ou des données AutoEq
(MIT, attribution) pour des corrections de casques.

---

## 4. Limites réelles d'Android pour traiter le son d'une autre application (cas Musicolet)

Cette section est le modèle de compatibilité affiché par l'application. Elle distingue quatre chemins.

### Chemin A — Lecture interne Sonic Sphere (référence, fiable)

L'application crée son propre `AudioTrack` (ou `MediaPlayer` interne), récupère sa session, applique
son graphe DSP (EQ, basses, clarté, spatial, dynamique, réverbération, limiteur) puis écrit
l'échantillon traité vers la sortie. C'est le **seul chemin entièrement maîtrisé et mesurable** :
utilisé par le moteur, le Studio, les modes, SMART et l'interface HTML plasma. Tout ce qui est
affiché dans l'interface (modes, jauges, presets, SMART, visualiseur) reflète cet état réel.

### Chemin B — `AudioEffect` / `DynamicsProcessing` sur la session d'une app tierce (non faisable publiquement)

- `AudioEffect` et `DynamicsProcessing` s'attachent à un **identifiant de session audio** fourni par
  l'application au moment de la création de l'effet (doc `AudioEffect`, `DynamicsProcessing`,
  `AudioTrack`).
- Une app tierce ne peut pas découvrir ni utiliser la session d'une autre app : il n'existe pas
  d'API publique « donner la liste des sessions » ni « attacher un effet à la session de Musicolet ».
- L'astuce historique consistait à utiliser la **session 0** (mix global) ; Android la **déprécie**
  pour les effets d'insertion (equalizer, bass boost, virtualizer) et les constructeurs/OEM la
  désactivent ou la réservent. Ce n'est donc pas une base fiable.
- Certaines apps musicales exposent volontairement leur session via l'intent
  `ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION` (contrôle d'égaliseur externe) : Musicolet ou tout
  autre lecteur n'y est pas obligé, et cela ne concerne que leur propre session déclarée, pas un
  branchement arbitraire de notre graphe DSP. En l'absence de preuve sur l'appareil cible, Sonic
  Sphere ne prétend pas traiter Musicolet.
- Conséquence UI : pas de faux interrupteur « traiter les autres applications ». L'interface indique
  « Interne (Sonic Sphere) » comme seul mode actif, et un état honnête « non disponible » pour les
  autres apps.

### Chemin C — Effet système global (non faisable sans privilège)

- Un égaliseur « système » qui s'applique à **toutes** les apps exige soit une intégration
  constructeur / système (permissions signature|privileged, package dans l'image système), soit un
  accès privilégié de type root (Magisk/KernelSU) ou un détournement de l'accès shell (débogage sans
  fil / ADB) comme le fait Eigentone : ce dernier décrit lui-même cette voie comme un contournement
  des limites d'Android, avec ~90 ms de latence supplémentaire, une réactivation après redémarrage
  et des limites (cf. `docs/KNOWN-LIMITS.md` d'Eigentone).
- Ce type de contournement n'est **pas** intégré à Sonic Sphere (pas de root, pas de débogage sans
  fil, pas de dépendance GPL).
- `CAPTURE_AUDIO_OUTPUT` est classé « Not for use by third-party applications »
  (doc `Manifest.permission`) ; `MODIFY_AUDIO_SETTINGS` ne permet que des réglages globaux de mode,
  route ou volume, pas l'insertion d'un DSP dans le mix d'une autre app.

### Chemin D — `AudioPlaybackCapture` (copie uniquement, sous conditions)

- Depuis Android 10 (API 29), une app peut **copier** le son d'autres apps via
  `AudioPlaybackCaptureConfiguration` + `AudioRecord`, après :
  1. permission `RECORD_AUDIO` ;
  2. consentement explicite de l'utilisateur via `MediaProjectionManager.createScreenCaptureIntent()`
     (jeton `MediaProjection` à usage unique) ;
  3. même profil utilisateur que l'app capturée ;
  4. usages autorisés uniquement : `USAGE_MEDIA`, `USAGE_GAME`, `USAGE_UNKNOWN` ;
  5. politique de capture de l'app source compatible : `ALLOW_CAPTURE_BY_ALL` (par défaut), manifeste
     `allowAudioPlaybackCapture` non refusé, `targetSdkVersion` ≥ 29 (sinon opt-in explicite).
- Ce mécanisme **ne remplace pas** la sortie de l'app source : Musicolet continue de jouer vers le
  haut-parleur ou le casque. Sonic Sphere ne peut que créer un **second** flux (copie), qui serait
  traité puis rendu par Sonic Sphere, avec décalage et double lecture s'il n'y a pas de coupure côté
  source — il n'y a pas d'API publique pour couper le son de l'autre app ni pour s'insérer dans sa
  sortie.
- En pratique, la capture n'est donc proposée que comme fonction expérimentale de **copie** (le
  `CaptureController` existant), jamais comme preuve d'un traitement en place, et Musicolet peut
  refuser la capture. Le cas Musicolet n'est **pas vérifiable ici** : aucun appareil physique
  n'est disponible, seulement un émulateur Android 15 sans Musicolet ni sortie audio réelle.

### Synthèse du modèle de compatibilité

| Chemin | Cible | Statut API publique | Statut Sonic Sphere v0.4 |
|---|---|---|---|
| A — lecture interne | Notre propre `AudioTrack` / lecteur | Autorisé, fiable | **Actif** : moteur, modes, Studio, SMART, interface HTML, visualiseur |
| B — effet par session d'une app tierce | Musicolet, Spotify… | Non : identifiant de session non exposé | **Non supporté** (affiché honnêtement, pas de faux toggle) |
| C — effet global système | Tout le son de l'appareil | Non sans root / privilège système / accès shell | **Non supporté** |
| D — capture de lecture | Son d'apps autorisées | Copie seulement, consentement `MediaProjection` | **Copie expérimentale** (jamais présentée comme un traitement en place) |

---

## 5. Références officielles Android consultées

- `AudioEffect` : https://developer.android.com/reference/android/media/audiofx/AudioEffect
  (session audio obligatoire, session 0 dépréciée pour les effets d'insertion, intent
  `ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION`)
- `DynamicsProcessing` : https://developer.android.com/reference/android/media/audiofx/DynamicsProcessing
- `AudioTrack` : https://developer.android.com/reference/android/media/AudioTrack
  (`getAudioSessionId()`, session partagée = effets partagés uniquement dans cette session)
- `AudioPlaybackCaptureConfiguration` :
  https://developer.android.com/reference/android/media/AudioPlaybackCaptureConfiguration
  (usages autorisés, politique de capture, même profil utilisateur)
- `AudioPlaybackCaptureConfiguration.Builder` :
  https://developer.android.com/reference/android/media/AudioPlaybackCaptureConfiguration.Builder
- Capturer la lecture vidéo et audio :
  https://developer.android.com/media/platform/av-capture (permission `RECORD_AUDIO`, consentement
  `MediaProjection`, politique `ALLOW_CAPTURE_BY_ALL`)
- Media projection : https://developer.android.com/media/grow/media-projection (consentement par
  session)
- `AudioManager` : https://developer.android.com/reference/android/media/AudioManager
  (`setAllowedCapturePolicy`, sessions audio)
- `AudioAttributes` : https://developer.android.com/reference/android/media/AudioAttributes
  (`ALLOW_CAPTURE_BY_ALL` / `BY_SYSTEM` / `NONE`, usages non capturables)
- `Manifest.permission` : https://developer.android.com/reference/android/Manifest.permission
  (`CAPTURE_AUDIO_OUTPUT` : « Not for use by third-party applications »)
- `Visualizer` : https://developer.android.com/reference/android/media/audiofx/Visualizer
- `Spatializer` : https://developer.android.com/reference/android/media/Spatializer

---

## 6. Ressources d'interface embarquées pour le mode hors-ligne (v0.4)

L'interface HTML plasma fournie utilise le CDN Tailwind et Google Fonts. Comme l'application n'a pas
la permission `INTERNET`, ces ressources sont hébergées localement dans
`app/src/main/assets/plasma/vendor/` :

| Ressource | Origine | Licence | Fichier local |
|---|---|---|---|
| Tailwind CSS (Play CDN, script navigateur) | https://cdn.tailwindcss.com?plugins=forms,container-queries | MIT (Tailwind Labs) | `vendor/tailwind.js` (≈ 419 Ko) |
| Wix Madefor Display, Ubuntu, Red Hat Mono | Google Fonts | SIL Open Font License 1.1 | `vendor/fonts/*.woff2` + `vendor/fonts.css` |
| Material Symbols Outlined | Google Fonts | Apache-2.0 | `vendor/fonts/*.woff2` + `vendor/fonts.css` |

Ces éléments sont des polices et une feuille de style utilitaire générée par Tailwind ; ils ne
contiennent aucun code DSP. Les 7 pages HTML fournies par l'utilisateur restent la source de vérité
de l'interface (copies originales dans `docs/plasma-html-source/`, copies adaptées hors-ligne dans
`app/src/main/assets/plasma/`).

---

## 7. Décisions finales pour v0.4

1. **Aucune nouvelle dépendance** : ni Oboe, ni MWEngine, ni fxdsp, ni TarsosDSP, ni miniaudio.
2. **Eigentone** : référence documentaire uniquement (GPL-3.0, aucune copie).
3. **fxdsp** : licence MIT vérifiée ; non intégré (inactif, hors besoin).
4. **Aucune promesse de traitement des apps tierces** : le modèle A/B/C/D du §4 est celui affiché
   dans l'application et la documentation.
5. **Procédure de licence maintenue** : toute future dépendance devra être MIT/Apache-2.0/BSD,
   justifiée, et reportée dans `NOTICE`, `docs/OPEN_SOURCE_AUDIT.md` et ce document.
