#!/usr/bin/env python3
"""Met à jour README.md pour v0.37.0-alpha01 (l'historique v0.36 et antérieur est conservé).
Usage : update_readme_v037.py <tag> <date> <release_id> <published_at> <merge_commit> <tag_obj> <apk_id> <sha_id> <size> <sha256> <full_suite>"""
import sys
tag, date, rid, pub, merge, tagobj, apkid, shaid, size, sha, fullsuite = sys.argv[1:12]
p = 'README.md'
s = open(p, encoding='utf-8').read()
# Top direct link + badge + installer link.
s = s.replace('https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/v0.36.0-alpha01/SonicSphere.apk',
              f'https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{tag}/SonicSphere.apk')
s = s.replace('[![Version publiée](https://img.shields.io/badge/version-0.36.0--alpha01-38bdf8)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.36.0-alpha01)',
              f'[![Version publiée](https://img.shields.io/badge/version-0.37.0--alpha01-38bdf8)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag})')
start = s.index('<!-- RELEASE-CURRENT-START -->'); end = s.index('<!-- RELEASE-CURRENT-END -->') + len('<!-- RELEASE-CURRENT-END -->')
block = f'''<!-- RELEASE-CURRENT-START -->
## Dernière version publiée

**Version publiée : `0.37.0-alpha01`** · **Date de publication : {date}** · **versionCode : 44**

**Release GitHub :** [v0.37.0-alpha01 — pré-release de test](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag}) · **Fiche de release :** [docs/releases/v0.37.0-alpha01.md](docs/releases/v0.37.0-alpha01.md) · [audit](docs/AUDIT_V037.md) · [Peak Guard](docs/PEAK_GUARD_ANALYSIS_V037.md) · [basses/voix](docs/BASS_VOCAL_STABILITY_V037.md) · [chemin du signal](docs/AUDIO_SIGNAL_PATH_V037.md) · [restauration spatiale](docs/SPATIAL_RESTORATION_V037.md) · [gestes](docs/SPATIAL_GESTURES_V037.md) · [balance stéréo](docs/STEREO_BALANCE_V037.md) · [démarrage SMART](docs/SMART_STARTUP_V037.md) · [performance](docs/PERFORMANCE_V037.md) · [comparaisons A/B](docs/AB_COMPARISONS_V037.md) · [limites](docs/LIMITS_V037.md) · [tests](docs/TEST_REPORT_V037.md) · [mesures](docs/measurements/v037/README.md)

**Téléchargement direct (APK Release signé) :**  
👉 **[SonicSphere.apk — v0.37.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{tag}/SonicSphere.apk)** 👈

APK **Release signé** (schéma v2, non debuggable) · Android 10 à 15 (API 29–35) · paquet `com.sonicsphere` · version **`0.37.0-alpha01`** (versionCode 44) · **{' '.join([str(size)[i:i+3] for i in range(0, len(str(size)), 3)]) if False else f'{int(size):,}'.replace(',', ' ')} octets**  \\
SHA-256 : `{sha}` (fichier `SonicSphere.apk.sha256` joint à la release)
<!-- RELEASE-CURRENT-END -->
'''
s = s[:start] + block + s[end:]
# Traceability paragraph right after END marker.
line_start = s.index("L'APK publié est le build Release signé local")
line_end = s.index('\n', line_start)
newpar = f"L'APK publié est le build Release signé local des mêmes sources applicatives que la branche/tag `v0.37.0-alpha01` : les secrets de signature ne sont pas configurés dans GitHub Actions, le workflow `Android Release` ne reconstruit donc pas l'APK (détail : [docs/releases/v0.37.0-alpha01.md](docs/releases/v0.37.0-alpha01.md)). Release GitHub id {rid}, pré-release publiée le {pub}, `make_latest=false` ; tag annoté `v0.37.0-alpha01` (objet {tagobj}) pointant le commit de fusion sur `main` (`{merge}`) ; PR impossible (HTTP 403, fusion `--no-ff` sur `main`) ; contrôle README réussi. Traçabilité complète dans la fiche de release."
s = s[:line_start] + newpar + s[line_end:]
# Pre-release alpha paragraph: update version and docs.
a0 = s.index('> **Pré-release alpha.**')
a1 = s.index('\n\n', a0)
alpha = f'''> **Pré-release alpha.** Les releases v0.5.1+ sont marquées **pré-release** sur GitHub : l'API « latest release » ne retient que les versions stables et pointe encore sur v0.5.0-alpha01. Le lien ci-dessus pointe directement sur le tag `v0.37.0-alpha01`, **dernière version effectivement publiée** (assets vérifiés : `SonicSphere.apk` et `SonicSphere.apk.sha256`, digest GitHub identique au SHA-256). La dernière release officielle reste **v0.10.0-alpha01** ; la v0.37.0-alpha01 est une pré-release de test, **non encore validée sur appareil physique ni à l'écoute** (aucune écoute humaine, aucun Pixel 6a / Android 16 ; « I Really Want to Stay at Your House », « Hikaru Nara » (Your Lie in April OP1) et « Black Sorrow » non testés). Règle et contrôle automatique : [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md).'''
s = s[:a0] + alpha + s[a1:]
# Intro paragraph.
i0 = s.index('**Sonic Sphere** est une application Android')
i1 = s.index('**Dépôt :**', i0)
intro = f'''**Sonic Sphere** est une application Android d'amélioration et de spatialisation audio : un **moteur DSP réel** en Kotlin (22 blocs, **32 modes** + 2 modes Intelligence, MIX, SMART Music Director, **SMART Immersive** à trois styles réels DIRECTOR / CINEMATIC / DREAMSCAPE, onglet **SMART** autonome). **SMART Music Spatial v0.37 — SPATIAL RESTORATION & AUDIO ENGINE CORRECTION** : `TruePeakGuardV037` (plafond d'étage 0,975 sous le limiteur moteur 0,97, 4× 12 taps, file monotone O(1), latence 135 éch.) ; `MusicSpatialStageV037` (limiteur basses à look-ahead 64 éch. avant recombinaison, plafond somme 0,94, porte de crête 2,00, plancher 0,50 ; `DRY_SIDE_POW 0.96`, wet side 1,00 ; fades 10/30 ms, crossfade d'activation 30 ms ; latence totale 263 éch. = 5,479 ms) ; `SpatialEngineV037` (ITD voix 0, pan voix 40 ms) ; `StereoBalanceV037` (servo final always-on, constantes V0.36, sortie−entrée) ; `SmartSpatialDirectorV037` (démarrage SMART immédiat sans neutralité, `OBSERVATION_MS=0`, baseOrbit 0,675/0,96/0,90, baseSide 4,1/8,6/8,10 dB, gScale 0,78/1,26/1,12) ; démarrage SMART premier bloc actif, zéro bloc neutre. JVM desktop : 23,3–26,6× temps réel en passage final de suite complète (pire item 14,1×), voix 1,95/3,03/3,26 dB ≤ V0.34, garde TP 16,3/17,5/17,3 % < V0.36, basses Δ −0,13/−0,08/−0,05 dB. Aucun son ajouté, aucune bibliothèque applicative ajoutée, aucune permission Internet.
'''
s = s[:i0] + intro + s[i1:]
# Repo line links outside history.
old_dep = s[s.index('**Dépôt :**'):s.index('\n', s.index('**Dépôt :**'))]
new_dep = f'''**Dépôt :** [github.com/fan2grandblue-sudo/SonicSphere](https://github.com/fan2grandblue-sudo/SonicSphere) · **Release :** [v0.37.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag}) · **Fiche de release :** [docs/releases/v0.37.0-alpha01.md](docs/releases/v0.37.0-alpha01.md) · **Toutes les releases :** [Releases](https://github.com/fan2grandblue-sudo/SonicSphere/releases) (les anciennes versions et leurs liens sont conservés : v0.36, v0.35, v0.34, v0.33, v0.32, v0.31, v0.30, v0.29, v0.28, v0.27, v0.26, v0.25, v0.24, v0.23, v0.21, v0.20, v0.19, v0.18, v0.17, v0.10, …) · **Validation Pixel 6a :** non réalisée (protocole d'écoute dans [docs/AB_COMPARISONS_V037.md](docs/AB_COMPARISONS_V037.md)) · **Audit v0.37 :** [docs/AUDIT_V037.md](docs/AUDIT_V037.md) · **Comparaisons A/B :** [docs/AB_COMPARISONS_V037.md](docs/AB_COMPARISONS_V037.md) · **Limites :** [docs/LIMITS_V037.md](docs/LIMITS_V037.md) · **Maintenance README :** [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md).'''
s = s.replace(old_dep, new_dep, 1)
# Insert v0.37 news section before v0.36 news section.
news_pos = s.find('## Nouveautés v0.36.0-alpha01')
if news_pos != -1 and '## Nouveautés v0.37.0-alpha01' not in s:
    news = f'''## Nouveautés v0.37.0-alpha01 (SPATIAL RESTORATION & AUDIO ENGINE CORRECTION)

- **Restauration spatiale** : scènes et gestes renforcés par identité, wet side 1,00, `DRY_SIDE_POW 0.96` ; excursion panoramique A/B 6,82/8,28/7,82 dB (V0.36 6,27/7,83/7,30), part side 19,8/27,4/28,2 % (V0.36 18,6/24,7/25,5), azimut |abs| 0,240/0,441/0,439.
- **Basses/voix** : limiteur basses à look-ahead 64 éch. avant recombinaison (plafond 0,94, crête 2,00, plancher 0,50) ; garde TP beaucoup moins sollicitée en A/B (16,3/17,5/17,3 % contre 18,0/18,8/18,4 % en V0.36 ; réduction max −0,97/−1,05/−1,14 dB contre −1,30/−1,40/−1,47) ; voix hors démarrage 1,95/3,03/3,26 dB (≤ V0.34 2,23/3,07/3,40) ; basses Δ −0,13/−0,08/−0,05 dB (meilleures que V0.34 −0,22, un peu sous V0.36 −0,01 à −0,06).
- **Démarrage SMART** : `OBSERVATION_MS=0`, scène active dès le premier tick sans analyse, zéro bloc neutre, fades 10 ms / 30 ms (V0.36 : 200 ms), crossfade d'activation 30 ms sans clic ; latence mesurée 263 éch. = 5,479 ms.
- **Équilibre stéréo** : servo final always-on, constantes V0.36 ; biais centré DIRECTOR −0,570 dB (limite 0,576 ; V0.36 −0,478), CINEMATIC −0,330 (V0.36 −0,304), DREAMSCAPE −0,163 (V0.36 −0,798) ; mouvement stéréo conservé.
- **Performance** : 23,3–26,6× temps réel JVM desktop en passage final de suite complète (pire item 14,1× ; rapport thread CPU 0,823× V0.36 en suite complète, 0,93–1,05× en isolé), tas JVM 206,9 → 241,2 Mo en suite complète ; pas de mesure Pixel 6a / Android 16.
- **Validation** : {fullsuite} ; bancs V0.37 : Peak Guard A–E, 192 rendus A/B, 132 rendus basses/voix, 30 balance + 10 signaux par étage, démarrage, 75 WAV, CSV et graphiques SVG (`scripts/analysis_v037.py` → « Contrôles V0.37 OK »). Détails : [docs/TEST_REPORT_V037.md](docs/TEST_REPORT_V037.md), [docs/releases/v0.37.0-alpha01.md](docs/releases/v0.37.0-alpha01.md).

'''
    s = s[:news_pos] + news + s[news_pos:]
s = s.replace('versionCode 43 > 42 ; mise à jour possible depuis la v0.10 à la v0.35', 'versionCode 44 > 43 ; mise à jour possible depuis la v0.10 à la v0.36')
s = s.replace('(même clé de signature, versionCode 43 > 42 ; mise à jour possible depuis la v0.10 à la v0.35)', '(même clé de signature, versionCode 44 > 43 ; mise à jour possible depuis la v0.10 à la v0.36)')
open(p, 'w', encoding='utf-8').write(s)
print('README mis à jour pour', tag)
