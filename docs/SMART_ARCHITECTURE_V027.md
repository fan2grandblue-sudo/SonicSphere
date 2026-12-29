# Architecture SMART v0.27 — moteurs existants pilotés par un directeur spatial

**Date :** 29 décembre 2026 (UTC) · **Branche :** `v0.27.0-alpha01` · Voir aussi [AUDIT_V027.md](AUDIT_V027.md) · [SPATIAL_ENGINE_COMPARISON_V027.md](SPATIAL_ENGINE_COMPARISON_V027.md).

## 1. Principe

SMART n'est plus un moteur parallèle : c'est un **directeur** qui pilote les moteurs spatiaux déjà présents dans l'application sur **toute la musique hors basses**, dans un **seul étage** audio (étape 2b d'`EngineCore`, avant les étages espace/stéréo/dynamique/maître et le limiteur 0,97 inchangé).

```
Musique (PCM stéréo)
  └─ EngineCore.process()  étape 2b : MusicSpatialStageV027 (0 allocation, en place)
       1. Split  basses  : low = entrée − scène      (HP8 180 Hz, LR4)  → voie de basses séparée
       2. Split  scène   : mid (corps/voix, 180–1400 Hz+) et high (HP4 1,4 kHz)
       3. Moteurs existants :
            SpatialUnit  « orbite » : mid à l'azimut corps (HRTF 0,60) + high à l'azimut aigu (HRTF 0,72)
                                       (ILD equal-power, ITD ≤ 0,45 ms, ombre de tête 18→6 kHz, distance + air)
            ImmersiveUnit « largeur » : largeur, air, réflexions sur la scène
            ReverbUnit    « wet »     : réverbération sans basses (dB relatif à l'envoi)
       4. Mixage de la couche spatiale : rest = dry·scène + orbitMix·orbite + wideMix·largeur + wet
            dry = 1 − orbitMix − wideMix (≤ 0 : sec résiduel), remplacement progressif du sec
       5. Compensation (couche spatiale SEULE) :
            rider RMS  : compare RMS(entrée HP8) à RMS(rest) → gain 0,75–1,30 (τ 0,5 s)
            peak trim  : bisection → plus grand gain spatial g tel que |low| + g·|rest| ≤ 0,985
                         (plancher REST_MIN_TRIM = 0,35 ; garde dure 0,998 seulement si lowPeak < 0,978)
       6. Sortie : lowOut (Bass Intelligence, coupure seule ≤ 1,2 dB) + g·rest
       7. Télémétrie lissée → AudioQualityGuardianV027 (veto 650 ms, soft → neutre 450 ms, trim largeur)
  └─ … suite d'EngineCore inchangée (espace, stéréo, dynamique, maître, limiteur 0,97)
```

- **Aucun son ajouté** : la matière première est la musique elle-même. La bibliothèque 59 sons / 20 moteurs, les textures et événements v0.23–v0.24 restent dans le code, **déconnectés du chemin SMART** depuis v0.25.
- **Passthrough bit-exact** : directive absente, hors ligne ou neutre → les échantillons ne sont pas touchés (test `V027StageTest`).
- **Un seul étage** : `setMusicSpatialV027` a priorité sur v0.26 et v0.25 ; en production `SmartEngine(enableSpatialV027 = true)` (v0.26/v0.25 conservés, désactivés dans l'application, leurs tests restent verts).

## 2. Directeur (`SmartSpatialDirectorV027` + `SmartSpatialSystemV027`)

Entrées : analyse musicale v0.24/v0.26 (profil, `moment` CALM / BUILD / DROP / BREAK / CHORUS / INSTRUMENTAL, énergie, densité, voix protégée, largeur source), Focus Engine (niveaux 1–2), Bass Intelligence.

| Identité | Orbite (`orbitMix`) | Largeur (`wideMix`) | Azimut corps / aigu | Distance / élévation | Réverb | Mouvement |
|---|---|---|---|---|---|---|
| **DIRECTOR** | 0,42–0,50 | 0,42–0,58 | 0 / 0 (statique) | 0,24–0,30 / 0 | −24,9…−11,9 dB (selon pièce) | aucun |
| **CINEMATIC** | 0,43–0,82 (calme 0,43) | 0,42–0,82 | 0,08–0,28 / 0,15–0,64 (×0,60 voix) | 0,37–0,60 / 0,07–0,10 | −14,8…−9,3 dB | balancement latéral 0,045 Hz (~22 s) + respiration 0,040 Hz + transitions par moment |
| **DREAMSCAPE** | 0,47–0,88 | 0,38–0,62 | **0,24–0,80 / 0,11–0,95** (voix ×0,58 / ×0,85) | 0,37–0,55 / 0,16 | −30,1…−8,6 dB | orbite organique 0,085 Hz (0,72/0,28), 2ᵉ trajectoire aigu (ratio doré), profondeur/élévation |

- **Confiance** : gate lié à la confiance d'analyse ; confiance faible → scène réduite, jamais inventée.
- **Voix** : protection = mobilité modérée (×0,58 corps, ×0,85 aigu), pas verrouillage (voir [VOICE_SPATIALIZATION_V027.md](VOICE_SPATIALIZATION_V027.md)).
- **Basses** : `bassTrimDb` ≤ 0 (Bass Intelligence), jamais liées à la position de la voix (voir [BASS_PROCESSING_V027.md](BASS_PROCESSING_V027.md)).

## 3. Gardien (`AudioQualityGuardianV027`)

Télémétrie : entrée (RMS, crête, side %, corrélation) vs sortie réelle ; références lissées. Voir [AUDIO_QUALITY_V027.md](AUDIO_QUALITY_V027.md).
- **Vetos durs** (→ neutre 650 ms) : non fini, clipping `outPeak > 0,999 && outPeak > inPeak + 0,002`, true-peak estimé > +1,5 dBTP, side > `max(40 %, src+12)`, corrélation < `min(−0,10, src−0,25)`, dérive d'équilibre > 6,5 dB (si |az| ≤ 0,12), ΔRMS > 1,8 dB, Δ basses > 1,8 dB, Δ corps > 2,8 dB, saut > 1,8.
- **Drapeaux souples** (3 ticks → neutre 450 ms) : dérive > 4,0 dB, side > `max(22 %, src+6)`, corr. < `min(0,15, src−0,12)`, pics signalés par l'étage.
- **Largeur seule** → réduction adaptative du trim (jamais neutre).

## 4. Fichiers

| Fichier | Rôle |
|---|---|
| `core/stage/MusicSpatialStageV027.kt` | Étages DSP, split HP8/HP4, pilotage `SpatialUnit`/`ImmersiveUnit`/`ReverbUnit`, rider, bisection de crête, télémétrie |
| `core/stage/SmartSpatialDirectorV027.kt` | `SpatialDirectiveV027`, directeur 3 identités, `SmartSpatialSystemV027` |
| `core/stage/AudioQualityGuardianV027.kt` | `StageTelemetryV027`, gardien (veto/neutre/trim) |
| `core/engine/EngineCore.kt` | `setMusicSpatialV027`, `musicSpatialV027Active`, `musicSpatialTelemetryV027`, étape 2b |
| `core/smart/SmartEngine.kt` | `enableSpatialV027`, `spatialSystemV027`, `spatialDirectiveV027`, `spatialTelemetryV027` |
| `service/EngineHub.kt` | Alimentation de l'étage, diagnostics v027 (`v027*`), statut demandé → accepté → appliqué |
| `core/atmosphere/AtmosphereDiagnostics.kt` | Champs `v027*` |
| `ui/SmartImmersivePanel.kt`, `ui/PlasmaScreen.kt` | Affichage : état, moteurs pilotés, demandé → appliqué, protection voix, écart corps, export JSON |
| `V027StageTest.kt` (6), `V027AbComparisonTest.kt` (1), `V027BenchQcTest.kt` (8) | Tests |

## 5. Valeurs de traitement importantes

| Paramètre | Valeur |
|---|---|
| Split basses / scène | `BASS_SPLIT_HZ = 180` (HP8 / LP8), `HIGH_SPLIT_HZ = 1400` (HP4) |
| Moteur spatial | `AZ_TO_RAD = π/2`, `STEREO_KEEP_MID/HIGH = 0,90`, `HRTF_MID = 0,60`, `HRTF_HIGH = 0,72`, `ITD_MAX_MS = 0,45` |
| Réverb (wet demandé) | `REVERB_UNIT_DIRECTOR_DB = 0,9` · `CINE = 2,6` · `DREAM = 2,9` ajoutés au `reverbDb` (borné −60…−6 dB) |
| Sec | `dryG = (1 − orbitMix − wideMix).coerceAtLeast(0)` |
| Rider RMS | `RMS_MIN_GAIN = 0,75`, `RMS_MAX_GAIN = 1,30`, `RMS_TAU_S = 0,50` |
| Peak trim | `OUT_CEILING = 0,985`, `REST_MIN_TRIM = 0,35`, `HARD_CEILING = 0,998` (si `lowPeak < 0,978`), `PEAK_EXCESS_GUARD = 1,60` |
| Lissages | `PARAM_TAU_S = 0,15`, `STAT_TAU_S = 0,35`, `DRIFT_TAU_S = 1,5`, `DRIFT_AZ_WINDOW = 0,12` |
| Sortie | `lowOut = low · bassGain` + `rest · g` ; 0 allocation ; `SNAP_SIZE = 256` |

## 6. Ordre exact dans `EngineCore`

1. étages utilisateur (spatial, immersif, réverb, etc. de la chaîne « mode ») → 2. **2b `MusicSpatialStageV027`** → 3. espace → 4. stéréo → 5. dynamique → 6. maître → limiteur 0,97. Un seul passage spatial SMART ; pas d'autre moteur concurrent.
