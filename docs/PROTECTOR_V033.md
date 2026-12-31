# Protecteur de crêtes, distorsion et fidélité — V0.33 (§6)

## 1. Architecture du protecteur

### 1.1 Trim lent du bus reste (macro)

- Plafond de crête du reste **0,90 FS** (`REST_PEAK_CEIL`), plancher 0,55, attaque 20 ms, relâche
  500 ms. Il n'agit que sur le bus reste (le bus basse < 180 Hz n'est jamais trimmé ni compressé).
- Rôle : absorber les crêtes **tenues** d'un mix chaud avant même que le limiteur look-ahead n'ait
  à intervenir (le limiteur ne traite donc pas constamment un signal qui n'en a pas besoin).
  Mesuré : 98,5 / 98,1 / 97,6 % des blocs sont **skippés par la porte de crête** en moyenne.

### 1.2 Limiteur look-ahead du bus reste (l'ancien protecteur V0.32, remplacé)

- Avance **64 échantillons** (1,333 ms à 48 kHz, délai exact bus reste ; le bus basse est
  retardé de la même valeur, alignement conservé).
- Pour chaque échantillon : gain requis `0,92 / |reste|` si la porte est ouverte et si
  `|reste| > 0,92 FS`, sinon 1. Gain appliqué = **minimum glissant sur [t−64, t]**, puis
  lissage **one-pole** : attaque 0,5 ms vers le bas, relâche **120 ms** vers 1 (plus de rampe
  linéaire par cycle → plus de dent de scie). Gain stéréo partagé, plancher 0,35 (−9,1 dB),
  borne dure 1,0.
- **Porte de crête** : ouverture si `crête > 1,00 FS` (porte dure) ou si `crête > 0,92 FS` **et**
  `crête > 1,65 × RMS lente` (τ 0,25 s). Un sinus tenu à 0,98 FS, dont la crête vaut 1,41 × RMS,
  n'ouvre pas la porte : le limiteur reste inactif et le signal traverse sans distorsion.
- Tampon circulaire de 64 échantillons pour le bus reste et pour le bus basse (rampe linéaire du
  tasseur de basses sur le bloc), zéro allocation.

### 1.3 Tasseur de basses sélectif

- Bande < 180 Hz uniquement, avant le bus basse : plafond 0,88 FS, plancher 0,84 (−1,51 dB),
  déclenchement si crête > 2,40 × RMS lente (τ 0,30 s), relâche 20 ms. Jamais de coupure statique :
  un burst tenu est tassé sur ses ~100–150 premiers ms puis relâché ; une basse tenue n'est jamais
  touchée. Actif **7,4 %** des blocs (V0.32 : 7,6 % ; V0.31 : 17,3 %).

### 1.4 Garde-fou wet ciblé et protection vocale statique

- Budget wet `orbit² + wide² + air² ≤ 0,40` ; dry core `sqrt(1 − wetEff + 0,10)` borné à 1.
- Déclencheur 1,06 FS ; seuls les niveaux **texture** (largeur + air + réverbération) sont
  abaissés : 0,85 → 0,72 → 0,62 → **0,55** (attaque 10 ms, relâche 180 ms) ; les trims wet
  **voix** et **aigu** restent à 1,0 (jamais réduits). Mesuré : réduction efficace moyenne
  −0,50 / −0,63 / −0,65 dB, pire cas −2,54 dB ; trims voix et high = 1,000 sur tous les rendus.

## 2. Distorsion mesurée (étage seul, 4 versions, 28 lignes, `distortion_v033.csv`)

Signaux mono, analyse sur 3 s après 2 s d'établissement, fenêtre 3 s, true-peak estimé 4×.

| Cas (amplitude) | V0.30 | V0.31 | V0.32 | **V0.33** |
|---|---|---|---|---|
| Sinus 440 Hz 0,35 — THD | −69,4 | −69,3 | −69,1 | **−72,3 dB** |
| Sinus 440 Hz 0,90 — THD | −69,3 | −66,7 | **−54,9** | **−71,8 dB** |
| Sinus 440 Hz 0,98 — THD | −69,4 | −66,2 | **−54,9** | **−71,4 dB** |
| 1,00 + 1,35 kHz 0,30 — IMD | −70,5 | −70,0 | −73,2 | −68,5 dB |
| 1,00 + 1,35 kHz 0,42 — IMD | −70,6 | −67,4 | **−45,1** | **−67,6 dB** |
| 80 Hz + 1 kHz 0,30 — IMD | −63,0 | −62,2 | −64,3 | −57,0 dB |
| 80 Hz + 1 kHz 0,45 — IMD | −63,0 | −62,1 | −64,3 | −57,0 dB |
| Crête de sortie max (0,98) | 1,254 | 0,980 | 0,980 | 0,980 |
| True-peak estimé max (sinus 0,98) | 1,254 | 1,197 | 1,013 | 1,100 |

Lecture :

- La régression V0.32 (dent de scie du protecteur) est **éliminée** : +16,9 dB de THD sur sinus
  0,90/0,98 et +22,6 dB d'IMD sur le deux-tons voix 1,00 + 1,35 kHz chaud.
- **Pire cas IMD** : V0.33 −57,0 dB contre V0.32 **−45,1 dB** → **+11,9 dB** sur le pire cas.
- **Limite assumée** : sur la paire 80 Hz + 1 kHz, V0.33 mesure −57,0 dB contre −64,3 dB en V0.32
  et −63,0 dB en V0.30 (écart +6 à +7 dB). Cause : la protection vocale statique n'attenue plus
  les couches wet quand la voix est détectée ; la normalisation de puissance du moteur binaural
  (τ 40 ms, 0,85–1,18) module légèrement les couches wet traversées par le 1 kHz. À −57 dB
  (0,14 %), la distorsion reste très faible et sans rapport avec la régression V0.32 (−45 dB).
- Aux niveaux modérés, toutes versions restent propres (THD/IMD ≤ −50 dB ; V0.33 ≤ −57 dB).

## 3. Travail du limiteur final et crêtes (16 items × 3 modes, V0.30 → V0.33)

| Indicateur (moyenne 16 items) | DIRECTOR | CINEMATIC | DREAMSCAPE |
|---|---|---|---|
| GR moyenne du limiteur (dB) | 0,47 → **0,38** | 0,50 → **0,40** | 0,49 → **0,41** |
| GR max par rendu (moyenne, dB) | 1,60 → **1,14** | 1,76 → **1,14** | 1,80 → **1,22** |
| Crête pré-limiteur moyenne (FS) | 0,999 → **0,940** | 1,035 → **0,952** | 1,043 → **0,971** |
| Limiteur reste — GR moyen (dB) | — | −0,126 / −0,193 / −0,223 (DIR/CINE/DREAM) | |
| Limiteur reste — part active / skippée | 22,2 / 25,8 / 25,8 % actifs ; 98,5 / 98,1 / 97,6 % skippés | | |
| Limiteur reste — pire GR (moyenne des pires par item, dB) | −0,81 | −1,31 | −1,29 |

Pires cas globaux (un rendu parmi 192) :

| Indicateur | V0.30 | V0.31 | V0.32 | **V0.33** |
|---|---|---|---|---|
| Crête pré-limiteur max | 2,030 FS | 1,762 | 1,702 | 1,805 FS |
| True-peak estimé max (4×) | 1,0718 | 1,0347 | 1,0493 | **1,0453** |
| GR limiteur max | 6,42 dB | 5,18 | 4,89 | 5,40 dB |
| GR limiteur moyenne max | 4,54 dB | 2,76 | 3,27 | 3,50 dB |
| Limiteur reste pire | — | — | −6,15 dB | **−6,09 dB** |
| Garde-fou wet pire | — | −6,02 dB | −2,13 | −2,54 dB |
| Crête de sortie max | 0,970 | 0,970 | 0,970 | 0,970 FS |
| Écrêtage dur | 0 | 0 | 0 | **0** |

- **Limiteur final allégé par rapport à V0.30** (référence de la mission) : GR moyenne −0,09 dB,
  GR max par rendu −0,46 à −0,58 dB ; par rapport à V0.32, la V0.33 travaille un peu plus
  (0,38–0,41 vs 0,31–0,33 dB de moyenne) car le dry core et le wet sont plus forts.
- Pire cas : `compressed_mix` (mix « brickwall ») concentre les pires valeurs (crête pré-limiteur
  1,805 FS, GR max 5,40 dB) — au-dessus de V0.32 (1,702 / 4,89) mais sous V0.30 (2,030 / 6,42).
- True-peak estimé (interéchant 4×) : ≤ 1,045 en V0.33 (V0.32 1,049, V0.30 1,072) ; le limiteur
  final est un limiteur en échantillons à 0,97, l'interéchant n'est pas écrêté.

## 4. Tests (`V033StageTest`, `V033DistortionTest`)

- Transparence : directive inactive = passthrough bit-exact ; DC → les 64 premiers échantillons de
  sortie sont nuls (latence exacte), gain DC ≈ 1, équilibre conservé ; sinus 0,98 tenu → porte
  fermée, THD < −70 dB.
- Limiteur : clics 1,4 FS sur lit calme → porte ouverte, réduction bornée ≥ −6 dB, crête de sortie
  ≤ 1,02 FS, relâche après les clics, > 50 % de blocs skippés.
- Basses : sinus 100 Hz 0,70 tenu → aucun tassement, gain de bande ±0,1 dB, THD ≤ −80 dB ; burst
  80 Hz 0,98 → première milliseconde préservée, partie précoce tassée ≤ 0,925 FS, partie tenue
  relâchée (≥ 0,95 FS), sous-bande 20–60 Hz intacte.
- Distorsion : 7 cas × 4 versions, critères ci-dessus + pire IMD V0.33 ≤ pire V0.32 − 10 dB.
- Robustesse : programme extrême (carré 1,35 FS, impulsions 2,2 FS, DC, bruit écrêté) + directive
  mobile → sortie finie, crête < 4 FS, télémétrie bornée, reset == état initial à 1e−6.
