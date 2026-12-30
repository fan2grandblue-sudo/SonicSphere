# Audit v0.30 — diagnostic comparatif v0.27 / v0.28 / v0.29 et cartographie du chemin audio

Date : 29 décembre 2026. Périmètre : code Kotlin du dépôt, campagnes de mesures JVM v0.27/v0.28/v0.29
(`docs/measurements/v027..v029/`) et banc v0.30 (`docs/measurements/v030/`). Aucune écoute humaine,
aucun Pixel 6a, aucun morceau commercial n'a été utilisé. Les retours d'écoute de l'utilisateur sont
traités comme des symptômes à expliquer, pas comme des causes établies.

## 1. Synthèse comparative

| Sujet | v0.27 | v0.28 | v0.29 | v0.30 |
|---|---|---|---|---|
| Chemin SMART actif dans l'app | `MusicSpatialStageV027` | `MusicSpatialStageV028` | `MusicSpatialStageV029` (désactivé dans `EngineHub` depuis v0.30) | **`MusicSpatialStageV030`** (`enableSpatialV029=false, enableSpatialV030=true`) |
| Anciens presets 3D/4D/8D/16D/360 | Chemin `EngineCore` séparé, conservé | idem | idem | **conservés et rendus** dans `presets_v030.csv` (aucune suppression) |
| Spatialisation | Unités spatiales + lit 16D, mouvements amples | HRTF/side boost, amplitude corporelle bridée | Gestes non centrés, az corps limité, pas de 3e couche aiguë | 3 unités (corps, aigu, **air** contre-phase), HRTF complète, gestes zéro-centrés, 15 gestes |
| Équilibre gauche/droite | Dépend du preset / de l'analyse | Dérive possible | Gestes non centrés, `resetGestures()` ne remet pas `gSeq` ; orientation résiduelle | Gestes à enveloppe `sin²(πp)`, paires symétriques LR/RL, état neutre au centre ; **aucune compensation arbitraire de canal** ; |Δ balance| ≤ 0,49 dB sur le panneau A/B |
| Reverb Room | Présente / coupée selon états | Réinitialisée en musique, queue coupée (~150 ms) | **toujours demandée** (`-22..-6 dB`, QC > 95 % des ticks actifs) | Demande **−60 dB = off**, gate par section/mode, montée 150 ms / descente 1,0 s, **queue tenue** en pause (56 ticks), reset après extinction |
| Gardien | Veto/trim sur variations musicales | Veto-neutre jusqu'à 57,6 % | Trim 0,45–1,0 sur variations normales (19 % moyen, 78 % mélancolique, 91 % piano calme) | **technique uniquement** : urgence > 2,5 FS / non fini (450 ms neutre), coupure, dérive persistante az≈0, ΔRMS > 3,2/5,0 dB ; plancher de trim 0,70 ; drapeaux musique **diagnostiques** |
| Voix/basses | Trim global lié aux kicks | Trim/veto global | `restTrim` 10 ms/400 ms + `restMakeup` 0,3–3,0 τ 120 ms + rider ±2 dB : pompage résiduel voix | `restTrim` 20 ms/500 ms plancher 0,55 ; rider 0,86–1,20 τ 0,5 s ; makeup 0,70–1,50 sur **mémoire longue 1,5 s** ; `bassTrimDb` directeur = **0 dB** ; limiteur prédictif sans clamp |
| Limiteur | Look-ahead | Look-ahead | Attaque `1−exp(−3/L)`, ~5 % résiduel + clamp dur 0,97 (craquements sur crêtes chaudes) | Cible d'attaque `(plafond/crête)×0,9998`, tenue tant que la crête dépasse le plafond, compteur `clampedSamples` = **0** sur les tests de crête |

## 2. Cartographie du chemin audio réel (v0.30)

```
Source (MediaPlayer / import local / capture externe)
  └─ EngineHub : buffer audio → EngineCore.render(blocs 256, 48 kHz)
        ├─ SmartEngine.update … (thread contrôle, 64 ms)
        │     analyze(l,r) → SignalAnalyzer (features, publiées ~43 ms)
        │     tick(nowMs, positionMs, playing) :
        │        └─ SmartSpatialSystemV030.update(...)
        │              ├─ MusicEventDetectorV023 / MusicProfileAnalyzerV024
        │              ├─ MusicAnalysisEngineV030 → MusicStateV030 (section UNKNOWN…, transitions, émotions, instruments)
        │              ├─ SpatialScoreFollowerV030.update(position, playing, liveState) → ScoreHintV030 (non contraignant)
        │              └─ SmartSpatialDirectorV030.update(snap, metrics, ctx, …, scoreHint)
        │                    ├─ AudioQualityGuardianV030.evaluate(télémétrie) → rapport technique
        │                    └─ SpatialDirectiveV030 (orbite, largeur, az corps/aigu/air, distance, reverb, side, geste)
        │        → EngineHub pousse la directive et la télémétrie ; EngineCore.setMusicSpatialV030(d)
        └─ EngineCore.render → MusicSpatialStageV030.process(blocs 256) :
              1) mesure entrée + split LR4 180 Hz (basses) et split 1400 Hz (corps/aigu)
              2) basses : gain unité (directeur envoie bassTrimDb = 0) → lowOut
              3) 3 × SpatialUnit (corps 180–1400 Hz, aigu >1400 Hz, air contre-phase) + WideUnit + ReverbUnit
              4) mix wet/dry normalisé (dryG = sqrt(1−wetP)), side boost, Reverb Room (wet L/R)
              5) passe 3a : largeur M/S sur la couche sans basses + reverb
              6) trim de crête lent et auto-level long terme sur la **couche sans basses uniquement**
              7) rider RMS lent (0,86–1,20) résolvant l'énergie d'entrée, sortie flottante sans clamp
              8) lowOut + couche spatiale → limiteur look-ahead 0,97 d'EngineCore → sortie
```

- **SMART actif** : `EngineHub` active `enableSpatialV030=true` et `enableSpatialV029=false` ; les étages
  V027/V028/V029 restent compilés et testés (compatibilité, bancs A/B) mais ne sont pas chaînés en
  parallèle sur la sortie de l'application. Le limiteur prédictif n'est activé par `EngineCore` que
  lorsque `MusicSpatialStageV030` est actif (`limiter.predictiveAttack = musicSpatialV030Pending != null`) :
  les chemins v0.25–v0.29 conservent leur limiteur historique, ce qui garde leurs tests de stabilité
  verts (le test `V029StabilityTest` avait échoué avec le limiteur prédictif appliqué aussi à v0.29).
- **SMART inactif / anciens presets** : `EngineCore` applique les couches `EffectType` du mode choisi
  (SPATIAL_3D, ORBIT_4D, ORBIT_8D, LAYER_16D, IMMERSIVE_360, REVERB, BINAURAL…). Ces modes sont
  réellement exécutés (rendus dans `docs/measurements/v030/presets_v030.csv` et WAV associés).
- **Pas de « Dolby Atmos »** : le seul mode apparenté est `IMMERSIVE_360` (« Atmos-inspired »), non
  certifié Dolby, sans décodage Atmos ni séparation d'objets.
- **Thread audio** : le suivi de score, l'analyse musicale, le directeur, le gardien et le cache de
  connaissances s'exécutent sur le thread de contrôle ; la pré-analyse de fichier s'exécute sur un
  exécuteur d'arrière-plan (`scoreExecutor`). Aucun appel réseau n'existe dans l'application (aucune
  permission `INTERNET`).

## 3. Explication des régressions et des symptômes d'écoute

### 3.1 Morceaux orientés à droite / à gauche, changement de côté
En v0.29, les gestes n'étaient pas centrés en moyenne et `resetGestures()` ne réinitialisait pas le
compteur de geste (`gSeq`) : un morceau pouvait hériter d'une orientation résiduelle, et la trajectoire
elle-même n'avait pas de moyenne nulle garantie. En v0.30 chaque geste est une forme à enveloppe
`sin²(πp)` (0 au début, 0 à la fin, moyenne nulle) ; les balayages existent en paires symétriques
gauche→droite / droite→gauche, les cercles/spirales/huits sont parcourus symétriquement, et l'état de
repos est le centre. Les tests vérifient sur source mono que |az moyen| reste faible (panel A/B :
|moyenne az| ≤ 0,131 sur extrait court, ≤ 0,015 sur `structured_track`, |Δ balance| ≤ 0,49 dB) **sans
aucune compensation du canal opposé**. Une dérive résiduelle de source (fichier large ou asymétrique)
n'est pas « corrigée » arbitrairement : elle est documentée (ex. `calm_piano` entrée +2,83 dB, sortie
+2,76 dB).

### 3.2 Spatialisation 3D moins perceptible, effets 4D/8D/16D/360 « disparus »
La v0.29 avait réduit l'amplitude du corps, supprimé la troisième couche aiguë et accéléré/élargi les
gestes sans restaurer la contre-phase aiguë ; les anciens presets, eux, n'étaient plus le chemin SMART.
En v0.30 : (1) les anciens presets restent intacts et fonctionnels (rendus 5/5, 0 échec, mouvement 8D
max |balance| 9,7–10,3 dB) ; (2) le chemin SMART utilise trois `SpatialUnit` (corps, aigu, air
contre-phase), un HRTF complet et des amplitudes jusqu'à 1,0 (CINEMATIC), 0,86 (DREAMSCAPE), 0,34
(DIRECTOR) pour le corps. Mesures : az max 0,48 (CINÉMATIQUE) / 0,42–0,44 (DREAMSCAPE) contre 0,08–0,21
(DIRECTOR) ; side boost 2,3–5,1 dB sur matériaux centrés ; largeur de scène (side %) 9,0→15,1→17,8 % sur
`structured_track`. Sur les sources déjà très larges/décorrélées (corrélation < 0,78 ou side > 0,45),
largeur et side boost sont **réduits** (facteur minimal 0,12) pour éviter d'ajouter du côté brut.

### 3.3 DIRECTOR et CINEMATIC trop similaires
En v0.29 les deux modes partageaient le même vocabulaire et les mêmes priorités de gestes. En v0.30 les
modes ont des voix, poids, durées et politiques de réverbération distincts (voir
`docs/ARTISTIC_DIRECTION_V030.md`) : CINÉMATIQUE amplitude 2–5× DIRECTOR sur l'azimut et side boost
supérieur de > 0,3 dB sur les matériaux centrés ; DREAMSCAPE combine gestes plus variés, couche air
maximale (0,34 vs 0,10 DIRECTOR) et Reverb Room plus présente ; DIRECTOR reste le plus retenu.

### 3.4 Reverb Room constamment présente
En v0.29, le directeur demandait toujours une réverbération (`REVERB_MIN_DB=-22`, `MAX=-6`) et le QC
v0.29 exigeait > 95 % de ticks actifs. En v0.30 la demande peut être **−60 dB (off)** ; la politique
`roomDepthFor` dépend de la section, du mode et de la protection de voix. Mesures : sur le panneau
stabilité v0.29 0 % de ticks off, v0.30 0–70 % selon item ; sur la piste structurée A/B, DIRECTOR 6,7 %
off, CINÉMATIQUE/DREAMSCAPE 4,3 % ; `electronic_dense` DIRECTOR 100 % off, CINÉMATIQUE/DREAMSCAPE 70 %.
La sortie de l'étage utilise une montée 150 ms / descente 1,0 s ; à l'arrêt ou en pause, le gain wet est
**tenu** et seule la queue naturelle de `ReverbUnit` décroît (56 ticks de maintien mesurés, queue
−32,3 / −41,1 / −54,4 / −76,1 dBFS à 0,15–0,35 / 0,5–0,85 / 1,1–1,6 / 2,5–3,0 s). Aucune coupure
brutale : 0 dropout > 12 dB/64 ms sur les items musicaux du panneau.

### 3.5 Basses, voix et craquements
Causes identifiées dans le code v0.29 : (a) le limiteur n'atteignait sa cible qu'à ~95 % avant la crête
(retard de look-ahead) et le **clamp de sécurité** à 0,97 écrêtait les crêtes chaudes ; (b) `restTrim`
très rapide (10 ms/400 ms) et `restMakeup` 0,3–3,0 τ 120 ms modulaient la couche sans basses au rythme
des kicks ; (c) le rider RMS ±2 dB pouvait corriger à chaque bloc ; (d) le gardien trimm­ait la scène
sur de simples variations musicales. En v0.30 : limiteur prédictif (cible sous le plafond, tenue tant
que la crête dépasse, `clampedSamples=0` dans le test de crête), `restTrim` 20 ms/500 ms plancher 0,55,
makeup sur mémoire 1,5 s (0,70–1,50), rider 0,86–1,20 τ 0,5 s, `bassTrimDb=0` (aucune baisse de basses
décidée par le directeur), plus aucun veto/trim gardien sur la musique. Résultats : 0 écrêtage, crête
≤ 0,9701, GR limiteur ≤ 6,6 dB (max sur master déjà saturé `compressed_mix`), 0–0,8 % de neutre
(silence uniquement), 0 % veto. Sur `hot_bass_voice` : couplage voix/basses moyen −0,47 → −0,34
(moins de réduction de voix synchronisée avec les kicks) ; p05 voix > −0,8 dB ; Δ sub ≈ −0,3 dB.
Limites restantes : sur un master déjà brickwallé (`brickwall_pop`, `compressed_mix`), le limiteur
travaille encore (−1,2 / −4,5 dB RMS, GR ~4 / 6,4 dB, couplage résiduel jusqu'à −0,84) : c'est le prix
de la protection contre l'écrêtage, pas un pompage ajouté ; les gestes plus rapides de v0.30 font varier
la somme stéréo de la bande voix sur une voix tenue synthétique (oscillations 205/min, pas max 2,9 dB,
p05 −0,32 dB) — mouvement spatial intentionnel, pas disparition de voix, mais à vérifier à l'écoute.

## 4. Reverb Room et problèmes voix/basses : causes indépendantes
L'A/B reverb on/off (`reverb_ab_v030.csv`, 5 items, DREAMSCAPE, même source/même niveau) montre :
Δ RMS total ≤ 0,19 dB, Δ sous-basses (20–100 Hz) ≤ 0,09 dB, Δ bande voix (300–3400 Hz) ≤ 0,46 dB,
Δ p05 voix ≤ 0,47 dB, Δ GR limiteur ≤ 0,20 dB. Sur `hot_bass_voice`, le couplage voix/basses persiste
quand la reverb est **off** (−0,25 vs −0,35 on) : la reverb n'est donc pas la cause principale du
pompage voix/basses. Effet secondaire réel : sur `structured_track`, `voice_step_max` passe de 2,71 dB
(off) à 5,35 dB (on) — la reverb, mélangée à la couche spatiale, accroît la modulation de bande voix
lors des changements de scène ; c'est pourquoi elle est maintenant gatée et fondue lentement (1 s).
