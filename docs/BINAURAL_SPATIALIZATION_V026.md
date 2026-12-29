# Spatialisation binaurale v0.26 — indices appliqués au champ

**Fichier :** `app/src/main/java/com/sonicsphere/core/stage/MusicSpatialStageV026.kt` (section « D. binaural field position »). **Date :** 29 décembre 2026.

## 1. Principe

Le système auditif localise une source latérale par trois familles d'indices :

1. **ITD** (différence de temps interaurale) — le son arrive plus tôt à l'oreille proche ;
2. **ILD** (différence d'intensité interaurale) — il est plus fort à l'oreille proche ;
3. **ombre de tête** — les aigus sont atténués sur l'oreille opposée (filtrage dépendant de la fréquence).

La v0.26 applique ces trois indices **au champ spatial** (side élargi + ambiance décorrélée), jamais au centre sec (voix, caisse claire, basse, leads centrés). La scène se déplace donc **autour** d'un centre stable.

## 2. Formules implémentées

Pour un azimut lissé `az ∈ [−1, +1]` (positif = champ vers la **gauche**), actif si `|az| > 10⁻³` :

| Indice | Implémentation | Valeur à `|az| = 1` | À 48 kHz | À 24 kHz (banc) |
|---|---|---|---|---|
| ILD | `gL²/gR² = 10^(az·1,2/20)` avec `gL² + gR² = 2` (puissance constante) | **1,2 dB** de rapport de puissance (≈ 1,32:1) | — | — |
| ITD | retard fractionnaire du canal **opposé** : `|az|·0,42 ms`, interpolation linéaire entre 2 échantillons, anneau de 128 échantillons | **0,42 ms** | 20,2 échantillons | 10,1 échantillons |
| Ombre de tête | one-pole sur le canal **opposé**, coupure `16 000 − (16 000 − 2 200)·|az|` Hz | **2,2 kHz** | — | — |

- **Canal proche** : `p · g_proche` (aucun retard, aucun filtre).
- **Canal opposé** : `−p_retardé · g_opposé`, puis filtre d'ombre de tête.
- Polarité : le champ est une paire side (`+p` à gauche, `−p` à droite) ; le canal opposé garde le signe opposé.
- Le filtre d'ombre de tête ajoute une **ILD dépendante de la fréquence** (forte dans les aigus, quasi nulle sous ~1 kHz) en plus de l'ILD large bande de 1,2 dB.
- À `az = 0` : aucun retard, aucun filtre, aucun gain (`gL = gR = 1`), le chemin est identique au mode sans position.

## 3. Ce que la position déplace exactement

```
  champ total     Sf = sfLow + sfHigh
  sfLow  = gLm·lmS + leak·freeM                      (bas-médium 180 Hz – 1,4 kHz du champ)
  sfHigh = gH·hS  + leak·freeM + spread·spOut        (aigu > 1,4 kHz du champ)
  niveau 1 : p = Sf,           u = 0                 → tout le champ (> 180 Hz) est positionné
  niveau 2 : p = sfHigh,       u = sfLow·narrowBlend → seul le champ aigu est positionné ; le bas-médium reste centré
```

- `narrowBlend` (lissé τ 120 ms) passe de 0 à 1 quand le Focus Engine niveau 2 est actif (`narrowFocus`), ce qui retire progressivement `sfLow` de la partie positionnée.
- Le **centre** (`core = M + (bassF − 1)·LP2(M)`) est ajouté après, identique à gauche et à droite : il ne reçoit ni ITD, ni ILD, ni ombre de tête, ni air.
- Les **basses** (< 180 Hz, mid et side) ne sont jamais positionnées.

## 4. Amplitude de l'azimut par identité (directeur v0.26)

| Identité | Azimut | ITD maximale | Où |
|---|---|---|---|
| **DIRECTOR** | toujours **0** | 0 µs | aucun mouvement |
| **CINEMATIC** | toujours **0** | 0 µs | aucun focus, aucun mouvement |
| **DREAMSCAPE** | jusqu'à **0,85** (refrain / instrumental : `0,85·(0,72·sin(2π·u) + 0,28·sin(2π·u2))` ; couplet 0,62 ; build 0,55–0,83 ; drop 0,80 ; break / fin de phrase 0,42 ; calme 0,18) ; ×0,55 sous voix ; ×gate de prudence ; ×0,45 si drapeau souple de dérive | 0,85 × 0,42 = **0,357 ms** (directeur) ; l'étage accepte jusqu'à 0,42 ms | orbite lente à `0,095 Hz × (0,72 + 0,56·énergie) × activité` (≈ 0,07–0,16 Hz selon le passage) |

La fréquence d'orbite est **causée par la musique** : elle accélère avec l'énergie et l'activité du moment (1,15 en build/drop, 1,0 refrain/instrumental, 0,8 couplet/reprise, 0,45 break/fin de phrase, 0,25 calme). Il n'y a pas de minuterie.

## 5. Mesures (banc A/B, 14 matériaux, [AB_COMPARISONS_V026.md](AB_COMPARISONS_V026.md))

| Mesure | DIRECTOR | CINEMATIC | DREAMSCAPE |
|---|---|---|---|
| Azimut maximal appliqué (valeur absolue, 0–1) | **0,000** (14/14) | **0,000** (14/14) | **0,136 – 0,639** (14/14 ≥ 0,12) |
| ITD maximale (série de télémétrie, µs) | **0 µs** | **0 µs** | **39 – 239 µs** (bornée par la résolution du tick de 50 ms ; pic théorique 357 µs) |
| Balayage de l'équilibre du champ (dB, max − min de la série) | 0,00 | 0,00 | **3,2 – 48,6 dB** selon le matériau |
| Fréquence dominante du mouvement du champ (Hz) | — | — | **0,075 – 0,320 Hz** (fenêtre de 9,5 s : résolution ≈ 0,1 Hz ; la consigne est 0,07–0,16 Hz) |
| Amplitude du mouvement à 0,095 Hz (dB, relatif au niveau) | — | — | −28,1 … +7,2 dB |
| Écart type / résidu entre modes (niveau égalisé), pire cas | DIR↔CINE −8,85 dB | DIR↔DREAM −9,54 dB | CINE↔DREAM −10,05 dB |

**Lecture.** L'azimut et l'ITD sont **réellement non nuls** en DREAMSCAPE et **exactement nuls** en DIRECTOR et CINEMATIC ; le balayage d'équilibre du champ montre que le mouvement est mesurable dans le signal rendu. Ces chiffres prouvent une **activité binaurale** (indices appliqués, amplitude, fréquence), **pas** une perception validée : aucune écoute humaine n'a eu lieu.

## 6. Limites

- **Modèle paramétrique, pas de HRTF mesurée** : pas de fonction de transfert de tête, pas de gestion avant/arrière ni d'élévation. L'ILD large bande (1,2 dB) est modeste ; l'essentiel de l'effet latéral repose sur l'ITD (≤ 0,36 ms en DREAMSCAPE) et l'ombre de tête sur les aigus du champ.
- **Le centre ne bouge pas** : c'est voulu (voix jamais décentrée). Sur un morceau purement centré et sans champ (mono strict), la position n'a rien à déplacer ; le pseudo-spread crée d'abord un champ (étroit en mono : Δ side 0 → 0,6 pt en DREAMSCAPE = +224 dB relatif car la source est à zéro).
- **Les bas-médiums du champ** (180 Hz – 1,4 kHz) sont aussi positionnés au niveau 1 : en DREAMSCAPE, le champ bas-médium se déplace avec le reste autour du centre.
- **Mono / enceinte unique** : l'ITD et l'ombre de tête disparaissent en mono ; l'élargissement du side reste borné par le gardien (side ≤ 26 % ou source + 10 pt, corrélation ≥ 0 ou source − 0,22).
- La fréquence dominante mesurée sur 9,5 s est limitée par la résolution de la fenêtre (≈ 0,1 Hz) : elle confirme l'ordre de grandeur (mouvement lent), pas la valeur exacte de l'orbite.
- **Aucune écoute réelle, aucun test Pixel 6a / Android 16** ; « Hikaru Nara » et « I Really Want to Stay at Your House » n'ont pas été testés.
