# Recherche open source, dépendances et licences — Sonic Sphere v0.20.0-alpha01

**Résumé :** la v0.20 n'ajoute **aucune dépendance audio**, **aucun son tiers**, **aucun échantillon**, **aucun morceau commercial**. Tout le bus SMART Immersive 2.0 (12 textures, 10 événements, double FDN, rotation stéréo) est du Kotlin procédural original sous licence du projet (Apache-2.0). Les seuls ajouts sont des dépendances **de test** Compose UI, retirées de l'APK Release.

## 1. Recherche préalable (rappel v0.19, revue pour v0.20)

La recherche de la v0.19 (voir `docs/OPEN_SOURCE_V019.md`) avait examiné les briques ouvertes pertinentes pour une spatialisation/ambiance légère sur Android :

| Projet / piste | Licence | Décision | Raison |
|---|---|---|---|
| Oboe | Apache-2.0 | Non intégré | Le projet utilise déjà `AudioTrack` bas niveau ; Oboe visait la latence faible NDK, hors besoin et ajouterait du natif C++. |
| MWEngine | Apache-2.0 | Non intégré | Moteur complet C++/NDK trop lourd pour une ambiance ajoutée à un moteur Kotlin existant. |
| Klarinet | LGPL-3.0 | Écarté | Licence LGPL incompatible avec une redistribution APK simple sans obligations supplémentaires. |
| Freeverb / verblib | Domaine public / MIT | Référence seulement | Principe de réverbération étudié ; réimplémentation originale FDN double banque en Kotlin, aucun code copié. |
| DaisySP | LGPL-3.0 | Écarté | Copyleft, taille C++. |
| STK | MIT-like | Référence seulement | Pas de code repris ; générateurs et événements réécrits en Kotlin procédural original. |
| Q DSP Library | MIT | Référence seulement | C++ moderne non nécessaire. |
| barelymusician | MIT | Référence seulement | Orienté génération musicale/rythmique, hors besoin d'ambiance non tonale. |
| DSPark | MIT | Non intégré | Trop généraliste ; risque de dépendance pour un besoin couvert par le moteur maison. |
| JUCE | GPL/commercial | Écarté | Taille, licence, C++. |
| TarsosDSP | GPL-3.0 | Écarté | Licence GPL. |
| Faust | GPL | Écarté | Chaîne de compilation externe, code généré volumineux. |
| Banques Mixkit / Sonniss / CC0 | Variables | Écartées | Provenance/licence non vérifiable pour une release ; aucun échantillon embarqué. |

**Conclusion v0.20 :** aucune de ces pistes n'est ajoutée. Les mesures ont montré que les défauts audio de la v0.19 venaient du code interne (FDN dégénérée, largeur CINEMATIC 10 %, ambiance en aval du limiteur), pas d'un manque de bibliothèque ; les correctifs restent donc 100 % internes, sans dépendance audio nouvelle.

## 2. Dépendances ajoutées (test uniquement)

Dans `app/build.gradle.kts` :

| Dépendance | Configuration | Usage | Présence dans l'APK Release |
|---|---|---|---|
| `androidx.compose:compose-bom` (BOM) | `androidTestImplementation` | Aligner les versions Compose UI Test | Non |
| `androidx.compose.ui:ui-test-junit4` | `androidTestImplementation` | Tests instrumentés Compose réels (`SmartImmersivePanelUiTest`) | Non |
| `androidx.compose.ui:ui-test-manifest` | `debugImplementation` | Activité hôte des tests Compose | Non (debug uniquement) |

Aucune dépendance de production n'est ajoutée. Les bibliothèques natives présentes dans l'APK (`libonnxruntime.so`, `libonnxruntime4j_jni.so`, `libtensorflowlite_jni.so`, `libandroidx.graphics.path.so`) sont celles déjà embarquées en v0.19 pour les modèles optionnels d'analyse ; elles n'ont pas changé de licence ni de version dans cette release.

## 3. Contenus originaux v0.20

- **12 textures** (`sub_drone`, `air_sheen`, `night_haze`, `distant_choir`, `cinema_strings`, `deep_brass`, `tension_riser`, `crystal_chimes`, `organic_breath`, `ethereal_choir`, `nocturnal_pad`, `sub_pulse`) : synthèse temps réel par bruit filtré et modulations lentes, graines fixes, aucun fichier audio.
- **10 événements** (`CHIME`, `AIR_SWELL`, `SPARKLE`, `SOFT_IMPACT`, `CINEMATIC_SWELL`, `CINEMATIC_RISER`, `CRYSTAL_SHOWER`, `DREAM_SWEEP`, `ORGANIC_BLOOM`, `CINEMATIC_MARK`) : enveloppes douces, bruit façonné, aucun partiel tonal.
- **Réverbération** : deux banques FDN 4 lignes symétriques, code original Kotlin.
- **Banc A/B** : 5 extraits synthétiques générés par le test, aucune source tierce.

Aucune attribution tierce n'est requise pour ces contenus ; licence du projet Apache-2.0.

## 4. Vérifications

- `git diff` des fichiers de build : seules les lignes de dépendances de test Compose sont ajoutées ; aucun dépôt audio, aucun fichier `.wav/.mp3/.ogg` ajouté.
- APK Release vérifié : `arm64-v8a` uniquement, bibliothèques natives inchangées (mêmes 4 `.so`), aucun asset audio embarqué (seuls les assets existants du projet).
- Aucune permission `INTERNET` ; traitement local.
