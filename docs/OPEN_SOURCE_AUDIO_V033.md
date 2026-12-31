# Recherche open source audio — V0.33

**Objet :** vérifier si une bibliothèque open source éprouvée devait remplacer ou compléter les
briques spatialisation / réverbération / équilibre / mesure de la V0.33, et documenter les
licences. **Décision : aucune dépendance ajoutée** (voir §3).

## 1. Bibliothèques et standards examinés

| Projet / standard | Licence | Ce qu'il apporte | Pourquoi non intégré en V0.33 |
|---|---|---|---|
| **OpenAL Soft** | LGPL-2.0-or-later | Rendu 3D, HRTF, réverbération, many-speakers | Bibliothèque C native (JNI + `.so` par ABI), HRTF par défaut non mesurée sur le Pixel 6a cible ; notre chaîne est 100 % Kotlin sans allocation sur le thread audio |
| **Steam Audio** | Apache-2.0 | HRTF, occlusion, réverbération par ray tracing, Ambisonics | Orienté jeux/Unity/Unreal, empreinte et complexité hors de proportion pour un lecteur Android ; pas de validation appareil |
| **Resonance Audio** | Apache-2.0 (**archivé** par Google) | Ambisonics + HRTF mobile | Projet archivé ; Android seulement via `.so`/Oboe ; pas de maintenance |
| **libmysofa** | BSD-3-Clause | Lecture de fichiers SOFA (HRTF mesurées) | Nécessiterait des données HRTF mesurées (SADIE II) et un rendu convolutif ; la V0.33 reste sur des modèles paramétriques documentés |
| **SADIE II** | Apache-2.0 | Base HRTF mesurée (Université d'York) | Données + convolution FFT lourdes ; non testable sans écoute ni appareil ; pas d'intégration cette version |
| **SpeexDSP** | BSD-3-Clause | Echo, préprocesseur, resampler | Sans rapport avec la balance/stéréo |
| **SoundTouch** | LGPL-2.1 | Time-stretch, pitch | Hors périmètre V0.33 |
| **Oboe** | Apache-2.0 | Accès audio bas niveau Android (AAudio/OpenSL) | Le projet utilise déjà son propre chemin audio Android ; Oboe n'apporte rien à l'étage DSP |
| **FFmpeg** | LGPL-2.1+ / GPL-2.0+ selon build | Décodage, filtres, `ebur128` | Déjà hors périmètre (décodage natif Android) ; un build LGPL complet pèserait l'APK |
| **libebur128** | MIT | Mesure loudness ITU-R BS.1770, true peak | Mesure de test : le banc utilise son propre true-peak 4× (interpolation fenêtrée) ; pas d'intégration runtime |
| **libspatialaudio** | LGPL-2.1-or-later | Ambisonics / binaural | Même remarque que Resonance Audio ; C++ natif |
| **`android.media.Spatializer`** | API Android 31+ | Spatialisation système (haut-parleurs/casque) | Dépend du matériel et de l'OS ; non disponible sur Android 10–11 (minSdk 29), non testable sans appareil |
| **ITU-R BS.1770-4/-5** (true peak) | standard public | Méthode d'estimation de crête interéchant (suréchantillonnage) | Implémenté « maison » dans les tests uniquement (`V033TestSupport.truePeak`, 4×) ; le runtime garde un limiteur en échantillons à 0,97 |

## 2. Ce que la recherche a orienté dans la conception

- **True peak** : la littérature BS.1770 recommande un suréchantillonnage (≥ 4×) pour estimer les
  crêtes interéchant ; c'est ce que fait le banc V0.33 (estimation 4× documentée, pas une
  conformité certifiée).
- **Spatialisation paramétrique** : faute de HRTF mesurée et d'écoute, la V0.33 garde les modèles
  ITD + ombre de tête + bascule spectrale + absorption d'air, honnêtement étiquetés « simulés ».
- **Balance** : aucun standard ne définit la compensation d'un déséquilibre *introduit par le
  processeur* ; la V0.33 applique un estimateur lent sur le wet seul, borné et power-neutral
  (pas de « recentrage » du mix original).
- **Protecteur** : la réduction de distorsion passe par un limiteur lisse à look-ahead (attaque
  one-pole 0,5 ms, relâche 120 ms, porte de crête) plutôt qu'une rampe linéaire par cycle.

## 3. Décision

- **Aucune dépendance, aucun binaire natif, aucune permission ajoutés.**
- Licences des projets cités : à revérifier avant toute intégration future (recherche documentaire
  de décembre 2026, pas d'audit juridique).
- Les liens et versions exactes n'ont pas été épinglés : aucune bibliothèque n'étant embarquée, il
  n'y a ni avis de licence ni SBOM à mettre à jour.
