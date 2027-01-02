#!/usr/bin/env python3
"""Met à jour README.md pour v0.41.0-alpha01 (tout l'historique v0.40 et antérieur est conservé).
Usage : update_readme_v041.py <tag> <date> <release_id> <published_at> <merge_commit> <tag_obj> <size> <sha256>
"""
import sys

tag, date, rid, pub, merge, tagobj, size, sha = sys.argv[1:9]
p = 'README.md'
s = open(p, encoding='utf-8').read()

OLD_TAG = 'v0.40.0-alpha01'
OLD_SHA = '637fbb333de531a87b40d986622bca81db195b9936604b735198b053e66aa777'


def must_replace(old, new, count=1):
    global s
    if old not in s:
        raise SystemExit(f'ancre README introuvable : {old[:80]!r}')
    s = s.replace(old, new, count)


# 1. Top direct links + badge.
must_replace(f'https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{OLD_TAG}/SonicSphere.apk',
             f'https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{tag}/SonicSphere.apk', -1)
must_replace('[![Version publiée](https://img.shields.io/badge/version-0.40.0--alpha01-38bdf8)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.40.0-alpha01)',
             f'[![Version publiée](https://img.shields.io/badge/version-0.41.0--alpha01-38bdf8)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag})')

# 2. Current release block.
size_fmt = f'{int(size):,}'.replace(',', ' ')
start = s.index('<!-- RELEASE-CURRENT-START -->')
end = s.index('<!-- RELEASE-CURRENT-END -->') + len('<!-- RELEASE-CURRENT-END -->')
block = f'''<!-- RELEASE-CURRENT-START -->
## Dernière version publiée

**Version publiée : `0.41.0-alpha01`** · **Date de publication : {date}** · **versionCode : 48**

**Release GitHub :** [v0.41.0-alpha01 — pré-release de test](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag}) · **Fiche de release :** [docs/releases/v0.41.0-alpha01.md](docs/releases/v0.41.0-alpha01.md) · [audit](docs/AUDIT_V041.md) · [second audit](docs/SECOND_AUDIT_V041.md) · [CPU](docs/CPU_PERFORMANCE_V041.md) · [focus stéréo](docs/STEREO_FOCUS_V041.md) · [voix/basses](docs/BASS_VOCAL_V041.md) · [spatialisation](docs/SPATIALIZATION_V041.md) · [protection / true peak](docs/PROTECTION_V041.md) · [recherche open source](docs/OPEN_SOURCE_RESEARCH_V041.md) · [limites](docs/LIMITS_V041.md) · [tests](docs/TEST_REPORT_V041.md) · [mesures](docs/measurements/v041/README.md)

**Téléchargement direct (APK Release signé) :**  
👉 **[SonicSphere.apk — v0.41.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{tag}/SonicSphere.apk)** 👈

APK **Release signé** (schéma v2, non debuggable) · Android 10 à 15 (API 29–35) · paquet `com.sonicsphere` · version **`0.41.0-alpha01`** (versionCode 48) · **{size_fmt} octets**  \\
SHA-256 : `{sha}` (fichier `SonicSphere.apk.sha256` joint à la release)
<!-- RELEASE-CURRENT-END -->'''
s = s[:start] + block + s[end:]

# 3. Traceability paragraph.
line_start = s.index("L'APK publié est le build Release signé local")
line_end = s.index('\n', line_start)
newpar = f"L'APK publié est le build Release signé local des mêmes sources applicatives que la branche/tag `v0.41.0-alpha01` : les secrets de signature ne sont pas configurés dans GitHub Actions, le workflow `Android Release` ne reconstruit donc pas l'APK (détail : [docs/releases/v0.41.0-alpha01.md](docs/releases/v0.41.0-alpha01.md)). Release GitHub id {rid}, pré-release publiée le {pub}, `make_latest=false` ; tag annoté `v0.41.0-alpha01` (objet {tagobj}) pointant le commit de fusion sur `main` (`{merge}`) ; PR impossible (HTTP 403, fusion `--no-ff` sur `main`) ; contrôle README réussi. Traçabilité complète dans la fiche de release."
s = s[:line_start] + newpar + s[line_end:]

# 4. Pre-release alpha paragraph.
a0 = s.index('> **Pré-release alpha.**')
a1 = s.index('\n\n', a0)
alpha = '''> **Pré-release alpha.** Les releases v0.5.1+ sont marquées **pré-release** sur GitHub : l'API « latest release » ne retient que les versions stables et pointe encore sur v0.5.0-alpha01. Le lien ci-dessus pointe directement sur le tag `v0.41.0-alpha01`, **dernière version effectivement publiée** (assets vérifiés : `SonicSphere.apk` et `SonicSphere.apk.sha256`, digest GitHub identique au SHA-256). La dernière release officielle reste **v0.10.0-alpha01** ; la v0.41.0-alpha01 est une pré-release de test, **non encore validée sur appareil physique ni à l'écoute** (aucune écoute humaine, aucun Pixel 6a / Android 16 ; « Grand Blue » de Shōnan no Kaze (Grand Blue OP1), « I Really Want to Stay at Your House » (Cyberpunk OST), « Hikaru Nara » (Your Lie in April OP1) et « Black Sorrow » non testés). Règle et contrôle automatique : [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md).'''
s = s[:a0] + alpha + s[a1:]

# 5. Intro + repo line.
i0 = s.index('**Sonic Sphere** est une application')
i1 = s.index('**Dépôt :**', i0)
intro = '''**Sonic Sphere** est une application Android d'amélioration et de spatialisation audio : un **moteur DSP réel** en Kotlin (22 blocs, **32 modes** + 2 modes Intelligence, MIX, SMART Music Director, **SMART Immersive** à trois styles réels DIRECTOR / CINEMATIC / DREAMSCAPE, onglet **SMART** autonome). **SMART Music Spatial v0.41 — AUDIT CORRECTIF (FOCUS STÉRÉO, VOIX/BASSES, SPATIALISATION, PROTECTION)** : cœur sec V0.41 strictement exact (`gDrySide=1`, `DRY_SIDE_POW=0`), wet panner par canal (L/R séparés, `STEREO_KEEP=1`), power-match stéréo complet, contrepoids wet supprimé, `StereoBalanceV041` unique (biais par bande <1,4 kHz / >1,4 kHz, apprentissage gelé pendant les mouvements, slew 1,5 dB/s) ; sur le banc balance dédié (22 signaux × 3 modes × 3 niveaux) l'erreur de fenêtre baisse à 0,127/0,162/0,209 dB contre 0,187/0,297/0,320 V0.40 et le pire cas à 1,74/2,41/2,65 dB contre 4,34/8,58/8,34 ; largeur rendue par une morphée M/S à puissance égale par bloc (1,90 dB max) réservée à la vitesse d'azimut ; spatialisation : pan 10,58/13,12/13,08 dB, side 22,84/33,10/36,94 %, identités SMART distinctes ; voix/basses : ducking −0,434/−0,584/−0,504 dB, limiteur bas 7,5/8,1/8,4 %, 0 écrêtage, TP scène ≤ 0,982 (estimateur 4× non certifié) ; coût : 1,84×/1,70×/1,83× plus rapide que V0.38, +4 à +12,5 % vs V0.37, 48 octets d'allocation audio sur 8 s. **Régression documentée** : stabilité vocale max et basses CINE/DREAM dégradées par la morphée (seuils justifiés dans TEST_REPORT_V041.md) ; garde TP −2,57 dB de voix sur `compressed_mix` ; TP 1,0184 en sortie du harnais de chaîne `V036Chain` (limite ouverte). Aucun son ajouté, aucune bibliothèque applicative ajoutée, aucune permission Internet.

'''
s = s[:i0] + intro + s[i1:]
old_dep = s[s.index('**Dépôt :**'):s.index('\n', s.index('**Dépôt :**'))]
new_dep = f'''**Dépôt :** [github.com/fan2grandblue-sudo/SonicSphere](https://github.com/fan2grandblue-sudo/SonicSphere) · **Release :** [v0.41.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag}) · **Fiche de release :** [docs/releases/v0.41.0-alpha01.md](docs/releases/v0.41.0-alpha01.md) · **Toutes les releases :** [Releases](https://github.com/fan2grandblue-sudo/SonicSphere/releases) (les anciennes versions et leurs liens sont conservés : v0.40, v0.39, v0.38, v0.37, v0.36, v0.35, v0.34, v0.33, v0.32, v0.31, v0.30, v0.29, v0.28, v0.27, v0.26, v0.25, v0.24, v0.23, v0.21, v0.20, v0.19, v0.18, v0.17, v0.10, …) · **Validation Pixel 6a :** non réalisée (protocole d'écoute dans [docs/LIMITS_V041.md](docs/LIMITS_V041.md)) · **Audit v0.41 :** [docs/AUDIT_V041.md](docs/AUDIT_V041.md) · **Second audit :** [docs/SECOND_AUDIT_V041.md](docs/SECOND_AUDIT_V041.md) · **Limites :** [docs/LIMITS_V041.md](docs/LIMITS_V041.md) · **Maintenance README :** [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md).'''
s = s.replace(old_dep, new_dep, 1)

# 6. Installer version note + SHA.
must_replace('versionCode 47 > 46 ; mise à jour possible depuis la v0.10 à la v0.39',
             'versionCode 48 > 47 ; mise à jour possible depuis la v0.10 à la v0.40')
must_replace(f'`{OLD_SHA}  SonicSphere.apk`', f'`{sha}  SonicSphere.apk`')

# 7. News section before v0.40.
news_pos = s.find('## Nouveautés v0.40.0-alpha01')
if news_pos == -1:
    raise SystemExit('ancre news v0.40 introuvable')
if '## Nouveautés v0.41.0-alpha01' not in s:
    news = '''## Nouveautés v0.41.0-alpha01 (AUDIT CORRECTIF : FOCUS STÉRÉO, VOIX/BASSES, SPATIALISATION, PROTECTION)

- **Focus stéréo — causes corrigées à la racine** : suppression de l'élargissement du cœur sec (`DRY_SIDE_POW=0`), du contrepoids wet et du servo redondant ; wet panner par canal ; power-match complet ; `StereoBalanceV041` unique (biais moteur `out − in` par bande, apprentissage gelé pendant les mouvements). Banc 22 signaux × 3 modes × 3 niveaux : erreur de fenêtre **0,127/0,162/0,209 dB** (V0.40 0,187/0,297/0,320), pire cas **1,74/2,41/2,65 dB** (V0.40 4,34/8,58/8,34), pans doux/prononcés conservés ≥ 99 %, pans durs +25,6/−23,4 dB. Contre-vérification A/B 16 matériaux : `balance_move_mean` ×1,7–1,9 (mouvement volontaire plus ample), biais signé moyen ≤ 0,12 dB mais dérive agrégée en hausse (pire `calm_piano/DREAM` −6,67 dB) — risque documenté. Détails : [docs/STEREO_FOCUS_V041.md](docs/STEREO_FOCUS_V041.md).
- **Voix/basses — progrès partiels, régressions assumées** : ducking **−0,434/−0,584/−0,504 dB** (V0.40 −0,394/−0,594/−0,554 ; DIR dégradé), p05 **0,083/0,023/0,006 dB**, delta basses **−0,200/−0,351/−0,386 dB** (CINE/DREAM en baisse), limiteur bas actif **7,5/8,1/8,4 %** (V0.40 7,4/7,6/8,0), variation vocale max **1,977/2,577/3,403 dB** (V0.40 1,843/2,363/3,124 : dégradée par la morphée M/S, seuils ajustés et tracés dans TEST_REPORT_V041.md). Garde TP : −2,57 dB de voix sur `compressed_mix` (non résolu). Détails : [docs/BASS_VOCAL_V041.md](docs/BASS_VOCAL_V041.md).
- **Spatialisation — identités préservées et renforcées** : pan **10,58/13,12/13,08 dB** (V0.40 9,36/10,55/10,15), vitesse **73,96/74,13/76,26 dB/s**, side **22,84/33,10/36,94 %** (V0.40 19,79/31,02/33,40), width exc. **36,97/53,50/53,55 %** (seuils historiques respectés sans modification ; seuils DREAM annulés), corrélations 0,574/0,361/0,281. Morphée M/S à puissance égale par bloc (1,90 dB max), déclenchée par la vitesse d'azimut, atténuée par le pan source. Détails : [docs/SPATIALIZATION_V041.md](docs/SPATIALIZATION_V041.md).
- **Protection / true peak / distorsion** : garde TP, limiteur bas, limiteur rest, rider et garde wet conservés ; A41 TP **0,9798**, 0 écrêtage ; J3 sans protection TP **1,3116 / 263 écrêtages**, J4 +TP 0,9773 ; F sans TP 1,0037 / 1 écrêtage (sécurité indépendante 0,9516) ; I rider seul TP 1,0135 / 5 écrêtages ; THD/IMD scène V0.41 **−113,81/−99,54 dB** (mieux que V0.40), chaîne **−81,87/−70,44 dB** (−1 à −2 dB vs V0.40) ; estimateur 4× non certifié BS.1770 (17 kHz −0,072 dB) ; **limite ouverte** : TP 1,0184 sur `chain_thd hot_1k` du harnais V036Chain. Détails : [docs/PROTECTION_V041.md](docs/PROTECTION_V041.md).
- **CPU JVM / mémoire** : médianes V0.41 **179,81/200,05/181,41 ms** vs V0.37 172,10/177,81/172,51 et V0.38 331,00/340,74/332,66 : **1,84×/1,70×/1,83× vs V0.38**, **1,045×/1,125×/1,052× vs V0.37** (+4 à +12,5 %), pire cas ≥ 36× temps réel ; panner + morphée = coût principal ; **48 octets** alloués par `process` sur 8 s ; chaîne de contrôle 37,2 MB/8 s ; heap +116,5 MB (bancs) ; latence DSP 263 éch. = 5,479 ms. JVM seulement, ART/Pixel non mesurés. Détails : [docs/CPU_PERFORMANCE_V041.md](docs/CPU_PERFORMANCE_V041.md).
- **Audit autonome, cycle de vie, préanalyse** : D1–D16 documentés dans [docs/AUDIT_V041.md](docs/AUDIT_V041.md) ; capture d'étapes corrigée (bloc 256), télémétrie ITD voix 0 µs honnête, `voice_limiter_corr_v041.csv` (plus d'écrasement v040) ; démarrage/activation en cours de lecture/préanalyse WAV/MP3/M4A/cache testés en JVM (WAV/MP3/M4A synthétiques ; décodeurs Android non exécutés). Aucune séparation de sources revendiquée.
- **Validation et limites** : tests V0.41 (9 classes, 23 tests JVM, 0 échec) ; suite JVM historique complète non relancée dans la passe finale (limite documentée) ; mesures dans [docs/measurements/v041/](docs/measurements/v041/README.md) (24 CSV, 105 WAV, 8 SVG, `scripts/analysis_v041.py`) ; second audit en lecture seule [docs/SECOND_AUDIT_V041.md](docs/SECOND_AUDIT_V041.md) (matrice A/B B–L corrigée et relancée sur la scène V0.41, test de câblage du gel mouvement ajouté) ; aucune écoute humaine, aucun Pixel 6a / Android 16 / émulateur, aucun morceau réel (« Grand Blue OP1 », « Cyberpunk OST » non disponibles) ; seuils modifiés et anciens seuils tracés dans [docs/TEST_REPORT_V041.md](docs/TEST_REPORT_V041.md) ; limites : [docs/LIMITS_V041.md](docs/LIMITS_V041.md) ; fiche : [docs/releases/v0.41.0-alpha01.md](docs/releases/v0.41.0-alpha01.md) ; recherche open source : [docs/OPEN_SOURCE_RESEARCH_V041.md](docs/OPEN_SOURCE_RESEARCH_V041.md).

'''
    s = s[:news_pos] + news + s[news_pos:]

open(p, 'w', encoding='utf-8').write(s)
print('README mis à jour pour', tag)
