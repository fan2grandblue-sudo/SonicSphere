# Diagnostics DSP — Sonic Sphere v0.28.0-alpha01

**Date :** 29 décembre 2026 (UTC) · **Objet :** ce que le signal subit réellement dans `MusicSpatialStageV028`, ce qui a été mesuré avant/après, et chaque réduction appliquée par les protections.
**Voir aussi :** [AUDIT_V028.md](AUDIT_V028.md) · [SMART_ARCHITECTURE_V028.md](SMART_ARCHITECTURE_V028.md) · [AB_COMPARISONS_V028.md](AB_COMPARISONS_V028.md) · [mesures](../measurements/v028/README.md).
**Moyens :** sondes JVM sur le vrai étage (48 kHz, blocs de 256) et banc `V028AbComparisonTest` (20 matériaux × 11 configurations, 48 kHz) ; **aucune écoute humaine**.

## 1. Chaîne réellement exécutée (stéréo en place, 48 kHz, 0 allocation par bloc)

```
entrée L/R (bloc 256)
  │  passthrough bit-exact si directive nulle / inactive / neutre / composants = 0
  ├─ LR4 180 Hz : scène = HP2×2 (2 biquads), low  = LP2×2 (2 biquads) ; HP+LP = plat (toute-passe)
  │    lowOut = LP4(180)·entrée + (bassF−1)·LP2(100)·entrée      (coupure seule, jamais de boost)
  ├─ scène → split aigu HP4 1,4 kHz : mid (corps/voix) + high (aigu)
  ├─ SpatialUnit « orbitMid »  sur mid   : azimut corps (curAz),   élévation, distance, STEREO_KEEP 0,84, HRTF 1,0, ITD ≤ 0,45 ms
  ├─ SpatialUnit « orbitHigh » sur high  : azimut aigu (curAzHigh), distance, STEREO_KEEP 0,84, HRTF 1,0
  ├─ ImmersiveUnit « wide » (largeur, air, réflexions) sur la scène
  ├─ ReverbUnit (wet = reverbDb + 0,9 / 2,6 / 2,9 dB selon style) sur la scène
  ├─ mix en puissance : wetP = orb² + larg² ; dryG = sqrt(max(0, 1 − wetP)) ; poids normalisés si wetP > 1
  │    rest = dryG·scène + orb·(orbitMid + orbitHigh) + larg·wide + wet
  ├─ étage de largeur : side (L−R)/2 de rest × gSide (+2,8 / +4,2 / +4,6 dB, max 9) ; mid inchangé ; basses hors rest
  ├─ auto-level du rest : gain lissé (0,3–3,0, τ 120 ms) ramenant le RMS de rest à celui de la scène
  ├─ rider RMS exact : E(g) = lowTot + 2g·crossTot + g²·restTot = inTot2 → racine positive, borné 0,65–1,45, τ 0,25 s
  │    cible ajustée par le peak guard : si crête(low + g·rest) > 0,985 → ×0,985/crête (plancher 0,65)
  │    mise à jour seulement sur les blocs de programme (inRms > 0,10 × enveloppe 8 s)
  ├─ peak guard lisse sur le mix réel : attaque 6 ms, relâche 220 ms, plancher 0,30
  ├─ plafond dur 0,998 par bisection (7 itérations) si lowPeak < 0,978
  └─ sortie = lowOut + g·rest, écrêtée à ±1,0 (jamais atteint : crête max mesurée −0,26 dBFS)
```

En aval : limiteur `EngineCore` 0,97 inchangé ; gardien `AudioQualityGuardianV028` évalué toutes les 64 ms sur la télémétrie de l'étage, veto → directive neutre 450 ms.

## 2. Défauts v0.27 reproduits et corrections v0.28

| Défaut | Symptôme mesuré | Correction | Effet mesuré après correction |
|---|---|---|---|
| **HP8 180 Hz asymétrique** (4 HP identiques) | Ton 196 Hz (fondamentale voix) : −9,4 dB ; bosse +2,4 dB vers 300 Hz ; `low = entrée − scène` culminait à 1,10 FS pour 0,88 FS ; fondamentales voix dans les basses | LR4 180 Hz (2 HP + 2 LP, somme plate) | Test unitaire ton 196 Hz + 60 Hz : **Δ low −0,03 dB, Δ corps +0,04 dB, ΔRMS +0,01 dB**, crête 0,585 |
| **Mix additif, wet faible** | Wet 3–5 dB sous son envoi ; rider saturé à 1,30 ; perte de niveau sur masters forts | Mix en puissance + auto-level du rest + rider exact | ΔRMS moyen **−0,25 / −0,29 / −0,33 dB** (min −1,37) au lieu de pertes ponctuelles jusqu'à −2 dB |
| **Bascule d'égalisation sur matériaux à basses dominantes** | Après un premier auto-level du wet seul : `heavy_bass` voix **+4,29 / +4,93 / +4,89 dB**, corps +2,97 / +3,39 / +3,38 dB (le rider ne voit pas les médiums, dominés par le grave) | Auto-level du **rest complet** (sec + wet + side boost) au RMS de la scène | `heavy_bass` : corps **+0,73 / +0,66 / +0,69 dB**, voix **+1,43 / +1,47 / +1,49 dB** ; plage 20 matériaux corps **−1,48…+0,73 dB**, voix **−1,27…+1,49 dB** |
| **Rider RMS approché** | Perte 1–2 dB près de 180 Hz (bandes corrélées) | Équation quadratique exacte | Rider inactif en régime nominal ; saturations seulement sur basses coupées (voir §3) |
| **Côté non traité** | +0,44 pt de side en DIRECTOR v0.27 | Side boost de la couche sans basses (+2,8 / +4,2 / +4,6 dB) | Δ side **+2,83 / +4,18 / +5,04 pt** ; side boost appliqué mesuré 2,64–2,80 / 3,54–4,20 / 3,77–4,60 dB |
| **Azimut/ITD trop faibles, DIRECTOR immobile** | v0.27 : az 0/0 ; ITD 0/0 µs en DIRECTOR, 75/205 µs max en CINEMATIC | Plafonds relevés + DIRECTOR mobile (0,060 Hz, az corps 0,22 ×0,70 voix, aigu 0,42) | ITD max **85/177 µs** (DIR), **203/294** (CINE), **195/299** (DREAM) ; az appliqué max **0,21/0,42**, **0,61/0,74**, **0,54/0,78** |
| **Directeur qui se neutralisait** | `!valid && (silence || silenceMs ≥ 1500 || rmsDb < −55)` → 40–70 % de neutre sur passages calmes / batteries espacées (mesuré sur bruit de fond et queue de réverb) | `quietMs` sous −68 dBFS seulement, neutre après 600 ms continus | Actif ≥ **87,2 %** par matériau (min), neutre 12,8 % max, 0 % sur 12 matériaux synthétiques hors silence de fin |
| **Faux vetos de saut** | Sauts de samples sur transitoires de bruit amplifiés → veto | Seuil relatif à la source : `max(1,8 ; 1,5·inJump + 0,20)` (`inJump` = pas max d'entrée du bloc) | Veto moyen **0,06 / 0,80 / 1,37 %**, max 1,10 / 5,90 / 11,70 % (avant : 0,97 / 0,91 / 0,89 % mais sur 14 matériaux plus faciles et DIRECTOR inactif) |
| **Faux vetos de fin de phrase** | Δ corps/RMS mesurés sur la queue de réverb / bruit de fond | Deltas mesurés sur les blocs de programme uniquement | `voice_solo` : veto 0 % (sauf DREAM 4,5 %), plus de veto à chaque fin de phrase |
| **Peak trim qui pompait** | `low` et `rest` partagent 180–300 Hz : trim de rest seul sautait 1,00 ↔ 0,40 | Peak guard lisse sur le mix réel (attaque 6 ms, relâche 220 ms) | Trim min 0,59–0,86 sur masters forts, 1,00 ailleurs ; pas de pompage mesuré (crête ≤ −0,26 dBFS) |

## 3. Pourquoi ΔRMS est légèrement négatif en moyenne (−0,25 à −0,33 dB)

Le rider tient le niveau exactement quand il n'est pas contraint. Les trois cas où il l'est :

| Matériau | ΔRMS DIR / CINE / DREAM | Cause mesurée |
|---|---|---|
| `heavy_bass` | −0,63 / −0,67 / −0,66 dB | Bass Intelligence coupe le LP2 100 Hz de −0,76 dB (sub −0,76) ; le grave domine le RMS, la scène médium-aigu est minuscule et le rider plafonne à ×1,45 sans pouvoir compenser. Le −0,65 dB est la **coupure de basses voulue**, pas une perte de scène. |
| `drums_perc` | −0,46 / −0,46 / −0,47 dB | idem : coupure sub −0,69 dB sur un matériau dominé par le grave. |
| `electronic_dense`, `wide_stereo_electronic`, `wide_decay_stereo`, `voice_solo` | −0,86…−1,37 dB | **Peak guard** : masters à 0 dBFS (ou voix seule à crête 0,9) ; le mix spatial a une crête plus élevée que la source, le guard ramène la crête à 0,985 FS (trim min 0,59–0,85) sur 990–2215 blocs. |

Aucun de ces cas ne dépasse 1,37 dB ; le gardien (limite 2,2 dB) n'est jamais déclenché par le RMS sur ces matériaux.

## 4. Protections et réductions : pourquoi, combien, combien de temps, impact

| Protection | Déclencheur | Quantité retirée | Durée | Impact mesuré / perception attendue |
|---|---|---|---|---|
| **Porte de silence du directeur** | `rmsDb < −68 dBFS` pendant ≥ 600 ms | Mise en neutre (passthrough) | Tant que le silence dure | 0 % des blocs sur 12 matériaux synthétiques hors silences finaux ; 12,8 % max (`melancholic_nocturne` DREAM, fins de notes) ; aucun changement sur les passages audibles |
| **Protection vocale (directeur)** | Voix détectée (`voiceProtect`) | Corps ×0,55 / aigu ×0,90 (DREAM), ×0,55 / ×0,88 (CINE), DIRECTOR az ×0,70 ; orbite/largeur ×0,92–0,97 | Pendant la voix | La voix **bouge quand même** : az appliqué corps jusqu'à 0,21 (DIR), 0,61 (CINE), 0,54 (DREAM) ; voix jamais coupée ni verrouillée ; voix −1,27…+1,49 dB |
| **Porte de prudence du directeur** (`gate`) | Crête source / largeur / voix | ×0…1 sur orbite, az, side | Par tick (64 ms), lissée | Non quantifiée séparément ; incluse dans les demandes max `max_*_req` déjà plafonnées |
| **Gardien — veto dur** | Non-fini, crête > 0,999 sans excès vs source, TP estimé > 1,5 dBTP, side > max(44 %, source+13), corrélation < min(0,00, source−0,25), RMS > 2,2 dB, basses > 1,8 dB, corps/voix > 3,5 dB, dérive > 6,5 dB (si |az| ≤ 0,12), saut > max(1,8 ; 1,5·inJump+0,20) | Retour à la directive neutre (passthrough) | 450 ms (`VETO_HOLD_MS`) | Veto moyen 0,06 / 0,80 / 1,37 % du temps ; max **11,7 %** (`melancholic_nocturne` DREAMSCAPE, 22 ticks sur 188) ; jamais > 12,5 % sur aucun matériau |
| **Gardien — drapeaux souples** | 3 ticks consécutifs : side > 28 %, corrélation < 0,18, RMS/corps/basses au-delà des limites | Neutre court | 450 ms | Neutre max 12,8 % (dont fins de silence) ; le drapeau de largeur **seul** ne veto jamais |
| **Gardien — `guardScale`** (échelle interne de l'étage) | Crête non compensée > 2,8 × enveloppe crête d'entrée et > 0,6 FS | −0,05 par bloc (plancher 0,50) puis +0,02/bloc | Quelques blocs | 0 déclenchement sur les 20 matériaux du banc (`guardianReductions` = 0 sur les tests nominaux) |
| **Auto-level du rest** | RMS(rest) ≠ RMS(scène) | Gain 0,3–3,0 | τ 120 ms | Compense la corrélation sec/wet et les pertes des moteurs ; pas une réduction de sécurité |
| **Rider RMS** | Énergie de sortie ≠ énergie d'entrée | Gain 0,65–1,45 | τ 0,25 s | En régime nominal : ×0,9–1,05 ; plafond ×1,45 atteint sur `heavy_bass` / `drums_perc` (compensation partielle de la coupure de basses) |
| **Peak guard** | Crête réelle (low + g·rest) > 0,985 FS | Gain jusqu'à 0,30 | Attaque 6 ms, relâche 220 ms | Actif sur 6 matériaux (masters chauds, percussions, voix seule) ; retire ≤ 1,37 dB de RMS ; **aucune crête au-dessus de −0,26 dBFS** sur les 220 rendus |
| **Plafond dur** | Sortie > 0,998 FS | Bisection du gain spatial | Immédiat | Jamais atteint sur le banc (crête max −0,26 dBFS) |
| **Bass Intelligence** | `bassTrimDb < 0` demandé par le directeur (contenu à basses excessives) | Coupure ≤ 1,5 dB sur LP2 100 Hz, **jamais de boost** (`max_bass_req = 0,000` sur 60 rendus SMART) | τ 150 ms | Sub −1,06…+0,14 dB ; écart inter-modes ≤ 0,71 dB (`piano_solo` −0,29 / +0,14 / −0,57, pied du crossover 180 Hz dans la mesure LP2 100) |
| **Limiteur `EngineCore` 0,97** | Crête > 0,97 | — | — | Inchangé ; en pratique le peak guard amont maintient la sortie de l'étage sous 0,99 FS |

## 5. Performance (VM JVM partagée, 48 kHz, blocs de 256 = 5,33 ms de budget)

| Config | µs/bloc moyen | [min ; max] | Temps réel moyen | Temps réel min |
|---|---|---|---|---|
| `original` | 0 | — | — | — |
| `director` | **165,3** | [101,3 ; 319,1] | 35,5× | 16,7× |
| `cinematic` | **178,2** | [91,3 ; 784,1] | 38,2× | 6,8× (pic VM isolé) |
| `dreamscape` | **149,7** | [97,7 ; 266,3] | 38,0× | 20,0× |
| `4d` / `8d` | 135,1 / 173,9 | | 42,0× / 32,5× | 22,9× / 17,8× |

2025 blocs traités par matériau (12 s). Les µs incluent le rendu complet (étage + gardien) hors I/O. Mesure JVM, **pas** une mesure sur appareil.

## 6. Intégrité du signal

- 220 rendus : aucun non-fini, crête ≤ −0,26 dBFS (hors originaux), TP estimé ≤ −0,05 dBTP (SMART) / ≤ +0,28 dBTP (source la plus chaude), saut max 1,94, corrélation SMART ≥ −0,12 (4D atteint −0,37 sur un matériau), aucun silence ajouté (zero-run ≤ source + 3,4 ms).
- Passthrough bit-exact vérifié par `V028StageTest` : directive nulle, inactive, neutre ou sans composant → différence max 0,0.
- Aucun ajout de son : seuls les moteurs existants (`SpatialUnit`, `ImmersiveUnit`, `ReverbUnit`, `CrossfeedUnit`) sont utilisés.
