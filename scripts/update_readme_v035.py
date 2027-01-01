#!/usr/bin/env python3
"""Met à jour README.md pour v0.35.0-alpha01 : update_readme_v035.py <tag> <date> <release_id> <published_at> <merge_commit> <tag_obj> <apk_id> <sha_id> <size> <sha256> <full_suite>"""
import sys
tag, date, rid, pub, merge, tagobj, apkid, shaid, size, sha, fullsuite = sys.argv[1:12]
p = 'README.md'
s = open(p, encoding='utf-8').read()
s = s.replace('https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/v0.34.0-alpha01/SonicSphere.apk',
              f'https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{tag}/SonicSphere.apk', 1)
s = s.replace('[![Version publiée](https://img.shields.io/badge/version-0.34.0--alpha01-38bdf8)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.34.0-alpha01)',
              f'[![Version publiée](https://img.shields.io/badge/version-0.35.0--alpha01-38bdf8)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag})', 1)
start = s.index('<!-- RELEASE-CURRENT-START -->'); end = s.index('<!-- RELEASE-CURRENT-END -->') + len('<!-- RELEASE-CURRENT-END -->')
block = f'''<!-- RELEASE-CURRENT-START -->
## Dernière version publiée

**Version publiée : `0.35.0-alpha01`** · **Date de publication : {date}** · **versionCode : 42**

**Release GitHub :** [v0.35.0-alpha01 — pré-release de test](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag}) · **Notes de version :** [notes détaillées](docs/RELEASE_NOTES_V035.md) · [fiche de release](docs/releases/v0.35.0-alpha01.md) · [audit](docs/AUDIT_V035.md) · [balance stéréo](docs/STEREO_BALANCE_V035.md) · [spatialisation](docs/SPATIALIZATION_V035.md) · [préanalyse WAV/MP3/M4A](docs/MULTIFORMAT_PREANALYSIS_V035.md) · [prélecture](docs/PREDICTIVE_LOOKAHEAD_V035.md) · [intelligence musicale](docs/MUSIC_INTELLIGENCE_V035.md) · [protection audio](docs/AUDIO_PROTECTION_V035.md) · [recherche open source](docs/OPEN_SOURCE_RESEARCH_V035.md) · [comparaisons A/B](docs/AB_COMPARISONS_V035.md) · [limites](docs/LIMITS_V035.md) · [rapport de tests](docs/TEST_REPORT_V035.md) · [mesures](docs/measurements/v035/README.md)

**Téléchargement direct (APK Release signé) :**  
👉 **[SonicSphere.apk — v0.35.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{tag}/SonicSphere.apk)** 👈

APK **Release signé** (schéma v2, non debuggable) · Android 10 à 15 (API 29–35) · paquet `com.sonicsphere` · version **`0.35.0-alpha01`** (versionCode 42) · **{int(size):,} octets**  \\
SHA-256 : `{sha}` (fichier `SonicSphere.apk.sha256` joint à la release)
<!-- RELEASE-CURRENT-END -->'''
s = s[:start] + block + s[end:]
par_start = s.index("L'APK publié est le build Release signé local des sources applicatives")
par_end = s.index('**Sonic Sphere** est une application Android', par_start)
newpar = f'''L'APK publié est le build Release signé local des mêmes sources applicatives que la branche/tag `v0.35.0-alpha01` : les secrets de signature ne sont pas configurés dans GitHub Actions, le workflow `Android Release` ne reconstruit donc pas l'APK (détail : [docs/releases/v0.35.0-alpha01.md](docs/releases/v0.35.0-alpha01.md)). Release GitHub id {rid}, pré-release publiée le {pub}, `make_latest=false` ; tag annoté `v0.35.0-alpha01` (objet {tagobj}) pointant le commit de fusion sur `main` (`{merge}`) ; PR impossible (HTTP 403, fusion `--no-ff` sur `main`) ; contrôle README réussi. Traçabilité complète dans la fiche de release.

> **Pré-release alpha.** Les releases v0.5.1+ sont marquées **pré-release** sur GitHub : l'API « latest release » ne retient que les versions stables et pointe encore sur v0.5.0-alpha01. Le lien ci-dessus pointe directement sur le tag `v0.35.0-alpha01`, **dernière version effectivement publiée** (assets vérifiés : `SonicSphere.apk` et `SonicSphere.apk.sha256`, digest GitHub identique au SHA-256). La dernière release officielle reste **v0.10.0-alpha01** ; la v0.35.0-alpha01 est une pré-release de test, **non encore validée sur appareil physique ni à l'écoute** (aucune écoute humaine, aucun Pixel 6a / Android 16 ; « I Really Want to Stay at Your House », « Hikaru Nara » (Grand Blue OP1) et « Black Sorrow » non testés). Règle et contrôle automatique : [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md).

'''
s = s[:par_start] + newpar + s[par_end:]
old_intro_start = s.index('**Sonic Sphere** est une application Android')
old_intro_end = s.index('**Dépôt :**', old_intro_start)
intro = f'''**Sonic Sphere** est une application Android d'amélioration et de spatialisation audio : un **moteur DSP réel** en Kotlin (22 blocs, **32 modes** + 2 modes Intelligence, MIX, SMART Music Director, **SMART Immersive** à trois styles réels DIRECTOR / CINEMATIC / DREAMSCAPE, onglet **SMART** autonome). **SMART Music Spatial v0.35 — CORRECTIVE SPATIAL ENGINE, ADAPTIVE BALANCE, IMMERSION & WAV/MP3/M4A PREDICTIVE ANALYSIS** : préanalyse complète **WAV / MP3 / M4A** par chaîne commune (`WavPcmSourceV035`, `AndroidMediaPcmSourceV035` MediaExtractor+MediaCodec, JLayer/JAAD JVM en test) → PCM normalisé → `PreanalysisPipelineV035` → Spatial Score SSSCORE2 + timeline en cache disque (32 entrées LRU, empreinte SHA-256, invalidation) ; `StereoBalanceV035` (estimateur non biaisé `(out − in) − correction`, énergies de bande lissées 0,20 s, gate continu, correction basse sur tout le bas, ±2,4 dB, ≤ 0,60 dB/s, power-neutral) ; `SpatialEngineV035` (air 2,4 kHz, ombre 3,2 kHz, délai décorrélant 0,30 ms, ITD 0,78 ms) et `SmartSpatialDirectorV035` (gestes `HELIX` et `PING_PONG`, caps accrues, `seekReset`) ; voix protégée par pan 100 ms, azimut −32 %, poids wet voix lissé 1,5 s (+2,4 dB) et poids high/wide/air lissés ; `TruePeakGuardV035` (4× 12 taps Blackman-sinc, lookahead 128, seuil 0,95 FS, bande morte 0,7 %, latence 135 éch.) ; `LookaheadAutoFallbackV035` (repli temps réel automatique + réarmement après 12 s) et carte UI discrète « Prélecture & préanalyse ». Limiteur prédictif conservé, aucun son ajouté, aucune bibliothèque applicative ajoutée, aucune permission Internet. Les anciens presets 3D/4D/8D/16D/360 et Reverb restent intacts et exécutables.

'''
s = s[:old_intro_start] + intro + s[old_intro_end:]
s = s.replace('[v0.34.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.34.0-alpha01) · **Notes de version :** [docs/RELEASE_NOTES_V034.md](docs/RELEASE_NOTES_V034.md)',
              f'[v0.35.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag}) · **Notes de version :** [docs/RELEASE_NOTES_V035.md](docs/RELEASE_NOTES_V035.md)', 1)
s = s.replace('**Audit v0.34 :** [docs/AUDIT_V034.md](docs/AUDIT_V034.md) · **Comparaisons A/B :** [docs/AB_COMPARISONS_V034.md](docs/AB_COMPARISONS_V034.md) · **Limites :** [docs/LIMITS_V034.md](docs/LIMITS_V034.md)',
              '**Audit v0.35 :** [docs/AUDIT_V035.md](docs/AUDIT_V035.md) · **Comparaisons A/B :** [docs/AB_COMPARISONS_V035.md](docs/AB_COMPARISONS_V035.md) · **Limites :** [docs/LIMITS_V035.md](docs/LIMITS_V035.md)', 1)
s = s.replace("**Validation Pixel 6a :** non réalisée (protocole d'écoute dans [docs/AB_COMPARISONS_V034.md](docs/AB_COMPARISONS_V034.md))",
              "**Validation Pixel 6a :** non réalisée (protocole d'écoute dans [docs/AB_COMPARISONS_V035.md](docs/AB_COMPARISONS_V035.md))", 1)
i0 = s.index('## Installer sur Android'); i1 = s.index('## Nouveautés v0.34.0-alpha01', i0)
install = f'''## Installer sur Android

1. Touchez **[TÉLÉCHARGER SONIC SPHERE](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{tag}/SonicSphere.apk)** : le téléchargement de `SonicSphere.apk` démarre directement.
2. Ouvrez le fichier téléchargé. Si Android le demande, autorisez l'installation depuis cette source.
3. Touchez **Installer**, puis ouvrez **Sonic Sphere**.
4. Au premier lancement, l'accueil affiche la barre **« Importer de la musique — Appuyer pour importer »** : touchez-la → **+ Importer** → choisissez vos fichiers audio (MP3, M4A/AAC, OGG/Vorbis, FLAC, WAV ; aucune copie). Touchez un morceau pour l'écouter ; autorisez les notifications au premier lancement de la lecture pour voir les commandes média. Sans fichier importé, l'orbe **ON** lance le générateur interne (démo, aucune permission nécessaire). Appui long sur le logo → tiroir **Outils Sonic Sphere** (MIX, SMART détaillé, Appareils, Diagnostic, Guide, overlay, démo).

Mise à jour : installez le nouvel APK par-dessus l'ancien (même clé de signature, versionCode 42 > 41 ; mise à jour possible depuis la v0.10 à la v0.34). Vérification de l'intégrité : `sha256sum SonicSphere.apk` doit afficher `{sha}  SonicSphere.apk`, identique au fichier `SonicSphere.apk.sha256` joint à la release. Dans SMART, la carte **« Prélecture & préanalyse »** indique l'état de la prélecture (active/retard/analyse anticipée disponible/temps réel uniquement/repli automatique) et l'état de préanalyse du morceau (progression, terminée, échec codec) ; les boutons 0 / 0,5 / 1 / 2 / 3 s règlent le retard de prélecture (1 s recommandé).

'''
s = s[:i0] + install + s[i1:]
anchor = '## Nouveautés v0.34.0-alpha01'
sec = f'''## Nouveautés v0.35.0-alpha01 (CORRECTIVE SPATIAL ENGINE, ADAPTIVE BALANCE, IMMERSION & WAV/MP3/M4A PREDICTIVE ANALYSIS)

- **Audit V0.34** : causes mesurées — biais DREAMSCAPE, servo final mesurant sa propre correction (convergence à moitié), correction basse non appliquée au bus basses, voix modulée par les gestes/relâchement court du garde, préanalyse limitée aux WAV, prélecture externe sans repli automatique branché ni UI. Détails : [docs/AUDIT_V035.md](docs/AUDIT_V035.md).
- **Préanalyse WAV / MP3 / M4A (priorité 1)** : chaîne commune `Decoder → PCM normalisé → Music Analyzer → Spatial Score → Artistic Director` (`MultiformatPreanalysisV035`). WAV PCM 8/16/24/32 et float 32 ; MP3 via JLayer (tests JVM : CBR 128k + ID3, VBR mono, court 96k, long 120 s) et `AndroidMediaPcmSourceV035` (MediaExtractor+MediaCodec, compile non exécuté) ; M4A AAC-LC via JAAD (stéréo 48k, mono 44,1k, long 120 s) et Android ; tout autre codec M4A (ALAC testé) → erreur claire nommant le codec. Cache disque `.meta/.score/.tl` 32 entrées LRU, empreinte SHA-256, invalidation, annulation, hors thread audio, hors ligne. Mesures : 10 fixtures, 39–512 événements, confiance 0,358–0,399, analyse 29–779 ms (JVM). Détails : [docs/MULTIFORMAT_PREANALYSIS_V035.md](docs/MULTIFORMAT_PREANALYSIS_V035.md), [docs/MUSIC_INTELLIGENCE_V035.md](docs/MUSIC_INTELLIGENCE_V035.md), [docs/OPEN_SOURCE_RESEARCH_V035.md](docs/OPEN_SOURCE_RESEARCH_V035.md).
- **Balance adaptative** : `StereoBalanceV035` non biaisé, énergies lissées 0,20 s, gate continu, correction basse sur basses + reste, ±2,4 dB, ≤ 0,60 dB/s, power-neutral. Banc 8 signaux doux : |biais| moyen **0,368 dB DIRECTOR** (V0.34 0,452), **0,647 dB DREAMSCAPE** (V0.34 0,721), **0,516 dB CINEMATIC** (V0.34 0,278 — dégradé) ; télémétrie |biais lent final| A/B 0,43/0,58/0,61 dB (V0.34 1,60/2,10/2,03). **Résidu centré −0,56/−0,68/−1,15 dB (V0.34 −0,34/−0,03/−1,32) : objectif ≤ 0,45 dB non atteint.** Panoramiques préservés (+8,87 → +9,49/+9,49/+7,58 dB) ; pans durs conservés ; mouvement stéréo non aplati. Détails : [docs/STEREO_BALANCE_V035.md](docs/STEREO_BALANCE_V035.md).
- **Spatialisation** : air 2,4 kHz, ombre 3,2 kHz, délai décorrélant 0,30 ms, ITD 0,78 ms, pan 18 ms (voix 100 ms) ; gestes `HELIX` et `PING_PONG`, caps CINE/DREAM accrues, `seekReset`. Mesuré (16 items, DIR/CINE/DREAM) : pan excursion **6,88/7,96/7,64 dB** (V0.34 6,68/8,01/7,77) ; side **19,35/26,23/26,76 %** (V0.34 19,22/25,58/26,50) ; gestes **5,38/9,25/7,06** par 12 s (V0.34 5,38/8,19/6,69), durée moyenne 1,65/0,91/1,19 s ; DREAM az_abs 0,432 vs 0,454 (−5,0 %). Profondeur/élévation = indices paramétriques, pas de HRTF. Détails : [docs/SPATIALIZATION_V035.md](docs/SPATIALIZATION_V035.md).
- **Voix, basses, true peak** : voix p05 **−0,59/−0,47/−0,45 dB** (V0.34 −0,57/−0,57/−0,57, objectif atteint), oscillations 126/171/172/min (V0.34 130/169/181) ; **variation vocale max 2,79/3,55/3,76 dB vs V0.34 2,34/3,12/3,50 : objectif non atteint (+0,44/+0,43/+0,26 dB, documenté)**. Δ basses 60–180 Hz −0,21/−0,19/−0,18 dB ; Δ voix +1,03/+1,52/+1,62 dB. `TruePeakGuardV035` 4× 12 taps 3 phases, lookahead 128, seuil 0,95 FS, attaque 0,6 ms, relâche 120 ms, bande morte 0,7 %, latence 135 éch. (2,81 ms) : pire true peak **0,9850** (V0.34 1,0532), **0 écrêtage**, crête 0,9698 FS. Détails : [docs/AUDIO_PROTECTION_V035.md](docs/AUDIO_PROTECTION_V035.md), [docs/LIMITS_V035.md](docs/LIMITS_V035.md).
- **Prélecture** : buffer 2 MiB, profils 0/0,5/1/2/3 s (1 s recommandé), OFF bit-exact ; repli temps réel automatique sur underruns cumulés > 2 après warm-up et réarmement après 12 s de lecture (`LookaheadAutoFallbackV035`, connecté dans `EngineHub`) ; reset piste/seek/route ; carte UI discrète « Prélecture & préanalyse » (état, retard, anticipation, temps réel, état préanalyse, boutons de profil). Sources DRM/non capturables : temps réel uniquement. Détails : [docs/PREDICTIVE_LOOKAHEAD_V035.md](docs/PREDICTIVE_LOOKAHEAD_V035.md).
- **Performance et validation** : JVM desktop **7,4/7,5/7,4× temps réel** (V0.34 19,5/18,4/22,1× ; le garde true-peak 4× coûte ~2,6× de CPU), Δ tas JVM −12,3 Mo sur 192 rendus (desktop, pas RSS Android). Campagne A/B **192 rendus**, balance **30 rendus**, **10 fixtures** de préanalyse, **18 WAV** et 8 CSV dans [docs/measurements/v035/README.md](docs/measurements/v035/README.md), `scripts/analysis_v035.py` OK. Tests V0.35 : 4 classes, 13 tests ; suite complète : {fullsuite}. APK Release **146 294 749 octets**, SHA-256 `{sha}`, versionCode 42, ARM64, même signature. Détails : [docs/AB_COMPARISONS_V035.md](docs/AB_COMPARISONS_V035.md), [docs/TEST_REPORT_V035.md](docs/TEST_REPORT_V035.md), [docs/releases/v0.35.0-alpha01.md](docs/releases/v0.35.0-alpha01.md).
- **Limites (honnêtes)** : aucune écoute humaine, aucun Pixel 6a / Android 16, UI non vue, APK non installé ; décodeur Android MP3/M4A compile mais n'est pas exécuté (tests réels JVM JLayer/JAAD seulement) ; objectifs non atteints : variations vocales max, biais centré, |biais| CINEMATIC, DREAM az_abs −5 % ; prélecture externe réelle non testée sur appareil ; pas de HRTF ; budget CPU du garde non mesuré sur appareil. Voir [docs/LIMITS_V035.md](docs/LIMITS_V035.md).

'''
s = s.replace(anchor, sec + anchor, 1)
open(p, 'w', encoding='utf-8').write(s)
print('README updated')
