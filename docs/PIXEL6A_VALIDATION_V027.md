# Validation Pixel 6a / Android 16 — v0.27.0-alpha01

**Date :** 29 décembre 2026 (UTC) · **Statut : protocole seulement — aucune validation sur appareil réel n'a été effectuée.**

L'environnement de développement Freebuff ne dispose **ni de Pixel 6a, ni d'Android 16, ni d'émulateur Android, ni de tests instrumentés exécutables**. Rien dans ce document ne doit être lu comme une validation physique.

## 1. Ce qui a été fait, séparément

| Type de test | Réalisé ? | Détail |
|---|---|---|
| **Tests JVM** | **Oui** | 639 tests, 0 échec, 0 ignoré (89 suites) — voir [TEST_REPORT_V027.md](TEST_REPORT_V027.md) ; banc A/B 154 rendus (24 kHz), 22 WAV |
| **Tests instrumentés** (androidTest, appareil ou émulateur) | **Non** | Aucun test instrumenté lancé ; pas d'appareil ni d'émulateur dans l'environnement |
| **Tests émulateur** | **Non** | Pas d'émulateur Android disponible |
| **Tests physiques** (Pixel 6a, Android 16) | **Non** | Aucun appareil réel |
| **Tests d'écoute humaine** | **Non** | Aucune écoute ; protocole dans [AB_COMPARISONS_V027.md](AB_COMPARISONS_V027.md) |

## 2. Ce qui est vérifié sur l'APK publié

- Build Release signé (v2, RSA 4096), paquet `com.sonicsphere`, versionCode 34, versionName `0.27.0-alpha01`, minSdk 29, targetSdk 35, `arm64-v8a` ; SHA-256 réel dans [docs/releases/v0.27.0-alpha01.md](releases/v0.27.0-alpha01.md) et le README.
- L'étage v0.27 est du Kotlin pur (aucune bibliothèque native nouvelle, aucune allocation par bloc) ; le code DSP JVM testé est celui embarqué dans le dex.
- Ce qui **reste inconnu** : latence réelle, comportement du pipeline de lecture externe sur Android 16, coupures, chauffage, mémoire, autonomie, compatibilité pages mémoire 16 Ko (inchangée : `libtensorflowlite_jni.so` non aligné 16 Ko, comme v0.26), rendu sur haut-parleur, Bluetooth, sortie USB.

## 3. Protocole de validation utilisateur (Pixel 6a, Android 16)

### Préparation
1. Télécharger `SonicSphere.apk` (lien dans le README) et vérifier `sha256sum SonicSphere.apk` = SHA-256 de la fiche de release.
2. Installer sur le Pixel 6a (Android 16) : autoriser les sources inconnues si demandé ; vérifier Paramètres → Applications → Sonic Sphere : version `0.27.0-alpha01` (34).
3. Importer 3 morceaux : « Hikaru Nara », « I Really Want to Stay at Your House », et un morceau instrumental/électro connu ; casque filaire ou Bluetooth, puis haut-parleur.
4. Activer SMART, choisir successivement DIRECTOR, CINEMATIC, DREAMSCAPE ; ouvrir les diagnostics : relever `smartV027Status`, les valeurs « brute → demandée → appliquée », l'ITD, l'écart corps.

### Grille de mesure (à remplir par l'utilisateur)
| Point | Comment vérifier | Attendu (v0.27) | Résultat |
|---|---|---|---|
| Fonctionnement audio réel | lecture 2 min par mode | son continu, aucun grésillement | ☐ |
| Pipeline de lecture externe | fichier local, écran verrouillé, changement de piste | pas de coupure, SMART se réinitialise proprement | ☐ |
| Coupures / clics | transitions pause/lecture, changement de mode | aucun clic (passthrough, lissages τ 0,15 s) | ☐ |
| Latence | changer de mode pendant la lecture | pas de saut audible > ~100 ms ; mesurer si possible (AudioTrack) | ☐ |
| Stabilité des transitions | CALM → BUILD → DROP sur 60 s | ouverture/élargissement progressifs, pas de saut | ☐ |
| Performance CPU | % CPU via `adb shell top` ou Profiler (sinon Developer options → GPU/Audio) | pas de surcharge ; JVM mesurée ≥ 48× temps réel (24 kHz) | ☐ |
| Mémoire / allocations | `adb shell dumpsys meminfo com.sonicsphere` avant/après 10 min | pas de croissance anormale ; 0 allocation sur le thread audio | ☐ |
| Comportement des modes | DIRECTOR / CINEMATIC / DREAMSCAPE | DIRECTOR naturel statique ; CINEMATIC large/profond avec perspective qui change ; DREAMSCAPE en mouvement, voix mobile modérée | ☐ |
| Basses | morceau à basses importantes, DREAMSCAPE | pas de gonflement, pas de baisse ; sub indépendant | ☐ |
| Mono / haut-parleur | haut-parleur du Pixel 6a | pas d'annulation, voix présente | ☐ |

### Retour à fournir
- Version (`0.27.0-alpha01`, versionCode 34), appareil, Android, casque, morceaux, mode, durée d'écoute.
- Notes 1–5 : scène spatiale, profondeur, positions, mouvement, naturel, fatigue ; commentaire libre par mode.
- Toute anomalie : mode, extrait, instant, diagnostic affiché (`smartV027Status`, brut/demandé/appliqué), `adb logcat -d | grep -i sonicsphere`.

## 4. Risques connus à surveiller

- Mouvement DREAMSCAPE (ITD ≤ 299 µs, azimut ≤ 0,92) : pourrait fatiguer sur longue écoute ; réduire si besoin.
- Masters très compressés : peak trim jusqu'à ×0,35 → scène réduite (vérifier à l'oreille).
- Pages mémoire 16 Ko : non garanti (inchangé).
- Aucune HRTF mesurée : la localisation avant/arrière n'est pas attendue.
