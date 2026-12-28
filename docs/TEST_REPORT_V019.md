# Rapport de tests et de vérifications — v0.19.0-alpha01

**Date :** 28 décembre 2026 · **Commit de code :** `5726e158e7c0fb1039bf2eb8b909de2dacee88c1`
**Environnement :** JVM OpenJDK 17, Android SDK Build-Tools 34.0.0, Gradle hors ligne. **Aucun appareil Android, aucune sortie audio réelle, aucun test instrumenté.**

## 1. Tests automatisés

Commande : `./gradlew --no-daemon --offline testDebugUnitTest assembleRelease` → **BUILD SUCCESSFUL**.

| Suite | Résultat |
|---|---|
| Suite JVM complète (`testDebugUnitTest`) | **516 tests, 0 échec, 0 ignorance** |
| Dont anciens tests v0.1–v0.18 (dont `V018StereoBalanceTest`, `V018AtmosphereAudibleTest`, `V018SmartImmersiveStylesTest`, `AtmosphereArchitectureTest` adapté 12/10) | 500 tests, 0 échec |
| `V019SmartImmersiveTest` | **15/15 PASS** |
| `V019AbComparisonTest` | **1/1 PASS** (banc de 15 rendus, CSV généré) |

Ce que couvre `V019SmartImmersiveTest` :
1. Métadonnées bibliothèque : 12 textures, 10 événements, 6 catégories, licence Apache-2.0, provenance, format, attribution, restrictions, palettes par style.
2. UI statique et câblage : présence de tous les textes/boutons/statuts dans `SmartScreen.kt`, `selectAtmosphereStyle`, transmission du style et de l'événement, reset au changement de piste.
3. `LocalMusicAnalyzer` : premier tick → `TRACK_START` avec repli local et confiance ≥ 0,25 ; détection `BUILD`, `DROP`, silence, reprise, fin de phrase ; rythme 120 BPM ; fusion d'une prédiction modèle (source modèle, valence/arousal).
4. `SoundDirectionEngine` : 1/2/3 textures selon le style, palettes correctes, plafonds respectés, décisions complètes (entrée, durée, intensité, position, filtre, enveloppe, transition, confiance, justification), mouvement Dreamscape seul.
5. NO_OP : Director s'abstient sur morceau riche ; confiance faible, silence, saturation → abstention/arrêt.
6. Événements : Director n'en produit jamais ; Cinematic = impact doux sur DROP, cooldown 8 s, aucun événement sans événement musical, anti-répétition, riser après cooldown ; Dreamscape = palette propre ≥ 3 s.
7. Voice Anchor : aucune texture masquante retenue en Cinematic/Dreamscape lorsque la voix est ancrée ; Director non masquant.
8. Orchestration : repli local appliqué sans modèle → cibles non nulles, statut `LOCAL_FALLBACK`, niveaux sous plafond ; silence/saturation → arrêt immédiat ; analyse invalide → aucun NaN/Inf.
9. Aperçu sans modèle : abstention si SMART Immersive est désactivé (contrat v0.16) ; un résultat modèle applique la direction.
10. Persistance : aller-retour des 3 styles (`atmosphereEnabled`, `atmosphereStyle`).
11. Changement progressif de style : après un bloc de 20 ms, le niveau ne s'effondre pas (fondu), puis converge en ≤ 1 texture et sous 0,10 FS.
12. Rendu réel `EngineCore` : 3 styles audibles et distincts, crêtes musique + lit ≤ 0,985 FS.
13. Équilibre L/R : biais plein cycle des 3 lits < 0,6 dB, pics sous plafond.
14. Rendu des événements : crêtes, centrage, fin sans clic, bus libéré.
15. Test de rendu d'un événement moteur : le lit diffère, pic global 0,914 FS, traîne nulle, bus libéré.

## 2. Mesures numériques clés

### 2.1 Lits des trois styles (test dédié, témoin musical 0,85 FS)

| Style | Textures mesurées | Niveau RMS du lit | Plafond | Pic musique + lit |
|---|---|---:|---:|---:|
| DIRECTOR | `air_sheen` | −38,7 dBFS | 0,10 FS | 0,811 FS |
| CINEMATIC | `cinema_strings` + `deep_brass` | −24,1 dBFS | 0,22 FS | 0,831 FS |
| DREAMSCAPE | `crystal_chimes` + `ethereal_choir` + `organic_breath` | −27,2 dBFS | 0,27 FS | 0,917 FS |

### 2.2 Équilibre et crêtes du mixeur seul (`V019SmartImmersiveTest`)

| Style | Pic | Biais L/R moyen plein cycle |
|---|---:|---:|
| DIRECTOR | 0,075 | −0,006 dB |
| CINEMATIC | 0,202 (plafond 0,220) | −0,114 dB |
| DREAMSCAPE | 0,176 | +0,086 dB |

Le mouvement panoramique Dreamscape (±0,14 à 0,045 Hz) est à énergie constante (`sqrt(1 ± pan)`) : le biais mesuré sur un cycle complet de 22,22 s reste inférieur à 0,1 dB.

### 2.3 Événements (rendu isolé, gain 1,0)

| Événement | Style | Pic | Biais | Traîne | Lecture |
|---|---|---:|---:|---:|---|
| Impact doux | CINEMATIC | 0,135 | 0,000 dB | 0,0 | OK |
| Montée cinématographique | CINEMATIC | 0,076 | 0,000 dB | 0,0 | OK |
| Riser de montée | CINEMATIC | 0,081 | 0,000 dB | 0,0 | OK |
| Pluie de cristaux | DREAMSCAPE | 0,083 | 0,000 dB | 0,0 | OK |
| Balayage onirique | DREAMSCAPE | 0,084 | 0,000 dB | 0,0 | OK |
| Éclosion organique | DREAMSCAPE | 0,082 | 0,000 dB | 0,0 | OK |
| Événement moteur (via `triggerAtmosphereEvent`) | CINEMATIC | 0,914 (global) | 0,139 dB | 0,0 | bus libéré après lecture |

### 2.4 Comparaisons A/B

15 rendus sur 5 extraits synthétiques : détail complet dans `docs/AB_COMPARISONS_V019.md` et `app/build/reports/v019_ab/ab_measurements.csv`. Plafond de sortie respecté partout ; pire headroom brut 0,0 dB sur `transitions` + CINEMATIC (pic −0,1 dBFS, limiteur doux).

## 3. Construction et vérification de l'APK Release

| Champ | Valeur vérifiée |
|---|---|
| Fichier | `SonicSphere.apk` (copie locale `SonicSphere_v0.19.0-alpha01.apk`) |
| Taille | **144 171 179 octets** (≈ 137,49 Mio) |
| SHA-256 | `2980e8ad338be3321c47ad6b5a04950b0ac235084712e7554a17820fdc220d3b` |
| Package | `com.sonicsphere` |
| versionName / versionCode | `0.19.0-alpha01` / `26` |
| minSdk / targetSdk / compileSdk | 29 / 35 / 35 |
| Architecture native | `arm64-v8a` |
| Signature | APK Signature Scheme **v2** valide (`apksigner verify` : Verifies), v1/v3 absents |
| Certificat | `CN=Sonic Sphere, OU=Android Release, O=Sonic Sphere, C=FR`, RSA 4096 ; empreinte SHA-256 `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7` |
| Build | `assembleRelease`, non debuggable (build type release) |
| Contenu dex | classes `SmartImmersiveSystem`, `selectAtmosphereStyle`, chaînes « SMART Immersive 2.0 », `CRYSTAL_SHOWER`, `CINEMATIC_RISER`, `cinema_strings`, `crystal_chimes` présentes |
| Assets modèles | identiques à v0.18 (CLAP2-M int8, emotion42, YAMNet) — aucun modèle ni son ajouté |

Delta de taille par rapport à v0.18.0-alpha01 (144 089 347 octets) : **+81 832 octets** (+0,06 %), dû au code Kotlin et aux métadonnées, sans nouvel asset.

## 4. Vérifications non faites

- **Aucune écoute réelle** (casque, haut-parleur, voiture) : timbre perçu, naturel, distinction des styles, confort des événements et des orbites non évalués.
- **Aucun test sur Pixel 6a / Android 16** : installation, lancement, permissions, audio réel, Bluetooth, écran verrouillé, changement de piste, veille, latence, CPU, RAM, batterie, température non mesurés.
- **Aucun test instrumenté Android** en v0.19.
- **`lintDebug` non relancé** pour v0.19 ; aucun changement de manifeste, de permission ou de dépendance (hors version).
- **Workflow GitHub Actions** non vérifié sur cette branche tant que la PR n'est pas poussée ; l'APK est un build Release local signé (les secrets de signature ne sont pas dans Actions).
- **Téléchargement anonyme de l'asset** : vérifié après publication via `scripts/check_readme_release.py --download-apk` (règle de maintenance).
