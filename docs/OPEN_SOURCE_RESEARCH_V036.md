# Recherche open source V0.36 — qualité basses/voix, spatialisation, true-peak et performance

Date : 2027-01-01. Cette recherche a été refaite **avant** de figer l'architecture V0.36, en complément de
[OPEN_SOURCE_RESEARCH_V035.md](OPEN_SOURCE_RESEARCH_V035.md). Aucune dépendance n'a été ajoutée : chaque
candidat est évalué ci-dessous et la solution retenue est un correctif ciblé du code existant, justifié.

| Projet | Licence | Maintenance | Android / offline | CPU, mémoire, latence | Taille APK | Intégration | Risque audio | Décision V0.36 |
|---|---|---|---|---|---|---|---|---|
| **Oboe / AAudio** | Apache-2.0 | Active (Google) | Oui (NDK C++), I/O basse latence | Faible surcoût, latence réduite | ~0,1–0,3 Mo | Remplace le chemin AudioTrack ; gros refactor natif | Changement de file audio, risque de régression hors périmètre | **Non intégré** : le problème est DSP (pompage voix/basses), pas la latence d'E/S ; hors budget de cette version. |
| **SpeexDSP** (resampler, echo, preprocess) | BSD-3 | Maintenance lente | Oui via NDK ou port | Préprocesseur léger ; echo canceller inutile ici | ~0,2–0,5 Mo | NDK + JNI | AGC/denoise peuvent créer pompage et artefacts ; pas de gestion multipiste | **Non intégré** : aucun gain démontré pour le chemin musique stéréo ; le preprocess est orienté voix mono. |
| **WebRTC Audio Processing** | BSD-3 | Active | Oui via NDK (artefact lourd) | Module AEC3/NS coûteux, orienté communication | Plusieurs Mo | NDK complexe, nombreux réglages | Fort : NS/AGC/limiteur pensés pour la parole, dégradent la musique | **Non intégré** : risque de dégradation musicale documenté ; notre problème est la stabilité de la voix dans la musique. |
| **FFmpeg** (libavfilter, libswresample) | LGPL/GPL selon build | Active | Oui mais lourde | Filtres variables, allocations, latence | 5–20+ Mo | NDK + licence, décodage déjà couvert par MediaExtractor/MediaCodec | Licence et taille ; filtres non conçus pour le graphe temps réel existant | **Non intégré** : surdimensionné pour un correctif ciblé ; le décodage Android natif reste MediaExtractor/MediaCodec. |
| **libebur128** | MIT | Stable, maintenance ponctuelle | Portable C, offline | Très léger, mesure LUFS/true-peak normalisé | <0,1 Mo | NDK/JNI ou port | Mesure seulement, pas de protection | **Non intégré** : utile pour la normalisation loudness, pas pour le garde true-peak à retard contrôlé ; notre estimateur 4× est conservé et optimisé. |
| **SoundTouch** | LGPL-2.1 | Maintenance faible | Oui | Modéré | ~0,2 Mo | NDK | Time-stretch/pitch-shift hors besoin, risque de phase | **Non intégré** : aucun besoin de changement de tempo/hauteur. |
| **OpenAL Soft** | LGPL-2.0 | Active | Oui mais natif | Spatialisation 3D complète, coût CPU modéré | ~1 Mo | Remplace le moteur spatial Kotlin | Change les gestes, l'image et les tests A/B ; pas de HRTF personnalisé sans données | **Non intégré** : régression d'identité des 3 modes et de l'équilibre mesuré ; nos couches paramétriques restent maîtrisées. |
| **Steam Audio** | Apache-2.0 (SDK) | Active (Valve) | Oui NDK, offline | HRTF/occlusion/ray tracing coûteux | Plusieurs Mo | NDK + données HRTF, gros refactor | Latence, CPU, changement complet de rendu | **Non intégré** : surdimensionné pour Pixel 6a et hors cible « corriger sans nouveaux gestes ». |
| **libmysofa** | BSD-3 | Stable | Portable C, offline | Lecture HRTF SOFA légère, données lourdes | 0,5–5 Mo selon HRTF | NDK + jeux de données | Nécessite convolution/partitionnement, latence, choix HRTF | **Non intégré** : nous n'avons pas de mesure d'apport ni de validation d'écoute ; rester paramétrique est honnête. |
| **CPAL/PortAudio/MiniAudio** | MIT/BSD | Active | Oui | I/O uniquement | Petit | NDK | Hors sujet DSP | **Non intégré** : AudioTrack suffit pour cette mission. |

## Pourquoi le correctif est interne et non une dépendance

1. **Cause CPU V0.35 identifiée** : la méthode `process()` de `MusicSpatialStageV036`/V035 dépassait la limite
   HotSpot `DontCompileHugeMethods` (8 000 octets de bytecode) et s'exécutait en interpréteur. Extraire deux
   boucles dans des méthodes plus petites (sans changer l'algorithme) fait passer le coût du moteur de ~8,5× à
   ~24× temps réel sur JVM desktop. Aucune bibliothèque externe ne peut corriger cela.
2. **Basses/voix** : le pompage venait du garde true-peak full-band à libération 120 ms, de l'ITD voix créant un
   peigne avec le sec et du boost statique wet voix. Ces mécanismes sont propres au graphe existant ; les filtres
   tout-faits (WebRTC APM, FFmpeg) imposeraient leurs propres AGC/limiteurs et dégraderaient la musique.
3. **True-peak** : `TruePeakGuardV036` conserve l'estimateur 4× 12 taps, le seuil 0,95 FS et le lookahead 128,
   mais remplace le minimum glissant O(129) par une file monotone O(1), libère en 15 ms et évite la convolution
   sous une borne sûre. Les bibliothèques citées ne fournissent pas ce couple protection+latence fixe+intégration
   sans allocation sur le thread audio.
4. **Prélecture** : l'audit V0.36 a montré que la détection de défaillance V0.35 ne reposait que sur les underruns.
   `LookaheadAutoFallbackV036` ajoute des signaux indépendants (stall de capture, épuisement du tampon, rafale de
   flushs, overflows) sans dépendance.
5. **Spatialisation** : les trois identités DIRECTOR/CINEMATIC/DREAMSCAPE et les gestes existants sont conservés ;
   aucun moteur open source ne reproduirait les métriques A/B V0.35 sans régression.

## Limites de cette recherche

- Elle conclut à **l'absence de besoin d'une nouvelle dépendance**, pas à l'inutilité de ces projets pour d'autres
  usages (par ex. libebur128 pour la normalisation LUFS, Oboe pour la latence d'E/S).
- Aucune mesure CPU Android réelle n'a été faite : les chiffres sont JVM desktop uniquement.
- Les licences et maintenances sont données à titre indicatif au 2027-01-01 ; aucune intégration n'ayant été faite,
  aucune revue juridique n'a été lancée.
