# Moteur DSP

Tout le code décrit ici se trouve dans `app/src/main/java/com/sonicsphere/core/dsp/`, `core/spatial/` et `core/engine/`. Aucun code tiers n'est copié ; les algorithmes sont réécrits à partir de descriptions publiques (voir `NOTICE`).

## 1. Graphe de traitement

`EngineCore.render()` exécute les étages dans un ordre fixe et documenté :

```
entrée stéréo (L, R)
  │  assainissement NaN/Inf → dryL/R
  ▼
1. TONAL      BassEnhancer (si actif) → EqBank 10 bandes (si actif) → tone stack 8 biquads (si actif)
  ▼
2. SPATIAL    producteurs spatiaux en PARALLÈLE (≤ 4 parmi 3D, 4D, 8D, 16D, Binaural)
              + ImmersiveUnit (max 1) + AmbisonicsUnit (max 1)
              sortie = entrée × (1 − Σ mix) + Σ (traité_i × mix_i × gain_i)
  ▼
3. ESPACE     ReverbUnit (wet ajouté) → HaasUnit (envoi croisé amorti)
  ▼
4. STÉRÉO     Widener (mid/side + protection) → CrossfeedUnit (casque)
  ▼
5. DYNAMIQUE  AdaptiveDynamics → Night (compresseur dédié) → Compressor → LoudnessBalance
  ▼
6. GAIN MAÎTRE (lissé 30 ms)
  ▼
7. LIMITEUR DE SÉCURITÉ (toujours actif hors bypass, plafond 0,5–0,98)
  ▼
8. FONDU BYPASS (4 ms) → sortie bornée
```

Chaque étage « wet/dry » mélange `sortie = sec × (1 − mix) + traité × mix`, puis applique le gain relatif de la couche (`gainDb`, borné à ±24/+12 dB dans le plan). Le gain maître est la somme des `gainDb` des couches actives + `masterGainDb`, bornée à −24…+12 dB.

### Règles de fusion

- Les couches **spatiales productrices** (3D, 4D, 8D, 16D, Binaural) sont rendues en parallèle, dans l'ordre de la liste, jusqu'à **4 couches** (les suivantes sont ignorées et signalées par `SPATIAL_LIMIT`). Le reste sec vaut `max(0, 1 − Σ mix)`.
- Les blocs **uniques** (Immersive, Ambisonics, Reverb, Haas, Widener, Crossfeed, Compressor, Night, Loudness, Adaptive, Bass, Limiter) sont fusionnés : la couche de plus fort `mix` gagne (seuil 0,4 %). Le détecteur de conflits signale les doublons (`DUPLICATE_*`).
- Les couches **tonales** sont additives : leurs courbes en dB sont sommées, pondérées par leur `mix` (un EQ à 50 % applique la moitié de la courbe en dB). `EqBank` (couche `CUSTOM_EQ`) et le tone stack sont deux étages distincts en série.

## 2. Blocs élémentaires

### 2.1 Biquad (RBJ)

`Biquad.set(type, fs, freq, q, gainDb)` calcule les coefficients normalisés du cookbook RBJ : `LOWPASS`, `HIGHPASS`, `BANDPASS`, `NOTCH`, `ALLPASS`, `PEAK`, `LOWSHELF`, `HIGHSHELF`. Forme directe II transposée, `flush()` anti-dénormaux. `magnitudeAt(freq, fs)` donne la réponse pour les tests et les courbes.

### 2.2 Lissage

`SmoothParam` et les gains internes utilisent `coeff = 1 − e^(−1/(fs·t))`. Constantes : gain maître 30 ms, bypass 4 ms, transitions de plan au bloc (≤ 5,3 ms à 256 échantillons / 48 kHz).

### 2.3 EQ graphique 10 bandes (`EqBank`)

Bandes : 31, 62, 125, 250, 500, 1 k, 2 k, 4 k, 8 k, 16 kHz. Bande 0 = low shelf, bande 9 = high shelf, autres = peak Q 1,4. Gain ±12 dB par bande. Une bande à |g| < 0,05 dB est court-circuitée.

### 2.4 Tone stack (8 biquads par canal)

| # | Fréquence | Type | Q | Contribution |
|---|---|---|---|---|
| 0 | 180 Hz | low shelf | 0,707 | Dialogue (basses allégées −3·intelligibilité), DIALOGUE |
| 1 | 250 Hz | peak | 0,9 | Vocal warmth (+0,8·warmth), Dialogue warmth (+3·warmth) |
| 2 | 2 kHz | peak | 1,0 | Dialogue (+4·intelligibilité) |
| 3 | 2,8 kHz | peak | 1,1 | Vocal Clarity (+presence) |
| 4 | 3,5 kHz | peak | 1,0 | Treble/Detail (+presence) |
| 5 | 4 kHz | peak | 1,0 | Dialogue (+3·intelligibilité) |
| 6 | 6,5 kHz | peak | 1,2 | Vocal deharsh (−4,5·deharsh), Dialogue (−0,5·intelligibilité) |
| 7 | 8,5 kHz | high shelf | 0,707 | Treble air (+air), Dialogue (+2·intelligibilité) |

Chaque contribution est multipliée par le `mix` de la couche ; somme bornée à ±12 dB.

### 2.5 Bass Enhancement (`BassEnhancer`)

- Shelf basse à 90 Hz, gain borné 0…+9 dB, pondéré par le mix.
- Harmoniques : copie passe-bas 120 Hz (OnePole par canal) → `tanh` (drive 2,2) → passe-haut 75 Hz → ajout × 0,45 × `harmonics`. But : rendre les basses perceptibles sur petits haut-parleurs sans ajouter de sub-basses ni de continu.

### 2.6 Compresseur (`Compressor`)

Détecteur de crête stéréo lié (`max(|L|,|R|)` converti en dB), gain reduction calculée avec knee doux :

- `over ≤ −knee/2` → 0 dB ;
- `over ≥ +knee/2` → `over × (1 − 1/ratio)` ;
- sinon interpolation quadratique sur la zone de knee.

Ballistiques : attaque quand la réduction augmente, relâchement sinon. Gain appliqué = `10^(−GR/20) × makeup`. Paramètres : seuil −40…0 dB, ratio 1…12, attaque 1…80 ms, relâchement 40…600 ms, knee 0…12 dB, compensation 0…12 dB. `meterMaxGrDb` expose la réduction maximale par bloc (remis à zéro par le graphe).

### 2.7 Limiteur à préécoute (`Limiter`)

- Ligne de retard de 64 échantillons ; le détecteur regarde l'échantillon entrant.
- Si le pic dépasse le plafond, `needed = plafond / pic` ; le gain courant rejoint `needed` avec `attackCoeff = 1 − e^(−3/64)` et n'est jamais supérieur à `needed`.
- Maintien de 64 échantillons puis relâchement exponentiel (30…400 ms, défaut 140).
- Écrêtage de sécurité final au plafond : **la sortie ne dépasse jamais le plafond**, même sur une entrée à +18 dB.
- Le limiteur de sécurité global utilise `EngineParams.limiterCeiling` (défaut 0,97) ; une couche `LIMITER` abaisse le plafond proportionnellement à son mix (`lerp(0,97, ceiling, mix)`), plancher 0,5, plafond 0,98.

### 2.8 Loudness Balance (`LoudnessBalance`)

RMS lissé (300 ms), cible −30…−12 dBFS (défaut −19), gain borné `[−12 dB, +maxBoost]` (maxBoost 0…9, défaut 6), vitesse 900 ms. Sous −55 dBFS RMS (seuil de silence), le gain est gelé. Aucun accès au volume matériel.

### 2.9 Adaptive Dynamics (`AdaptiveDynamics`)

Enveloppe de crête (25 ms) → normalisation sur 0,35 → renfort `(1 − norm)² × maxBoost × amount` (maxBoost 0…6 dB), nul sous le seuil de silence (0,0015). Utilisé par `ADAPTIVE`.

### 2.10 Réverbe (`ReverbUnit`)

Topologie Schroeder/Moorer de la famille Freeverb, réécrite :

- 8 combs par canal, réglages de base à 44,1 kHz : 1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617 échantillons (canal droit décalé de 23), mis à l'échelle de `fs/44100`.
- 4 allpass en série : 556, 441, 341, 225 (+23 à droite).
- Entrée mono `0,5·(L+R)·0,03`, pré-délai 0…100 ms (ligne de 120 ms), feedback `0,7 + 0,28·room`, amortissement `0,4·damping`, largeur `wet1 = 0,5 + 0,5·width`, `wet2 = 0,5·(1 − width)`.
- Retourne le signal mouillé ; le graphe ajoute `wet × mix × gain`.

### 2.11 Widener (`Widener`)

Mid/side : `M = (L+R)/2`, `S = (L−R)/2`. Le côté passe par un passe-haut (basses mono, 60…300 Hz, défaut 140). Largeur 1…2,5. Protection mono : si la corrélation L/R lissée (250 ms) descend sous 0,65, l'élargissement additionnel est réduit proportionnellement (`safety = clamp((corr − 0,15)/0,5)`). `correlation` est exposé à la télémétrie.

### 2.12 Crossfeed (`CrossfeedUnit`)

Chaque oreille reçoit une copie de l'autre canal retardée de 0,32 ms et filtrée passe-bas (`1200 − 650·level` Hz), niveau `0,65·level`, direct `1 − 0,18·level`. `level` 0…1.

### 2.13 Haas (`HaasUnit`)

Envoi croisé du médium retardé (5…35 ms, ligne de 4096 échantillons), amorti à 6,5 kHz, sans réinjection : `mix` borné à 0…0,6 (0…0,5 dans les specs), ajouté aux deux canaux avec un léger décalage droit (×0,85).

### 2.14 `Fft`

FFT radix-2 à tables préallouées (1024 pour le spectre d'affichage, 4096 pour l'analyseur), fenêtre de Hann, sortie en puissance.

## 3. Modèle de couches et paramètres

`EffectSpecs` déclare pour chaque `EffectType` la liste des `ParamSpec` (clé, libellé français, min, max, défaut, unité). `EffectSpecs.sanitize()` supprime les clés inconnues et borne les valeurs ; il est utilisé à la compilation du plan, à l'enregistrement des profils et à l'import.

`EngineParams` (immuable) : `layers`, `bypass`, `masterGainDb`, `masterIntensity` (0…1,5 ; multiplie chaque `mix`, borné à 1 par couche), `limiterCeiling`, `limiterReleaseMs`, `sourceLabel`.

## 4. Les 22 blocs (`EffectType`)

| Type | Catégorie | Coût rel. | Rôle |
|---|---|---|---|
| `SPATIAL_3D` | Spatial | 2 | placement statique, largeur, profondeur, binaural léger |
| `ORBIT_4D` | Spatial | 2 | orbite lente (vitesse, rayon, profondeur, élévation, irrégularité) |
| `ORBIT_8D` | Spatial | 2 | orbite prononcée + synchro rythmique facultative |
| `LAYER_16D` | Spatial | 2 | couche de trajectoire indépendante (multicouche) |
| `IMMERSIVE` | Spatial | 2 | champ large 3 bandes + réflexions précoces |
| `BINAURAL` | Spatial | 2 | source ponctuelle binaurale (ITD/ombre de tête max) |
| `AMBISONICS` | Spatial | 3 | FOA W/X/Y, rotation, décodage binaural ou stéréo |
| `CUSTOM_EQ` | Tonalité | 1 | EQ graphique 10 bandes |
| `BASS_ENHANCE` | Tonalité | 1 | shelf 90 Hz + harmoniques |
| `ADAPTIVE_BASS` | Tonalité | 1 | shelf 90 Hz dynamique : renfort quand la part d'énergie < 120 Hz est sous la cible (35 % par défaut), 0 dB quand les basses dominent ; +9 dB max, 0,4 s / 0,8 s |
| `TREBLE_DETAIL` | Tonalité | 1 | présence 3,5 kHz + aigus 8,5 kHz |
| `VOCAL_CLARITY` | Tonalité | 1 | présence 2,8 kHz, chaleur 250 Hz, anti-agressivité 6,5 kHz |
| `DIALOGUE` | Tonalité | 1 | intelligibilité 2 k/4 k, basses −3 dB, aigus +2 dB |
| `COMPRESSOR` | Dynamique | 1 | compresseur complet |
| `LIMITER` | Dynamique | 1 | plafond de sortie réglable |
| `LOUDNESS_BALANCE` | Dynamique | 1 | niveau perçu borné |
| `NIGHT_MODE` | Dynamique | 1 | compresseur dédié (seuil −18−16·amount, ratio 1,5+3,5·amount, makeup 2,5·amount) |
| `ADAPTIVE` | Adaptatif | 1 | renfort des passages calmes |
| `CROSSFEED` | Stéréo | 1 | crossfeed casque |
| `STEREO_WIDENING` | Stéréo | 1 | mid/side + graves mono + protection |
| `REVERB` | Espace | 3 | réverbe algorithmique |
| `HAAS_SPACE` | Espace | 2 | envoi croisé retardé |

Les coûts sont **relatifs et indicatifs** (1 à 4) ; aucun temps CPU absolu n'a été mesuré sur appareil.

## 5. Les 29 modes statiques

Chaque mode est un préréglage de couches réelles (`core/modes/Modes.kt`). Aucun mode n'est une variation cosmétique : les tests mesurent des descripteurs distincts (balance L/R, variance de balance, ratio side/mid, dynamique, etc.).

| # | Mode | Catégorie | Couches principales |
|---|---|---|---|
| 1 | Original / Bypass | Origine | aucune (bypass) |
| 2 | 3D Spatial | Spatial | SPATIAL_3D 100 % + CROSSFEED 40 % |
| 3 | 4D Motion | Spatial | ORBIT_4D 0,11 Hz + HAAS_SPACE + limiteur |
| 4 | 8D Orbit | Spatial | ORBIT_8D 0,18 Hz + REVERB 18 % + CROSSFEED 30 % |
| 5 | 16D Multilayer | Spatial | 4 × LAYER_16D (0,07/0,13/0,21/0,31 Hz, mixes 0,34/0,28/0,20/0,16) + REVERB 15 % |
| 6 | Immersive 360 (Atmos-inspired) | Spatial | IMMERSIVE 100 % + REVERB 12 % + CROSSFEED 25 % |
| 7 | Binaural / Headphone 3D | Spatial | BINAURAL 100 % + REVERB 10 % |
| 8 | Ambisonics FOA | Spatial | AMBISONICS 100 % (rotation 0,05 Hz) + REVERB 12 % |
| 9 | Graphic EQ | Tonalité | CUSTOM_EQ (courbe douce) |
| 10 | Bass Enhancement | Tonalité | BASS_ENHANCE + LIMITER |
| 11 | Adaptive Bass | Tonalité | ADAPTIVE_BASS (`maxBoost` 6 dB, `target` 0,35) + LIMITER |
| 12 | Treble / Detail | Tonalité | TREBLE_DETAIL |
| 13 | Vocal Clarity | Tonalité | VOCAL_CLARITY |
| 14 | Dialogue / Podcast | Tonalité | DIALOGUE + COMPRESSOR 55 % + SPATIAL_3D 22 % |
| 15 | Compressor | Dynamique | COMPRESSOR |
| 16 | Limiter / Peak Guard | Dynamique | LIMITER (plafond 0,89) |
| 17 | Loudness Balance | Dynamique | LOUDNESS_BALANCE |
| 18 | Crossfeed | Stéréo | CROSSFEED |
| 19 | Stereo Widening | Stéréo | STEREO_WIDENING (1,6×, graves mono 150 Hz) |
| 20 | Reverb / Room | Espace | REVERB 35 % |
| 21 | Concert / Live | Espace | SPATIAL_3D 55 % + REVERB 22 % + WIDENING 35 % + VOCAL 25 % |
| 22 | Cinema | Espace | SPATIAL_3D 60 % + IMMERSIVE 35 % + DIALOGUE 50 % + COMPRESSOR 50 % + REVERB 16 % |
| 23 | Gaming | Espace | BINAURAL 75 % (hrtf 0,9 ; distance 0,12) + TREBLE_DETAIL 50 % (air 2, présence 4) + COMPRESSOR 45 % (2,5:1, seuil −24 dB, 8 ms) + CROSSFEED 20 % ; aucune réverbération |
| 24 | Ambient / Atmosphere | Espace | ORBIT_4D 0,035 Hz 70 % + REVERB 30 % + IMMERSIVE 25 % |
| 25 | Focus | Espace | VOCAL 45 % + COMPRESSOR 35 % + CROSSFEED 40 % (aucun mouvement) |
| 26 | Night / Low-level | Espace | NIGHT_MODE + LOUDNESS 60 % + LIMITER 0,85 + CROSSFEED 25 % |
| 27 | Headphone Adapt | Adaptatif | BINAURAL + CROSSFEED + WIDENING + COMPRESSOR ; variante haut-parleur via `adaptForRoute` |
| 28 | Adaptive Audio | Adaptatif | ADAPTIVE + SPATIAL_3D 35 % |
| 29 | Custom | Adaptatif | couches libres de l'utilisateur |

Les descriptions complètes (objectif, fonctionnement, limites) sont dans `Modes.all` et affichées dans l'écran Modes.

### Modes d'automatisation

- **MIX** (`AutomationMode` / `MixEngine`) : fait évoluer les couches selon des règles configurées. Voir `docs/MIX_MODE.md`.
- **SMART** (`SmartEngine`) : choisit un mode parmi les catégories autorisées à partir de l'analyse locale. Voir `docs/SMART_MODE.md`.

## 6. Détection de conflits (`ConflictDetector`)

| Code | Gravité | Condition | Correction proposée (`applyFix`) |
|---|---|---|---|
| `SPATIAL_LIMIT` | Attention | > 4 couches productrices spatiales | désactive les couches en trop |
| `SPATIAL_STACK` | Attention | Σ mix spatiaux > 1,25 | normalise les mixes spatiaux à somme 1 |
| `DUPLICATE_<TYPE>` | Info | > 1 couche d'un type unique | ne garde que la plus forte |
| `REVERB_HIGH` | Info | réverbe > 45 % | ramène à 35 % |
| `PHASE_RISK` | Risque | widener > 1,8× avec immersif large ou réverbe > 20 % | largeur ≤ 1,5× + protection mono |
| `MONO_UNPROTECTED` | Attention | widener > 1× sans protection mono | active protection + graves mono ≥ 140 Hz |
| `DYNAMICS_STACK` | Attention | ≥ 2 étages de dynamique forts ou 1 + Loudness > 50 % | garde un étage fort, atténue les autres |
| `GAIN_STACK` | Attention | Σ gainDb > +9 dB | remet les gains relatifs à 0 |
| `BASS_CLIP_RISK` | Risque | boost basses > 7 dB et maxBoost loudness > 6 dB | 6 dB / 4 dB |
| `AMBISONICS_PHASE` | Info | Ambisonics + widener ou 8D/16D | désactive le widener |
| `MOTION_CONFLICT` | Info | 4D + 8D avec somme spatiale > 1 | 4D à 30 % max |

Aucune correction n'est appliquée automatiquement : l'interface affiche le conflit et un bouton « Appliquer la correction ».

## 7. Qualité et garde-fous

- Assainissement des entrées (`NaN`/`Infini` → 0) et des sorties.
- Limiteur de sécurité obligatoire ; plafond jamais dépassé (testé).
- Bypass vrai après 4 ms de fondu ; retour immédiat au signal original (testé).
- Aucun contrôle du volume matériel.
- Bornes : mix 0…1, gain relatif −24…+12 dB (plan) / −24…+12 (specs), intensité globale 0…1,5, plafond 0,5…0,98, sons dry/wet et largeurs bornés dans chaque bloc.
- Modes mono et stéréo : les blocs travaillent sur deux canaux ; un signal mono (L = R) reste stable (côté nul → widener sans effet, corrélation 1).

## 8. Performances

- Coût par bloc mesuré par `System.nanoTime()` autour de `render()` : `EngineTelemetry.avgBlockNanos` (moyenne exponentielle), affiché en % CPU relatif dans l'application (temps de rendu / 5,33 ms).
- Un test de performance JVM mesure le traitement de 10 s de signal pour 8D et 16D et vérifie une marge temps réel très large (voir `docs/TESTING.md`).
- **Aucune mesure réelle sur téléphone** (latence, batterie, mémoire) n'a été faite. Ne pas citer de chiffre non mesuré.
