# Garde-fou wet V0.32 — ciblé, hiérarchique, borné

## 1. Problème V031

En V031, le garde-fou réduisait **tout** le wet (orbite + largeur + air + réverbération) avec un plancher de 0,5 (−6,02 dB) et une relâche de 120 ms. Sur le banc 16 items : actif 27,5 / 30,2 / 31,6 % (DIR / CINE / DREAM), réduction efficace moyenne −2,257 / −2,257 / −2,629 dB, pire cas −6,02 dB. L'orbite — qui porte la voix — était donc réduite avec la texture, et le dry, recalculé en complément de puissance, remontait quand le wet baissait.

## 2. Mécanisme V032 (`MusicSpatialStageV032`)

### 2.1 Budget wet et dry fixe

```
wetPRaw = orbit² + wide² + air²  (bandes mid et high complémentaires : l'orbite compte une fois)
wetNorm = 1 / sqrt(wetPRaw) si wetPRaw > 1
wetEff  = wetBase − (1 − midWetScale²) · orbit² · MID_POWER_SHARE      (plancher 0)
dryBase = sqrt(1 − wetEff)                                            (FIXE pendant le bloc)
```

- `MID_POWER_SHARE = 0,50` : part de la puissance du bus reste attribuée à la couche mid (180–1400 Hz). `midWetScale = 1 − 0,30·voiceSafe` réduit le poids wet du porteur voix, ce qui rend un peu de noyau sec.
- **Le dry n'est jamais recalculé quand le garde-fou agit.** C'était le bug de la première itération V032 : baisser le wet faisait monter le dry d'autant, les crêtes ne baissaient pas et la voix n'était pas protégée.

### 2.2 Garde-fou ciblé hiérarchique

| Élément | Valeur |
|---|---|
| Déclencheur | pic du bloc mix (rampes incluses) > `STAGE_HEADROOM = 1,06 FS` |
| Niveaux appliqués (texture, high, mid voix) | (1,00, 1,00, 1,00) → (0,85, 1, 1) → (0,72, 1, 1) → (0,62, 1, 1) → (**0,55**, 1, 1) → (0,55, **0,90**, 1) → (0,55, 0,90, **0,88**) |
| Ordre | 1. texture = largeur + air + réverbération ; 2. orbite high ; 3. orbite mid (voix) en dernier |
| Choix | premier niveau qui ramène le pic sous 1,06 FS ; sinon le niveau le plus bas ; **si réduire le wet ne baisse pas le pic, aucune réduction** (on conserve les trims précédents) |
| Attaque | 10 ms (`SPACE_TRIM_ATTACK_S`) |
| Relâche | 180 ms (`SPACE_TRIM_RELEASE_S`) |
| Rampe intra-bloc | linéaire du trim précédent au trim courant, sur les 256 échantillons |
| Dry | inchangé (`dryBase`) |
| Planchers | texture 0,55 = −5,19 dB ; high 0,90 = −0,92 dB ; voix 0,88 = −1,11 dB |

Borne théorique sur la puissance wet : si la texture domine, `20·log10(0,55) = −5,19 dB` ; si l'orbite pèse autant que la texture (50/50), les planchers high 0,90 et voix 0,88 donnent `10·log10((0,5·0,88² + 0,5·0,90² + 0,55²) / 2) ≈ −2,6 dB`. La pire réduction réellement mesurée sur le banc est **−2,13 dB** (garde-fou seul, hors `midWetScale`).

### 2.3 Télémétrie

`wetGuardGainDb` = dB de réduction effective de la **puissance wet** entre l'état pré-gardien (porteur voix déjà à `midWetScale`) et l'état appliqué (trims texture/high/voix), 0 si aucune réduction ; `wetGuardActiveBlocks`, `wetGuardMaxReductionDb` ; `appliedTextureWetTrim`, `appliedHighWetTrim`, `appliedVoiceWetTrim`, `appliedWetPower`.

## 3. Résultats mesurés (moyenne 16 items)

| Indicateur | V031 DIR / CINE / DREAM | V032 DIR / CINE / DREAM |
|---|---|---|
| Garde-fou actif (% blocs) | 27,5 / 30,2 / 31,6 | 26,6 / 31,1 / 31,8 |
| Réduction efficace moyenne | −2,257 / −2,257 / −2,629 dB | **−0,505 / −0,577 / −0,641 dB** |
| Pire réduction (max global) | −6,02 dB | **−2,13 dB** |
| Trim texture minimum moyen | 0,5 (plancher, global) | 0,882 / 0,866 / 0,867 (min global 0,56) |
| Trim high minimum | 1,000 | **1,000** (jamais déclenché) |
| Trim voix (mid) minimum | 1,000 | **1,000** (jamais déclenché) |
| Dry moyen | 0,733 / 0,439 / 0,448 | 0,769 / 0,541 / 0,546 |

- Sur le banc, la réduction est portée **uniquement par la texture** : les planchers high et voix ne sont jamais atteints (le pic est déjà ramené sous 1,06 FS par la texture, ou le garde-fou n'agit pas).
- Le pire cas (`compressed_mix` DREAMSCAPE) atteint −2,13 dB : la texture est poussée vers son plancher 0,55 mais le mix reste au-dessus de 1,06 FS (crête pré-limiteur 1,703 FS sur cet item) ; le protecteur du bus reste et le limiteur moteur prennent le relais.
- Fréquence d'activation quasi identique à V031 (le déclencheur reste un dépassement de 1,06 FS) mais **effet moyen 4 à 4,5× plus faible**.

## 4. Limites

- Le garde-fou wet ne peut pas corriger une crête portée par le dry + les basses : il ne baisse que le wet et n'agit pas si cela ne réduit pas le pic. Ces cas sont traités par le protecteur du bus reste puis par le limiteur.
- La borne −3,3 dB décrite dans l'architecture est une borne de puissance aux planchers ; la valeur mesurée la plus basse est −2,13 dB.
- `wetGuardGainDb` n'inclut pas `midWetScale` (réduction structurelle du porteur voix) : celle-ci apparaît dans `midWetScale` et `appliedDryGain`.
