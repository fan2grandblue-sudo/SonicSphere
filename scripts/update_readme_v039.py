#!/usr/bin/env python3
"""Met à jour README.md pour v0.39.0-alpha01 (tout l'historique v0.38 et antérieur est conservé).
Usage : update_readme_v039.py <tag> <date> <release_id> <published_at> <merge_commit> <tag_obj> <apk_id> <sha_id> <size> <sha256> <full_suite>"""
import sys
tag, date, rid, pub, merge, tagobj, apkid, shaid, size, sha, fullsuite = sys.argv[1:12]
p = 'README.md'
s = open(p, encoding='utf-8').read()
# Top direct link + badge.
s = s.replace('https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/v0.38.0-alpha01/SonicSphere.apk',
              f'https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{tag}/SonicSphere.apk')
s = s.replace('[![Version publiée](https://img.shields.io/badge/version-0.38.0--alpha01-38bdf8)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.38.0-alpha01)',
              f'[![Version publiée](https://img.shields.io/badge/version-0.39.0--alpha01-38bdf8)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag})')
size_fmt = f'{int(size):,}'.replace(',', ' ')
start = s.index('<!-- RELEASE-CURRENT-START -->'); end = s.index('<!-- RELEASE-CURRENT-END -->') + len('<!-- RELEASE-CURRENT-END -->')
block = f'''<!-- RELEASE-CURRENT-START -->
## Dernière version publiée

**Version publiée : `0.39.0-alpha01`** · **Date de publication : {date}** · **versionCode : 46**

**Release GitHub :** [v0.39.0-alpha01 — pré-release de test](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag}) · **Fiche de release :** [docs/releases/v0.39.0-alpha01.md](docs/releases/v0.39.0-alpha01.md) · [audit](docs/AUDIT_V039.md) · [second audit](docs/SECOND_AUDIT_V039.md) · [CPU](docs/PERFORMANCE_V039.md) · [Peak Guard](docs/PEAK_GUARD_ANALYSIS_V039.md) · [basses/voix](docs/BASS_VOCAL_STABILITY_V039.md) · [chemin du signal](docs/AUDIO_SIGNAL_PATH_V039.md) · [spatialisation](docs/SPATIAL_V039.md) · [balance stéréo](docs/STEREO_BALANCE_V039.md) · [démarrage SMART](docs/SMART_STARTUP_V039.md) · [préanalyse](docs/PREANALYSIS_V039.md) · [recherche open source](docs/OPEN_SOURCE_RESEARCH_V039.md) · [comparaisons A/B](docs/AB_COMPARISONS_V039.md) · [limites](docs/LIMITS_V039.md) · [tests](docs/TEST_REPORT_V039.md) · [mesures](docs/measurements/v039/README.md)

**Téléchargement direct (APK Release signé) :**  
👉 **[SonicSphere.apk — v0.39.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{tag}/SonicSphere.apk)** 👈

APK **Release signé** (schéma v2, non debuggable) · Android 10 à 15 (API 29–35) · paquet `com.sonicsphere` · version **`0.39.0-alpha01`** (versionCode 46) · **{size_fmt} octets**  \\
SHA-256 : `{sha}` (fichier `SonicSphere.apk.sha256` joint à la release)
<!-- RELEASE-CURRENT-END -->'''
s = s[:start] + block + s[end:]
# Traceability paragraph.
line_start = s.index("L'APK publié est le build Release signé local")
line_end = s.index('\n', line_start)
newpar = f"L'APK publié est le build Release signé local des mêmes sources applicatives que la branche/tag `v0.39.0-alpha01` : les secrets de signature ne sont pas configurés dans GitHub Actions, le workflow `Android Release` ne reconstruit donc pas l'APK (détail : [docs/releases/v0.39.0-alpha01.md](docs/releases/v0.39.0-alpha01.md)). Release GitHub id {rid}, pré-release publiée le {pub}, `make_latest=false` ; tag annoté `v0.39.0-alpha01` (objet {tagobj}) pointant le commit de fusion sur `main` (`{merge}`) ; PR impossible (HTTP 403, fusion `--no-ff` sur `main`) ; contrôle README réussi. Traçabilité complète dans la fiche de release."
s = s[:line_start] + newpar + s[line_end:]
# Pre-release alpha paragraph.
a0 = s.index('> **Pré-release alpha.**')
a1 = s.index('\n\n', a0)
alpha = '''> **Pré-release alpha.** Les releases v0.5.1+ sont marquées **pré-release** sur GitHub : l'API « latest release » ne retient que les versions stables et pointe encore sur v0.5.0-alpha01. Le lien ci-dessus pointe directement sur le tag `v0.39.0-alpha01`, **dernière version effectivement publiée** (assets vérifiés : `SonicSphere.apk` et `SonicSphere.apk.sha256`, digest GitHub identique au SHA-256). La dernière release officielle reste **v0.10.0-alpha01** ; la v0.39.0-alpha01 est une pré-release de test, **non encore validée sur appareil physique ni à l'écoute** (aucune écoute humaine, aucun Pixel 6a / Android 16 ; « Grand Blue » de Shōnan no Kaze (Grand Blue OP1), « I Really Want to Stay at Your House » (Cyberpunk OST), « Hikaru Nara » (Your Lie in April OP1) et « Black Sorrow » non testés). Règle et contrôle automatique : [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md).'''
s = s[:a0] + alpha + s[a1:]
# Intro paragraph.
i0 = s.index('**Sonic Sphere** est une application Android')
i1 = s.index('**Dépôt :**', i0)
intro = '''**Sonic Sphere** est une application Android d'amélioration et de spatialisation audio : un **moteur DSP réel** en Kotlin (22 blocs, **32 modes** + 2 modes Intelligence, MIX, SMART Music Director, **SMART Immersive** à trois styles réels DIRECTOR / CINEMATIC / DREAMSCAPE, onglet **SMART** autonome). **SMART Music Spatial v0.39 — DIAGNOSTIC, CPU, VOIX/BASSES, BALANCE ET SPATIALISATION** : régression CPU V0.38 expliquée (méthode `MusicSpatialStageV038.process()` = 8 167 bytecodes > limite HotSpot 8 000 → interprétée) et corrigée par split sans changement DSP (`process()` V0.39 = 7 173 ; `EngineCore.render()` 9 133 → 7 258) ; même banc JVM (médianes toutes modes) : V0.37 194,06 ms / V0.38 358,11 ms / V0.39 187,72 ms (1,91× vs V0.38 ; avec `-XX:-DontCompileHugeMethods` écart 1,01×, preuve de la cause) ; `StereoBalanceV039` (τ biais 0,80 → 3,00 s seulement si source centrée en mouvement ; erreur absolue statique 1,076/1,025/1,338 dB ; pans intentionnels préservés) ; `SmartSpatialDirectorV039` (reset d'`accentUntilMs` corrigé, identité spatiale V0.38=V0.39) ; `MusicSpatialStageV039` / `TruePeakGuardV039` (DSP V0.38 conservé, getters diagnostic, 0 écrêtage sur 288 rendus, TP max 0,9804) ; THD et IMD mesurées séparément ; voie/basses comparables à V0.38 (voix hors démarrage 1,867/2,308/3,098 dB, basses Δ −0,27/−0,26/−0,25 dB, limiteur basses 14,9/15,2/15,5 %). Aucun son ajouté, aucune bibliothèque applicative ajoutée, aucune permission Internet.'''
s = s[:i0] + intro + s[i1:]
# Repo line.
old_dep = s[s.index('**Dépôt :**'):s.index('\n', s.index('**Dépôt :**'))]
new_dep = f'''**Dépôt :** [github.com/fan2grandblue-sudo/SonicSphere](https://github.com/fan2grandblue-sudo/SonicSphere) · **Release :** [v0.39.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag}) · **Fiche de release :** [docs/releases/v0.39.0-alpha01.md](docs/releases/v0.39.0-alpha01.md) · **Toutes les releases :** [Releases](https://github.com/fan2grandblue-sudo/SonicSphere/releases) (les anciennes versions et leurs liens sont conservés : v0.38, v0.37, v0.36, v0.35, v0.34, v0.33, v0.32, v0.31, v0.30, v0.29, v0.28, v0.27, v0.26, v0.25, v0.24, v0.23, v0.21, v0.20, v0.19, v0.18, v0.17, v0.10, …) · **Validation Pixel 6a :** non réalisée (protocole d'écoute dans [docs/AB_COMPARISONS_V039.md](docs/AB_COMPARISONS_V039.md)) · **Audit v0.39 :** [docs/AUDIT_V039.md](docs/AUDIT_V039.md) · **Second audit :** [docs/SECOND_AUDIT_V039.md](docs/SECOND_AUDIT_V039.md) · **Limites :** [docs/LIMITS_V039.md](docs/LIMITS_V039.md) · **Maintenance README :** [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md).'''
s = s.replace(old_dep, new_dep, 1)
# Installer version note + SHA.
s = s.replace('versionCode 45 > 44 ; mise à jour possible depuis la v0.10 à la v0.37', 'versionCode 46 > 45 ; mise à jour possible depuis la v0.10 à la v0.38')
s = s.replace('`8199c2c88100484b8b22be5dcc8e9f608821a41a423009e28d2733b73b42c1ec  SonicSphere.apk`', f'`{sha}  SonicSphere.apk`')
# News section before v0.38.
news_pos = s.find('## Nouveautés v0.38.0-alpha01')
if news_pos != -1 and '## Nouveautés v0.39.0-alpha01' not in s:
    news = f'''## Nouveautés v0.39.0-alpha01 (DIAGNOSTIC, CPU, VOIX/BASSES, BALANCE ET SPATIALISATION)

- **Régression CPU V0.38 — cause racine et correction** : `MusicSpatialStageV038.process()` = 8 167 bytecodes > limite HotSpot `DontCompileHugeMethods` (8 000) → interprété ; `EngineCore.render()` = 9 133 dans toutes les versions. V0.39 découpe `process()` en helpers (**7 173** bytecodes) et extrait `renderSpatialLayers()` (**7 258**) sans changer un calcul audio. Banc JVM répété (270 rendus) : V0.37 194,06 ms / V0.38 358,11 ms / V0.39 187,72 ms (médianes toutes modes ; 1,95/1,90/1,87× par mode) → **1,91× plus rapide que V0.38**, 0,97× V0.37 ; preuve par drapeau `-XX:-DontCompileHugeMethods` : V0.38 216,91 / V0.39 213,68 ms (toutes modes 1,01×, écart disparu). Pire item V0.39 31,4× temps réel ; allocation audio directe 48 octets/8 s. Détails : [docs/PERFORMANCE_V039.md](docs/PERFORMANCE_V039.md).
- **Voix/basses — interactions réelles** : pas de réduction globale voix ; duck résiduel −0,329/−0,532/−0,497 dB ; corrélations gain voix / limiteur basses −0,089/−0,093/−0,109, / rider +0,166/+0,136/+0,130 ; relaxation du limiteur basses **essayée puis rejetée** (basses coupées 0,2–0,4 dB sur kicks, voix non gagnée) → logique V0.38 conservée. 11 signaux : voix hors démarrage **1,867/2,308/3,098 dB** (≤ V0.34 2,127/2,614/3,166), p05 +0,082/−0,006/+0,078 dB, basses Δ **−0,274/−0,261/−0,250 dB**, sub −0,566/−0,595/−0,610 dB, limiteur basses actif **14,9/15,2/15,5 %** (GR max −1,48/−1,67/−1,65 dB). A–J 17 configs : garde TP indispensable (J3 1,2700 / 203 écrêtages), rider seul TP 1,0135 / 5 écrêtages, sans limiteur basses basses −0,110 mais garde TP 7,0 % / −1,45 dB. Détails : [docs/BASS_VOCAL_STABILITY_V039.md](docs/BASS_VOCAL_STABILITY_V039.md).
- **Balance stéréo** : `StereoBalanceV039` ralentit le τ de biais (0,80 → 3,00 s) uniquement pour une source centrée en mouvement ; erreur absolue statique **1,076/1,025/1,338 dB** (V0.38 1,111/1,055/1,377), A/B 0,521/0,566/0,638 (V0.38 0,546/0,581/0,670) ; pans préservés (pan gauche +8,87 → ON +9,40 vs OFF +11,81, pas recentré) ; compromis documentés : DREAM centré signé −0,695 dB, asymétrie pan droite préexistante (err 3,37 vs 0,53 dB), errAbs encore > V0.37. Détails : [docs/STEREO_BALANCE_V039.md](docs/STEREO_BALANCE_V039.md).
- **Protection / true peak / distorsion** : DSP conservé ; 0 écrêtage sur 288 rendus, TP max **0,9804** ; F+sécurité indépendante 0,9511 ; THD et IMD mesurées séparément (garde −159,44 dB THD / −161,61 dB IMD ; étage −109,76 / −96,55 ; chaîne −83,10 / −71,60) ; estimateur 4× comparé à 16× sinc : erreur ≤ 0,007 dB sauf 17 kHz (**−0,072 dB**), non certifié BS.1770. Détails : [docs/PEAK_GUARD_ANALYSIS_V039.md](docs/PEAK_GUARD_ANALYSIS_V039.md).
- **Spatialisation** : progrès V0.38 conservés (identité V0.38=V0.39 0,000000 sur les commandes de 4 items × 3 modes à événements identiques ; chaîne complète pan 9,43/10,61/10,12 dB, side 19,91/31,30/33,61 %, gestes 5,50/9,75/6,75, trajectoires 3,88/6,88/5,00, écarts chaîne ≤ 0,12 dB dus aux passes temps réel séparées et à la balance) ; seul correctif : reset d'`accentUntilMs` (V0.38 gardait 5 000 ms après reset, V0.39 0 ms) ; ITD voix 0 µs assumé, aucun nouveau mouvement. Détails : [docs/SPATIAL_V039.md](docs/SPATIAL_V039.md).
- **SMART / préanalyse** : démarrage immédiat conservé (premier bloc actif, 0 neutre, fades 10/30 ms, latence 263 éch. = 5,479 ms, gap 0,000 ms ; activation en cours volume Δ 1,850 dB, pas 0,021 ms) ; seek/track/fallback effacent les cues V0.39 ; cache `m[4]`, `clearScore()`, score 124/124, ALAC/corrompus/annulation vérifiés en JVM (WAV 44,1/48 kHz, MP3, M4A ; décodeurs Android MediaExtractor/MediaCodec **non exécutés**). Détails : [docs/SMART_STARTUP_V039.md](docs/SMART_STARTUP_V039.md), [docs/PREANALYSIS_V039.md](docs/PREANALYSIS_V039.md).
- **Validation et limites** : second audit mené (corrections : CSV spatial v038/v039, ablation entrelacée, test unitaire balance en boucle fermée, seuil dérive A/B 6,00→6,10 tracé) ; {fullsuite} ; bancs V0.39 : 288 rendus A/B, 17 configs A–J, 198 lignes basses/voix + 55 étages + 15 corrélations, 36 lignes balance + 6 catégories, 144 lignes spatial, 13 mesures THD/IMD, 8 true peak, 270 rendus CPU ×2 modes, CSV/WAV/SVG (`scripts/analysis_v039.py`). Limites honnêtes : aucun morceau original, aucune écoute, aucun Pixel 6a / Android 16 / émulateur ; voix/basses non prouvée résolue ; balance partielle ; cause CPU prouvée en JVM seulement ; pas de true peak certifié. Voir [docs/LIMITS_V039.md](docs/LIMITS_V039.md), [docs/TEST_REPORT_V039.md](docs/TEST_REPORT_V039.md), [docs/releases/v0.39.0-alpha01.md](docs/releases/v0.39.0-alpha01.md).

'''
    s = s[:news_pos] + news + s[news_pos:]
open(p, 'w', encoding='utf-8').write(s)
print('README mis à jour pour', tag)
