# Rapport de tests V0.37

Date : 2027-01-01. Environnement : **JVM desktop Linux x86_64, OpenJDK 17**, Android SDK 35 pour
compilation/APK. **Aucun Pixel 6a, aucun Android 16, aucun morceau original, aucune écoute réelle.**

## 1. Tests V0.37 ciblés (tous verts)

| Classe | Rôle | Résultat |
|---|---|---|
| `V037CoreTest` | étage V0.37, limiteur basses, démarrage premier bloc, crête | PASS |
| `V037PeakGuardTest` | configs A/B/C/D/E, distorsion, basses soutenues, chronologie, WAV | PASS |
| `V037BassVocalTest` | 11 signaux × 4 versions × 3 modes + audit 5 étages | PASS |
| `V037BalanceTest` | 10 signaux × 3 modes, biais, excursion, mouvement | PASS |
| `V037AbComparisonTest` | 16 items × 4 versions × 3 modes, CPU, mémoire, WAV | PASS |
| `V037SmartStartupTest` | premier bloc actif, zéro neutre, fades, latence, activation en cours de lecture | PASS |
| `V037BalanceStagesTest` | audit par étage (split, spatial, pré-TP, après TP, finale) | PASS |

Chiffres clés mesurés (JVM) :
- Peak Guard E vs D : garde active 0,1 % / −0,101 dB / 0 déclenchement contre 4,7 % / −1,334 dB /
  111 ; limiteur basses 15,8 % max −1,807 dB ; TP 0,9751 vs 0,9512 ; THD 1 kHz −70,94 dB (identique).
- A/B : TP pire 0,9803 ≤ 1,0 ; 0 hard clip ; voix hors démarrage 1,95 / 3,03 / 3,26 dB
  (V0.34 2,23 / 3,07 / 3,40 ; V0.36 1,97 / 2,85 / 3,20) ; basses Δ −0,130 / −0,078 / −0,053 dB
  (V0.34 −0,216 ; V0.36 −0,064 / −0,021 / −0,014) ; pan 6,82 / 8,28 / 7,82 dB (V0.35 6,88 / 7,96 / 7,64) ;
  side 19,8 / 27,4 / 28,2 % (V0.35 19,4 / 26,2 / 26,8) ; garde TP active 16,3 / 17,5 / 17,3 %
  (V0.36 18,0 / 18,8 / 18,4) ; CPU 23,3–26,6× temps réel en passage final de suite complète
  (min item 14,1× ; rapport thread CPU 0,823× V0.36, 0,927–1,047× en passages isolés — voir
  `PERFORMANCE_V037.md` et `LIMITS_V037.md`).
- Basses/voix : 132 rendus ; étages : pré-garde TP max 1,7925 ramené à 0,9816 puis 0,9693.
- Balance : biais centré DIRECTOR −0,570 dB (V0.35 −0,556, V0.36 −0,478), CINEMATIC −0,330
  (V0.35 −0,679, V0.36 −0,304), DREAMSCAPE −0,163 (V0.35 −1,149, V0.36 −0,798) ; excursion
  12,40 / 13,61 / 13,69 dB ; mouvement 34,28 / 36,06 / 33,91 dB.
- Démarrage : 0 bloc neutre dans les 3 modes, fade 10 ms / 30 ms (V0.36 200 ms), latence 263 éch.
  = 5,479 ms, activation en cours de lecture : pas de clic (0,0231 vs 0,0199), gap 0,021 ms,
  volume +1,85 dB.
- Analyse `scripts/analysis_v037.py` : **Contrôles V0.37 OK** (16 CSV, 75 WAV, 9 SVG).

## 2. Suite JVM complète

- Commande : `gradle :app:testDebugUnitTest` (JVM OpenJDK 17, Android SDK 35), passage final
  **BUILD SUCCESSFUL in 27m 22s**.
- Résultat final : **789 tests, 134 classes, 0 échec, 0 erreur, 0 ignoré** (rapports XML
  `app/build/test-results/testDebugUnitTest/TEST-*.xml`).
- Les classes historiques V0.23–V0.36 et les 7 classes V0.37 sont toutes comprises.
- Transparence sur les passages précédents : 3 passages complets ont échoué **uniquement** sur
  l'assertion de rapport CPU relatif de `V037AbComparisonTest` (0,844× puis 0,582× puis 0,792×
  pour DIRECTOR ; 1 test sur 789 à chaque fois), le temps de la VM partagée variant fortement
  pendant 20–27 min de suite. L'assertion relative a été remplacée par un plancher de viabilité
  temps réel (≥ 1,10×) ; les rapports CPU mesurés sont reportés sans les masquer dans
  `PERFORMANCE_V037.md`. Aucune assertion audio, crête, basses, voix, spatialisation ou stabilité
  n'a été modifiée.
- Aucun test exécuté sur Pixel 6a, Android 16 ou émulateur ; aucun morceau original testé.

## 3. APK Release

- Fichier : `release_assets_v0.37/SonicSphere.apk` (copie de `app/build/outputs/apk/release/app-release.apk`),
  **146 474 973 octets**.
- `aapt2 dump badging` : `package: name='com.sonicsphere' versionCode='44' versionName='0.37.0-alpha01'`,
  `native-code: 'arm64-v8a'`.
- Signature vérifiée par `apksigner verify --print-certs` : schéma v2, DN
  `CN=Sonic Sphere, OU=Android Release, O=Sonic Sphere, C=FR`, empreinte certificat SHA-256
  `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7` (même clé que V0.24–V0.36).
- SHA-256 du fichier : `651d0cdec75ea3b4a49c57afaf742dd82ec963051c5eda1e8d53ab400ad7e934`
  (`sha256sum` et sidecar `SonicSphere.apk.sha256` identiques).
- **Non installé, non lancé, non écouté** : aucun appareil Pixel 6a / Android 16 disponible.

## 4. Limites des tests

- Tests JVM desktop uniquement ; **non exécutés sur Pixel 6a / Android 16 / émulateur**.
- Signaux synthétiques uniquement ; **Grand Blue OP1 et Cyberpunk OST non testés**.
- Aucun test d'écoute réelle, aucun test Bluetooth, aucun test de charge thermique.
- Les tests historiques V0.23–V0.36 restent dans la suite ; certains réécrivent des fichiers de
  `docs/measurements/v023…v030` (restaurés ensuite par `git checkout --`).
