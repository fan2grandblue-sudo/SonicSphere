# Mesures — Sonic Sphere v0.24.0-alpha01

**Date :** 28 décembre 2026 (UTC) · **Commit de code :** voir `docs/TEST_REPORT_V024.md` · **Branche :** `v0.24.0-alpha01`
**Nature :** sorties du banc JVM hors ligne (`V024StageTest`, `V024BenchQcTest`, `V024AbComparisonTest`), PCM 24 kHz (sauf banc de performance 48 kHz), blocs de 256 échantillons. **Aucune écoute réelle, aucun Pixel 6a / Android 16, aucun test instrumenté ni émulateur.**

> Les mesures v0.23 dans [../v023/](../v023/README.md) sont conservées intactes pour comparaison.

## 1. Fichiers

| Fichier | Lignes | Contenu |
|---|---|---|
| [sounds_v024.csv](sounds_v024.csv) | 59 | Un son par ligne : famille, moteur, nouveau en v0.24, moteur modifié vs v0.23, durée, crête de base, envoi de réverbération, crête et RMS mesurés (rendu seul, 24 kHz), centroïde spectral, ratio des 48 premiers échantillons (clic d'attaque), ratio des 6 derniers ms (clic de fin), tags, rôle. |
| [panner_v024.csv](panner_v024.csv) | 20 | Banc du panneur `SpatialPannerV024` : 9 positions latérales (x de −1 à +1), 3 distances (0 / 0,5 / 1), ombre de tête à 300 Hz et 6 kHz, avant/arrière, élévation haute/basse, `spatial = 0` (mono exact). Colonnes : ILD (dB), ITD (µs), niveau (dB), delta d'ombre HF (dB), corrélation L/R, perte mono (dB), énergie side (%). |
| [spatial_movements.csv](spatial_movements.csv) | 14 | Banc « mouvements » à 48 kHz : équilibre sec début/fin, balayage sec (pleine durée et fenêtré 100 ms), énergie latérale ON/OFF, ILD télémétrique max, balayage de panorama, excursion, énergie spatiale, queue de réverbération, pas maximal (continuité), différence ON/OFF, corrélation ON/OFF, mouvement OFF (contrôle : le son ne bouge pas sans spatialisation). |
| [performance_v024.csv](performance_v024.csv) | 42 | Performances du moteur en rendu réel à 48 kHz (1875 blocs de 256 éch. = 10 s) : étage seul OFF, CINÉMATIQUE typique (1 cue / 1,7 s), CINÉMATIQUE stress (1 cue / 45 blocs, 8 voix), DREAMSCAPE typique ; temps mur et CPU par bloc (µs), p95/p99/max, octets alloués par bloc, pic de voix, budget d'un bloc (5333,3 µs), tas JVM. **JVM hors ligne sur VM cloud partagée : pas une mesure Pixel 6a.** |
| [ab_summary.csv](ab_summary.csv) | 90 | Banc A/B : 15 matériaux (7 scénarios + 8 extraits réels) × 6 configurations (`original`, `director`, `cinematic_spatial_on`, `cinematic_spatial_off`, `dreamscape_spatial_on`, `dreamscape_spatial_off`) : 80 colonnes (RMS, crêtes, true-peak estimé, balance, largeur, ratio bande vocale, Δ, bus, limiteur, latences, cues, refus, télémétrie spatiale, différence ON/OFF, vérité terrain…). |
| [ab_events.csv](ab_events.csv) | 398 | Un cue déclenché par ligne (configs spatialisées ON) : événement, confiance, latence détecteur, scène, son, mouvement, gain, gain spatial demandé/envoyé, mesures du cue isolé (RMS, crête, équilibre 1re/2e moitié, balayage, énergie latérale), confiance du profil au déclenchement, raison du choix, tags, `isolated`. |
| [ab_detections.csv](ab_detections.csv) | 480 | Événements détectés par le détecteur v0.23 pour chaque matériau × config (séparément des cues) : premier instant, confiance, latence, scène, cues programmés à la détection. |
| [profile_analysis.csv](profile_analysis.csv) | 15 | Profil musical détecté par matériau : profils acceptés (vérité), profil élu, confiance, raison complète (features mesurées), premier instant, nombre de bascules, drapeaux de contexte. |
| `wav/` | 47 WAV | 28 rendus de scénarios (7 × CINÉMATIQUE ON/OFF + DREAMSCAPE ON/OFF), 11 rendus d'extraits réels (les fichiers nécessaires aux comparaisons), 8 rendus de mouvements isolés (`spatial_*_on/off.wav`). PCM 16 bits, 24 kHz. |
| `wav/sounds/` | 26 WAV | Contrôle qualité individuel des sons nouveaux ou retravaillés (`qc_<son>.wav`), 48 kHz. |

**Total : 73 fichiers WAV, 7 CSV (1 320 lignes de mesures).**

## 2. Chiffres clés (extraits des CSV, run complet vert du 29/12/2026)

### 2.1 Panneur (panner_v024.csv)

- ILD : **±29,46 dB** aux extrêmes (x = ±1), 13,61 dB à x = ±0,75, 7,74 dB à x = ±0,50, 3,89 dB à x = ±0,25, 0 dB au centre (equal-power).
- ITD signé : **−729,2 µs** à x = −1 (son à gauche : oreille gauche en avance), **+729,2 µs** à x = +1 ; 0 au centre.
- Distance : −19,49 dB (d = 0) → −25,42 dB (d = 0,5) → −33,17 dB (d = 1), soit **−13,68 dB**.
- Ombre de tête (x = +1) : 300 Hz **−26,08 dB**, 6 kHz **−38,14 dB** sur l'oreille cachée.
- Élévation (d = 0,1) : +1 → −8,51 dB, −1 → −22,59 dB (13,6 dB d'écart) ; avant/arrière : −22,54 / −23,59 dB.
- `spatial = 0` : ILD 0, ITD 0, niveau −19,26 dB, corrélation 1,0000, perte mono 0,00 dB, side 0,00 % → **mono exact**.

### 2.2 Mouvements (spatial_movements.csv, 48 kHz, force CINÉMATIQUE 0,92)

| Mouvement | Son | Balayage fenêtré (dB) | Énergie latérale ON / OFF (%) | ILD télém. max (dB) | Balayage télém. | Excursion | Diff. ON/OFF (dB) | Corr. ON/OFF | Balayage OFF (dB) |
|---|---|---|---|---|---|---|---|---|---|
| `LEFT_TO_RIGHT` | whoosh | **23,96** | 21,84 / 2,77 | 26,49 | 1,831 | 0,915 | −3,21 | 0,756 | −0,004 |
| `RIGHT_TO_LEFT` | whoosh | **23,25** | 21,98 / 2,77 | 26,49 | 1,831 | 0,915 | −3,22 | 0,756 | −0,004 |
| `CIRCULAR_PROPAGATION` | gentle_waves | 9,15 | 19,93 / 8,16 | 26,70 | 1,831 | 0,915 | −4,08 | 0,786 | 0,080 |
| `STONE_IN_WATER` | water_ripple | 4,91 | 13,18 / 9,12 | 26,28 | 1,631 | 0,911 | −5,33 | 0,845 | 0,025 |
| `EXPANDING_RING` | water_drop | 2,96 | 7,59 / 6,14 | 7,94 | 1,657 | 0,912 | −13,44 | 0,977 | −0,575 |
| `CONVERGENCE_SPIRAL` | cinematic_swell | 15,60 | 17,10 / 14,74 | 21,01 | 1,513 | 0,844 | −9,99 | 0,949 | 1,003 |
| `SPHERE_FRONT_TO_BACK` | crystal_drop | 11,94 | 28,35 / 2,04 | 8,72 | 0,920 | 0,460 | −0,88 | 0,570 | −1,747 |
| `SPHERE_BACK_TO_FRONT` | ethereal_halo | 8,78 | 9,25 / 5,90 | 16,54 | 0,920 | 0,460 | −8,47 | 0,926 | 0,019 |
| `SURROUND_SWEEP` | bowed_strings | 13,01 | 9,65 / 8,81 | 29,38 | 1,831 | 0,915 | −11,18 | 0,961 | −0,569 |
| `SPIRAL_OUT` | atmospheric_veil | 13,85 | 9,89 / 6,17 | 28,30 | 1,651 | 0,912 | −11,43 | 0,964 | 0,264 |
| `NEAR_TO_FAR` | soft_pulses | 11,64 | 3,89 / 2,52 | 8,21 | 0,736 | 0,368 | −9,71 | 0,953 | −0,347 |
| `FAR_TO_NEAR` | glass_resonance | 8,27 | 8,71 / 6,24 | 6,42 | 0,736 | 0,368 | −5,05 | 0,831 | −2,497 |
| `HORIZONTAL_ORBIT` | orbital_resonance | 8,22 | 9,59 / 4,42 | 18,74 | 1,831 | 0,915 | −7,30 | 0,902 | −5,317 |
| `DEPTH_ORBIT` | deep_pulses | 18,89 | 26,75 / 12,70 | 37,64 | 1,831 | 0,915 | −6,53 | 0,882 | 3,548 |

- **14/14 mouvements** : balayage fenêtré > 0,6 dB, excursion télémétrique > 0,36, énergie latérale ON ≥ OFF.
- **OFF** (sans spatialisation) : le son reste immobile (|balayage| ≤ 5,3 dB dû au seul contenu stéréo du son, jamais de balayage télémétrique) ; la différence ON/OFF est réelle sur les échantillons (corrélation 0,57–0,98, jamais 1).
- `onoff_diff_rel_db` (énergie de la différence ON−OFF rapportée au signal) : −0,9 à −13,4 dB ; la trace change réellement.

### 2.3 Sons (sounds_v024.csv)

- **59 sons** : 39 conservés (retravaillés ou non), **20 nouveaux** dont 7 nouveaux moteurs (`PLOP`, `LIQUID`, `STREAM`, `BREATH`, `GLASS`, `CHIME`, `GLITCH`).
- Crêtes mesurées : **−17,51 à −3,31 dBFS** ; RMS : **−37,23 à −16,01 dBFS** ; durées : **1,1 à 6,2 s** ; centroïdes : 556 à 9 753 Hz (58 valeurs distinctes sur 59).
- Clic d'attaque : ratio des 48 premiers échantillons ≤ 0,133 ; clic de fin : ratio des 6 dernières ms ≤ 0,043.

### 2.4 Comparaisons A/B (ab_summary.csv)

Détail complet et interprétation : [AB_COMPARISONS_V024.md](../../AB_COMPARISONS_V024.md). Résumé :

| Config | Cues | Abandonnés | Refus | Δ RMS sortie vs source | Δ balance | Énergie du bus | Pic du bus |
|---|---|---|---|---|---|---|---|
| `original` | 0 | 0 | 0 | −0,14…0 dB (limiteur) | 0,00 | 0 % | −120 dBFS |
| `director` | 0 | 0 | 0 | −0,14…+0,33 dB | −0,16…+0,01 dB | 0–3,53 % (lit d'ambiance) | −48,6…−26,3 dBFS |
| `cinematic_spatial_on` | 77 | **0** | 76 | −0,19…+0,84 dB | −0,43…+0,25 dB | 0–17,4 % | −240…−8,33 dBFS |
| `dreamscape_spatial_on` | 122 | **0** | 93 | −0,26…+0,81 dB | −0,47…+0,18 dB | 0,45–16,9 % | −19,9…−8,41 dBFS |

- **0 cue abandonné** (`cues_dropped = 0`) sur les 90 configurations ; `cues_rendered = cues_triggered` partout et `cues_triggered + cues_pending_end = cues_scheduled` partout (`cues_pending_end` = cues programmés dont l'échéance tombe après la fin du fichier, donc jamais déclenchés dans le run : 0 à 6 selon le matériau).
- Profils élus : `build_drop`/`break_resume`/`electronic_voice_bass`/`wide_stereo_electronic` → `ELECTRONIC_DENSE`, `cuts`/`electronic_dense` → `ELECTRONIC_VOCAL`, `rock` → `ROCK`, `calm`/`epic_orchestra`/`dynamic_orchestra`/`voice_choir` → `ORCHESTRAL`, `calm_piano` → `ACOUSTIC_CALM`, `melancholic_nocturne` → `MELANCHOLIC`, `wide_decay_stereo` → `AMBIENT`.
- À comparer avec v0.23 : [../v023/README.md](../v023/README.md) et [../../AB_COMPARISONS_V023.md](../../AB_COMPARISONS_V023.md).

## 3. Limites de ces mesures

- JVM **hors temps réel** (PCM 24 kHz pour l'A/B, 48 kHz pour le panneur, les mouvements et la performance) ; aucune mesure sur Pixel 6a / Android 16.
- True-peak **estimé** (interpolation de Hermite 4×) et non mesuré par un true-peak-mètre certifié.
- HRTF **paramétrique** (ILD/ITD/ombre de tête/filtre d'élévation étroits), pas une HRTF mesurée en chambre anéchoïque.
- Le substitut `electronic_voice_bass` est un **mélange synthétique** (battement électro + basse + nappe + lead « voix »), pas la chanson commerciale « I Really Want to Stay at Your House », dont les fichiers ne sont pas disponibles.
- Le banc `spatial_movements` mesure des sons de synthèse : un cas par mouvement (14 des 47 mouvements de `MovementLibraryV024`).
