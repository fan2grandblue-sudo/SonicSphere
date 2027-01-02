# Voix et basses — V0.42.0-alpha01

**Portée :** JVM desktop, 48 kHz, blocs 256, 11 signaux synthétiques du banc voix/basses
(`voice_only`, `bass_only`, `voice_bass_sync`, `voice_sustained_bass`, `voice_kicks`,
`rich_voice_bass`, `strong_bass_transients`, `dynamic_mix`, `electronic_drop`, `fast_transition`,
`compressed_mix`), 3 modes. **Aucun morceau réel, aucune écoute humaine, aucun Pixel 6a.**
La « voix » est la bande 300–3400 Hz du mix, pas un stem séparé : aucune séparation de sources
n'est revendiquée. Aucune coupe globale des basses, aucun boost dynamique vocal, aucune protection
désactivée.

## 1. Changements V0.42 et ablation du side lift wet

1. **Morphée M/S post-limiteur sur le mix entier supprimée** (V0.41 `postSideWiden`, 1,90 dB max,
   atténuation du mid jusqu'à −2,6 dB).
2. **Side lift wet par geste supprimé** (`WET_GESTURE_SIDE_EXTRA_DB_V042` : 2,60 dB essayé puis
   ramené à 0, code retiré). C'est une décision issue de la mesure, pas d'un chiffre de largeur.

Ablation mesurée (banc 11 signaux, `V042BassVocalTest`, même reste du code) :

| Variante | Step vocal DIR/CINE/DREAM | p05 voix | Delta voix | Delta basses | Ducking | Side moyen |
|---|---|---|---|---|---|---|
| V0.42 avec side lift wet 2,60 dB | 1,868 / 2,765 / 3,553 | 0,064 / −0,077 / 0,058 | 1,508 / 1,823 / 2,111 | −0,170 / −0,185 / −0,142 | −0,473 / −0,719 / −0,640 | 9,9 / 17,5 / 18,3 % |
| **V0.42 sans side lift (retenu)** | **1,766 / 2,249 / 2,765** | **0,120 / −0,101 / 0,016** | **1,450 / 1,591 / 1,796** | **−0,178 / −0,206 / −0,179** | **−0,455 / −0,657 / −0,545** | **8,8 / 15,9 / 16,7 %** |

Le side lift augmentait l'énergie wet (mid inchangé) pendant les gestes, donc le niveau de la
bande voix : il dégradait le step vocal de +0,10/+0,52/+0,79 dB et le ducking. Il est retiré.
3. `sidePanScale` restauré aux paramètres V0.40 (τ 0,40 s, fade 2,5 → 9,0 dB, 0,80 max).
4. `azBias*` supprimé (voir `STEREO_FOCUS_V042.md`).

## 2. Mesures (`bass_vocal_v042.csv`, moyennes 11 signaux)

| Mode | Version | Step vocal steady (dB) | p05 voix (dB) | Delta voix (dB) | Delta basses (dB) | Ducking voix/basses (dB) | Low lim actif (%) | Low lim GR max (dB) |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| DIRECTOR | V0.34 | 2,127 | −0,407 | 0,706 | −0,278 | −0,417 | 0,0 | 0,00 |
| DIRECTOR | V0.37 | 1,892 | 0,137 | 1,176 | −0,265 | −0,343 | 20,5 | −1,38 |
| DIRECTOR | V0.38 | 1,872 | 0,075 | 1,163 | −0,273 | −0,329 | 14,9 | −1,46 |
| DIRECTOR | V0.40 | 1,843 | 0,082 | 1,132 | −0,225 | −0,394 | 7,4 | −0,86 |
| DIRECTOR | V0.41 | 1,977 | 0,083 | 1,487 | −0,200 | −0,434 | 7,5 | −0,87 |
| **DIRECTOR** | **V0.42** | **1,766** | **0,120** | **1,450** | **−0,178** | **−0,455** | **7,4** | **−0,86** |
| CINEMATIC | V0.40 | 2,363 | −0,020 | 1,394 | −0,210 | −0,594 | 7,6 | −0,86 |
| CINEMATIC | V0.41 | 2,577 | 0,023 | 1,721 | −0,351 | −0,584 | 8,1 | −0,91 |
| **CINEMATIC** | **V0.42** | **2,249** | **−0,101** | **1,591** | **−0,206** | **−0,657** | **7,9** | **−0,90** |
| DREAMSCAPE | V0.40 | 3,124 | 0,064 | 1,644 | −0,194 | −0,554 | 8,0 | −0,89 |
| DREAMSCAPE | V0.41 | 3,403 | 0,006 | 1,977 | −0,386 | −0,504 | 8,4 | −0,95 |
| **DREAMSCAPE** | **V0.42** | **2,765** | **0,016** | **1,796** | **−0,179** | **−0,545** | **8,3** | **−0,86** |

Valeurs complètes V0.34/V0.37/V0.38 dans le CSV. TP max **0,9796/0,9797/0,9796**, 0 écrêtage ;
ITD voix 0 µs (désactivé, télémétrie honnête) ; gate balance 1.

### Améliorations réelles vs V0.41

- **Stabilité vocale (step steady)** : 1,766/2,249/2,765 dB contre 1,977/2,577/3,403 V0.41
  (**−0,211/−0,328/−0,638 dB**) et 1,843/2,363/3,124 V0.40 (**mieux que V0.40 dans les 3 modes**).
  Le seuil pré-enregistré `≤ V0.41 + 0,005`, `≤ V0.40 + 0,03`, `≤ V0.37 + 0,05` passe.
- **p05 voix** : DIRECTOR 0,120 (meilleur que V0.41 0,083 et V0.40 0,082) ; DREAMSCAPE 0,016
  (≈ V0.41 0,006, sous V0.40 0,064) ; CINEMATIC −0,101 (recul vs V0.41 +0,023 et V0.40 −0,020).
- **Énergie des basses** : delta −0,178/−0,206/−0,179 dB contre −0,200/−0,351/−0,386 V0.41 :
  la baisse CINE/DREAM de V0.41 est corrigée (≈ V0.40 −0,210/−0,194 ; DIR meilleur que V0.40).
- **Delta voix** : 1,450/1,591/1,796 contre 1,487/1,721/1,977 V0.41 (baisse), mais au-dessus de
  V0.40 (1,132/1,394/1,644) : la couche wet voice-carrier statique V0.41 reste en place ; ce n'est
  pas un boost dynamique ajouté en V0.42.
- **Limiteur bas** : 7,4/7,9/8,3 % (V0.41 7,5/8,1/8,4 ; V0.40 7,4/7,6/8,0), GR max −0,86/−0,90/−0,86 dB.
  `voice_sustained_bass` : 0 % d'activation, GR 0 (passe) ; kicks : actif et réduction réelle
  (test dédié passe).

### Régression résiduelle : ducking

`voice_duck_bass_db` moyen : **−0,455/−0,657/−0,545 dB** contre −0,434/−0,584/−0,504 V0.41 et
−0,394/−0,594/−0,554 V0.40. DIR et CINE sont **pires que V0.41** (−0,021/−0,073 dB), DREAM pire que
V0.41 (−0,041) mais meilleur que V0.40 (+0,009). L'assertion pré-enregistrée
`ducking V0.42 ≥ V0.41 − 0,012 dB` **échoue** et n'a pas été élargie ; `V042BassVocalTest` reste
donc en échec sur ce point (les 4 autres tests de la classe passent).

Détail par signal, CINEMATIC (V0.41 → V0.42) : `rich_voice_bass` −0,314 → −0,401 ;
`voice_bass_sync` −0,735 → −0,844 ; `voice_kicks` −0,927 → −1,090 ; `voice_sustained_bass`
−0,491 → −0,446 ; en revanche `compressed_mix` +0,736 → +0,480 (mieux), `dynamic_mix` +0,766 →
+0,554 (mieux), `strong_bass_transients` −2,552 → −2,291 (mieux), `voice_only` −0,025 → −0,242
(pire : signal sans source de basses, la métrique y mesure la modulation basse interne de la voix).
La moyenne est donc portée par les signaux voix+basses et par `voice_only`. Cause probable :
V0.41 modulait le gain mid du mix (donc la bande voix) avec la vitesse d'azimut, couplant
artificiellement le gain vocal au mouvement ; sa suppression retire ce couplage. Ce n'est pas une
baisse réelle de voix sous les basses ajoutée par V0.42 (le limiteur bas et le rider sont
inchangés), mais **le critère 7 n'est que partiellement satisfait** : stabilité et basses
améliorées, ducking moyen dégradé. Cause exacte à confirmer par étage (non totalement isolée).

## 3. Cas `compressed_mix` (obligatoire)

| Mode | Delta voix (dB) | Delta basses (dB) | Step voix | Low lim actif | GR max bas | Garde TP active | TP max | Clips |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| DIRECTOR | −3,825 | −3,200 | 1,709 | 47,6 % | −6,021 dB | 99,9 % | 0,9796 | 0 |
| CINEMATIC | −3,902 | −3,140 | 1,743 | 47,2 % | −6,021 dB | 99,9 % | 0,9796 | 0 |
| DREAMSCAPE | −4,145 | −3,159 | 1,700 | 47,4 % | −6,021 dB | 99,9 % | 0,9796 | 0 |

Le mix très compressé reste le point dur : la garde TP agit sur 99,9 % des blocs et réduit la
voix de 3,8–4,1 dB (V0.41 : −3,66/−3,6/−3,88). La protection reste prioritaire ; pas de
contournement. Aucun clip.

## 4. Étapes (`bass_vocal_stagestaps_v042.csv`, 5 signaux, CINEMATIC) et sous-tests

Les étapes 03–05 sont des bus parallèles (instantanés), pas une chaîne additive. Exemple
`voice_kicks` (delta voix / delta basses / TP) :

| Étape | Delta voix | Delta basses | TP |
|---|---:|---:|---:|
| `01_input` | 0,000 | 0,000 | 0,9200 |
| `03_low_bus_after_split` | −28,105 | −1,280 | 0,5839 |
| `04_dry_core` | −1,142 | −11,001 | 0,5408 |
| `05_wet_sources` | −0,608 | −14,674 | 0,5227 |
| `06_spatial_pre_balance` | +5,904 | −6,822 | 1,0345 |
| `07_rest_pre_limiter` | +3,838 | −8,508 | 0,7720 |
| `08_low_post_limiter` | −28,113 | −1,343 | 0,5852 |
| `09_rest_post_limiter` | +3,863 | −8,509 | 0,7720 |
| `10_pre_guard` | +4,043 | +0,282 | 1,1895 |
| `11_final_guard` | +4,021 | +0,187 | 0,9771 |

`compressed_mix` : pré-garde TP 1,8267 (voix −0,948 dB), garde finale 0,9798 (voix −3,514 dB pour
cette capture de référence CINE ; le banc complet donne −3,902 dB). C'est le seul signal du capture
avec une perte vocale forte due à la garde.

`voice_limiter_corr_v042.csv` (V0.42 seul) : sur `voice_kicks/DIRECTOR`, gain voix moyen +3,43 dB,
écart-type 2,68 dB, p05 +1,67 dB, ducking blocs basses actives −1,25 dB, corrélations avec niveau
basses −0,34, limiteur bas +0,015, rider +0,225, limiteur rest 0,000, garde TP +0,100 (le rider est
le principal modulateur corrélé aux basses). Fichier non comparatif (V0.42 seulement) — limite.

## 5. Limites

- Banc synthétique ; métriques de bande, pas de perception.
- Ducking moyen dégradé vs V0.41 (test en échec assumé, seuil non élargi) ; p05 CINEMATIC négatif.
- `compressed_mix` : perte vocale sous garde TP toujours forte.
- Le « side lift wet » a été retiré : largeur en gestes réduite (voir `SPATIALIZATION_V042.md`),
  compromis assumé au profit de la stabilité vocale.
