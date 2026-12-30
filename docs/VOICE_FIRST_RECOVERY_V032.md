# Voice-First Recovery V0.32 — restaurer la stabilité vocale

**Hiérarchie appliquée :** 1. voix → 2. basses → 3. reste du mix → 4. effets spatiaux wet.
**Aucune revendication de séparation de sources** : le « porteur voix » est la bande 180–1400 Hz (corps) et la bande 300–3400 Hz (mesure voix) ; la confiance voix est une heuristique de niveau, pas une détection de source.

## 1. Le problème

En V031, la voix p05 moyenne (banc 16 items) était de −1,209 / −1,829 / −2,065 dB (DIRECTOR / CINEMATIC / DREAMSCAPE) contre −0,830 / −1,012 / −1,114 dB en V030, avec un pas vocal max de 3,19 dB en CINE (V030 2,42 dB) et une modulation de la bande voix à l'étage jusqu'à −0,97 / −1,08 dB (min). Causes : profil binaural unique appliquant distance/air/élévation/ombre forte au corps, garde-fou wet global, réduction du wet médian non contrôlée.

## 2. Mécanismes V032

### 2.1 Profil porteur voix (`BinauralExpansionUnitV032`, `voiceCarrier = true`)

| Paramètre | V031 (corps) | V032 mid 180–1400 Hz |
|---|---|---|
| Pan / bed | 0,985 / 0,06 | 0,985 / 0,06 (même excursion latérale) |
| Gain oreille proche | jusqu'à ×1,389 (+2,85 dB) | plafonné ×1,18 (+1,43 dB) |
| Ombre de tête (oreille opposée) | 15,5 kHz → 3,5 kHz | 17 kHz → 9 kHz (quasi plate sur 180–1400 Hz) |
| Atténuation de distance | `1/(1 + 0,85·d)` jusqu'à −5,3 dB | **aucune** sur le mid (`distGain = 1`) |
| Filtre d'air | 19 kHz → 4,2 kHz selon distance | **aucun** sur le mid |
| Élévation | 0,55 | 0,40 |
| ITD max | 0,65 ms | 0,45 ms × (1 − 0,35·voiceSafe) |
| Power matching | absent | toujours actif, gain borné 0,82–1,22, τ 45 ms |
| Lissage paramètres | 22 ms | 32–48 ms quand la voix est présente |

Le power matching mesure la puissance d'entrée du mid et la puissance de sortie de l'unité (pan + ITD + ombre) et compense **uniquement** la perte due aux filtres de l'unité : il ne dépasse jamais +1,22 et ne touche ni le dry ni le bus basses.

### 2.2 Profil ouvert high/air (`voiceCarrier = false`)

- ITD 0,65 ms × (1 − 0,20·voiceSafe), lissage 22 ms, ombre 15,5 → 3,5 kHz (V031 conservé).
- Distance/air : atténuation réduite jusqu'à 35 % quand `voiceSafe` monte.
- Power matching : poids 0,25 + 0,60 · voiceSafe (25 % sans voix → 85 % avec voix), borné 0,82–1,22.
- La couche high garde son poids d'orbite V031 ; seule la couche mid est réduite par `midWetScale`.

### 2.3 Confiance voix et poids wet médian

- `voiceSafe` (0..1) : cible = 0,65 si le directeur demande la protection voix (`protectVoice`), sinon part de l'énergie d'entrée en 180–1400 Hz au-delà de 10 % (0,75 max) ; attaque τ 60 ms, relâche τ 300 ms ; lissée.
- `midWetScale = 1 − 0,30 · voiceSafe` : le poids wet de l'orbite mid passe de 1,0 à 0,70 au maximum, ce qui rend un peu de noyau sec sur la voix.
- Le budget wet reste `orbit² + wide² + air²` (bandes mid et high comptées une seule fois), corrigé de la baisse de puissance de la part mid (`MID_POWER_SHARE = 0,50`), ce qui augmente légèrement le dry (`dry = sqrt(1 − wetEff)`), dry **fixe** ensuite.

### 2.4 Hiérarchie en cas de crête

Le garde-fou wet ne touche la couche voix (plancher 0,88) qu'après la texture (plancher 0,55) et la couche high (plancher 0,90), et seulement si cela baisse le pic du bloc. Sur les 144 rendus du banc, **les trims high et voix n'ont jamais été déclenchés** (`wet_high_min = wet_voice_min = 1,000`), seule la texture a été réduite.

## 3. Résultats mesurés (banc 16 items × 3 modes, 8 s, JVM 48 kHz)

| Indicateur | V030 | V031 | V032 | V032 − V031 | V032 − V030 |
|---|---|---|---|---|---|
| Voix p05 DIRECTOR | −0,830 | −1,209 | **−1,011** | +0,199 dB | −0,181 dB |
| Voix p05 CINEMATIC | −1,012 | −1,829 | **−1,115** | +0,714 dB | −0,103 dB |
| Voix p05 DREAMSCAPE | −1,114 | −2,065 | **−1,096** | +0,969 dB | +0,018 dB |
| Pas vocal max DIR / CINE / DREAM | 1,82 / 2,42 / 2,77 | 1,96 / 3,19 / 3,61 | **1,86 / 2,74 / 3,11** | −0,10 / −0,45 / −0,50 dB | +0,04 / +0,32 / +0,33 dB |
| Δ bande voix moyenne (180–1400, étage) DIR / CINE / DREAM | +0,354 / +0,425 / +0,446 | +0,001 / +0,024 / +0,151 | **+0,094 / +0,247 / +0,361** | +0,09 / +0,22 / +0,21 dB | −0,26 / −0,18 / −0,09 dB |
| Δ bande voix min (étage) DIR / CINE / DREAM | −0,118 / −0,192 / −0,253 | −0,487 / −0,968 / −1,080 | **−0,371 / −0,421 / −0,432** | +0,12 / +0,55 / +0,65 dB | −0,25 / −0,23 / −0,18 dB |
| Δ bande voix brute 300–3400 Hz (moyenne) DIR / CINE / DREAM | +0,000 | +0,000 | **+0,228 / +0,495 / +0,659** | +0,23 / +0,50 / +0,66 dB | +0,23 / +0,50 / +0,66 dB |
| Dry moyen DIR / CINE / DREAM | 0,786 / 0,698 / 0,611 | 0,733 / 0,439 / 0,448 | **0,769 / 0,541 / 0,546** | +0,036 / +0,102 / +0,098 | −0,017 / −0,157 / −0,065 |
| Confiance voix moyenne (16 items) | — | — | 0,587 | — | — |
| `midWetScale` moyen | — | — | 0,824 | — | — |

Lecture : la récupération est nette contre V031 dans les trois modes (+0,20 / +0,71 / +0,97 dB sur la voix p05). Contre V030, DREAMSCAPE est restauré (+0,02 dB), CINEMATIC reste à 0,10 dB et DIRECTOR à 0,18 dB.

## 4. Matériaux restant sous V030 en voix p05 (CINEMATIC)

| Matériau | V030 | V031 | V032 | Écart V032 − V030 |
|---|---|---|---|---|
| `voice_only` | +0,04 | −1,28 | −0,65 | −0,69 |
| `compressed_mix` | −5,31 | −6,26 | −5,98 | −0,67 |
| `hot_bass_voice` | +0,02 | −2,48 | −0,63 | −0,65 |
| `bass_drop_voice` | +0,03 | −1,23 | −0,36 | −0,39 |
| `brickwall_pop` | −1,94 | −3,18 | −2,26 | −0,32 |
| `fast_percussion` | +0,32 | −0,59 | +0,11 | −0,21 |
| `melancholic_nocturne` | −0,74 | −0,90 | −0,85 | −0,11 |
| `wide_stereo_electronic` | −1,53 | −2,52 | −1,63 | −0,10 |
| `calm_piano` | −0,19 | −0,55 | −0,26 | −0,07 |

Matériaux **au-dessus** de V030 en CINE : `electronic_dense` +0,50, `instrumental_groove` +0,38, `dynamic_pop` +0,32, `structured_track` +0,23, `calm_pad` +0,12, `sudden_transitions` +0,04, `powerful_bass` −0,02.

En DIRECTOR, les 5 plus gros reculs vs V030 sont `compressed_mix` −0,63, `wide_stereo_electronic` −0,50, `hot_bass_voice` −0,46, `bass_drop_voice` −0,36, `brickwall_pop` −0,26. En DREAMSCAPE : `voice_only` −0,55, `bass_drop_voice` −0,40, `compressed_mix` −0,39, `hot_bass_voice` −0,15, `fast_percussion` −0,09.

## 5. Limites

- La « voix » est une bande (180–1400 Hz / 300–3400 Hz) plus l'ancrage du directeur : un instrument dans cette bande est traité comme la voix (conservateur), et une voix hors bande ne serait pas suivie.
- Le power matching est borné (0,82–1,22) : il compense la perte des filtres de l'unité, pas les creux de la source.
- `voice_only` (source mono sans musique) reste 0,69 dB sous V030 en CINE : le profil conservateur ne restitue pas tout le niveau V030 sur ce cas.
- Aucune écoute humaine : ces gains sont des mesures de niveau, pas une preuve de qualité perçue.
