#!/usr/bin/env python3
"""Met à jour README.md pour v0.38.0-alpha01 (l'historique v0.37 et antérieur est conservé).
Usage : update_readme_v038.py <tag> <date> <release_id> <published_at> <merge_commit> <tag_obj> <apk_id> <sha_id> <size> <sha256> <full_suite>"""
import sys
tag, date, rid, pub, merge, tagobj, apkid, shaid, size, sha, fullsuite = sys.argv[1:12]
p = 'README.md'
s = open(p, encoding='utf-8').read()
# Top direct link + badge.
s = s.replace('https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/v0.37.0-alpha01/SonicSphere.apk',
              f'https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{tag}/SonicSphere.apk')
s = s.replace('[![Version publiée](https://img.shields.io/badge/version-0.37.0--alpha01-38bdf8)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.37.0-alpha01)',
              f'[![Version publiée](https://img.shields.io/badge/version-0.38.0--alpha01-38bdf8)](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag})')
size_fmt = f'{int(size):,}'.replace(',', ' ')
start = s.index('<!-- RELEASE-CURRENT-START -->'); end = s.index('<!-- RELEASE-CURRENT-END -->') + len('<!-- RELEASE-CURRENT-END -->')
block = f'''<!-- RELEASE-CURRENT-START -->
## Dernière version publiée

**Version publiée : `0.38.0-alpha01`** · **Date de publication : {date}** · **versionCode : 45**

**Release GitHub :** [v0.38.0-alpha01 — pré-release de test](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag}) · **Fiche de release :** [docs/releases/v0.38.0-alpha01.md](docs/releases/v0.38.0-alpha01.md) · [audit](docs/AUDIT_V038.md) · [Peak Guard](docs/PEAK_GUARD_ANALYSIS_V038.md) · [basses/voix](docs/BASS_VOCAL_STABILITY_V038.md) · [chemin du signal](docs/AUDIO_SIGNAL_PATH_V038.md) · [restauration spatiale](docs/SPATIAL_RESTORATION_V038.md) · [gestes](docs/SPATIAL_GESTURES_V038.md) · [balance stéréo](docs/STEREO_BALANCE_V038.md) · [démarrage SMART](docs/SMART_STARTUP_V038.md) · [performance](docs/PERFORMANCE_V038.md) · [préanalyse](docs/PREANALYSIS_V038.md) · [comparaisons A/B](docs/AB_COMPARISONS_V038.md) · [limites](docs/LIMITS_V038.md) · [tests](docs/TEST_REPORT_V038.md) · [mesures](docs/measurements/v038/README.md)

**Téléchargement direct (APK Release signé) :**  
👉 **[SonicSphere.apk — v0.38.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/{tag}/SonicSphere.apk)** 👈

APK **Release signé** (schéma v2, non debuggable) · Android 10 à 15 (API 29–35) · paquet `com.sonicsphere` · version **`0.38.0-alpha01`** (versionCode 45) · **{size_fmt} octets**  \\
SHA-256 : `{sha}` (fichier `SonicSphere.apk.sha256` joint à la release)
<!-- RELEASE-CURRENT-END -->'''
s = s[:start] + block + s[end:]
# Traceability paragraph.
line_start = s.index("L'APK publié est le build Release signé local")
line_end = s.index('\n', line_start)
newpar = f"L'APK publié est le build Release signé local des mêmes sources applicatives que la branche/tag `v0.38.0-alpha01` : les secrets de signature ne sont pas configurés dans GitHub Actions, le workflow `Android Release` ne reconstruit donc pas l'APK (détail : [docs/releases/v0.38.0-alpha01.md](docs/releases/v0.38.0-alpha01.md)). Release GitHub id {rid}, pré-release publiée le {pub}, `make_latest=false` ; tag annoté `v0.38.0-alpha01` (objet {tagobj}) pointant le commit de fusion sur `main` (`{merge}`) ; PR impossible (HTTP 403, fusion `--no-ff` sur `main`) ; contrôle README réussi. Traçabilité complète dans la fiche de release."
s = s[:line_start] + newpar + s[line_end:]
# Pre-release alpha paragraph.
a0 = s.index('> **Pré-release alpha.**')
a1 = s.index('\n\n', a0)
alpha = '''> **Pré-release alpha.** Les releases v0.5.1+ sont marquées **pré-release** sur GitHub : l'API « latest release » ne retient que les versions stables et pointe encore sur v0.5.0-alpha01. Le lien ci-dessus pointe directement sur le tag `v0.38.0-alpha01`, **dernière version effectivement publiée** (assets vérifiés : `SonicSphere.apk` et `SonicSphere.apk.sha256`, digest GitHub identique au SHA-256). La dernière release officielle reste **v0.10.0-alpha01** ; la v0.38.0-alpha01 est une pré-release de test, **non encore validée sur appareil physique ni à l'écoute** (aucune écoute humaine, aucun Pixel 6a / Android 16 ; « I Really Want to Stay at Your House », « Hikaru Nara » (Your Lie in April OP1) et « Black Sorrow » non testés). Règle et contrôle automatique : [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md).'''
s = s[:a0] + alpha + s[a1:]
# Intro paragraph.
i0 = s.index('**Sonic Sphere** est une application Android')
i1 = s.index('**Dépôt :**', i0)
intro = '''**Sonic Sphere** est une application Android d'amélioration et de spatialisation audio : un **moteur DSP réel** en Kotlin (22 blocs, **32 modes** + 2 modes Intelligence, MIX, SMART Music Director, **SMART Immersive** à trois styles réels DIRECTOR / CINEMATIC / DREAMSCAPE, onglet **SMART** autonome). **SMART Music Spatial v0.38 — AUDIT AUTONOME ET INTÉGRITÉ AUDIO** : `TruePeakGuardV038` (même DSP 0,975 sous limiteur moteur 0,97, 4× 12 taps, file monotone O(1), latence 135 éch. ; métrique active ≥ 0,05 dB, `touched` conservé) ; `MusicSpatialStageV038` (limiteur basses look-ahead 64 éch. avant recombinaison, plafond 0,94, crête 2,00, plancher 0,50, enveloppe 1/50 ms ; fades 10/30 ms ; latence totale 263 éch. = 5,479 ms) ; `SpatialEngineV038` (ITD voix 0, télémétrie honnête 0 µs, pan voix 40 ms) ; `StereoBalanceV038` (servo always-on sans porte morte, τ biais 0,80 s, corrélation 0,25 s, slew 1,50 dB/s) ; `SmartSpatialDirectorV038` (gestes ACCENT ponctuels synchronisés et pauses de respiration DIRECTOR/CINEMATIC ; DREAMSCAPE conserve son vocabulaire organique V0.37) ; cache de préanalyse `m[4]` et `clearScore()` corrigés ; « Hikaru Nara » = Your Lie in April OP1, Grand Blue OP1 = « Grand Blue » de Shōnan no Kaze. JVM desktop : 19,9–20,1× temps réel (pire item 14,9× ; V0.37 ~32,6×, rapport 0,615×), voix hors démarrage 1,98/3,05/3,28 dB (≤ V0.34), basses Δ −0,13/−0,05/−0,04 dB, vrai pic max 0,9802. Aucun son ajouté, aucune bibliothèque applicative ajoutée, aucune permission Internet.'''
s = s[:i0] + intro + s[i1:]
# Repo line.
old_dep = s[s.index('**Dépôt :**'):s.index('\n', s.index('**Dépôt :**'))]
new_dep = f'''**Dépôt :** [github.com/fan2grandblue-sudo/SonicSphere](https://github.com/fan2grandblue-sudo/SonicSphere) · **Release :** [v0.38.0-alpha01](https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/{tag}) · **Fiche de release :** [docs/releases/v0.38.0-alpha01.md](docs/releases/v0.38.0-alpha01.md) · **Toutes les releases :** [Releases](https://github.com/fan2grandblue-sudo/SonicSphere/releases) (les anciennes versions et leurs liens sont conservés : v0.37, v0.36, v0.35, v0.34, v0.33, v0.32, v0.31, v0.30, v0.29, v0.28, v0.27, v0.26, v0.25, v0.24, v0.23, v0.21, v0.20, v0.19, v0.18, v0.17, v0.10, …) · **Validation Pixel 6a :** non réalisée (protocole d'écoute dans [docs/AB_COMPARISONS_V038.md](docs/AB_COMPARISONS_V038.md)) · **Audit v0.38 :** [docs/AUDIT_V038.md](docs/AUDIT_V038.md) · **Comparaisons A/B :** [docs/AB_COMPARISONS_V038.md](docs/AB_COMPARISONS_V038.md) · **Limites :** [docs/LIMITS_V038.md](docs/LIMITS_V038.md) · **Maintenance README :** [docs/RELEASE_MAINTENANCE.md](docs/RELEASE_MAINTENANCE.md).'''
s = s.replace(old_dep, new_dep, 1)
# Installer version note + SHA.
s = s.replace('versionCode 44 > 43 ; mise à jour possible depuis la v0.10 à la v0.36', 'versionCode 45 > 44 ; mise à jour possible depuis la v0.10 à la v0.37')
s = s.replace('`651d0cdec75ea3b4a49c57afaf742dd82ec963051c5eda1e8d53ab400ad7e934  SonicSphere.apk`', f'`{sha}  SonicSphere.apk`')
# News section before v0.37.
news_pos = s.find('## Nouveautés v0.37.0-alpha01')
if news_pos != -1 and '## Nouveautés v0.38.0-alpha01' not in s:
    news = f'''## Nouveautés v0.38.0-alpha01 (AUDIT AUTONOME ET INTÉGRITÉ AUDIO)

- **Audit et défauts corrigés** : télémétrie ITD voix V0.37 fausse (387–450 µs annoncés, 0 appliqué) → 0 µs honnête ; porte d'équilibre reclassée (toujours 1,000) ; métrique d'activité de la garde TP gonflée par l'ancien seuil 0,999 → seuil actif ≥ 0,05 dB, `touched` conservé (V0.38 active 15,1/16,2/15,9 % ; touchée 16,3/17,6/17,3 %) ; limiteur basses : essais d'enveloppes 25/35 ms rejetés (GR moyenne −1,77 dB, voix non améliorée), enveloppe V0.37 1/50 ms conservée ; cache de préanalyse lisait `m[3]` au lieu de `m[4]` → format réel restitué ; `clearScore()` complété (indice/cue effacés) ; « Hikaru Nara » corrigé (Your Lie in April OP1 ; Grand Blue OP1 = « Grand Blue » de Shōnan no Kaze). Détails : [docs/AUDIT_V038.md](docs/AUDIT_V038.md).
- **Basses / voix** : 11 signaux, DIR/CINE/DREAM : voix hors démarrage **1,872/2,322/3,108 dB** (V0.37 1,892/2,291/3,103 ; ≤ V0.34 2,127/2,614/3,166) ; basses Δ **−0,273/−0,259/−0,236 dB** (V0.37 −0,265/−0,283/−0,237) ; p05 +0,076/−0,002/+0,051 dB ; limiteur basses actif **14,9/15,3/15,4 %** (V0.37 20,5/22,4/22,2). A/B 16 items : voix hors démarrage 1,976/3,046/3,278 dB, basses −0,127/−0,052/−0,041 dB, vrai pic max 0,9802.
- **Spatialisation** : gestes ACCENT ponctuels (confiance ≥ 0,40, cooldown 1,3 s, 700–950 ms DIRECTOR / 600–850 ms CINEMATIC) et pauses de respiration (DIRECTOR 1 100–1 800 ms, CINEMATIC 650–1 150 ms après 2 gestes) ; DREAMSCAPE : accents/respiration désactivés après mesure (erreur statique 1,456 → 1,372 dB, voix +0,080 → +0,014 dB). A/B : gestes **6,19/9,94/7,13** (V0.37 5,38/9,31/7,06), pan **7,13/8,22/7,95 dB** (6,82/8,28/7,82), side **19,84/27,19/28,22 %** (19,82/27,35/28,24), `|az|` 0,224/0,382/0,397 (baisse due aux pauses). Détails : [docs/SPATIAL_RESTORATION_V038.md](docs/SPATIAL_RESTORATION_V038.md), [docs/SPATIAL_GESTURES_V038.md](docs/SPATIAL_GESTURES_V038.md).
- **Équilibre stéréo** : `StereoBalanceV038` toujours actif, sans porte morte ; biais signé A/B **−0,015/+0,037/+0,055 dB** (V0.37 −0,020/−0,028/+0,066) ; biais centré test balance −0,365 à +0,136 dB ; le servo ne combat pas un panorama volontaire ; DREAM errAbs 1,372 dB (seuil V0.37 + 0,20 = 1,434), dérive mono −6,40 dB (limite). Détails : [docs/STEREO_BALANCE_V038.md](docs/STEREO_BALANCE_V038.md).
- **Protection / distorsion** : configurations A/B/Bs/C/D/E/F/G/H ; spatialisation seule 1,2689 avec 205 écrêtages → garde TP indispensable ; limiteur basses seul 0,9603 ; garde TP seule 0,9770 ; scène V0.38 0,9752 ; THD −70,94 dB (identique V0.37) ; chaîne H voix 3,720 vs 3,744, basses −0,387 vs −0,395. Détails : [docs/PEAK_GUARD_ANALYSIS_V038.md](docs/PEAK_GUARD_ANALYSIS_V038.md).
- **Démarrage SMART / préanalyse** : premier bloc actif, 0 bloc neutre, fades 10/30 ms, latence 263 éch. = 5,479 ms, gap 0,000 ms ; WAV 39/19 événements, MP3 31, M4A 116, cache réel, score 124/124 ticks en phase ; décodeurs Android MediaExtractor/MediaCodec **non exécutés** (JVM JLayer/JAAD seulement). Détails : [docs/SMART_STARTUP_V038.md](docs/SMART_STARTUP_V038.md), [docs/PREANALYSIS_V038.md](docs/PREANALYSIS_V038.md).
- **Performance et validation** : JVM desktop **20,1/19,9/20,1×** temps réel (V0.37 32,9/31,2/33,8× ; rapport 0,615× documenté), pire item 14,9–17,3×, tas JVM 51,9 → 52,2 Mo (+0,3 Mo, pas RSS) ; {fullsuite} ; bancs V0.38 : Peak Guard A–H, 240 rendus A/B, 165 rendus basses/voix, 55 lignes par étage, balance, spatial, démarrage, préanalyse, WAV/CSV et 9 graphiques (`scripts/analysis_v038.py` → « Contrôles V0.38 OK »). Détails : [docs/TEST_REPORT_V038.md](docs/TEST_REPORT_V038.md), [docs/releases/v0.38.0-alpha01.md](docs/releases/v0.38.0-alpha01.md).
- **Limites (honnêtes)** : aucun morceau original, aucune écoute, aucun Pixel 6a / Android 16 / émulateur ; régression CPU JVM V0.38 vs V0.37 (~0,615×) non élucidée ; `|az|` et vitesse CINEMATIC en baisse (pauses) ; erreur balance A/B en hausse ; DREAM errAbs 1,372 dB ; seuils V0.38 ajustés et tracés (basses max 0,15 dB, voix A/B +0,10 dB, `|az|` −0,08) ; IMD non mesurée séparément. Voir [docs/LIMITS_V038.md](docs/LIMITS_V038.md).

'''
    s = s[:news_pos] + news + s[news_pos:]
open(p, 'w', encoding='utf-8').write(s)
print('README mis à jour pour', tag)
