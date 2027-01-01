# Comparaisons A/B V0.30 vs V0.31 (v0.31)

## 1. Méthode

- Banc JVM 48 kHz, `V031Chain` exécute le **vrai chemin** `SmartEngine → EngineCore → MusicSpatialStageV030/V031 → limiteur` ; 9 matériaux de 8 s : `structured_track`, `hot_bass_voice`, `brickwall_pop`, `dynamic_pop`, `electronic_dense`, `melancholic_nocturne`, `calm_piano`, `instrumental_groove`, `powerful_bass`. Les extraits libres du dépôt (`V029TestSupport.realExcerpt`) et signaux synthétiques sont utilisés ; **aucun morceau commercial**.
- 2 versions (v0.30, v0.31) × 3 modes (DIRECTOR, CINEMATIC, DREAMSCAPE) × 9 items = **54 rendus**.
- Données : [docs/measurements/v031/ab_v031.csv](measurements/v031/ab_v031.csv), [mode_differences_v031.csv](measurements/v031/mode_differences_v031.csv), [guard_summary_v031.csv](measurements/v031/guard_summary_v031.csv), [performance_v031.csv](measurements/v031/performance_v031.csv), [memory_v031.csv](measurements/v031/memory_v031.csv), 15 WAV PCM 48 kHz 16 bits dans [wav/](measurements/v031/wav/) (3 originaux, 3 rendus v0.30 DREAMSCAPE, 9 rendus v0.31 pour `structured_track`, `hot_bass_voice`, `electronic_dense`).
- Les mesures sont **séparées** : qualité du signal (crête, écrêtage, GR limiteur, Δ RMS), stabilité vocale (p05, pas max, Δ bande corps), stabilité basses (Δ sub, tasseur), intensité spatiale (azimut, orbite, largeur, air, gestes), performance (temps réel ×, mémoire JVM).

## 2. Synthèse par mode (moyenne 9 items)

| Indicateur | v0.30 DIR / CINE / DREAM | v0.31 DIR / CINE / DREAM |
|---|---|---|
| Azimut moyen |az| | 0,063 / 0,157 / 0,144 | 0,072 / **0,163** / 0,149 |
| Azimut max moyen | 0,156 / 0,403 / 0,363 | 0,185 / **0,505** / 0,477 |
| Orbite moyenne | 0,552 / 0,653 / 0,726 | 0,594 / **0,786** / 0,760 |
| Largeur moyenne | 0,314 / 0,325 / 0,309 | 0,338 / 0,380 / 0,348 |
| Air moyen | 0,056 / 0,136 / 0,213 | 0,088 / 0,199 / **0,280** |
| Gestes (changements / 8 s) | 4,56 / 5,78 / 4,67 | 4,89 / **6,22** / 6,00 |
| Durée moyenne geste (s) | 1,85 / 1,41 / 1,86 | 1,86 / **1,30** / 1,40 |
| GR limiteur moyenne (dB) | 1,27 / 1,36 / 1,38 | **0,88 / 0,97 / 0,99** |
| GR limiteur max (pire item) | 5,37 / 5,82 / 6,09 | **3,48 / 3,99 / 3,91** |
| Voix p05 moyenne (dB) | −0,64 / −0,85 / −0,87 | −0,97 / −1,54 / −1,83 |
| Pas vocal max moyen (dB) | 1,67 / 2,47 / 2,78 | 1,83 / 3,44 / 3,55 |
| Δ bande corps (dB) | +0,02 / +0,02 / +0,06 | −0,18 / −0,20 / +0,02 |
| Δ RMS (dB) | −0,20 / −0,21 / −0,17 | −0,31 / −0,39 / −0,28 |
| Crête max | 0,970 | 0,970 |
| Écrêtage dur | 0 | **0** |
| Blocs wet garde-fou actif | 0 % | 18,1 / 21,1 / 20,4 % |

## 3. Points clés par matériau

| Matériau / mode | GR v0.30 → v0.31 (dB) | Azimut |az| v0.30 → v0.31 | Orbite v0.30 → v0.31 | Voix min Δ bande (v0.31) |
|---|---|---|---|---|
| `brickwall_pop` DIR | 3,89 → **2,81** | 0,111 → 0,142 | 0,560 → 0,620 | −0,33 dB (garde-fou wet 76,8 % du temps) |
| `brickwall_pop` CINE | 3,87 → **2,96** | 0,253 → 0,262 | 0,660 → 0,820 | −1,09 dB |
| `brickwall_pop` DREAM | 4,00 → **2,76** | 0,237 → 0,279 | 0,760 → 0,812 | −1,40 dB |
| `electronic_dense` DIR | 5,37 → **3,48** | 0,041 → 0,041 | 0,545 → 0,580 | −1,49 dB |
| `electronic_dense` CINE | 5,82 → **3,99** | 0,116 → 0,118 | 0,636 → 0,761 | −1,95 dB |
| `electronic_dense` DREAM | 6,09 → **3,91** | 0,095 → 0,089 | 0,700 → 0,730 | −1,40 dB |
| `hot_bass_voice` DIR | 2,06 → **1,66** | 0,058 → 0,060 | 0,563 → 0,599 | −0,34 dB |
| `hot_bass_voice` CINE | 2,42 → **1,75** | 0,134 → 0,146 | 0,666 → 0,792 | −1,90 dB |
| `hot_bass_voice` DREAM | 2,28 → 2,21 | 0,136 → 0,117 | 0,740 → 0,768 | −2,02 dB |
| `structured_track` DIR | 0 → 0 | 0,080 → 0,090 | 0,559 → 0,605 | −0,04 dB |
| `structured_track` CINE | 0 → 0 | 0,176 → 0,173 | 0,664 → **0,805** | −0,56 dB |
| `structured_track` DREAM | 0 → 0 | 0,169 → **0,179** | 0,752 → 0,794 | −1,15 dB |
| `calm_piano` CINE | 0 → 0 | 0,110 → 0,112 | 0,656 → **0,779** | −0,85 dB |

## 4. Qualité du signal

- **Aucun écrêtage dur** (54/54 lignes, crête ≤ 0,970 exactement comme V030).
- **GR limiteur** : moyenne en baisse de 1,27/1,36/1,38 → 0,88/0,97/0,99 dB ; max en baisse de 5,37/5,82/6,09 → 3,48/3,99/3,91 dB. Sur les 9 lignes « matériaux chauds » (`hot_bass_voice`, `brickwall_pop`, `structured_track` × 3 modes), la moyenne passe de 2,06 à 1,59 dB ; `brickwall_pop` baisse sur les 3 modes et `hot_bass_voice` aussi (2,06/2,42/2,28 → 1,66/1,75/2,21 dB). La variabilité d'un run à l'autre sous JIT est de ±0,2 dB.
- **Δ RMS** : −0,20 à −0,39 dB en V031 (aucun gain global ; légère baisse moyenne).
- **Dynamique** : non recalculée comme métrique séparée dans ce banc (elle l'était en V030 : Δ dynamique ≈ −0,3 à −0,6 dB) ; la baisse de GR suggère moins de compression par le limiteur, mais **aucune mesure de dynamique V031 dédiée** n'a été refaite — limite honnête.
- **Crête pré-limiteur** : jusqu'à 1,54 FS sur `brickwall_pop` avant le limiteur (le limiteur ramène à 0,970) ; le garde-fou n'est pas un limiteur absolu.

## 5. Stabilité vocale et basses

- **Voix** : V031 reste dans les seuils V030 (`voice_step_max < 9 dB`, `voice_p05 > −6,5 dB`) mais **CINEMATIC et DREAMSCAPE sont moins stables que V030** : p05 −1,54/−1,83 dB vs −0,85/−0,87 dB ; pas max moyen 3,44/3,55 vs 2,47/2,78 dB. DIRECTOR reste proche de V030 (p05 −0,97 vs −0,64 ; pas max 1,83 vs 1,67).
- **Basses** : Δ sub moyen −0,2 dB, jamais de coupure statique ; tasseur basses actif 0 % sur la plupart des items, 3,2 % blocs sur `hot_bass_voice`, 29,6 % sur `powerful_bass`, 82,4 % sur `brickwall_pop` (max −1,92 dB). `powerful_bass` : GR 0,09 → 0,00 dB.
- **Équilibre / centre** : dérive de balance fenêtrée ≤ 4 dB sur tous les rendus (max V031 3,2 dB sur `calm_piano`, lié à la dynamique du morceau calme) ; test mono dédié : |balance moyenne| < 1,0 dB et |fenêtre| < 4,5 dB pour les 3 modes.
- **Pause / reprise / seek** : test d'étage `stageStaysFiniteBoundedAndResetsCleanlyAfterPauseSeek` (après `clear()` : télémétrie neutre, aucune queue résiduelle, sortie finie) ; pas de test instrumenté Android ni de test lecteur réel pause/seek sur appareil.

## 6. Performance (JVM desktop, 9 items × 8 s par configuration)

| Configuration | Audio total (s) | Temps réel moyen (×) | Pire item (×) |
|---|---|---|---|
| v0.30 DIRECTOR | 72 | 19,2 | 13,1 |
| v0.30 CINEMATIC | 72 | 28,2 | 18,4 |
| v0.30 DREAMSCAPE | 72 | 27,5 | 12,5 |
| v0.31 DIRECTOR | 72 | **27,1** | 15,2 |
| v0.31 CINEMATIC | 72 | 27,8 | 19,0 |
| v0.31 DREAMSCAPE | 72 | **33,0** | 22,4 |

- Mémoire : delta de tas JVM **+19,4 Mo** pour 54 rendus (91,9 → 111,3 Mo), **pas une RSS Pixel 6a**.
- Latence audio, CPU et mémoire sur Pixel 6a / Android 16 : **non mesurés** (pas d'appareil).

## 7. Protocole d'écoute V0.30 vs V0.31 (à réaliser par un humain)

Matériel : Pixel 6a sous Android 16 si disponible (sinon autre Android), casque filaire ou Bluetooth, volume fixe. Installer V0.30 puis V0.31 (même clé, versionCode 37 → 38), ou utiliser les WAV du banc pour une pré-écoute au casque.

1. **Préparation** : mêmes morceaux importés localement, mêmes réglages SMART, mêmes positions de départ, noter le mode et le timestamp.
2. **Références demandées** (à faire si les fichiers sont disponibles ; **non testées ici**) :
   - *I Really Want to Stay at Your House* (Cyberpunk OST) : intro, couplet voix, refrain, passage basse/transition.
   - *Hikaru Nara* (Your Lie in April OP1) ; contrôle séparé : *Grand Blue* (Shōnan no Kaze, Grand Blue OP1) : montée, refrain énergique, passage batterie/basse, changement d'énergie.
   - *Black Sorrow* (Alien Stage) : voix principale, passages riches en basses, transition/climax.
3. **Modes et paires** : pour chaque extrait de 30–45 s, écouter V0.30 puis V0.31 dans le même mode (DIRECTOR, CINEMATIC, DREAMSCAPE), à 10 s d'intervalle minimum, 2 répétitions en ordre inversé (ABBA) pour limiter le biais.
4. **Grille de notation (1–5)** :
   - amplitude du mouvement perçu ; vitesse ; variété des trajectoires ;
   - profondeur / distance / avant-arrière ; étendue stéréo ;
   - stabilité de la voix (niveau, timbre, intelligibilité, pas de disparition) ;
   - basses (craquements, pompage, niveau, propreté) ;
   - distorsion / dureté / fatigue ; perte de dynamique ;
   - différence perçue DIRECTOR / CINEMATIC / DREAMSCAPE (comparer aussi CINE vs DREAM) ;
   - préférence globale et commentaire.
5. **Critères de réussite** : V0.31 préféré ≥ 2/3 des extraits, voix jamais jugée moins stable sur au moins 2/3, aucun craquement/clipping perçu, CINE et DREAM distinguishablement différents, DIRECTOR non dégradé.
6. **Tests fonctionnels appareil** : lecture locale MP3/FLAC, pause 3 s puis reprise, seek à 50 %, changement de mode en lecture, source externe (Musicolet / YouTube via sortie audio) ; noter latence, glitches, chauffe, batterie.
7. **Consigner** les résultats avec date, appareil, casque, morceau, mode, extrait et notes ; ne pas déclarer la mission réussie sans cette étape (ou sans l'assumer comme non réalisée).
