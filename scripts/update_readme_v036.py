#!/usr/bin/env python3
"""Met à jour README.md pour v0.36.0-alpha01.
Usage : update_readme_v036.py <tag> <date> <release_id> <published_at> <merge_commit> <tag_obj> <apk_id> <sha_id> <size> <sha256> <full_suite>"""
import sys
tag, date, rid, pub, merge, tagobj, apkid, shaid, size, sha, fullsuite = sys.argv[1:12]
p = 'README.md'
s = open(p, encoding='utf-8').read()
s = s.replace('https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/v0.35.0-alpha01/SonicSphere.apk',
              f'https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{tag}/SonicSphere.apk', 1)
s = s.replace('[![Version publiée](https://img.shields.io/badge/version-0.35.0--alpha01-38bdf8)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.35.0-alpha01)',
              f'[![Version publiée](https://img.shields.io/badge/version-0.36.0--alpha01-38bdf8)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag})', 1)
start = s.index('<!-- RELEASE-CURRENT-START -->'); end = s.index('<!-- RELEASE-CURRENT-END -->') + len('<!-- RELEASE-CURRENT-END -->')
block = f'''<!-- RELEASE-CURRENT-START -->
## Dernière version publiée

**Version publiée : `0.36.0-alpha01`** · **Date de publication : {date}** · **versionCode : 43**

**Release GitHub :** [v0.36.0-alpha01 — pré-release de test](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag}) · **Fiche de release :** [docs/releases/v0.36.0-alpha01.md](docs/releases/v0.36.0-alpha01.md) · [audit](docs/AUDIT_V036.md) · [stabilité basses/voix](docs/BASS_VOCAL_STABILITY_V036.md) · [chemin du signal](docs/AUDIO_SIGNAL_PATH_V036.md) · [balance](docs/STEREO_BALANCE_V036.md) · [spatialisation](docs/SPATIALIZATION_V036.md) · [true-peak & performance](docs/TRUE_PEAK_PERFORMANCE_V036.md) · [préanalyse/prélecture](docs/PREANALYSIS_V036.md) · [recherche open source](docs/OPEN_SOURCE_RESEARCH_V036.md) · [comparaisons A/B](docs/AB_COMPARISONS_V036.md) · [limites](docs/LIMITS_V036.md) · [tests](docs/TEST_REPORT_V036.md) · [mesures](docs/measurements/v036/README.md)

**Téléchargement direct (APK Release signé) :**  
👉 **[SonicSphere.apk — v0.36.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{tag}/SonicSphere.apk)** 👈

APK **Release signé** (schéma v2, non debuggable) · Android 10 à 15 (API 29–35) · paquet `com.sonicsphere` · version **`0.36.0-alpha01`** (versionCode 43) · **{int(size):,} octets**  \\
SHA-256 : `{sha}` (fichier `SonicSphere.apk.sha256` joint à la release)
<!-- RELEASE-CURRENT-END -->'''
s = s[:start] + block + s[end:]
par_start = s.index("L'APK publié est le build Release signé local") - 2
par_end = s.index('**Sonic Sphere** est une application Android', par_start)
newpar = f'''L'APK publié est le build Release signé local des mêmes sources applicatives que la branche/tag `v0.36.0-alpha01` : les secrets de signature ne sont pas configurés dans GitHub Actions, le workflow `Android Release` ne reconstruit donc pas l'APK (détail : [docs/releases/v0.36.0-alpha01.md](docs/releases/v0.36.0-alpha01.md)). Release GitHub id {rid}, pré-release publiée le {pub}, `make_latest=false` ; tag annoté `v0.36.0-alpha01` (objet {tagobj}) pointant le commit de fusion sur `main` (`{merge}`) ; PR impossible (HTTP 403, fusion `--no-ff` sur `main`) ; contrôle README réussi. Traçabilité complète dans la fiche de release.

> **Pré-release alpha.** Les releases v0.5.1+ sont marquées **pré-release** sur GitHub : l'API « latest release » ne retient que les versions stables et pointe encore sur v0.5.0-alpha01. Le lien ci-dessus pointe directement sur le tag `v0.36.0-alpha01`, **dernière version effectivement publiée** (assets vérifiés : `SonicSphere.apk` et `SonicSphere.apk.sha256`, digest GitHub identique au SHA-256). La dernière release officielle reste **v0.10.0-alpha01** ; la v0.36.0-alpha01 est une pré-release de test, **non encore validée sur appareil physique ni à l'écoute** (aucune écoute humaine, aucun Pixel 6a / Android 16 ; « I Really Want to Stay at Your House », « Hikaru Nara » (Your Lie in April OP1) et « Black Sorrow » non testés). Règle et contrôle automatique : [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md).

'''
s = s[:par_start] + newpar + s[par_end:]
old_intro_start = s.index('**Sonic Sphere** est une application Android')
old_intro_end = s.index('**Dépôt :**', old_intro_start)
intro = f'''**Sonic Sphere** est une application Android d'amélioration et de spatialisation audio : un **moteur DSP réel** en Kotlin (22 blocs, **32 modes** + 2 modes Intelligence, MIX, SMART Music Director, **SMART Immersive** à trois styles réels DIRECTOR / CINEMATIC / DREAMSCAPE, onglet **SMART** autonome). **SMART Music Spatial v0.36 — AUDIO QUALITY RECOVERY & BASS/VOCAL STABILITY** : `TruePeakGuardV036` (4× 12 taps, file monotone O(1), release 15 ms au lieu de 120 ms, skip sous borne sûre, seuil 0,95 FS, latence 135 éch.) ; `SpatialEngineV036` (ITD voix désactivé, pan voix 65 ms, voix conservée dans le wet) ; `StereoBalanceV036` (boucle fermée always-on lente ±2,4 dB, 1 dB/s, power-neutral) ; `MusicSpatialStageV036` (extraction `buildWetAndMeasure`/`composeFinalRest` → `process` 7 645 octets compilé JIT, **~2,8–3,0× plus rapide** que V0.35, 25,3× temps réel JVM desktop ; basses Δ −0,01 à −0,06 dB ; voix hors démarrage 1,97/2,85/3,20 dB ≤ V0.34 2,23/3,07/3,40) ; `LookaheadAutoFallbackV036` (stall capture, épuisement tampon, rafale de flushs, overflows, seek court < 2,5 s, UI réarmement/source non capturable). Préanalyse WAV/MP3/M4A, cache et prélecture V0.35 conservés. Aucun son ajouté, aucune bibliothèque applicative ajoutée, aucune permission Internet.

'''
s = s[:old_intro_start] + intro + s[old_intro_end:]
s = s.replace('[v0.35.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.35.0-alpha01)', '[v0.35.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.35.0-alpha01)', 1)
s = s.replace("versionCode 42 > 41 ; mise à jour possible depuis la v0.10 à la v0.34", "versionCode 43 > 42 ; mise à jour possible depuis la v0.10 à la v0.35")
s = s.replace("(même clé de signature, versionCode 42 > 41 ; mise à jour possible depuis la v0.10 à la v0.34)", "(même clé de signature, versionCode 43 > 42 ; mise à jour possible depuis la v0.10 à la v0.35)")
i0 = s.index('## Installer sur Android'); i1 = s.index('## Nouveautés v0.35.0-alpha01', i0)
install = f'''## Installer sur Android

1. Touchez **[TÉLÉCHARGER SONIC SPHERE](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{tag}/SonicSphere.apk)** : le téléchargement de `SonicSphere.apk` démarre directement.
2. Ouvrez le fichier téléchargé. Si Android le demande, autorisez l'installation depuis cette source.
3. Touchez **Installer**, puis ouvrez **Sonic Sphere**.
4. Au premier lancement, l'accueil affiche la barre **« Importer de la musique — Appuyer pour importer »** : touchez-la → **+ Importer** → choisissez vos fichiers audio (MP3, M4A/AAC, OGG/Vorbis, FLAC, WAV ; aucune copie). Touchez un morceau pour l'écouter ; autorisez les notifications au premier lancement de la lecture pour voir les commandes média. Sans fichier importé, l'orbe **ON** lance le générateur interne (démo, aucune permission nécessaire). Appui long sur le logo → tiroir **Outils Sonic Sphere** (MIX, SMART détaillé, Appareils, Diagnostic, Guide, overlay, démo).

Mise à jour : installez le nouvel APK par-dessus l'ancien (même clé de signature, versionCode 43 > 42 ; mise à jour possible depuis la v0.10 à la v0.35). Vérification de l'intégrité : `sha256sum SonicSphere.apk` doit afficher `{sha}  SonicSphere.apk`, identique au fichier `SonicSphere.apk.sha256` joint à la release. Dans SMART, la carte **« Prélecture & préanalyse »** indique l'état de la prélecture (active/retard/analyse anticipée disponible/temps réel uniquement/repli automatique/réarmement/source non capturable) et l'état de préanalyse du morceau (progression, terminée, échec codec) ; les boutons 0 / 0,5 / 1 / 2 / 3 s règlent le retard de prélecture (1 s recommandé).

'''
s = s[:i0] + install + s[i1:]
anchor = '## Nouveautés v0.35.0-alpha01'
sec = f'''## Nouveautés v0.36.0-alpha01 (AUDIO QUALITY RECOVERY & BASS/VOCAL STABILITY)

- **Audit V0.35 et causes** : pompage voix/basses par `TruePeakGuardV035` full-band à libération 120 ms déclenché par les crêtes graves ; ITD voix actif et pan voix 100 ms ; boost wet voix statique ; balance V0.35 non always-on (biais CINEMATIC 0,516 dB, DREAM centré −1,149 dB) ; méthode `MusicSpatialStageV035.process()` > 8 000 octets de bytecode interprétée par HotSpot (~7–9× temps réel) ; détection d'échec prélecture limitée aux underruns. Détails : [docs/AUDIT_V036.md](docs/AUDIT_V036.md), [docs/AUDIO_SIGNAL_PATH_V036.md](docs/AUDIO_SIGNAL_PATH_V036.md), [docs/OPEN_SOURCE_RESEARCH_V036.md](docs/OPEN_SOURCE_RESEARCH_V036.md) (aucune nouvelle dépendance).
- **Basses / voix (P0)** : `TruePeakGuardV036` (file monotone O(1), release 15 ms, skip sous borne sûre, seuil 0,95 FS inchangé, lookahead 128) ; `SpatialEngineV036` (ITD voix=0, pan voix 65 ms, voix conservée dans le wet `voiceOrbitWeight×1.32`, AGC 2,41 dB) ; `MusicSpatialStageV036` (dry widening `pow(gSide,0.90)` restauré, side wet 1,00, extraction helpers → JIT). Banc 11 signaux ciblés + 5 étages : voix hors démarrage **1,927/2,208/3,158 dB ≤ V0.34 2,127/2,614/3,166** ; A/B 16 matériaux : **1,966/2,853/3,197 ≤ V0.34 2,231/3,065/3,396** (brut 2,50/3,30/3,54 vs 2,34/3,12/3,50, ≤ +0,5 dB, p05 amélioré). Basses Δ **−0,064/−0,021/−0,014 dB** (V0.34 −0,216 ; aucune réduction globale). True-peak max **0,985**, 0 hard clip, crête ≤ 0,971, libération 0,969 vs V0.35 0,705. Détails : [docs/BASS_VOCAL_STABILITY_V036.md](docs/BASS_VOCAL_STABILITY_V036.md), [docs/TRUE_PEAK_PERFORMANCE_V036.md](docs/TRUE_PEAK_PERFORMANCE_V036.md).
- **Balance** : `StereoBalanceV036` boucle fermée always-on lente (biais 2 s, corrélation 0,5 s, lissage 0,4 s, wet ±2 dB 0,8 dB/s, final ±2,4 dB 1 dB/s, gate continu `quietGate=1`). Banc : |biais| **DIR 0,409** (V0.35 0,368, +0,041 documenté), **CINE 0,482** (0,516, corrigé), **DREAM 0,477** (0,648) ; centré DREAM **−0,798** (V0.35 −1,149, −30,5 %) ; CINE −0,304 (V0.35 −0,679). A/B |biais| final **0,343/0,505/0,527** (V0.35 0,428/0,582/0,610). Résidu DREAM non nul, pans artistiques conservés. Détails : [docs/STEREO_BALANCE_V036.md](docs/STEREO_BALANCE_V036.md).
- **Spatialisation** : identités et gestes conservés, aucun nouveau geste, pas de HRTF ; `az_abs` identique V0.35 (0,211/0,431/0,432). **Régression partielle déclarée** : side 18,56/24,69/25,47 % vs 19,35/26,23/26,76 % (−0,79/−1,54/−1,29 pp) ; pan excursion 6,27/7,83/7,30 vs 6,88/7,96/7,64 dB (−8,9/−1,6/−4,3 %) ; compromis assumé pour la voix/balance (les essais de compensation side 1,20/1,35 dégradaient voix et balance). Détails : [docs/SPATIALIZATION_V036.md](docs/SPATIALIZATION_V036.md), [docs/LIMITS_V036.md](docs/LIMITS_V036.md).
- **Prélecture / préanalyse** : acquis V0.35 (WAV/MP3/M4A, cache, Spatial Score) conservés ; `LookaheadAutoFallbackV036` détecte stall capture 1,5 s, épuisement tampon 0,6 s (<25 %), rafale de flushs 3/5 s, overflows, en plus des underruns ; réarmement cooldown 12 s + progrès récent ; seek court <2,5 s détecté dans `EngineHub` ; UI `captureUnavailable`/`rearming`, textes temps réel / prélecture active / préanalyse terminée / repli automatique / source non capturable. Détails : [docs/PREANALYSIS_V036.md](docs/PREANALYSIS_V036.md).
- **Performance** : JVM desktop chaîne A/B **19,54×** temps réel vs V0.35 **6,96×** (**2,97×**) et V0.34 27,69× ; garde seul 379,0× vs 194,5× (**1,95×**) ; Δ tas JVM +180,2 Mo en run suite complète (desktop, pas RSS Android). Cause : `process` 8 757 → 7 645 octets de bytecode (limite HotSpot 8 000). Détails : [docs/TRUE_PEAK_PERFORMANCE_V036.md](docs/TRUE_PEAK_PERFORMANCE_V036.md), [docs/AB_COMPARISONS_V036.md](docs/AB_COMPARISONS_V036.md), [docs/measurements/v036/README.md](docs/measurements/v036/README.md).
- **Validation** : 144 rendus A/B + 99 rendus basses/voix + 55 lignes 5 étages + 30 balance + 55 WAV + CSV et analyse indépendante `scripts/analysis_v036.py` OK ; tests V0.36 : 5 classes, 12 tests ; **suite JVM complète : {fullsuite}**. APK Release **{int(size):,} octets**, SHA-256 `{sha}`, versionCode 43, ARM64, même signature. Détails : [docs/TEST_REPORT_V036.md](docs/TEST_REPORT_V036.md), [docs/releases/v0.36.0-alpha01.md](docs/releases/v0.36.0-alpha01.md).
- **Limites (honnêtes)** : aucun morceau original Grand Blue OP1 (« Grand Blue », Shōnan no Kaze) / Hikaru Nara (Your Lie in April OP1) / OST Cyberpunk, aucune écoute humaine, aucun Pixel 6a / Android 16, APK ni UI non testés sur appareil, décodeurs natifs MediaExtractor/MediaCodec non exécutés, CPU/mémoire JVM desktop uniquement ; régression spatiale partielle déclarée ; résidu centré DREAM −0,798 dB ; voix brute > V0.34 ; garde true-peak toujours full-band. Voir [docs/LIMITS_V036.md](docs/LIMITS_V036.md).

'''
s = s.replace(anchor, sec + anchor, 1)
open(p, 'w', encoding='utf-8').write(s)
print('README updated')
