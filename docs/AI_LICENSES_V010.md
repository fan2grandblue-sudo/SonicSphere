# Licences et attributions — Sonic Sphere v0.10.0-alpha01

**Date :** 27 décembre 2026 · **Règle :** aucune dépendance ni aucun modèle n'est ajouté sans
vérification de licence compatible avec la distribution de l'APK et la licence du projet (MIT,
voir `LICENSE` et `NOTICE`).

## 1. Modèles IA intégrés dans l'APK

**Aucun.** Aucun poids, aucun runtime d'inférence (TFLite, LiteRT, ONNX Runtime), aucun code
d'inférence n'est embarqué. L'APK n'est donc soumis à aucune licence de modèle. Le point d'accueil
`AiAnalysisHost` / `AiMusicModel` est du code original du projet.

### Candidats étudiés et écartés (étude documentaire, aucun téléchargement)

| Projet | Code | Poids / modèles | Motif d'exclusion |
|---|---|---|---|
| MTG/essentia | AGPL-3.0 | Modèles Essentia souvent CC BY-NC-SA 4.0 | Copyleft fort + poids non commerciaux ; runtime Android non officiel |
| audeering/opensmile | Licence audeering non commerciale | eGeMAPS/ComParE | Usage commercial interdit ; orienté parole |
| AMAAI-Lab/Music2Emotion | MIT (selon composants) | MERT, centaines de millions de paramètres | PyTorch/GPU incompatibles avec un téléphone |
| OpenMOSS/MOSS-Music | Apache-2.0 | ~9,1 Md de paramètres | Taille mémoire disproportionnée (Pixel 6a) |
| YAMNet (Google) | Apache-2.0 | TFLite ~4,1 Mo, AudioSet | Événements sonores, pas atmosphère musicale |
| PANNs CNN14 | Apache-2.0 | ~162 Mo | Trop lourd ; tagging d'événements |
| EfficientAT | MIT | ~4–5 Mo | Événements AudioSet, pas émotion/atmosphère |

Origine des données d'entraînement : AudioSet (YouTube) pour YAMNet/PANNs/EfficientAT, données
MTG (MSD, MTG-Jamendo) pour les modèles Essentia — aucune n'a été acquise ni utilisée ici.
Détail complet : [AI_RESEARCH_V090.md](AI_RESEARCH_V090.md).

## 2. Bibliothèques logicielles de l'application (inchangées en v0.10)

| Nom | Version | Dépôt officiel | Licence | Rôle | Raison de l'intégration |
|---|---|---|---|---|---|
| AndroidX Media3 (`media3-exoplayer`, `media3-session`) | 1.9.5 | https://github.com/androidx/media | Apache-2.0 | Décodage, lecture, session, notification | Voie Android maintenue (successeur d'ExoPlayer v2) |
| Jetpack Compose (BOM 2024.10.01), Material3, activity-compose | 1.9.3 | https://developer.android.com/jetpack/androidx | Apache-2.0 | Interface | Standard Android maintenu |
| AndroidX Core KTX / Lifecycle / Coroutines | 1.15.0 / 2.8.7 / 1.9.0 | https://developer.android.com/jetpack/androidx · https://github.com/Kotlin/kotlinx.coroutines | Apache-2.0 | Cycle de vie, tâches | Dépendances de base existantes |
| Kotlin / plugin Compose | 2.0.21 | https://github.com/JetBrains/kotlin | Apache-2.0 | Langage | Langage du projet |
| Android Gradle Plugin | 8.6.1 | https://developer.android.com/build | Apache-2.0 | Build | Outil de build |
| JUnit | 4.13.2 | https://github.com/junit-team/junit4 | EPL-1.0 | Tests JVM uniquement | Non embarqué dans l'APK |
| org.json | 20240303 | https://github.com/stleary/JSON-java | JSON (domaine public modifié) | Tests JVM uniquement (fourni par Android à l'exécution) | Non embarqué dans l'APK |

Aucune bibliothèque GPL, AGPL ou non commerciale n'est intégrée. Auxio (GPL-3.0) et ExoPlayer v2
n'ont pas été réutilisés. Aucun code open source n'a été copié dans cette version : les fichiers
v0.10 (`AiAnalysis.kt`, tests, docs) sont originaux.

## 3. Attributions

Les mentions de licence des dépendances redistribuées par l'APK sont conservées via les artefacts
Maven d'origine (les fichiers `META-INF/LICENSE*`/`NOTICE*` sont exclus du pack pour éviter les
doublons ; les licences applicables restent Apache-2.0). Voir `NOTICE`.
