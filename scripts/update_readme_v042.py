#!/usr/bin/env python3
"""Met à jour README.md pour v0.42.0-alpha01 (tout l'historique v0.41 et antérieur est conservé).
Usage : update_readme_v042.py <tag> <date> <release_id> <published_at> <merge_commit> <tag_obj> <size> <sha256> [suite_line]
"""
import sys

tag, date, rid, pub, merge, tagobj, size, sha = sys.argv[1:9]
suite_line = sys.argv[9] if len(sys.argv) > 9 else "suite JVM historique complète : voir docs/TEST_REPORT_V042.md"
p = 'README.md'
s = open(p, encoding='utf-8').read()

OLD_TAG = 'v0.41.0-alpha01'
OLD_SHA = 'e9cf856e98f2b126a8c5eca5b83181173ac08e44a06ca492a204a5229e869b7a'


def must_replace(old, new, count=1):
    global s
    if old not in s:
        raise SystemExit(f'ancre README introuvable : {old[:80]!r}')
    s = s.replace(old, new, count)


# 1. Top direct links + badge.
must_replace(f'https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{OLD_TAG}/SonicSphere.apk',
             f'https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{tag}/SonicSphere.apk', -1)
must_replace('[![Version publiée](https://img.shields.io/badge/version-0.41.0--alpha01-38bdf8)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.41.0-alpha01)',
             f'[![Version publiée](https://img.shields.io/badge/version-0.42.0--alpha01-38bdf8)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag})')

# 2. Current release block.
size_fmt = f'{int(size):,}'.replace(',', ' ')
start = s.index('<!-- RELEASE-CURRENT-START -->')
end = s.index('<!-- RELEASE-CURRENT-END -->') + len('<!-- RELEASE-CURRENT-END -->')
block = f'''<!-- RELEASE-CURRENT-START -->
## Dernière version publiée

**Version publiée : `0.42.0-alpha01`** · **Date de publication : {date}** · **versionCode : 49**

**Release GitHub :** [v0.42.0-alpha01 — pré-release expérimentale](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag}) · **Fiche de release :** [docs/releases/v0.42.0-alpha01.md](docs/releases/v0.42.0-alpha01.md) · [audit](docs/AUDIT_V042.md) · [second audit](docs/SECOND_AUDIT_V042.md) · [CPU](docs/CPU_PERFORMANCE_V042.md) · [focus stéréo](docs/STEREO_FOCUS_V042.md) · [voix/basses](docs/BASS_VOCAL_V042.md) · [spatialisation](docs/SPATIALIZATION_V042.md) · [protection / true peak](docs/PROTECTION_V042.md) · [recherche open source](docs/OPEN_SOURCE_RESEARCH_V042.md) · [limites](docs/LIMITS_V042.md) · [tests](docs/TEST_REPORT_V042.md) · [mesures](docs/measurements/v042/README.md)

**Téléchargement direct (APK Release signé) :**  
👉 **[SonicSphere.apk — v0.42.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{tag}/SonicSphere.apk)** 👈

APK **Release signé** (schéma v2, non debuggable) · Android 10 à 15 (API 29–35) · paquet `com.sonicsphere` · version **`0.42.0-alpha01`** (versionCode 49) · **{size_fmt} octets**  \\
SHA-256 : `{sha}` (fichier `SonicSphere.apk.sha256` joint à la release)
<!-- RELEASE-CURRENT-END -->'''
s = s[:start] + block + s[end:]

# 3. Traceability paragraph.
line_start = s.index("L'APK publié est le build Release signé local")
line_end = s.index('\n', line_start)
newpar = f"L'APK publié est le build Release signé local des mêmes sources applicatives que la branche/tag `v0.42.0-alpha01` : les secrets de signature ne sont pas configurés dans GitHub Actions, le workflow `Android Release` ne reconstruit donc pas l'APK (détail : [docs/releases/v0.42.0-alpha01.md](docs/releases/v0.42.0-alpha01.md)). Release GitHub id {rid}, pré-release expérimentale publiée le {pub}, `make_latest=false` ; tag annoté `v0.42.0-alpha01` (objet {tagobj}) pointant le commit de fusion sur `main` (`{merge}`) ; PR impossible (HTTP 403, fusion `--no-ff` sur `main`) ; contrôle README réussi. Traçabilité complète dans la fiche de release."
s = s[:line_start] + newpar + s[line_end:]

# 4. Pre-release alpha paragraph.
a0 = s.index('> **Pré-release alpha.**')
a1 = s.index('\n\n', a0)
alpha = '''> **Pré-release alpha.** Les releases v0.5.1+ sont marquées **pré-release** sur GitHub : l'API « latest release » ne retient que les versions stables et pointe encore sur v0.5.0-alpha01. Le lien ci-dessus pointe directement sur le tag `v0.42.0-alpha01`, **dernière version effectivement publiée** (assets vérifiés : `SonicSphere.apk` et `SonicSphere.apk.sha256`, digest GitHub identique au SHA-256). La dernière release officielle reste **v0.10.0-alpha01** ; la v0.42.0-alpha01 est une **pré-release expérimentale de test** (focus corrigé à la source, mais largeur/mouvement en régression, ducking moyen en régression et 4 tests V0.42 en échec sur seuils pré-enregistrés non élargis ; voir LIMITS_V042.md), **non encore validée sur appareil physique ni à l'écoute** (aucune écoute humaine, aucun Pixel 6a / Android 16 ; « Grand Blue » de Shōnan no Kaze (Grand Blue OP1), « I Really Want to Stay at Your House » (Cyberpunk OST), « Hikaru Nara » (Your Lie in April OP1) et « Black Sorrow » non testés). Règle et contrôle automatique : [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md).'''
s = s[:a0] + alpha + s[a1:]

# 5. Intro + repo line.
i0 = s.index('**Sonic Sphere** est une application')
i1 = s.index('**Dépôt :**', i0)
intro = '''**Sonic Sphere** est une application Android d'amélioration et de spatialisation audio : un **moteur DSP réel** en Kotlin (22 blocs, **32 modes** + 2 modes Intelligence, MIX, SMART Music Director, **SMART Immersive** à trois styles réels DIRECTOR / CINEMATIC / DREAMSCAPE, onglet **SMART** autonome). **SMART Music Spatial v0.42 — AUDIT CORRECTIF (FOCUS STÉRÉO À LA SOURCE, VOIX/BASSES, PROTECTION)** : biais moteur `azBias` supprimé (`azApply = curAz`, ni A ni C corrigés) et morphée M/S post-limiteur sur le mix entier supprimée ; side lift wet 2,60 dB essayé puis retiré après mesure (il dégradait la voix) ; `sidePanScale` V0.40 restauré. Banc A/B/C à trajectoires strictement identiques (16 matériaux × 3 modes, V0.37–V0.42) : B gelé ≤ 0,005 dB (`calm_piano/DREAMSCAPE` +0,011 dB, sortie réelle −1,044 dB due au mouvement volontaire C), repos 0,209/0,442/0 dB (V0.41 0,302/0,732/0), `legacy_quiet_drift` 0,086/0,313/0,042 dB (V0.41 0,132/0,647/0,292). Voix/basses : step vocal 1,766/2,249/2,765 dB (V0.41 1,977/2,577/3,403 ; V0.40 1,843/2,363/3,124), delta basses −0,178/−0,206/−0,179 dB (V0.41 −0,200/−0,351/−0,386), **ducking −0,455/−0,657/−0,545 dB (V0.41 −0,434/−0,584/−0,504 : régression documentée)**. Spatialisation : pan 8,82/12,23/12,32 dB, side 16,59/26,19/28,18 %, identités SMART et gestes conservés, **largeur et mouvement DIRECTOR en régression** (11 bornes historiques non tenues, seuils non élargis). Protection : TP scène ≤ 0,9818, 0 écrêtage ; le 1,0184 `V036Chain` V0.41 est un artefact de zéro-remplissage de fin de buffer (263 éch. ; intérieur 0,97139, crête 0,96981) ; chaîne V0.42 intérieur 0,9714 ; THD scène V0.42 −113,81 dB (vraie scène), IMD chaîne −68,57/−71,05 dB (moins bonne que V0.41). Coût JVM : 174,62/189,11/172,00 ms (V0.41 175,94/193,25/178,79 ; V0.37 167,09/172,88/167,42), 48 octets d'allocation audio sur 8 s. **Pré-release expérimentale** : 4 tests V0.42 en échec (ducking, 11 bornes spatiales, dérive `melancholic_nocturne/DREAM`, conservation pan/latéralité) et aucune écoute. Aucun son ajouté, aucune bibliothèque applicative ajoutée, aucune permission Internet.\n\n'''
s = s[:i0] + intro + s[i1:]
old_dep = s[s.index('**Dépôt :**'):s.index('\n', s.index('**Dépôt :**'))]
new_dep = f'''**Dépôt :** [github.com/fan2grandblue-sudo/SonicSphere](https://github.com/fan2grandblue-sudo/SonicSphere) · **Release :** [v0.42.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag}) · **Fiche de release :** [docs/releases/v0.42.0-alpha01.md](docs/releases/v0.42.0-alpha01.md) · **Toutes les releases :** [Releases](https://github.com/fan2grandblue-sudo/SonicSphere/releases) (les anciennes versions et leurs liens sont conservés : v0.41, v0.40, v0.39, v0.38, v0.37, v0.36, v0.35, v0.34, v0.33, v0.32, v0.31, v0.30, v0.29, v0.28, v0.27, v0.26, v0.25, v0.24, v0.23, v0.21, v0.20, v0.19, v0.18, v0.17, v0.10, …) · **Validation Pixel 6a :** non réalisée (protocole d'écoute dans [docs/LIMITS_V042.md](docs/LIMITS_V042.md)) · **Audit v0.42 :** [docs/AUDIT_V042.md](docs/AUDIT_V042.md) · **Second audit :** [docs/SECOND_AUDIT_V042.md](docs/SECOND_AUDIT_V042.md) · **Limites :** [docs/LIMITS_V042.md](docs/LIMITS_V042.md) · **Maintenance README :** [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md).'''
s = s.replace(old_dep, new_dep, 1)

# 6. Installer version note + SHA.
must_replace('versionCode 48 > 47 ; mise à jour possible depuis la v0.10 à la v0.40',
             'versionCode 49 > 48 ; mise à jour possible depuis la v0.10 à la v0.41')
must_replace(f'`{OLD_SHA}  SonicSphere.apk`', f'`{sha}  SonicSphere.apk`')

# 7. News section before v0.41.
news_pos = s.find('## Nouveautés v0.41.0-alpha01')
if news_pos == -1:
    raise SystemExit('ancre news v0.41 introuvable')
if '## Nouveautés v0.42.0-alpha01' not in s:
    news = f'''## Nouveautés v0.42.0-alpha01 (AUDIT CORRECTIF : FOCUS STÉRÉO À LA SOURCE, VOIX/BASSES, PROTECTION — PRÉ-RELEASE EXPÉRIMENTALE)

- **Focus stéréo — biais à la source supprimé, démonstration A/B/C** : suppression de `azBias*` (moyenne glissante τ 2 s ±0,60 qui poussait la couche wet du mauvais côté après un geste asymétrique) et de la morphée M/S post-limiteur sur le mix entier ; `azApply = curAz` (aucun recentrage de A, aucun compteur de C) ; `sidePanScale` V0.40 restauré ; side lift wet 2,60 dB essayé puis **retiré** (il dégradait la voix). Banc A/B/C à trajectoires strictement identiques (16 matériaux × 3 modes, V0.37–V0.42, 288 entrées) : **B gelé ≤ 0,005 dB** (0,001/0,005/0,002 ; V0.41 0,003/0,009/0,002), `calm_piano/DREAMSCAPE` B gelé **+0,011 dB** (A = 2,831 dB conservé, sortie réelle −1,044 dB = mouvement volontaire C), erreur au repos **0,209/0,442/0 dB** (V0.41 0,302/0,732/0), `legacy_quiet_drift` **0,086/0,313/0,042 dB** (V0.41 0,132/0,647/0,292). Banc balance 23 signaux × 3 modes × 3 niveaux (V0.40/V0.41/V0.42) : erreur moyenne `full` 0,240/0,366/0,428 dB (V0.40 0,351/0,589/0,629 ; V0.41 0,192/0,247/0,323 — V0.41 plus bas car `azBias` combattait C), biais signé +0,097/−0,125/+0,010 dB, 3 tests PASS. **Échecs assumés** : `V042FocusAbcTest` échoue sur pan DIRECTOR 7,01 vs ≥ 7,29 dB, C DIRECTOR 0,916 vs ≥ 0,95×V0.41, latéralité 17,6/22,6/23,6 % vs ≥ 90 % V0.40 (17,64/24,21/25,29) ; `V042AbComparisonTest` échoue sur `melancholic_nocturne/DREAM` drift 7,73 dB > 7,00 (biais moteur −0,08 dB, mouvement C) ; seuils non élargis. Détails : [docs/STEREO_FOCUS_V042.md](docs/STEREO_FOCUS_V042.md).
- **Voix/basses — stabilité et basses améliorées, ducking moyen dégradé** : 11 signaux × 3 modes : step vocal **1,766/2,249/2,765 dB** (V0.41 1,977/2,577/3,403 ; V0.40 1,843/2,363/3,124), p05 **0,120/−0,101/0,016 dB**, delta voix 1,450/1,591/1,796 dB (V0.41 1,487/1,721/1,977), delta basses **−0,178/−0,206/−0,179 dB** (V0.41 −0,200/−0,351/−0,386), limiteur bas 7,4/7,9/8,3 %, **ducking −0,455/−0,657/−0,545 dB (V0.41 −0,434/−0,584/−0,504 : régression, assertion en échec, seuil non élargi)**. `compressed_mix` : voix −3,83/−3,90/−4,15 dB sous garde TP (99,9 % des blocs), TP 0,9796, 0 clip. Aucune coupe globale des basses, aucun boost dynamique vocal, aucune séparation de sources. Détails : [docs/BASS_VOCAL_V042.md](docs/BASS_VOCAL_V042.md).
- **Spatialisation — identités et gestes conservés, largeur et mouvement en régression** : pan **8,82/12,23/12,32 dB** (V0.41 10,58/13,12/13,08), vitesse **59,38/68,79/70,93 dB/s**, side **16,59/26,19/28,18 %** (V0.41 22,84/33,10/36,94 ; V0.40 19,79/31,02/33,40), gestes 5,88/9,75/6,75, identités des 3 modes et vocabulaires distincts (test identité PASS). **`V042SpatialTest` échoue : 11 bornes pré-enregistrées non tenues** (5 DIRECTOR, 3 CINEMATIC, 3 DREAMSCAPE) ; aucun paramètre remonté pour le chiffre de largeur. Détails : [docs/SPATIALIZATION_V042.md](docs/SPATIALIZATION_V042.md).
- **Protection / true peak / distorsion** : le dépassement `V036Chain` 1,0184 de V0.41 est **un artefact de zéro-remplissage du harnais** (263 éch. de latence alignés en fin de buffer) : tableau complet 1,01414, **intérieur [1 s, fin−1 s] 0,97139**, référence 16× sinc 0,97131, crête échantillonnée 0,96981, pic pré-limiteur 0,97890, GR limiteur 0,081 dB. Aucun gain après la garde, aucune crête de transition. Matrice A–L 20 configurations : garde TP indispensable (F sans TP 1,0096/6 clips ; J3 spatial+balance sans protection 1,2628/256 clips ; I rider seul 1,0135/5 clips ; sécurité indépendante F 0,9513) ; A41 TP 0,9753, E sans balance 0,9787/err 1,119, D sans spatial 0,9588. THD scène V0.42 **−113,81/−111,20 dB** (vraie scène : les chiffres V0.41 publiés étaient ceux de la scène V0.40, A1), IMD scène −99,54/−99,13 dB ; chaîne V0.42 intérieur THD **−87,73/−85,63 dB**, IMD **−68,57/−71,05 dB** (V0.41 −74,56/−78,86 : moins bonne) ; estimateur 4× non certifié ITU-R BS.1770 (−0,072 dB à 17 kHz). Détails : [docs/PROTECTION_V042.md](docs/PROTECTION_V042.md).
- **CPU JVM / mémoire** : médianes 30 passes × 8 s **174,62/189,11/172,00 ms** (V0.41 175,94/193,25/178,79 ; V0.37 167,09/172,88/167,42 ; V0.40 163,16/178,09/167,89 ; V0.38 319,75/328,96/322,03), pire passe ≥ 34,9× temps réel, ablation : spatialisation ~−20 %, protections −2 à −9 % ; **48 octets** alloués par `process` sur 8 s, chaîne de contrôle 37,8 MB/8 s, heap +121 MB (bancs), latence DSP 263 éch. = 5,479 ms. JVM desktop seulement, ART/Pixel non mesurés. Détails : [docs/CPU_PERFORMANCE_V042.md](docs/CPU_PERFORMANCE_V042.md).
- **Audit autonome, CI et tests** : A1–A13 dans [docs/AUDIT_V042.md](docs/AUDIT_V042.md) (test V0.41 de distorsion mesurant V0.40, artefact TP, **CI Android rouge depuis V0.40 par OOM de compilation** corrigée dans `gradle.properties` (timeout workflow 90 min non poussé : PAT sans scope `workflow`, reste 40 min), métrique de dérive V0.41 confondant A/B/C, bancs V0.42 étiquetant V0.41 comme v0.42, filtre de test vide, side lift nuisible retiré, **V0.42 non câblée dans EngineHub — corrigé, A13**). Tests V0.42 : **10 classes, 25 tests, 21 pass / 4 échecs** (V042BassVocalTest 4/5, V042SpatialTest 2/3, V042AbComparisonTest 0/1, V042FocusAbcTest 0/1 ; V042BalanceTest 3/3, V042CpuTest 1/1, V042ProtectionTest 2/2, V042CoreTest 3/3, V042SmartStartupTest 4/4, V042PreanalysisTest 2/2). **Câblage production vérifié** : `EngineHub` active `enableSpatialV042 = true` et pousse `setMusicSpatialV042`/télémétrie V042 (constat critique du second audit A13, corrigé ; test source + chemin EngineCore/SmartEngine réel). {suite_line}. Mesures : [docs/measurements/v042/](docs/measurements/v042/README.md) (28 CSV, 139 WAV, 9 SVG, `scripts/analysis_v042.py`). Second audit : [docs/SECOND_AUDIT_V042.md](docs/SECOND_AUDIT_V042.md) ; limites : [docs/LIMITS_V042.md](docs/LIMITS_V042.md) ; fiche : [docs/releases/v0.42.0-alpha01.md](docs/releases/v0.42.0-alpha01.md) ; recherche open source : [docs/OPEN_SOURCE_RESEARCH_V042.md](docs/OPEN_SOURCE_RESEARCH_V042.md).

'''
    s = s[:news_pos] + news + s[news_pos:]

open(p, 'w', encoding='utf-8').write(s)
print('README mis à jour pour', tag)
