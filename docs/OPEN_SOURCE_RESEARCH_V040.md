# Recherche open source V0.40

Date : 2027-01-02. Recherche refaite avant toute implémentation V0.40, en complément des rapports
[OPEN_SOURCE_RESEARCH_V038.md](OPEN_SOURCE_RESEARCH_V038.md) et
[OPEN_SOURCE_RESEARCH_V039.md](OPEN_SOURCE_RESEARCH_V039.md). **Aucune dépendance n'est ajoutée** :
les corrections V0.40 sont internes en Kotlin (side adapté au panoramique source, porte de
transitoire sur le limiteur des basses, τ de balance 1,80 s, grammaire spatiale contextuelle).

Les valeurs de taille, RAM, CPU et latence des projets tiers ci-dessous sont des **ordres de grandeur
issus de la documentation publique ou de l'expérience générale**, pas des mesures sur Pixel 6a.
Aucun de ces projets n'a été compilé ni exécuté dans cette mission.

## 1. Synthèse obligatoire

| Projet | Dépôt / documentation officielle | Licence | Maintenance (constat 2027-01-02) | Android / hors ligne | Dépendances natives | Taille APK ajoutée (est.) | RAM / CPU / latence (est.) | Faisabilité Pixel 6a | Gain réel attendu vs DSP V0.40 | Décision |
|---|---|---|---|---|---|---|---|---|---|---|
| **Oboe** | github.com/google/oboe · developer.android.com/ndk/guides/audio | Apache-2.0 | Active (Google, 1.11.2) | Oui NDK C++, AAudio API 27+, OpenSL ES avant ; hors ligne | `liboboe.so` par ABI | ~0,1–0,3 Mo | I/O faible CPU/RAM, latence minimale | Oui | **Nul pour le DSP** : la régression CPU V0.38 était un seuil JIT HotSpot interne ; Oboe ne touche ni voix, ni basses, ni spatialisation | Non intégré |
| **Android Audio (AAudio / AudioTrack / AudioPlaybackCapture)** | developer.android.com/media/optimize/audio · source.android.com | API Android | Active | Oui, natif | Aucune | 0 | Existant | Oui | Déjà utilisé par l'application ; aucune correction DSP supplémentaire ; non exécutable sur Pixel ici | Conservé |
| **SpeexDSP** | gitlab.xiph.org/xiph/speexdsp | BSD-3-Clause | Stable 1.2.1, maintenance lente | Oui (port NDK C), hors ligne | `libspeexdsp.so` | ~0,2–0,5 Mo | Faible CPU/RAM, préprocesseur parole mono | Oui techniquement | AGC/denoise créent pompage et artefacts sur musique stéréo ; V0.40 cherche au contraire à supprimer le pompage | Non intégré |
| **SoundTouch** | codeberg.org/soundtouch/soundtouch | LGPL-2.1 | 2.4.1, activité faible | Oui NDK C++, hors ligne | `libsoundtouch.so` | ~0,2 Mo | Modéré | Oui | Tempo/hauteur sans rapport avec les défauts V0.40 | Non intégré |
| **FFmpeg** | ffmpeg.org · github.com/FFmpeg/FFmpeg | LGPL-2.1+ (build par défaut), GPL possible | Très active (9.x) | Oui NDK, hors ligne | Plusieurs `.so` | 5–20+ Mo selon codecs | Décodage CPU/RAM variables, allocations | Possible mais lourd | Décodeurs Android déjà en place ; aucun gain démontré pour le graphe temps réel ; ajoute des questions de licence | Non intégré |
| **libebur128** | github.com/jiixyj/libebur128 | MIT | Stable 1.2.6, maintenance ponctuelle | Portable C, hors ligne | `libebur128.so` ou JNI | <0,1 Mo | Très faible CPU/RAM | Oui | Mesure LUFS/true-peak normalisée utile pour un futur banc ; ne remplace pas une garde à latence fixe ; V0.40 compare déjà son estimateur 4× à une référence 16× sinc | Non intégré |
| **OpenAL Soft** | openal-soft.org · github.com/kcat/openal-soft | LGPL-2.0+ | Active (1.25.2) | Oui NDK C++, hors ligne | `libopenal.so` | ~1 Mo | Spatialisation 3D, CPU modéré, latence tampon | Oui | Remplace l'architecture spatiale Kotlin, change les trois identités SMART et les tests A/B ; pas de HRTF sans données ; aucune écoute | Non intégré |
| **Steam Audio** | github.com/ValveSoftware/steam-audio · valvesteam.com/steamaudio | Apache-2.0 | Active (Valve, 4.8.1) | Oui NDK, hors ligne | Bibliothèques + données HRTF | Plusieurs Mo | HRTF/occlusion/ray tracing coûteux en CPU et RAM | Possible mais surdimensionné | Dépasse le besoin (pas de scène 3D à objets, pas de géométrie) ; refonte complète non validable sans écoute | Non intégré |
| **Resonance Audio** | github.com/resonance-audio/resonance-audio | Apache-2.0 | **Archivé (septembre 2022)** | Oui SDK Android, hors ligne | Bibliothèques natives | Plusieurs Mo | Ambisonique/HRTF, CPU modéré | Oui techniquement | Projet non maintenu ; refonte du rendu et validation d'écoute impossibles ici | Non intégré |
| **libmysofa** | github.com/hoene/libmysofa | BSD-3-Clause | Stable 1.3.5 | Portable C, hors ligne | `libmysofa.so` + fichiers SOFA | 0,5–5 Mo avec HRTF | Lecture légère ; convolution supplémentaire coûteuse | Oui | Fournit seulement un lecteur SOFA ; il faudrait convolution/partitionnement et choix de HRTF ; aucune preuve d'élévation perçue | Non intégré |
| **libspatialaudio** | github.com/videolan/libspatialaudio | LGPL-2.1+ ou commercial | Active (VideoLAN, 0.4.1) | Oui C++, hors ligne | Bibliothèques C++ | Plusieurs Mo | Rendu HOA/objets/binaural, CPU modéré à élevé | Possible | Change l'architecture, les gestes et l'identité des modes ; aucune écoute ; risque de régression des acquis V0.38/V0.39 | Non intégré |
| **ONNX Runtime (Android)** | github.com/microsoft/onnxruntime | MIT | Active (1.32.0) | Oui, hors ligne | `libonnxruntime.so` + modèle | Runtime ~2–10 Mo + modèle | CPU/RAM dépendants du modèle ; latence non bornée | Runtime oui, modèles non | Utile seulement avec un modèle de séparation lourd ; aucun modèle compatible temps réel voix+basses n'est prouvé ici | Non intégré |
| **LiteRT (ex-TFLite)** | github.com/google-ai-edge/LiteRT | Apache-2.0 | Active (2.5.x) | Oui, hors ligne | `libtensorflowlite_jni.so` (déjà présente) | Déjà dans l'APK ; + modèle | CPU/RAM élevés pour un modèle audio | Déjà présent | Même limite : le runtime existe, pas le modèle de séparation léger et validé ; l'alignement 16 Ko des bibliothèques natives reste à surveiller | Non intégré |
| **Séparation de sources musicales (Demucs, Spleeter, MDX, etc.)** | github.com/adefossez/demucs · github.com/deezer/spleeter · modèles communautaires | Code variable ; **licences de poids souvent recherche/non commerciales ou incertaines** | Recherche active | Possible hors ligne | Runtime + poids | Dizaines à centaines de Mo | **Très élevé** : Demucs ≈ 0,6 Go par segment, pic mesuré ≈ 3,34 Go sur Galaxy S24 (source publique) ; CPU plusieurs secondes par seconde d'audio | **Non faisable en temps réel sur Pixel 6a** | Aucune garantie de latence, RAM ou licence ; V0.40 ne prétend pas séparer la voix | Non intégré |

### Note Android 15+ : pages ELF de 16 Ko

Toute bibliothèque native ajoutée devrait être alignée sur des pages mémoire de **16 Ko** pour les
appareils Android 15+ (exigence Google Play à partir de novembre 2025). Les bibliothèques tierces
précitées ne sont pas garanties alignées 16 Ko dans leurs archives précompilées ; une intégration
NDK augmenterait donc aussi le risque de compatibilité, en plus du poids et de la validation
impossible sans appareil.

## 2. Pourquoi aucune dépendance en V0.40

1. **Voix/basses** : le besoin mesuré est double — le limiteur des basses agissait sur des basses
   soutenues (70 % des blocs sur `compressed_mix` en V0.39) et les crêtes de basses réduisaient la
   voix. Une **porte d'onset** (RMS rapide 20 ms vs RMS lente 300 ms, ratio 1,35, en plus de la porte
   de crête existante) corrige le ciblage sans AGC générique ni modèle de séparation. SpeexDSP
   aggraverait le pompage ; un modèle Demucs coûterait 0,6–3,3 Go de RAM.
2. **Balance** : l'asymétrie gauche/droite a été attribuée par sonde à un **biais de side boost**
   (le side boost V0.39 amplifiait le panoramique déjà présent) et non à un filtre défectueux. Une
   réduction du side proportionnelle au pan source (Kotlin pur) ramène l'erreur droite de −2,94 dB à
   +0,22 dB sur le pan droit doux. Aucune bibliothèque ne traite ce cas.
3. **Spatialisation** : les gestes sont déjà générés par le directeur interne ; V0.40 renforce la
   grammaire contextuelle et l'alternance expansion/rapprochement en Kotlin. OpenAL Soft, Steam
   Audio, Resonance Audio ou libspatialaudio imposeraient une refonte et une validation d'écoute
   indisponibles ; libmysofa ne fournit que des données HRTF, sans preuve d'élévation réelle.
4. **Protection / mesure** : libebur128 et FFmpeg n'ajouteraient pas de sécurité à latence fixe ;
   l'estimateur 4× reste documenté comme approximation (comparaison 16× dans
   `distortion_v040.csv` / `true_peak_estimator_v040.csv`).
5. **CPU** : le seuil HotSpot de 8 000 bytecodes est interne à la JVM ; Oboe/FFmpeg ne le
   concernent pas. V0.40 garde `process()` à 7 279 bytecodes et `EngineCore.render()` à 7 305.
6. **Préanalyse** : les décodeurs Android natifs restent la référence ; FFmpeg ajouterait 5–20+ Mo
   et des obligations de licence sans bénéfice démontré.

## 3. Limites de cette recherche

- **Mesuré** : aucun projet tiers ; seules les métriques internes V0.40 sont mesurées en JVM.
- **Déduit** : les coûts et tailles sont des ordres de grandeur documentaires.
- **Hypothèse** : une séparation de sources légère pourrait améliorer la perception voix/basses,
  mais aucun modèle compatible temps réel/offline/Android n'est démontré ici.
- **Non testé / non validé** : toute intégration native, tout HRTF, tout décodeur FFmpeg, tout
  modèle ONNX/LiteRT sur Pixel 6a.
