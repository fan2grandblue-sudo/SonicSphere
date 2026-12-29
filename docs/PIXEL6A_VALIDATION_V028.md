# Validation Pixel 6a / Android 16 — v0.28.0-alpha01

**Date :** 29 décembre 2026 (UTC) · **Statut : protocole seulement — aucune validation sur appareil réel, aucune écoute humaine, aucun test instrumenté, aucun émulateur.**

L'environnement de développement ne dispose **ni de Pixel 6a, ni d'Android 16, ni d'émulateur Android, ni de tests instrumentés exécutables**. Rien dans ce document ne doit être lu comme une validation physique ou perceptive. Les mesures JVM ([TEST_REPORT_V028.md](TEST_REPORT_V028.md)) et les rendus WAV ([docs/measurements/v028/](measurements/v028/README.md)) sont des preuves de **signal**, pas d'écoute.

## 1. Ce qui a été fait, séparément

| Type de test | Réalisé ? | Détail |
|---|---|---|
| **Tests JVM** | **Oui** | Voir [TEST_REPORT_V028.md](TEST_REPORT_V028.md) : suite complète, `V028StageTest` (7), `V028BenchQcTest` (10), banc `V028AbComparisonTest` (220 rendus 48 kHz, 25 WAV) |
| **Rendus WAV** | **Oui** | 22 clips 7,5 s + 3 paires niveau égalisé 8,0 s, 48 kHz PCM16, `docs/measurements/v028/wav/` |
| **Écoutes humaines** | **Non** | Aucune écoute ; protocole dans [AB_COMPARISONS_V028.md](AB_COMPARISONS_V028.md) §5 et ci-dessous |
| **Tests instrumentés** (androidTest) | **Non** | Aucun appareil ni émulateur dans l'environnement |
| **Tests émulateur** | **Non** | Pas d'émulateur Android |
| **Tests physiques** (Pixel 6a, Android 16) | **Non** | Aucun appareil réel |

## 2. Ce qui est vérifié sur l'APK publié

- Build Release signé (v2, RSA 4096), paquet `com.sonicsphere`, versionCode 35, versionName `0.28.0-alpha01`, minSdk 29, targetSdk 35, `arm64-v8a` ; SHA-256 réel dans [docs/releases/v0.28.0-alpha01.md](releases/v0.28.0-alpha01.md) et le README.
- L'étage v0.28 est du Kotlin pur (aucune bibliothèque native nouvelle, aucune allocation par bloc) ; le symbole `MusicSpatialStageV028` est présent dans le dex.
- **Reste inconnu** : latence réelle, comportement du pipeline de lecture externe sur Android 16, coupures, chauffage, mémoire, autonomie, compatibilité pages mémoire 16 Ko (inchangée : `libtensorflowlite_jni.so` non aligné 16 Ko, comme v0.26/v0.27), rendu sur haut-parleur, Bluetooth, sortie USB, **et surtout la perception à l'écoute**.

## 3. Protocole d'écoute utilisateur (Pixel 6a, Android 16)

### Préparation
1. Télécharger `SonicSphere.apk` (lien dans le README) et vérifier `sha256sum SonicSphere.apk` = SHA-256 de la fiche de release.
2. Installer sur le Pixel 6a (Android 16) : autoriser les sources inconnues si demandé ; vérifier Paramètres → Applications → Sonic Sphere : version `0.28.0-alpha01` (35).
3. Importer 3 morceaux : « Hikaru Nara », « I Really Want to Stay at Your House », et un morceau instrumental/électro connu ; casque filaire ou Bluetooth, puis haut-parleur.
4. Activer SMART, choisir successivement DIRECTOR, CINEMATIC, DREAMSCAPE ; ouvrir les diagnostics : relever `smartV028Status`, les valeurs « brute → demandée → appliquée », l'ITD corps/aigu, l'azimut, le side boost, le dry, le dernier verdict du gardien.

### Grille de mesure (à remplir par l'utilisateur)
| Point | Comment vérifier | Attendu (v0.28, mesures JVM) | Résultat |
|---|---|---|---|
| Fonctionnement audio réel | lecture 2 min par mode | son continu, aucun grésillement | ☐ |
| Pipeline de lecture externe | fichier local, écran verrouillé, changement de piste | pas de coupure, SMART se réinitialise proprement | ☐ |
| Coupures / clics | transitions pause/lecture, changement de mode | aucun clic (passthrough bit-exact, lissages τ 0,15 s) | ☐ |
| Latence | changer de mode pendant la lecture | pas de saut audible > ~100 ms ; mesurer si possible | ☐ |
| Stabilité des transitions | CALM → BUILD → DROP sur 60 s | ouverture/élargissement progressifs (CINEMATIC), pas de saut | ☐ |
| Performance CPU | % CPU via `adb shell top` ou Profiler | pas de surcharge ; JVM 150–180 µs/bloc à 48 kHz (~35× temps réel) | ☐ |
| Mémoire / allocations | `adb shell dumpsys meminfo com.sonicsphere` avant/après 10 min | pas de croissance anormale ; 0 allocation sur le thread audio | ☐ |
| **Critère 1 — spatialisation perçue** | Original vs DIRECTOR, CINEMATIC, DREAMSCAPE sur le même passage | scène plus large/profonde, éléments répartis, jamais « simple volume » | ☐ |
| **Critère 2 — modes distincts** | DIRECTOR vs CINEMATIC vs DREAMSCAPE, à volume égalisé | DIRECTOR naturel et légèrement mobile ; CINEMATIC ample avec bascule ; DREAMSCAPE en orbite, plus d'élévation/réverb | ☐ |
| **Critère 3 — vs anciens modes** | 4D, 8D, 16D, 360/Atmos, Reverb Room vs SMART | SMART nettement spatial sans baisse de niveau ni basses creusées | ☐ |
| **Critère 4 — mouvement perçu** | CINEMATIC et DREAMSCAPE, 30 s, casque | balancement / rotation perceptible, pas seulement dans les logs | ☐ |
| Voix | `voice_solo` / morceau chanté, DREAMSCAPE | voix mobile modérément, intelligible, jamais verrouillée au centre | ☐ |
| Basses | morceau à basses importantes, DREAMSCAPE | pas de gonflement, pas de baisse notable, basses stables au centre | ☐ |
| Mono / haut-parleur | haut-parleur du Pixel 6a | pas d'annulation, voix présente | ☐ |

### Retour à fournir
- Version (`0.28.0-alpha01`, versionCode 35), appareil, Android, casque, morceaux, mode, durée d'écoute.
- Notes 1–5 par critère (intensité spatiale, différence entre modes, mouvement perçu, naturel, intelligibilité, basses) et commentaire libre par mode.
- Toute anomalie : mode, extrait, instant, diagnostic affiché, `adb logcat -d | grep -i sonicsphere`.

## 4. Risques connus à surveiller

- **DREAMSCAPE vs CINEMATIC** : différence d'amplitude faible (balayage corps −0,08 dB, ITD corps 195 vs 203 µs) ; si l'utilisateur ne les distingue pas à l'écoute, le critère 2 reste en échec malgré le résidu de −10,1 dB.
- **DIRECTOR** : plus léger que les anciens 4D/8D à pleine intensité (balayage 5,9 vs 22–23 dB) ; à valider comme « naturel mais réel » et non comme « discret ».
- **Masters très compressés / 0 dBFS** : peak guard (trim min 0,59–0,82) → ΔRMS jusqu'à −1,37 dB et scène un peu réduite.
- **Voix seule** : DREAMSCAPE 4,5 % de vetos ; movement de la voix jusqu'à ±0,36 (ITD 161 µs).
- **`melancholic_nocturne` DREAMSCAPE** : 11,7 % de vetos (fins de notes, corrélation/largeur) — mouvement brièvement suspendu.
- Pages mémoire 16 Ko : non garanti (inchangé).
- Aucune HRTF mesurée : pas de localisation avant/arrière réelle attendue.
