# Moteur spatial v0.26 — centre sec + champ binaural

**Version :** `0.26.0-alpha01` · **Date :** 29 décembre 2026 · **Objet :** comment `MusicSpatialStageV026` transforme le signal musical dans les trois modes, sans ajouter de son. Ce document remplace [SMART_ARCHITECTURE_V025.md](SMART_ARCHITECTURE_V025.md) pour la version courante (le document v0.25 reste la référence historique).

## 1. Vue d'ensemble

```
  ┌────────────────────────── thread de contrôle (~20 Hz, EngineHub.tick) ───────────────────────────┐
  │  détecteur d'événements v0.23  +  analyseur de profil v0.24 (réutilisés, inchangés)              │
  │            │                                  │                                                   │
  │            ▼                                  ▼                                                   │
  │   SmartSpatialSystemV026.update(...)                                                              │
  │     ├─ FocusEngineV026        (priorité, niveau 1 / 2 ; niveau 3 = étude)                        │
  │     ├─ BassIntelligenceV026   (0 dB ou coupure ≤ 1,2 dB, jamais de boost)                        │
  │     ├─ AudioQualityGuardianV026.evaluate(télémétrie de l'étage)  → veto / drapeaux souples        │
  │     └─ SmartSpatialDirectorV026.update(...) → SpatialDirectiveV026 (immuable, @Volatile)          │
  └──────────────────────────────────────────────────┬─────────────────────────────────────────────────┘
                                                     │  engine.setMusicSpatialV026(directive)
  ┌──────────────────────── thread audio (EngineCore.render, bloc de 256 éch. max 2048) ─────────────┐
  │  1. étage tonal · 2. étage spatial (couches du preset ; doublons retirés par stripForV025)        │
  │  2b. MusicSpatialStageV026.process(L, R, n, directive)   ← musique seule, en place, 0 allocation  │
  │  3. espace · 4. stéréo · 5. dynamique · 6. maître · normalisation/volume · 9. limiteur 0,97 (inchangé) │
  └────────────────────────────────────────────────────────────────────────────────────────────────────┘
```

- **Aucun son ajouté** : `EngineHub` n'alimente aucun bus de sons sur le chemin SMART ; la bibliothèque (59 sons / 20 moteurs) et les bus v0.20–v0.24 restent dans le code, hors de ce chemin.
- **Un seul étage** : tous les modes passent par `MusicSpatialStageV026` ; seule la **directive** change.
- **Thread audio** : aucune allocation, aucun verrou, aucune E/S. `EngineCore` lit une seule référence `@Volatile` (`musicSpatialV026Pending`) ; si elle est nulle, l'étage v0.25 (lui aussi nul sur le chemin de l'application) ou rien n'est appliqué.
- **Thread de contrôle** : l'analyse, le directeur, le gardien et l'instantané de télémétrie allouent (hors thread audio).

## 2. Décomposition (complémentaire, reconstruction exacte)

- `M = (L+R)/2`, `S = (L−R)/2`.
- **Basses < 180 Hz** : `bM = LP2(M)` (utilisé pour la coupure des basses), `freeM = HP4(M)` (Linkwitz-Riley 4, matériau **sans basses** pour l'envoi, les réflexions et le pseudo-spread).
  - Centre sec : `core = M + (bassF − 1)·LP2(M)` → **exactement `M`** quand la coupure de basses vaut 0 dB (aucune rotation de phase des basses).
  - Côté : `bS = LP4(S)` (basses du side), `restS = HP4(S)` (side sans basses), puis split LR4 à **1,4 kHz** : `lmS = LP4(restS)` (bas-médium), `hS = HP4(restS)` (aigu).
- La bande < 180 Hz n'est **jamais** élargie, panoramisée, réfléchie ni envoyée à la réverbération.

## 3. Centre sec et champ

```
  core = M + (bassF − 1)·LP2(M)                         (sec, centré, aligné, non filtré)
  Sf   = gLm·lmS + gH·hS + leak·freeM  +  spread·AllPass₂(0,80·hM + 0,30·lmM)
  gLm  = 1 + 0,60·largeur        gH = 1 + 1,50·largeur        (bornés 1…2,5)
  leak = −[(gLm−1)·E(freeM·lmS) + (gH−1)·E(freeM·hS)] / E(freeM²)      (borné ±1,5 ; 0 si gains = 1)
```

- **Largeur neutre en équilibre** : `leak` est calculé à partir de statistiques lissées (τ 0,60 s) pour que le side sans basses garde exactement sa corrélation avec le mid (`E[freeM·Sf] = E[freeM·restS]`). Seule l'ambiance stéréo **non corrélée au mid** est élargie ; une voix ou un instrument panoramisé (corrélé au mid) ne bouge pas.
- **Spread** (pseudo-stéréo) : deux all-pass de Schroeder (magnitude plate, retards 4,1 ms et 9,0 ms) dispersent le mid aigu, ajouté au champ (`spreadEff = 2,2·spread`, `spread ≤ 0,50`). Aucune énergie n'est créée dans le centre.
- **Champ pur** : quand l'azimut est 0, `fL = +Sf`, `fR = −Sf` (paire side).

## 4. Position binaurale du champ (détail : [BINAURAL_SPATIALIZATION_V026.md](BINAURAL_SPATIALIZATION_V026.md))

Pour `az ∈ [−1, +1]`, `|az| > 10⁻³` :

| Indice | Formule | Valeur à |az| = 1 |
|---|---|---|
| **ILD** | `gL²/gR² = 10^(az·1,2/20)`, `gL² + gR² = 2` (puissance constante) | 1,2 dB de rapport de puissance |
| **ITD** | retard fractionnaire (interpolation linéaire, anneau 128 éch.) du canal **opposé** : `|az|·0,42 ms` | 0,42 ms (20,2 éch. à 48 kHz) |
| **Ombre de tête** | one-pole sur le canal opposé, coupure `16 kHz − (16 − 2,2 kHz)·|az|` | 2,2 kHz |

- Le canal **proche** reçoit `p·g_proche` (sans retard) ; le canal **opposé** reçoit `−retardé(p)·g_opposé`, filtré par l'ombre de tête. La polarité opposée du champ (`+p` / `−p`) est conservée.
- **`narrowFocus`** (Focus Engine niveau 2) : seule la partie `sfHigh` du champ est positionnée ; `lmS` reste non panoramisé (`u`).
- Le **centre** n'est jamais positionné.

## 5. Profondeur

| Élément | Réglage |
|---|---|
| Réflexions précoces | 7 prises (11,7 / 17,3 / 23,1 / 29,9 / 37,3 / 47,1 / 58,7 ms), alternées L/R, LP one-pole 4,8 kHz, gains équilibrés en énergie (`[1,00, 1,058, 0,76, 0,769, 0,52, 0,505, 0,34]` : L = prises 0,2,4,6, R = 1,3,5 ; somme des carrés 1,964 chacune) ; source `freeM + 0,55·Sf` ; quantité `0,50·profondeur + 0,14·spread` (≤ 0,62). |
| Réverbération | `ReverbUnit` (Freeverb partagé, stéréo) **nourrie par `freeM + 0,55·Sf`** (jamais par les basses) ; niveau wet demandé **en dB relatif à l'envoi** : `−31 + 26·profondeur` (coupée sous profondeur 0,02 ; plafond 0 dB) ; pièce 0,62 / 0,82 / 0,84 et amortissement 0,50 / 0,36 / 0,34 et prédélai 16 / 26 / 34 ms selon DIRECTOR / CINEMATIC / DREAMSCAPE. |
| Absorption de l'air | one-pole sur le **champ seul** : `17 kHz − (17 − 5,2 kHz)·(0,70·profondeur + 0,25·spread)` → le champ lointain est plus sourd, le centre reste net. |
| Distance | Pas d'atténuation globale ajoutée : la profondeur vient du rapport direct/diffus, de l'air et des réflexions. |

## 6. Basses

- `bassF = 10^(bassTrimDb/20)`, `bassTrimDb ∈ [−1,5 ; 0]` : la coupure s'applique à **toute la bande basse** (`bM` et `bS` multipliés ensemble → équilibre L/R des basses inchangé) : `oL = core + bS·bassF + fOutL`, `oR = core − bS·bassF + fOutR`.
- Le side sans basses (`restS`) n'est pas affecté par la coupure.
- Voir [BASS_INTELLIGENCE_V026.md](BASS_INTELLIGENCE_V026.md).

## 7. Garde audio (thread audio, à chaque bloc)

| Garde | Règle |
|---|---|
| Lissage des paramètres | one-pole τ 120 ms par bloc (largeur, profondeur, azimut, spread, `narrow`, basses, réverb en dB). |
| Protection vocale | `protectVoice` → spread ≤ 0,12 et envoi réverbération ×0,55 ; largeur, profondeur et position du champ **non réduites** (le centre est sec par construction). |
| Rider RMS lent | cible = RMS d'entrée **ajusté de la coupure de basses** / RMS de sortie brute ; gain borné **0,82–1,25**, τ 0,50 s → le rider n'annule pas la coupure de basses et le centre ne paie pas plus de 1,7 dB pour le side. |
| Trim de crête | cible 0,985 FS, baisse immédiate, remontée 25 %/bloc ; **plafond dur 0,998 FS** appliqué au gain. |
| Réduction d'effet | crête brute > 1,60 × enveloppe de crête d'entrée (relâchement ~85 ms) **et** > 0,6 FS → `guardScale` −0,04/bloc (min 0,50), récupération +0,02/bloc ; `guardScale` réduit aussi la coupure de basses et la réverb (dB). |
| Neutralité | tous paramètres lissés < 10⁻³, réverb ≤ −59,5 dB et énergie de queue < 10⁻⁷ → reconstruction neutre (compteur `neutralBlocks`) ; fin de queue → silence numérique exact (reset réverbération). |
| Passthrough | directive nulle ou inactive → aucune écriture dans les tampons (**bit-exact**). |

Aucun plafond automatique de largeur dans l'étage : c'est le gardien de contrôle qui surveille le side, la corrélation et la dérive d'équilibre ([AUDIO_QUALITY_V026.md](AUDIO_QUALITY_V026.md)).

## 8. Télémétrie (`StageTelemetryV026`)

Par bloc, l'étage publie : blocs, blocs neutres, blocs trimmés, réductions, crête entrée/sortie, RMS entrée/sortie, **side %**, **corrélation** et **équilibre** de sortie, **side % et corrélation d'entrée** (moyennes d'énergie τ 0,35 s), **ΔRMS**, **Δ basses** (< 180 Hz) et **Δ centre** (`core²`, donc rider + limiteur seuls) lissés τ 0,4 s, dérive d'équilibre sortie − entrée lissée τ 1,5 s, trim, gain RMS, **équilibre du champ** (dB, positif = champ à gauche), rapports champ/centre, réflexions/centre, réverb/centre, **ITD appliquée** (µs signés), échantillons de sortie (256) pour le true-peak estimé et les contrôles de saut / silence.

## 9. Intégration et limites

- `EngineCore` : `setMusicSpatialV026`, `musicSpatialV026Active`, `musicSpatialV026Blocks()`, `musicSpatialV026GuardianReductions()`, `musicSpatialV026NeutralBlocks()`, `musicSpatialTelemetryV026()`. Reset complet dans `reset()` et `silenceStageForBypass()`.
- `SmartEngine(sampleRate, legacyStageV023 = false, enableSpatialV025 = false, enableSpatialV026 = false)` : quand `enableSpatialV026`, `tick()` appelle `spatialSystemV026.update(...)` (métriques, ancre voix, section, style, activé, télémétrie v0.26, horodatage) et expose `spatialDirectiveV026` / `spatialSystem26`.
- `EngineHub` : `SmartEngine(SAMPLE_RATE, enableSpatialV025 = false, enableSpatialV026 = true)` ; à chaque tick SMART actif : `engine.setMusicSpatialV026(smart.spatialDirectiveV026)` puis `smart.spatialTelemetryV026 = engine.musicSpatialTelemetryV026()` ; à l'arrêt : `setMusicSpatialV026(null)`. Les diagnostics existants (`AtmosphereDiagnostics.v025*`, panneau SMART, JSON `smartV025*`) sont réutilisés : `v025FocusRequested` / `v025AppliedFocus` portent désormais l'**azimut**, `v025SphericalRequested` / `v025AppliedSpherical` le **spread**, `v025ReverbRequested` / `v025AppliedReverb` la réverb en **dB**, `v025RestDeltaDb` le **Δ centre**.
- **Limites** : pas de HRTF mesurée ; pas de séparation de sources ; le split LR4 à 1,4 kHz laisse une transition douce entre bas-médium et aigu du side (pas de fuite dans les basses : LR4 à 180 Hz donne −38 dB à 60 Hz, −16 dB à 120 Hz) ; les ratios télémétriques champ/centre, réflexions/centre et réverb/centre ne sont pas interprétables sur les matériaux dont le centre est quasi nul par instants (guitares doublées, percussions) ; aucune mesure temps réel sur appareil.
