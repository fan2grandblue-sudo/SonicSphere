# Audit V0.32 — récupération voix-first, stabilité DSP et protection spatiale intelligente

**Mission :** Sonic Sphere v0.32.0-alpha01 — *Voice-First Recovery, DSP Stability & Intelligent Spatial Protection*.
**Date :** 30 décembre 2026. **Branche :** `v0.32.0-alpha01`.
**Portée :** audit des étages V030 et V031 **avant** toute modification, causes mesurées de la régression vocale V031, architecture V032 réellement câblée, itérations de mise au point et correctifs retenus. Aucune écoute humaine, aucun Pixel 6a : toutes les mesures sont des mesures de banc JVM 48 kHz ou des relevés de code.

---

## 1. Ce que l'audit V030/V031 a établi

### 1.1 Chemins audio réels avant V032

| Élément | V030 | V031 |
|---|---|---|
| Directeur | `SmartSpatialDirectorV030` | `SmartSpatialDirectorV031` (copie + voix + gardes) |
| Étage | `MusicSpatialStageV030` | `MusicSpatialStageV031` |
| Unité binaurale | `SpatialUnit` (bed 0,25, pan 0,90, ITD 0,45 ms) | `BinauralExpansionUnitV031` (bed 0,06, pan 0,985, ITD 0,65 ms, ombre 3,5 kHz, air 4,2 kHz, distance −5,3 dB) |
| Garde-fou wet | aucun (trim de crête global `restTrim` sur le reste) | `wetTrim` global avec plancher 0,5 (−6,02 dB) |
| Tasseur de basses | aucun | plafond 0,88 FS, plancher 0,80 (−1,94 dB), relâche 120 ms |
| Gardien | `AudioQualityGuardianV030` | `AudioQualityGuardianV031` |
| Coordination des garde-fous | aucune | aucune (gardien, saturation et voix évalués séparément) |
| Limiteur moteur | look-ahead 0,97 FS | look-ahead 0,97 FS (inchangé) |

Les anciens fichiers V030 et V031 n'ont **pas** été modifiés. Tout le code V032 est dans de nouveaux fichiers.

### 1.2 Régression vocale V031 : mesures de référence

Banc V032 (16 matériaux × 3 modes, 8 s, 48 kHz, `V032Chain` = vrai chemin `SmartEngine → EngineCore → étage → limiteur`) ; les chiffres publiés en V031 sur le panneau 9 items sont donnés entre parenthèses pour mémoire.

| Indicateur (moyenne 16 items) | V030 | V031 | Écart V031 − V030 |
|---|---|---|---|
| Voix p05 DIRECTOR | −0,830 dB | −1,209 dB | −0,379 dB |
| Voix p05 CINEMATIC | −1,012 dB | −1,829 dB | −0,817 dB |
| Voix p05 DREAMSCAPE | −1,114 dB | −2,065 dB | −0,951 dB |
| Pas vocal max CINE | 2,42 dB | 3,19 dB | +0,77 dB |
| Δ bande voix min (étage, 180–1400 Hz) CINE | −0,192 dB | −0,968 dB | −0,78 dB |
| Garde-fou wet : réduction efficace moyenne CINE/DREAM | 0 | −2,26 / −2,63 dB | pire cas −6,02 dB |
| Tasseur de basses actif | 0 % | 17,3 % des blocs | — |
| Crête pré-limiteur moyenne CINE | 1,035 FS | 0,951 FS | −0,084 FS |
| GR limiteur moyenne CINE | 0,496 dB | 0,256 dB | −0,240 dB |
| Amplitude spatiale orbite CINE | 0,652 | 0,787 | +0,135 |

La V031 a donc **gagné l'immersion** (orbite, air, azimut, 20 gestes) mais **perdu en stabilité vocale** : voix p05 jusqu'à −2,07 dB en DREAMSCAPE, pas vocal max +0,77 dB, et un garde-fou wet qui retire en moyenne plus de 2 dB sur toute la couche wet.

### 1.3 Causes identifiées dans le code V031 (avec preuve mesurée)

1. **Profil binaural unique pour le porteur voix.** `BinauralExpansionUnitV031` applique le même profil au corps/voix (180–1400 Hz) et à l'aigu : gain proche jusqu'à ×1,389 (+2,85 dB), ombre de tête 15,5 kHz → 3,5 kHz, atténuation de distance `1/(1+0,85·d)` (−5,3 dB à d=1), filtre d'air 19 kHz → 4,2 kHz, élévation 0,55 et ITD jusqu'à 0,65 ms. Le niveau de la bande voix dépend donc de l'azimut, de la distance et de l'élévation : chaque geste module la voix. Mesure : Δ bande voix min à l'étage −0,968 dB en CINE, −1,080 dB en DREAM (V030 : −0,192 / −0,253 dB).
2. **Garde-fou wet global.** `wetTrim` V031 réduit l'ensemble du wet (orbite + largeur + air + réverbération) avec un plancher 0,5 et diminue le wet par pas de bloc ; il agit 27 à 32 % des ticks, avec une réduction efficace moyenne de −2,26 dB (DIRECTOR, CINEMATIC) à −2,63 dB (DREAMSCAPE) et un pire cas de −6,02 dB. La composante orbit qui porte la voix est réduite avec le reste.
3. **Tasseur de basses non sélectif.** Le tasseur V031 agit sur tout bloc dont le pic de la bande basse dépasse 0,88 FS, sans distinguer un transitoire d'un grave tenu : actif 17,3 % des blocs sur le banc, jusqu'à 99,7 % (`brickwall_pop`), 68,3 % (`powerful_bass`), 13,3 % (`hot_bass_voice`). Le tassement module le niveau des basses et, par le rider RMS, le niveau du reste.
4. **Aucune protection de crête avant le limiteur.** En V031, la crête pré-limiteur atteint 1,762 FS (moyenne 0,918 / 0,951 / 0,948 FS) et le limiteur doit prendre jusqu'à 5,18 dB (moyenne max 1,17 / 1,27 / 1,26 dB). En V030, la crête pré-limiteur atteint 2,03 FS et la GR max 6,42 dB. Le limiteur n'est donc pas un dernier recours mais le principal correcteur de crêtes.
5. **Garde-fous non coordonnés.** Gardien, garde-fou de saturation et protection voix peuvent corriger en même temps ; rien n'empêche deux actions simultanées sur le même problème (pas de propriétaire unique, pas de journal de délégation).

---

## 2. Architecture V032 réellement câblée

### 2.1 Nouveaux fichiers (aucun ancien fichier V0xx modifié)

| Fichier | Rôle |
|---|---|
| `app/src/main/java/com/sonicsphere/core/stage/MusicSpatialStageV032.kt` | Étage audio : split LR4 180 Hz / HP4 1,4 kHz, analyse voix, unités V032, garde-fou wet ciblé, trim/makeup lents, rider RMS, protecteur de crête du bus reste, télémétrie. 0 allocation, 0 verrou dans `process`. |
| `.../stage/SpatialEngineV032.kt` | `BinauralExpansionUnitV032` : profil porteur voix (mid) + profil ouvert (high/air), ITD adaptatif, power matching borné. |
| `.../stage/SmartSpatialDirectorV032.kt` | Copie de V031 (20 gestes, 3 modes, intelligence V030, SSSCORE2) + `ProtectionCoordinatorV032`, champs de coordination. |
| `.../stage/AudioQualityGuardianV032.kt` | `StageTelemetryV032`, `GuardianReportV032`, `AudioQualityGuardianV032` (sécurité technique seule). |
| `.../stage/VoiceFirstProtectionV032.kt` | `VoiceReportV032`, `VoiceFirstProtectionV032` (surveillance de la bande voix, hiérarchie). |
| `.../stage/SaturationGuardV032.kt` | `SaturationReportV032`, `SaturationGuardV032` (surveillance crêtes/GR/bandes). |
| `.../stage/ProtectionCoordinatorV032.kt` | Propriétaire unique par tick, actions déléguées (`deferred`), priorité documentée. |

### 2.2 Câblage

- `EngineHub` : `SmartEngine(..., enableSpatialV031 = false, enableSpatialV032 = true)` ; lit `spatialDirectiveV032` / `spatialTelemetryV032`, charge/efface le score V032, appelle `engine.setMusicSpatialV032(...)` et publie `smart.spatialTelemetryV032 = engine.musicSpatialTelemetryV032()`.
- `SmartEngine` : nouveaux membres `enableSpatialV032`, `spatialSystemV032`, `spatialTelemetryV032`, `spatialDirectiveV032`, `loadSpatialScoreV032`, `clearSpatialScoreV032` ; `update` appelle `spatialSystemV032.update(...)` quand `enableSpatialV032` est vrai ; `reset` et l'arrêt d'analyse réinitialisent aussi V032.
- `EngineCore` : `musicStageV032`, `setMusicSpatialV032`, accesseurs légers par bloc (`musicSpatialV032LastPreLimiterPeak`, `...LastWetGuardDb`, `...LastBassGuardGain`), `musicSpatialTelemetryV032()` ; dans le rendu : `if (d32 != null) musicStageV032.process(...) else if (d31 != null) ...` ; `limiter.predictiveAttack` inclut `musicSpatialV032Pending != null` ; `reset`/`clear` incluent l'étage V032.
- `app/build.gradle.kts` : `versionCode = 39`, `versionName = "0.32.0-alpha01"`.

### 2.3 Chaîne de traitement V032 (ordre réel)

```
SRC → LR4 180 Hz (scène = 2 HP, bas = 2 LP, somme plate)
    → split aigu HP4 1,4 kHz
    → analyse voix (part d'énergie 180–1400 Hz + ancrage conservateur du directeur → voiceSafe)
    → unités binaurales V032 : mid (porteur voix) + high (ouvert) + air (ouvert), largeur, réverbération
    → somme dry + wet ; dry FIXE = sqrt(1 − wetEff)
    → garde-fou wet ciblé (texture → high → mid voix) si pic du bloc > 1,06 FS
    → trim de crête lent du reste (plafond 0,86, plancher 0,55) + makeup lent (≤ 1,05)
    → rider RMS exact résolu sur le low NON tassé (0,86–1,03)
    → protecteur de crête look-ahead du bus reste (0,84 FS, 32 échantillons, relâche 30 ms)
    → sortie flottante propre, AUCUN clamp dans l'étage
    → limiteur look-ahead du moteur (0,97 FS) : dernier recours
Bus basses : lowOut = LP4(180) + (bassF−1)·LP2(100), bassF ≤ 1 (coupure seule), tassement transitoire sélectif 0,88 / 0,82.
```

---

## 3. Itérations de mise au point (bugs réels trouvés et corrigés)

Ces points sont consignés parce qu'ils ont chacun produit une régression mesurée avant correction ; ils ne sont pas dans le code final.

| # | Itération | Symptôme mesuré | Cause | Correction retenue |
|---|---|---|---|---|
| 1 | Budget wet V032 initial | Dry écrasé (~0,1), voix et crêtes dégradées | `wetEff` additionnait `appOrbitMid² + appOrbitHigh²` : les bandes mid et high sont complémentaires, l'orbite était comptée deux fois | Budget V031 `orbit² + wide² + air²`, corrigé de la réduction de poids du porteur voix (`MID_POWER_SHARE = 0,50`), borné à 1 |
| 2 | Dry « power-complementary » | Crêtes pires quand le garde-fou baissait le wet | Le dry était recalculé `sqrt(1 − wetAppliqué)` : baisser le wet faisait monter le dry d'autant, annulant l'effet du garde-fou | Dry **fixe** `sqrt(1 − wetEff)` avant garde-fou ; le garde-fou ne baisse que le wet |
| 3 | Garde-fou duckant l'orbite | Voix moins stable qu'avec le garde-fou ciblé | Réduire l'orbite retire la voix avec le wet | Texture d'abord (0,85 → 0,72 → 0,62 → 0,55), puis high 0,90, puis mid voix 0,88 ; déclencheur 1,06 ; n'agit que si ça baisse le pic |
| 4 | Relâche du protecteur de crête reste | Relâche de 0,117 ms au lieu de 30 ms | Coefficient calculé avec le nombre d'échantillons `n` au lieu de la période d'échantillonnage | `kRelLim = 1 − exp(−1 / (sampleRate · 0,030))`, appliqué par échantillon |
| 5 | Seuils du protecteur et du tasseur | Protecteur actif sur des blocs tenus chauds ; tasseur actif sur masters brickwall | Plafond reste 0,88 ; tasseur sans critère de transitoire | Protecteur reste à 0,84 FS ; tasseur à 0,88 FS / plancher 0,82 / critère de crête > 2,2 sur RMS lente 0,30 s / relâche 20 ms |
| 6 | Performance de l'étage | Chaîne V032 à 4,6× temps réel contre 23× pour V031 ; étape seule 1,5 s pour 8 s de audio | `process` monolithique dépassait la limite HotSpot des « huge methods » (8 000 octets) : jamais compilé par le JIT (vérifié avec `-XX:+PrintCompilation`, aucun `MusicSpatialStageV032::process` compilé, contrairement à V031) | Découpage en 4 méthodes chaudes (`splitAndMeasure`, `chooseWetGuardLevel`, `applyRestPeakLimiter`, `renderAndMeasure`) ; **sorties identiques** (0 différence hors colonnes de temps sur les 144 rendus, CSV distorsion identique) ; étape 85× temps réel, chaîne 20,6 / 21,1 / 24,4× |

---

## 4. Correspondance cause → correctif V032

| Cause V031 | Correctif V032 | Preuve mesurée (moyenne 16 items) |
|---|---|---|
| Profil binaural unique | Profil porteur voix dédié : gain proche plafonné 1,18, ombre 17 → 9 kHz, aucune atténuation distance/air sur le mid, power matching borné 0,82–1,22, ITD 0,45 ms × (1 − 0,35·voiceSafe), lissage 32–48 ms | Voix p05 CINE −1,829 → −1,115 dB ; DREAM −2,065 → −1,096 dB |
| Garde-fou wet global | Garde-fou ciblé hiérarchique texture → high → mid voix, plancher texture 0,55, déclencheur 1,06, attaque 10 ms, relâche 180 ms | Réduction efficace −2,257 → −0,577 dB (CINE) ; pire cas −6,02 → −2,13 dB ; voix/high jamais touchés sur le banc |
| Tasseur non sélectif | Tasseur sélectif transitoires (crête > 2,2 × RMS lente) borné 0,82 ; rider RMS résolu sur le low non tassé | Actif 17,3 % → 7,6 % des blocs ; Δ sub CINE −0,502 (V030) / −0,414 (V032) |
| Crêtes avant limiteur | Protecteur look-ahead du bus reste 0,84 FS (32 échantillons, 30 ms, gain stéréo partagé, basses intactes) + garde-fou wet ciblé | Crête pré-limiteur moyenne CINE 0,951 → 0,907 FS, max global 1,762 → 1,703 FS ; GR max moyenne 1,27 → 1,04 dB |
| Garde-fous non coordonnés | `ProtectionCoordinatorV032` : propriétaire unique par tick, `deferred` | 0 double correction ; gardien = technique seul, saturation = étage, voix = portée par l'étage |

---

## 5. Ce que la V032 ne corrige pas entièrement (mesuré)

- **DIRECTOR reste 0,18 dB sous V030** en voix p05 (−1,011 vs −0,830 dB) : dans ce mode, V031 n'avait perdu que 0,38 dB, et le profil porteur voix V032 ne compense pas totalement.
- **Matériaux chauds ou voix seule** restent sous V030 en CINE : `voice_only` −0,65 (V030 +0,04), `compressed_mix` −5,98 (−5,31), `hot_bass_voice` −0,63 (+0,02), `bass_drop_voice` −0,36 (+0,03), `brickwall_pop` −2,26 (−1,94). Tous sont très au-dessus de V031.
- **GR moyenne du limiteur légèrement supérieure à V031** (+0,041 / +0,077 / +0,072 dB en DIR/CINE/DREAM) : le garde-fou wet étant beaucoup plus léger, une petite partie du travail de crête revient au limiteur, tout en restant sous V030 (−0,16 / −0,16 / −0,15 dB).
- **Masters saturés** (`compressed_mix`) : le protecteur du bus reste agit 99,2 % des blocs (DREAMSCAPE) et le limiteur garde une GR moyenne jusqu'à 3,27 dB (max 4,89 dB).
- **Non testés** : écoute humaine, Pixel 6a / Android 16, UI, lint, YouTube/Musicolet, morceaux commerciaux. Voir [LIMITS_V032.md](LIMITS_V032.md).
