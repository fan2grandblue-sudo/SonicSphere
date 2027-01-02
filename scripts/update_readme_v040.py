#!/usr/bin/env python3
"""Met à jour README.md pour v0.40.0-alpha01 (tout l'historique v0.39 et antérieur est conservé).
Usage : update_readme_v040.py <tag> <date> <release_id> <published_at> <merge_commit> <tag_obj> <size> <sha256> <full_suite>"""
import sys

tag, date, rid, pub, merge, tagobj, size, sha, fullsuite = sys.argv[1:10]
p = 'README.md'
s = open(p, encoding='utf-8').read()

OLD_TAG = 'v0.39.0-alpha01'
OLD_SHA = '036268946d480142391450a97900b377623174eeef8bb42e59c3ecde91d8de9b'


def must_replace(old, new, count=1):
    global s
    if old not in s:
        raise SystemExit(f'ancre README introuvable : {old[:80]!r}')
    s = s.replace(old, new, count)


# 1. Top direct link + badge.
must_replace(f'https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{OLD_TAG}/SonicSphere.apk',
             f'https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{tag}/SonicSphere.apk')
must_replace('[![Version publiée](https://img.shields.io/badge/version-0.39.0--alpha01-38bdf8)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.39.0-alpha01)',
             f'[![Version publiée](https://img.shields.io/badge/version-0.40.0--alpha01-38bdf8)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag})')

must_replace(f'[TÉLÉCHARGER SONIC SPHERE](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{OLD_TAG}/SonicSphere.apk)',
             f'[TÉLÉCHARGER SONIC SPHERE](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{tag}/SonicSphere.apk)')

# 2. Current release block.
size_fmt = f'{int(size):,}'.replace(',', ' ')
start = s.index('<!-- RELEASE-CURRENT-START -->')
end = s.index('<!-- RELEASE-CURRENT-END -->') + len('<!-- RELEASE-CURRENT-END -->')
block = f'''<!-- RELEASE-CURRENT-START -->
## Dernière version publiée

**Version publiée : `0.40.0-alpha01`** · **Date de publication : {date}** · **versionCode : 47**

**Release GitHub :** [v0.40.0-alpha01 — pré-release de test](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag}) · **Fiche de release :** [docs/releases/v0.40.0-alpha01.md](docs/releases/v0.40.0-alpha01.md) · [audit](docs/AUDIT_V040.md) · [second audit](docs/SECOND_AUDIT_V040.md) · [CPU](docs/PERFORMANCE_V040.md) · [Peak Guard](docs/PEAK_GUARD_ANALYSIS_V040.md) · [basses/voix](docs/BASS_VOCAL_STABILITY_V040.md) · [chemin du signal](docs/AUDIO_SIGNAL_PATH_V040.md) · [spatialisation](docs/SPATIAL_V040.md) · [balance stéréo](docs/STEREO_BALANCE_V040.md) · [démarrage SMART](docs/SMART_STARTUP_V040.md) · [préanalyse](docs/PREANALYSIS_V040.md) · [recherche open source](docs/OPEN_SOURCE_RESEARCH_V040.md) · [comparaisons A/B](docs/AB_COMPARISONS_V040.md) · [limites](docs/LIMITS_V040.md) · [tests](docs/TEST_REPORT_V040.md) · [mesures](docs/measurements/v040/README.md)

**Téléchargement direct (APK Release signé) :**  
👉 **[SonicSphere.apk — v0.40.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{tag}/SonicSphere.apk)** 👈

APK **Release signé** (schéma v2, non debuggable) · Android 10 à 15 (API 29–35) · paquet `com.sonicsphere` · version **`0.40.0-alpha01`** (versionCode 47) · **{size_fmt} octets**  \\
SHA-256 : `{sha}` (fichier `SonicSphere.apk.sha256` joint à la release)
<!-- RELEASE-CURRENT-END -->'''
s = s[:start] + block + s[end:]

# 3. Traceability paragraph.
line_start = s.index("L'APK publié est le build Release signé local")
line_end = s.index('\n', line_start)
newpar = f"L'APK publié est le build Release signé local des mêmes sources applicatives que la branche/tag `v0.40.0-alpha01` : les secrets de signature ne sont pas configurés dans GitHub Actions, le workflow `Android Release` ne reconstruit donc pas l'APK (détail : [docs/releases/v0.40.0-alpha01.md](docs/releases/v0.40.0-alpha01.md)). Release GitHub id {rid}, pré-release publiée le {pub}, `make_latest=false` ; tag annoté `v0.40.0-alpha01` (objet {tagobj}) pointant le commit de fusion sur `main` (`{merge}`) ; PR impossible (HTTP 403, fusion `--no-ff` sur `main`) ; contrôle README réussi. Traçabilité complète dans la fiche de release."
s = s[:line_start] + newpar + s[line_end:]

# 4. Pre-release alpha paragraph.
a0 = s.index('> **Pré-release alpha.**')
a1 = s.index('\n\n', a0)
alpha = '''> **Pré-release alpha.** Les releases v0.5.1+ sont marquées **pré-release** sur GitHub : l'API « latest release » ne retient que les versions stables et pointe encore sur v0.5.0-alpha01. Le lien ci-dessus pointe directement sur le tag `v0.40.0-alpha01`, **dernière version effectivement publiée** (assets vérifiés : `SonicSphere.apk` et `SonicSphere.apk.sha256`, digest GitHub identique au SHA-256). La dernière release officielle reste **v0.10.0-alpha01** ; la v0.40.0-alpha01 est une pré-release de test, **non encore validée sur appareil physique ni à l'écoute** (aucune écoute humaine, aucun Pixel 6a / Android 16 ; « Grand Blue » de Shōnan no Kaze (Grand Blue OP1), « I Really Want to Stay at Your House » (Cyberpunk OST), « Hikaru Nara » (Your Lie in April OP1) et « Black Sorrow » non testés). Règle et contrôle automatique : [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md).'''
s = s[:a0] + alpha + s[a1:]

# 5. Intro + repo line (repair possible missing newline before Dépôt).
i0 = s.index('**Sonic Sphere** est une application')
i1 = s.index('**Dépôt :**', i0)
intro = '''**Sonic Sphere** est une application Android d'amélioration et de spatialisation audio : un **moteur DSP réel** en Kotlin (22 blocs, **32 modes** + 2 modes Intelligence, MIX, SMART Music Director, **SMART Immersive** à trois styles réels DIRECTOR / CINEMATIC / DREAMSCAPE, onglet **SMART** autonome). **SMART Music Spatial v0.40 — VOIX/BASSES, BALANCE, SPATIALISATION ET PROTECTION CIBLÉES** : gate d'onset ajouté au limiteur basses (basses soutenues 0 % vs 46,7–48,0 % V0.39 ; kicks 27,2 % / −1,13 dB ; limiteur actif 7,4/7,6/8,0 % vs 14,9/15,2/15,5 %) sans réduction globale des basses ; `StereoBalanceV040` (τ biais en mouvement 1,80 s + contrepoids wet aligné sur le pan source ; errAbs statique 1,189/1,144/1,001 V0.37 → 0,829/0,825/0,974 dB ; pans intentionnels préservés) ; side adapté au pan source (V0.39 CINE 31,30 → 31,02 %, DREAM 33,61 → 33,40 %) ; `SmartSpatialDirectorV040` (gestes contextuels, 3 identités DSP distinctes, reset d'`accentUntilMs`) ; CPU V0.39 conservé (médianes toutes modes V0.37 180,70 / V0.38 341,19 / V0.39 178,33 / V0.40 178,43 ms soit 1,91× vs V0.38 et 0,987× vs V0.37 ; drapeau JIT : écart V0.38/V0.40 1,00×) ; bytecode `MusicSpatialStageV040.process()` 7 279, `EngineCore.render()` 7 305, `SmartSpatialDirectorV040.update()` 6 347 (< 8 000) ; 0 écrêtage, TP max 0,9803 sur 336 rendus A/B. Aucun son ajouté, aucune bibliothèque applicative ajoutée, aucune permission Internet.

'''
s = s[:i0] + intro + s[i1:]
old_dep = s[s.index('**Dépôt :**'):s.index('\n', s.index('**Dépôt :**'))]
new_dep = f'''**Dépôt :** [github.com/fan2grandblue-sudo/SonicSphere](https://github.com/fan2grandblue-sudo/SonicSphere) · **Release :** [v0.40.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag}) · **Fiche de release :** [docs/releases/v0.40.0-alpha01.md](docs/releases/v0.40.0-alpha01.md) · **Toutes les releases :** [Releases](https://github.com/fan2grandblue-sudo/SonicSphere/releases) (les anciennes versions et leurs liens sont conservés : v0.39, v0.38, v0.37, v0.36, v0.35, v0.34, v0.33, v0.32, v0.31, v0.30, v0.29, v0.28, v0.27, v0.26, v0.25, v0.24, v0.23, v0.21, v0.20, v0.19, v0.18, v0.17, v0.10, …) · **Validation Pixel 6a :** non réalisée (protocole d'écoute dans [docs/AB_COMPARISONS_V040.md](docs/AB_COMPARISONS_V040.md)) · **Audit v0.40 :** [docs/AUDIT_V040.md](docs/AUDIT_V040.md) · **Second audit :** [docs/SECOND_AUDIT_V040.md](docs/SECOND_AUDIT_V040.md) · **Limites :** [docs/LIMITS_V040.md](docs/LIMITS_V040.md) · **Maintenance README :** [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md).'''
s = s.replace(old_dep, new_dep, 1)

# 6. Installer version note + SHA.
must_replace('versionCode 46 > 45 ; mise à jour possible depuis la v0.10 à la v0.38',
             'versionCode 47 > 46 ; mise à jour possible depuis la v0.10 à la v0.39')
must_replace(f'`{OLD_SHA}  SonicSphere.apk`', f'`{sha}  SonicSphere.apk`')

# 7. News section before v0.39.
news_pos = s.find('## Nouveautés v0.39.0-alpha01')
if news_pos == -1:
    raise SystemExit('ancre news v0.39 introuvable')
if '## Nouveautés v0.40.0-alpha01' not in s:
    news = f'''## Nouveautés v0.40.0-alpha01 (VOIX/BASSES, BALANCE, SPATIALISATION, PROTECTION)

- **Voix/basses — limiteur d'onset, pas de coupe globale** : le limiteur basses reçoit une porte d'onset (RMS rapide 20 ms / lente 300 ms, ratio 1,35) en plus de la porte de crête. Basses soutenues : **0 %** d'activation (V0.39 46,7–48,0 %) ; kicks : 27,2 % / −1,13 dB (V0.39 27,3 % / −1,13) ; 11 signaux : limiteur actif **7,4/7,6/8,0 %** (V0.39 14,9/15,2/15,5 %), voix hors démarrage **1,843/2,363/3,124 dB** (V0.39 1,867/2,308/3,098), p05 +0,082/−0,020/+0,064, basses Δ **−0,225/−0,210/−0,194 dB** (V0.39 −0,274/−0,261/−0,250), duck −0,394/−0,594/−0,554 dB, 0 écrêtage ; `rich_voice_bass` limiteur 1,2 % / GR max −0,208 dB (V0.39 10,2 % / −5,823) ; `compressed_mix` 47,6 % (V0.39 70,1 %), voix 2,223 (V0.39 1,876), basses −3,348 (V0.39 −3,769). Corrélations voix/protections basses −0,054/−0,064/−0,069, rider +0,161/+0,137/+0,132. Aucune séparation de sources revendiquée. Détails : [docs/BASS_VOCAL_STABILITY_V040.md](docs/BASS_VOCAL_STABILITY_V040.md).
- **Balance stéréo — biais moteur vs pan original** : `StereoBalanceV040` (τ biais en mouvement 1,80 s, contrepoids wet aligné sur le pan source `targetWetBalDb`) réduit l'erreur absolue statique de 1,189/1,144/1,001 (V0.37) à **0,829/0,825/0,974 dB** (V0.39 1,076/1,025/1,338) ; 12 signaux, pans intentionnels préservés (gauche +8,95/+9,04/+8,37, droite −8,88/−9,54/−9,86), erreur absolue panoramique CINE 0,780/0,669, DREAM 1,557/0,765 ; biais centré DREAM encore −0,556 dB, asymétrie droite préexistante ; cas non fiables (corrélation faible, diff spectral) documentés. Détails : [docs/STEREO_BALANCE_V040.md](docs/STEREO_BALANCE_V040.md).
- **Spatialisation — gestes contextuels et side maîtrisé** : `SmartSpatialDirectorV040` choisit des gestes selon section/accent/intensité/polarité ; côté chaîne complète : pan 9,36/10,55/10,16 dB, side **19,79/31,02/33,40 %** (V0.39 19,91/31,30/33,61), largeur 34,00/49,73/52,28 %, gestes 5,88/9,75/6,75, trajectoires 4,38/7,00/5,00 ; side adapté au pan (réduction max 80 %) ; 3 identités DSP distinctes, aucun bruit ni son ajouté, aucune élévation/HRTF revendiquée. Détails : [docs/SPATIAL_V040.md](docs/SPATIAL_V040.md).
- **Protection / true peak / distorsion** : garde TP et rider conservés ; **0 écrêtage, TP max 0,9803 sur 336 rendus A/B** (V0.34 1,0532) ; `J3` sans garde TP 1,2722 / 201 écrêtages, `J4` 0,9773 (garde 10,2 % / −2,29 dB), `F+sécurité` 0,9517 ; THD/IMD : garde −159,44/−161,61 dB, étage −109,76/−105,19 (THD), −96,55/−93,58 (IMD), chaîne −83,26/−81,70 (THD), −71,46/−83,91 (IMD) ; estimateur 4× non certifié BS.1770 (17 kHz −0,072 dB). Détails : [docs/PEAK_GUARD_ANALYSIS_V040.md](docs/PEAK_GUARD_ANALYSIS_V040.md).
- **A/B 16 items × 3 modes (V0.34–V0.40 = 336 rendus)** : voix 1,943/3,074/3,315 dB, p05 −0,245/−0,214/−0,145, basses −0,087/−0,014/−0,005, limiteur basses 7,59/8,34/8,49 %, erreur balance 0,525/0,569/0,639 dB ; pire item voix `sudden_transitions` 6,48/8,78/8,38 dB (clairement signalé). Détails : [docs/AB_COMPARISONS_V040.md](docs/AB_COMPARISONS_V040.md).
- **CPU, bytecode, mémoire** : `MusicSpatialStageV040.process()` **7 279**, `EngineCore.render()` **7 305**, `SmartSpatialDirectorV040.update()` **6 347** bytecodes (< 8 000) ; médianes toutes modes V0.37 180,70 / V0.38 341,19 / V0.39 178,33 / V0.40 **178,43 ms** (1,91× vs V0.38, 0,987× vs V0.37 ; CINÉMATIC +3,6 % en médiane vs V0.37, dans les bornes) ; drapeau `-XX:-DontCompileHugeMethods` : V0.40 188,24 vs V0.38 187,69 ms (1,00×) ; allocation audio directe 48 octets/8 s (~0). Détails : [docs/PERFORMANCE_V040.md](docs/PERFORMANCE_V040.md).
- **SMART / préanalyse** : démarrage immédiat conservé (premier bloc actif, 0 neutre, fades 10/30 ms, latence 263 éch. = 5,479 ms, gap 0,000 ms ; activation en cours volume Δ 1,850 dB, pas 0,021 ms) ; seek/piste/fallback effacent les cues V0.40 ; cache, `clearScore()`, WAV 44,1/48 kHz, MP3, M4A vérifiés en JVM (JLayer/JAAD) ; décodeurs Android MediaExtractor/MediaCodec **non exécutés**. Détails : [docs/SMART_STARTUP_V040.md](docs/SMART_STARTUP_V040.md), [docs/PREANALYSIS_V040.md](docs/PREANALYSIS_V040.md).
- **Validation et limites** : {fullsuite} ; bancs V0.40 : 336 rendus A/B, 17 configs A–J, 231 lignes basses/voix + 55 étapes + 15 corrélations, 36 lignes balance + 6 catégories, 168 lignes spatial, 13 mesures THD/IMD, 8 true peak, 270 rendus CPU ×2 modes, CSV/WAV/SVG (`scripts/analysis_v040.py`, 26 CSV, 104 WAV, 14 SVG). Seuils ajustés tracés dans [docs/AUDIT_V040.md](docs/AUDIT_V040.md) §4 (10 points, anciens seuils et résultats conservés) ; limites honnêtes : cartographie 5 étapes composites au lieu de 10 bus séparés, pas de fixture « corrélation faible » dédiée en balance, aucun morceau original, aucune écoute, aucun Pixel 6a / Android 16 / émulateur ; voix/basses non prouvée résolue ; cause CPU prouvée en JVM seulement ; pas de true peak certifié. Voir [docs/LIMITS_V040.md](docs/LIMITS_V040.md), [docs/TEST_REPORT_V040.md](docs/TEST_REPORT_V040.md), [docs/releases/v0.40.0-alpha01.md](docs/releases/v0.40.0-alpha01.md), [docs/OPEN_SOURCE_RESEARCH_V040.md](docs/OPEN_SOURCE_RESEARCH_V040.md).

'''
    s = s[:news_pos] + news + s[news_pos:]

open(p, 'w', encoding='utf-8').write(s)
print('README mis à jour pour', tag)
