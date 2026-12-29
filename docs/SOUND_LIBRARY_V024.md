# Bibliothèque sonore v0.24 — audit, sons améliorés et nouveaux sons

**Objet :** points 5 à 7 de la documentation V0.24 — état de la bibliothèque avant/après, liste des sons améliorés, liste des nouveaux sons. Les métadonnées et règles de compatibilité sont dans [MUSICAL_COMPATIBILITY_V024.md](MUSICAL_COMPATIBILITY_V024.md).

**Version :** `0.24.0-alpha01` (versionCode 31) · **Date :** 28 décembre 2026.
**Nature des données :** mesure hors ligne en JVM (`docs/measurements/v024/sounds_v024.csv`) ; **aucune écoute humaine**. Les WAV de contrôle sont des fichiers d'écoute (mono 24 kHz, normalisés à −1,9 dBFS) : ils permettent d'écouter chaque nouveau son et chaque son retravaillé, pas de valider la perception.

---

## 1. Avant / après

| | v0.23 | v0.24 |
|---|---|---|
| Sons dans la bibliothèque | 39 | **59** (les 39 identifiants v0.23 conservés + 20 nouveaux) |
| Moteurs de synthèse | 13 | **20** (7 nouveaux : `PLOP`, `LIQUID`, `STREAM`, `BREATH`, `GLASS`, `CHIME`, `GLITCH`) |
| Synthèse à cordes pincées | cassée (`VoiceSynth.pluck()` : rétroaction sur 4096 échantillons → fréquence ≈ 12 Hz) | **corrigée** : ligne à retard accordée, boucle filtrée, accord exact de la note |
| Sons retravaillés en synthèse | — | **6 sons existants** réorientés vers de nouveaux moteurs |
| Nouveaux sons | — | **20 sons distincts** répartis dans 7 familles |
| Métadonnées artistiques | aucune | **59 fiches** : affinités, profils acceptables, profils refusés, tags, rareté, autorisation de fin de phrase |
| Contrôle qualité | partiel | `sounds_v024.csv` (niveau, RMS, centrode, attaque, fin) + 26 WAV de contrôle (20 nouveaux + 6 retravaillés) |

La bibliothèque v0.24 reste **entièrement procédurale** : aucun échantillon externe n'est utilisé pour les sons de scène (voir [OPEN_SOURCE_V024.md](OPEN_SOURCE_V024.md)).

---

## 2. Audit des 39 sons v0.23 et sons améliorés

### 2.1 Constats de l'audit

| Constat | Sons concernés | Correction v0.24 |
|---|---|---|
| Fréquence de corde pincée ≈ 12 Hz au lieu de la note (rétroaction sur 4096 échantillons) | `HARP_PLUCK`, `PLUCKED_STRING`, `ARPEGGIO` | `VoiceSynth` réécrit : `pluck()` = ligne à retard accordée sur `sr / freq`, boucle filtrée, enveloppe d'attaque/relâche ; note juste, timbre de corde. |
| Goutte d'eau trop proche d'un clic électronique | `WATER_DROP` | Moteur **`PLOP`** : bulle qui monte (sinus à fréquence ascendante), « plop » rond, micro-bulle secondaire, attaque douce 45 ms, décroissance 140 ms. |
| Pluie fine perçue comme un grésillement continu | `RAIN_FINE` | Moteur **`STREAM`** : événements granulaires irréguliers (patter), pas de bruit blanc permanent. |
| Vague calme bouclée / artificielle | `WAVES_CALM` | Moteur **`LIQUID`** : houle unique avec écume et bulles, attaque 1,1 s, décroissance 1,6 s. |
| Vent léger trop « bruit blanc » | `WIND_LIGHT` | Moteur **`BREATH`** : souffle à bandes de formants, niveau et filtre varient lentement. |
| Brume sans identité | `MIST` | Moteur **`BREATH`** : voile de brume en formants. |
| Verre strident | `GLASS_RESONANCE` | Moteur **`GLASS`** : partiels inharmoniques contrôlés, attaque douce, partiels hauts limités en niveau. |

### 2.2 Liste des 6 sons retravaillés

| Identifiant | Nom | Moteur v0.23 | Moteur v0.24 | Ce qui change |
|---|---|---|---|---|
| `water_drop` | Goutte d'eau | `CHIRP`/`NOISE` (clic) | **`PLOP`** | Bulle montante + plop + micro-bulle ; attaque 45 ms. |
| `rain_fine` | Pluie fine | `NOISE` | **`STREAM`** | Patter granulaire irrégulier, jamais un grésillement continu. |
| `waves_calm` | Vague calme | `NOISE` | **`LIQUID`** | Houle unique avec bulles et écume, sans boucle. |
| `wind_light` | Vent léger | `NOISE` | **`BREATH`** | Souffle de vent court en bandes de formants. |
| `mist` | Brume | `NOISE` | **`BREATH`** | Voile de brume en formants. |
| `glass_resonance` | Résonance de verre | `BELL` | **`GLASS`** | Partiels de verre adoucis, attaque progressive, moins d'aigus. |

S'y ajoutent, sans changement d'identifiant ni de famille : `HARP_PLUCK`, `PLUCKED_STRING` et `ARPEGGIO`, dont la synthèse à corde pincée est réparée par la réécriture de `VoiceSynth.pluck()`.

Les 30 autres sons v0.23 sont **conservés** (mêmes identifiants, mêmes familles, même enveloppe globale) ; la réécriture commune de `VoiceSynth` (oscillateurs, enveloppes, fades) s'applique à tous, et les portes de qualité v0.23 (durée, crête, RMS, centrode, attaque et fin silencieuses, énergie répartie) restent vérifiées pour les 59 sons.

---

## 3. Nouveaux sons v0.24 (20)

Chaque nouveau son a une synthèse propre (moteur + paramètres dédiés), jamais une copie d'un son existant. Famille, moteur, durée et rôle sont ceux de `StageModels.kt`.

### 3.1 Eau et nature (5)

| Identifiant | Nom | Moteur | Durée | Rôle |
|---|---|---|---|---|
| `water_plop_deep` | Goutte d'eau profonde | `PLOP` | 2,0 s | Plop rond et profond : bulle qui remonte. |
| `water_ripple` | Ondes aquatiques | `LIQUID` | 4,8 s | Ondelettes qui s'élargissent à la surface. |
| `rain_on_leaves` | Pluie sur feuilles | `STREAM` | 4,2 s | Patter fin et irrégulier sur le feuillage. |
| `wind_in_leaves` | Vent dans les feuilles | `STREAM` | 3,6 s | Frôlement de feuilles porté par une brise. |
| `gentle_waves` | Vagues délicates | `LIQUID` | 5,2 s | Houle douce avec écume. |

### 3.2 Atmosphères (4)

| Identifiant | Nom | Moteur | Durée | Rôle |
|---|---|---|---|---|
| `ethereal_halo` | Halo harmonique | `PAD` | 6,0 s | Halo chaud en quinte, sans attaque. |
| `air_veil` | Voile aérien | `BREATH` | 5,0 s | Souffle large et lent, jamais un bruit blanc. |
| `suspended_resonance` | Résonance suspendue | `GLASS` | 5,4 s | Verre tenu, vibrato lent, longue traîne. |
| `celestial_texture` | Texture céleste | `PAD` | 6,2 s | Nappe céleste en quinte et octave. |

### 3.3 Cristallin et mélodique (2)

| Identifiant | Nom | Moteur | Durée | Rôle |
|---|---|---|---|---|
| `glass_harp` | Harpe de verre | `PLUCK` | 2,8 s | Corde de verre pincée, brillante puis douce. |
| `crystal_notes` | Notes cristallines | `CHIME` | 4,4 s | Quatre notes de cristal espacées. |

### 3.4 Organique (1)

| Identifiant | Nom | Moteur | Durée | Rôle |
|---|---|---|---|---|
| `ethereal_piano` | Piano éthéré | `PIANO` | 4,6 s | Piano lointain, marteau feutré, longue résonance. |

### 3.5 Électronique et futuriste (3)

| Identifiant | Nom | Moteur | Durée | Rôle |
|---|---|---|---|---|
| `deep_pulses` | Pulsations profondes | `SEQ_PULSE` | 4,0 s | Six impulsions basses feutrées. |
| `atmospheric_arp` | Arpège atmosphérique | `SEQ_PLUCK` | 3,6 s | Arpège lent, cordes de synthèse feutrées. |
| `subtle_glitch` | Glitch musical discret | `GLITCH` | 1,6 s | Micro-cellules mélodiques, jamais du bruit. |

### 3.6 Cinématique (2)

| Identifiant | Nom | Moteur | Durée | Rôle |
|---|---|---|---|---|
| `deep_resonance` | Résonance profonde | `STRING` | 5,4 s | Contrebasses et cors, nappe grave contenue. |
| `cinematic_end` | Fin cinématique | `PAD` | 4,6 s | Accord ouvert qui s'éteint doucement. |

### 3.7 Textures spatiales abstraites (3)

| Identifiant | Nom | Moteur | Durée | Rôle |
|---|---|---|---|---|
| `orbital_resonance` | Résonance orbitale | `GLASS` | 4,8 s | Verre lointain qui tourne. |
| `spherical_propagation` | Propagation sphérique | `LIQUID` | 5,0 s | Trois anneaux d'onde successifs. |
| `diffuse_cloud` | Nuage diffus | `BREATH` | 5,6 s | Masse d'air mouvante sans souffle permanent. |

---

## 4. Contrôle qualité

- **CSV** : [docs/measurements/v024/sounds_v024.csv](measurements/v024/sounds_v024.csv) — 59 lignes : famille, moteur, durée, crête de base, envoi de réverbération, crête mesurée, RMS, centrode spectral, ratio des 48 premiers échantillons, ratio des 6 derniers ms, tags, rôle.
- **WAV de contrôle** : `docs/measurements/v024/wav/sounds/qc_<id>.wav` — 20 nouveaux sons + 6 sons retravaillés, mono 24 kHz 16 bits, normalisés à −1,9 dBFS pour l'écoute comparative.
- **Portes automatiques** (tests `V023StageTest` et `V024StageTest`) : pour les 59 sons — durée 0,8–7 s, crête 0,02–0,998, RMS > −50 dBFS, valeurs finies, départ et fin à zéro (48 premiers échantillons < 0,25 × crête ; 6 derniers ms < 0,20 × crête), énergie des 80 premiers % > 0,5 × RMS total ; centrodes bornés par son (SUB_DROP 20–260 Hz, CINEMATIC_IMPACT 30–700 Hz, LOW_PIANO 60–1200 Hz, SOFT_BELL 500–2500 Hz, GLASS_RESONANCE > SOFT_BELL, WATER_DROP 300–2500 Hz, WHOOSH 250–5000 Hz, MIST / WIND_LIGHT / DISTANT_THUNDER < 7500 Hz, tonnerre < 900 Hz) ; au moins 15 centrodes distincts (arrondis à 50 Hz) parmi les 59 sons ; familles et métadonnées présentes pour les 59.

### 4.1 Résultats mesurés

Voir la section « Résultats mesurés » ajoutée à partir de `sounds_v024.csv` dans [AB_COMPARISONS_V024.md](AB_COMPARISONS_V024.md#sons) (niveaux, centrodes, attaques) et la ligne de synthèse ci-dessous.

**Synthèse mesurée (`sounds_v024.csv`, 59 sons, tirage hors ligne 48 kHz, JVM)** :

- 59 sons mesurés : 19 familles de moteurs, 20 nouveaux sons, 6 sons existants migrés vers un moteur refondu (`water_drop` → PLOP, `rain_fine` → STREAM, `waves_calm` → LIQUID, `wind_light` et `mist` → BREATH, `glass_resonance` → GLASS).
- Crêtes mesurées : −17,51 à −3,31 dBFS ; RMS : −37,23 à −16,01 dBFS ; centrodes spectraux : 556 Hz (`sub_drop`) à 9 753 Hz (`arpeggio`), 43 centrodes distincts à 50 Hz près.
- Attaques et fins : ratio maximal des 48 premiers échantillons = 0,133 × crête (< 0,25 requis) ; ratio maximal des 6 dernières ms = 0,043 × crête (< 0,20 requis) : aucun clic de départ ou d'arrêt mesuré.
- Répartition : NATURE 11, AÉRIEN 10, CINÉMATIQUE 9, ÉLECTRONIQUE 9, CRISTALLIN 7, ABSTRAIT 7, ORGANIQUE 6.
- Moteurs : PAD 9, NOISE 5, LIQUID 4, BREATH 4, BELL 4, STRING 4, STREAM 3, SEQ_CHIRP 3, PLUCK 3, GLASS 3, MODAL 3, SEQ_PULSE 3, PLOP 2, PIANO 2, SEQ_PLUCK 2, CHIRP 1, SEQ_BELL 1, SUB 1, CHIME 1, GLITCH 1.
- Exemples retravaillés : `rain_on_leaves` (STREAM, centrode 5 333 Hz, crête −6,00 dBFS), `rain_fine` (STREAM, 3 334 Hz), `wind_in_leaves` (STREAM, 2 890 Hz), `glass_resonance` (GLASS, 2 506 Hz), `water_drop` (PLOP, 2 574 Hz), `waves_calm` (LIQUID).
- Banque de contrôle acoustique : 26 WAV mono 24 kHz 16 bits dans `docs/measurements/v024/wav/sounds/` (20 nouveaux + 6 retravaillés), normalisés à −1,9 dBFS.

**Ce que ces chiffres ne disent pas** : aucun jugement de naturel ou de plaisir d'écoute ; aucune écoute humaine n'a été faite. Voir [TEST_PROTOCOL_V024.md](TEST_PROTOCOL_V024.md) pour l'écoute comparative restant à mener.

---

## 5. Limites

- **Synthèse procédurale uniquement** : pas d'échantillons enregistrés (pas de banque externe). Les sons « nature » sont des synthèses réalistes, pas des enregistrements de terrain.
- **Pas d'écoute humaine** : les portes automatiques garantissent niveau, enveloppe, spectre et absence de discontinuité numérique ; elles ne garantissent ni le naturel perçu ni le plaisir d'écoute. Les WAV de contrôle servent à cette évaluation (voir [TEST_PROTOCOL_V024.md](TEST_PROTOCOL_V024.md)).
- **Centroïde** : estimé par DFT sur 4096 échantillons au milieu du son (48 kHz) ; c'est un indicateur de brillance, pas une description complète du timbre.
- **WAV de contrôle normalisés** : le gain d'écoute (−1,9 dBFS) n'est pas le niveau réel d'usage dans le bus (voir `base_peak` et le plafond de scène).
