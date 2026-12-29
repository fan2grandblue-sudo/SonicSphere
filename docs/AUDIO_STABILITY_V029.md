# Stabilité audio et Reverb Room — v0.29

**Portée :** étage `MusicSpatialStageV029`, gardien `AudioQualityGuardianV029`, directeur `SmartSpatialDirectorV029` (réverbération). **Aucune écoute humaine.** Mesures JVM 48 kHz, blocs de 256 échantillons, ticks de 64 ms, pré-roll 1 s.

## 1. Mécanismes fautifs en v0.28 (rappel)

Quatre causes, détaillées dans [AUDIT_V029.md](AUDIT_V029.md) : (A) trim de crête global `outTrim` réagissant à chaque kick et appliqué à tout le mix, bisection de plafond sautée sur les masters chauds ; (B) gardien qui **veto → neutre 450 ms** (+ réverb à −60 dB) ; (C) contrôle de clip absolu sur la sortie d'étage ; (D) `ReverbUnit` réinitialisée quand ses paramètres changeaient en pleine musique et wet coupé en ~150 ms au neutre. Les basses n'étaient pas boostées : elles déclenchaient (A) et (C).

## 2. Ce qui change

| Mécanisme | v0.28 | v0.29 |
|---|---|---|
| Plafond de crête | trim global `outTrim` + bisection (sautée si `lowPeak ≥ 0,978`) + plafond dur 0,998 | **aucun** dans l'étage : sortie flottante → limiteur look-ahead `EngineCore` 0,97 |
| Anti-clip de la scène | trim global (touche basses + voix) | **`restTrim`** sur la couche spatiale seule (après auto-level RMS), plafond 1,12, plage 0,40–1, attaque τ 10 ms, relâche τ 400 ms ; **basses jamais touchées** |
| Rider RMS | 0,65–1,45, τ 0,25 s | 0,80–1,30, τ 0,40 s (plus lent) |
| Auto-level | `restMakeup` 0,3–3,0, τ 0,12 s | idem, appliqué **avant** `restTrim` |
| Gardien | veto dur → neutre 450 ms ; 3 souples → neutre ; clip absolu | **`trimTarget` 0,45–1,0** progressif par drapeaux (.74/.88, .76/.90, .74/.86, .74/.86, .92, .86) ; urgence seulement si non-fini ou crête > 2,5 FS |
| Neutre en lecture | dès qu'un drapeau tombe | **jamais** tant que la directive est active |
| Réverb. : params | appliqués à chaque tick | appliqués **uniquement depuis le silence** |
| Réverb. : pause | wet → −60 dB en ~150 ms | **wet tenu** (`revWetGain ≥ REV_TAIL_FLOOR`) tant qu'il n'y a ni entrée ni demande → décroissance naturelle |
| Réverb. : reset | immédiat au neutre | seulement si `!revRequested && tailRms < REV_RESET_RMS` (queue éteinte) |

## 3. Tests ciblés (JVM)

| Test | Ce qu'il vérifie | Résultat |
|---|---|---|
| `V029StageTest.inactiveDirectiveIsBitExactPassthrough` | passthrough bit-exact, 0 son ajouté à l'arrêt | ✅ |
| `V029StageTest.noInternalClampOnHotMaster` | pas de plafond interne : la sortie d'étage dépasse 1,0 (jusqu'à ~1,05 en test) sur master chaud sans écrêtage interne | ✅ |
| `V029StageTest.neutralTransitionIsContinuousAndLeavesBassUntouched` | transition vers neutre sans saut (continuité), basses inchangées | ✅ |
| `V029StageTest.reverbTailIsPreservedOnPauseAndDecaysNaturally` | pause 2 s : wet tenu, queue −33 / −38 / −50 / −72 dBFS (4 fenêtres), pas de coupure | ✅ |
| `V029StageTest.reverbRoomResetsOnlyAfterTailIsGone` | reset à −120 dB seulement après extinction (17 s), pas avant | ✅ |
| `V029StageTest.styleChangeDuringPlaybackIsContinuous` | changement de style en lecture : pas de discontinuité | ✅ |
| `V029StageTest.voiceIsNotDuckedByBassAndRiderStaysBounded` | voix non écrasée par un kick fort, rider borné | ✅ |
| `V029StageTest.stereoImageIsKeptAndWidenedNotCollapsed` | image stéréo conservée et élargie : corr 0,581 → 0,216, side 10,5 → 19,7 % | ✅ |
| `V029StageTest.extremeInputStaysFinite` | entrées extrêmes : sortie finie | ✅ |
| `V029StabilityTest.beforeAfterStabilityOnStressAndRealItems` | 11 matériaux × v028/v029, 8 familles de défauts (voir ci-dessous) + WAV | ✅ |
| `V029StabilityTest.reverbTailAfterPauseBeforeAfter` | queue avant/après (WAV) | ✅ |
| `V029BenchQcTest.stabilityEvidenceMeetsStabilityContract` | relit `stability_v029.csv` et applique les seuils | ✅ |
| `V029BenchQcTest.reverbTailEvidenceShowsNaturalDecay` | relit `tail_v029.csv` | ✅ |

> Note d'implémentation : lors de la première passe, le canal droit recevait par erreur `l[i]` au lieu de `r[i]` (sortie mono, corr 0,997–1,000) ; détecté par contrôle des WAV (`side ≈ 0,1 %`), corrigé, et un test dédié `stereoImageIsKeptAndWidenedNotCollapsed` a été ajouté. Toutes les mesures publiées ici sont celles d'après correction.

**Familles de défauts couvertes par `V029StabilityTest`** : coupures/silences (plus long zero-run hors 50 ms d'attaque, seuil 1 ms), discontinuités de gain (saut max du gain voix Δ, saut max RMS), changements brusques de traitement (pas du gain appliqué, ticks neutres), oscillations (oscillations voix/min, pas max), conflits de couches (corrélation voix/basses, Δ sub/corps/voix/RMS), queue de réverbération coupée (`rev_dropouts`, `rev_min_db`), perte de voix (p05 de la voix), dégradation dynamique (Δ plage dynamique, réduction du limiteur). Les matériaux : 5 signaux de stress (`hot_bass_voice`, `brickwall_pop`, `bass_drop_voice`, `dynamic_pop`, `structured_track` 36 s) + 6 extraits réels (`electronic_dense`, `wide_stereo_electronic`, `melancholic_nocturne`, `dynamic_orchestra`, `calm_piano`, `dynamic_orchestra` variante) — voir `V029TestSupport.kt`.

## 4. Résultats avant/après — panneau stabilité (styles mixtes)

Source : `docs/measurements/v029/stability_v029.csv` (22 lignes : 11 matériaux × 2 versions). Chaque matériau est rendu avec le style indiqué dans son nom (`_director`, `_cinematic`, `_dreamscape`).

### 4.1 Indicateurs de protection

| Matériau | Version | Neutre % | Veto % | Trim % | Coupures rév. | Réverb. min–max dB | Limiteur GR max dB | ΔRMS dB | Δsub dB | Voix p05 dB | Pas voix dB | Osc. voix/min | Corr voix/basses | Δ dyn. dB |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| hot_bass_voice_director | v028 | 1,06 | 0,00 | 0 | 0 | −14,6…−13,7 | 0,24 | −0,39 | −0,76 | +0,40 | 1,10 | 55 | −0,27 | −0,71 |
| | **v029** | 0,53 | 0,00 | 0 | 0 | −16,0…−15,5 | 1,38 | −0,51 | −0,86 | +0,22 | 1,04 | 35 | −0,43 | −0,61 |
| hot_bass_voice_cinematic | v028 | 1,06 | 0,00 | 0 | 0 | −13,3…−8,2 | 0,24 | −0,41 | −0,77 | +0,21 | 2,03 | 165 | −0,45 | −0,93 |
| | **v029** | 0,53 | 0,00 | 0 | 0 | −14,9…−11,3 | 1,45 | −0,55 | −0,90 | +0,21 | 1,29 | 55 | −0,51 | −0,78 |
| hot_bass_voice_dreamscape | v028 | 1,06 | 0,00 | 0 | 0 | −13,2…−7,3 | 0,25 | −0,42 | −0,77 | −0,01 | 1,95 | 145 | −0,42 | −0,98 |
| | **v029** | 0,53 | 0,00 | 0 | 0 | −14,0…−10,7 | 1,83 | −0,57 | −0,92 | +0,12 | 1,27 | 75 | −0,48 | −0,63 |
| brickwall_pop_dreamscape | v028 | 13,83 | 12,77 | 12,8 | 0 | −59,1…−7,4 | 0,26 | −0,80 | −0,81 | −1,66 | 2,63 | 285 | −0,69 | −0,40 |
| | **v029** | 0,53 | 0,00 | 0,0 | 0 | −12,4…−10,6 | 3,44 | −1,55 | −1,58 | −1,47 | 2,25 | 320 | −0,69 | −1,75 |
| bass_drop_voice_cinematic | v028 | 1,06 | 0,00 | 0 | 0 | −13,0…−6,6 | 0,00 | −0,40 | −0,65 | −0,54 | 2,81 | 255 | −0,26 | −1,71 |
| | **v029** | 0,53 | 0,00 | 0 | 0 | −17,0…−6,6 | 0,00 | −0,43 | −0,64 | −0,62 | 1,94 | 285 | −0,33 | −1,55 |
| dynamic_pop_dreamscape | v028 | 8,00 | 13,60 | 13,6 | **1** | −59,2…−6,0 | 0,00 | −0,48 | −0,83 | −0,64 | 2,64 | 172 | +0,35 | −1,15 |
| | **v029** | 0,40 | 0,00 | 16,4 | **0** | −14,6…−6,0 | 0,00 | −0,55 | −0,83 | −0,88 | 4,00 | 168 | +0,14 | −1,39 |
| electronic_dense_dreamscape | v028 | 1,60 | 0,00 | 0 | 0 | −22,1…−9,4 | 0,25 | −1,35 | −0,47 | −4,09 | 10,10 | 255 | −0,23 | −2,55 |
| | **v029** | 0,80 | 0,00 | 0 | 0 | −14,7…−12,9 | 5,23 | −1,53 | −0,79 | −4,13 | 9,14 | 345 | −0,37 | −2,58 |
| wide_stereo_electronic_cinematic | v028 | 1,60 | 4,80 | 4,8 | 0 | −13,0…−8,2 | 0,25 | −0,92 | −0,88 | −1,47 | 0,89 | 75 | +0,11 | −0,04 |
| | **v029** | 0,80 | 0,00 | 23,2 | 0 | −9,8…−9,2 | 3,36 | −1,23 | −1,79 | −1,39 | 1,17 | 105 | −0,07 | +0,04 |
| melancholic_nocturne_dreamscape | v028 | **40,00** | **52,80** | 52,8 | **1** | −60,0…−29,9 | 0,00 | +0,04 | −0,15 | −0,87 | 1,76 | 67 | +0,10 | +0,75 |
| | **v029** | 0,80 | 0,00 | 78,4 | **0** | −13,4…−11,6 | 0,00 | +0,05 | −0,21 | −0,43 | 0,86 | 52 | +0,23 | +0,23 |
| dynamic_orchestra_director | v028 | 1,60 | 8,80 | 8,8 | 0 | −15,9…−13,7 | 0,00 | +0,01 | −0,12 | −0,42 | 1,48 | 82 | −0,02 | +0,26 |
| | **v029** | 0,80 | 0,00 | 0 | 0 | −16,0…−15,5 | 0,00 | +0,03 | −0,10 | −0,33 | 1,08 | 52 | −0,04 | +0,31 |
| calm_piano_director | v028 | 1,60 | **57,60** | 57,6 | 0 | −15,3…−13,7 | 0,00 | +0,01 | −0,34 | −0,26 | 1,34 | 22 | +0,13 | +0,54 |
| | **v029** | 0,80 | 0,00 | 91,2 | 0 | −16,0…−13,7 | 0,00 | +0,05 | −0,33 | −0,11 | 0,67 | 7 | −0,17 | +0,43 |

Aucun échantillon en écrêtage dur dans les deux versions (limiteur 0,97) ; crête finale 0,970 max, 0,255 min.

### 4.2 Moyennes

| Indicateur | Panneau basses lourdes (3 styles) v028 → v029 | Tous matériaux v028 → v029 |
|---|---|---|
| ΔRMS | −0,41 → −0,54 dB | — |
| Δsub | −0,77 → −0,89 dB | — |
| Δcorps | +0,67 → +0,51 dB | — |
| Δvoix | +0,89 → +0,68 dB | — |
| Voix p05 | +0,20 → +0,18 dB | −0,85 → −0,80 dB |
| Pas max voix | 1,69 → **1,20 dB** | 2,61 → **2,25 dB** |
| Oscillations voix/min | 121,7 → **55,0** | — |
| Corrélation voix/basses | −0,38 → −0,47 | — |
| Δ dynamique | −0,87 → **−0,67 dB** | −0,63 → −0,75 dB |
| Réduction limiteur max | 0,24 → 1,55 dB | 0,14 → 1,52 dB |
| Ticks neutres max | 13,8 → 0,5 % | 40,0 → **0,8 %** |
| Veto max | 57,6 → **0,0 %** | 57,6 → **0,0 %** |
| Trim (moyenne des % par matériau) | 0 → 0 % | 13,7 → 19,0 % |

### 4.3 Commentaires honnêtes

- **Voix** : pas écrasée sur le panneau chaud (p05 +0,12…+0,22 dB, pas max 1,20 dB, oscillations 55/min contre 122). Sur `electronic_dense` (master réel 0 dBFS très dense), la voix baisse de −1,38 dB (p05 −4,13) à cause du limiteur (5,2 dB de réduction) : la v0.28 faisait −1,35 dB (p05 −4,09), donc **pas d'amélioration** sur ce matériau.
- **Corrélation voix/basses** : un peu plus négative (−0,47 vs −0,38) : le limiteur réduit le « reste » quand un kick coïncide avec une crête de voix. Le couplage reste modéré et la voix n'est pas perdue.
- **Dynamique** : meilleure sur le panneau basses lourdes (−0,67 vs −0,87 dB), **moins bonne en moyenne** sur tous les matériaux (−0,75 vs −0,63 dB) car le limiteur travaille plus fort (jusqu'à 5,2 dB sur `electronic_dense`, 3,4 sur `brickwall_pop`). C'est le compromis assumé : plus de trim aveugle, un seul limiteur propre en fin de chaîne.
- **Basses** : jamais boostées ; Δsub entre −1,79 (`wide_stereo_electronic` CINEMATIC) et −0,10 dB ; la baisse vient du limiteur sur les crêtes, pas d'un traitement des basses.
- **Trim du gardien** : 78 % sur `melancholic_nocturne` et 91 % sur `calm_piano` (morceaux calmes, crêtes du reste faibles) → scène réduite en niveau mais **jamais coupée** ; la v0.28 passait 40–58 % du temps en neutre sur ces matériaux.
- **`brickwall_pop`** : la v0.29 laisse passer les crêtes (limiteur 3,4 dB, ΔRMS −1,55 dB, Δ dyn. −1,75 vs −0,40) au lieu de faire 12,8 % de veto + 13,8 % de neutre. Plus stable, mais plus de réduction dynamique sur ce cas extrême.

## 5. Reverb Room : queue après pause

`tail_v029.csv` (matériau `reverb_tail`, style DREAMSCAPE, réverb −8 dB ; musique jusqu'à 3 s, pause 2 s, reprise) :

| Fenêtre | v0.28 | v0.29 |
|---|---|---|
| 0,15–0,35 s après la fin de la musique | −36,84 dBFS | −34,98 dBFS |
| 0,5–0,85 s | **−50,04 dBFS** | **−41,56 dBFS** |
| 1,1–1,6 s | **−240,00 dBFS** (silence numérique) | **−54,87 dBFS** |
| 2,5–3,0 s | −240,00 dBFS | −79,68 dBFS |
| Ticks de wet tenu | 0 | **56** |
| Coupures (`rev_dropouts` sur ce scénario) | 1 | 1 (le wet redescend à −60 dB après extinction pendant la pause, ce qui est attendu) |

Même matériau, test d'étage `reverbTailIsPreservedOnPauseAndDecaysNaturally` : queue −33,1 / −37,9 / −49,7 / −71,5 dBFS sur 4 fenêtres ; `reverbRoomResetsOnlyAfterTailIsGone` : wet à −120 dB, mais seulement à 17 s, queue éteinte.

**WAV avant/après** (PCM 16 bits, 48 kHz, stéréo, `docs/measurements/v029/wav/`) :

- `before_after_hot_bass_voice_dreamscape_{v028,v029}.wav`
- `before_after_brickwall_pop_dreamscape_{v028,v029}.wav`
- `before_after_dynamic_pop_dreamscape_{v028,v029}.wav`
- `before_after_electronic_dense_dreamscape_{v028,v029}.wav`
- `before_after_melancholic_nocturne_dreamscape_{v028,v029}.wav`
- `before_after_reverb_tail_{v028,v029}.wav`

Même source, même départ, aucun nivellement séparé (les deux versions passent par la même chaîne `V029Chain` → `EngineCore` → `SmartEngine` → `EngineHub`).

## 6. Ce qui n'est pas prouvé

- **Aucune écoute** : impossible d'affirmer que les craquements ont disparu à l'oreille sur les morceaux de l'utilisateur (non disponibles). Les preuves sont : plus de neutre/veto/coupure de réverb, pas/oscillations réduits, pas d'écrêtage, WAV à écouter.
- Pas de test sur appareil (Pixel 6a / Android 16), ni Android réel, ni latence réelle, ni charge CPU réelle.
- `restTrim` sur `calm_piano`/`melancholic_nocturne` : forte réduction (78–91 %) non écoutée.
