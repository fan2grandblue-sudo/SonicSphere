# Audio Quality Guardian v0.26 — garde-fous et retour au neutre

**Fichiers :** `core/stage/AudioQualityGuardianV026.kt` (thread de contrôle), garde audio dans `core/stage/MusicSpatialStageV026.kt` (thread audio), limiteur final 0,97 d'`EngineCore` (inchangé).

**Principe :** le gardien qualité est un **superviseur de sécurité**, pas une preuve perceptuelle. En cas de dépassement ou d'incertitude, il demande un **traitement neutre** (la musique reste telle quelle ; passthrough bit-exact si l'étage est inactif, reconstruction neutre sinon) pendant une courte durée, puis laisse le directeur reprendre progressivement.

## 1. Garde audio (thread audio, à chaque bloc de 256 échantillons)

| Garde | Règle | Effet |
|---|---|---|
| Lissage des paramètres | one-pole τ 120 ms par bloc | aucun pas audible de largeur / profondeur / azimut / spread / basses / réverb |
| Protection vocale | `protectVoice` → spread ≤ 0,12, envoi réverbération ×0,55 | le centre est sec par construction ; la scène reste audible autour de la voix |
| Rider RMS lent | cible = RMS d'entrée **ajusté de la coupure de basses** / RMS de sortie brute ; gain borné **0,82–1,25**, τ 0,50 s | niveau comparable ; le centre ne perd pas plus de 1,7 dB pour payer le side ; la coupure de basses n'est pas annulée |
| Trim de crête | cible **0,985 FS** ; baisse immédiate, remontée 25 %/bloc ; **plafond dur 0,998 FS** appliqué au gain | aucune crête > 0,998 FS en sortie d'étage |
| Réduction d'effet | crête brute > **1,60 ×** l'enveloppe de crête d'entrée (relâchement ~85 ms) **et** > 0,6 FS → `guardScale` −0,04/bloc (min 0,50), récupération +0,02/bloc | réduit largeur, profondeur, azimut, spread, coupure de basses et réverb (dB) |
| Neutralité | tous paramètres lissés < 10⁻³, réverb ≤ −59,5 dB et énergie de queue < 10⁻⁷ → reconstruction neutre (`neutralBlocks`) ; fin de queue → silence numérique exact | retour au neutre sans clic |
| Passthrough | directive nulle ou inactive → aucune écriture | **bit-exact** |

Contrairement à la v0.25, l'étage n'a **pas** de garde de largeur automatique : il n'élargit que le side non corrélé au mid (`leak`), et le contrôle de largeur est confié au gardien de contrôle, relatif à la source.

## 2. Télémétrie et mesures lissées (`StageTelemetryV026`)

- **Moyennes d'énergie τ 0,35 s** pour : side % de sortie, corrélation de sortie, **side % et corrélation d'entrée** (`inSidePct`, `inCorrelation`) → un bloc de 5 ms n'est pas significatif (le side instantané saute de 20 points).
- **Lissés τ 0,4 s** : ΔRMS (sortie vs entrée), **Δ basses** (< 180 Hz, bandes reconstruites `bM`/`bS`, non applicable si < 2 % de l'énergie ou bloc sous −60 dBFS) et **Δ centre** (`core²`, donc uniquement le gain du rider et du trim/plafond).
- Dérive d'équilibre L/R (sortie − entrée) lissée τ 1,5 s ; crête, RMS, trim, gain RMS, équilibre du champ, ITD, rapports champ/centre, réflexions/centre, réverb/centre ; instantané de sortie de 256 échantillons (true-peak estimé, saut max, silence max).

## 3. Gardien de contrôle (`AudioQualityGuardianV026.evaluate`, toutes les 50 ms)

### Violations dures → veto + maintien **900 ms**

| Violation | Seuil |
|---|---|
| Crête de sortie écrêtée | `outPeak > 0,999 FS` ou un échantillon de l'instantané ≥ 0,9995 FS |
| True-peak estimé (Hermite ×4) | > **+1,5 dBTP** |
| ΔRMS (lissé τ 0,4 s) | > **1,8 dB** |
| **Δ centre** (mid sec) | > **2,5 dB** |
| **Largeur dure** | `sidePct > max(26 % ; side source + 10 pt)` **ou** `corr < min(0 ; corr source − 0,22)` |
| Saut d'échantillon (instantané) | > 1,8 FS |

### Violations souples → composant désactivé / réduit au tick suivant

| Violation souple | Seuil | Effet |
|---|---|---|
| Dérive d'équilibre L/R lissée | > **4,5 dB** | `GUARD_FOCUS` : azimut ×0,45 |
| **Largeur souple** | `sidePct > max(20 % ; side source + 6 pt)` **ou** `corr < min(0,20 ; corr source − 0,12)` | `GUARD_WIDTH` : trim adaptatif de la largeur ×0,82 (spread ×(0,5 + 0,5·trim)) toutes les 350 ms, récupération +0,02/350 ms ; **jamais de neutre** si c'est le seul drapeau et que la source est connue |
| Δ basses | > **1,8 dB** | `GUARD_BASS` : coupure de basses = 0 au tick |

- **Sans référence d'entrée** (`inSidePct = 0` et `inCorrelation = 1` : télémétrie d'un ancien format ou test) : seuils absolus d'origine (side 20 % / 26 %, corrélation 0,20 / 0). **3 ticks souples consécutifs** non couverts par le trim adaptatif → neutre **500 ms** ; un seul tick souple ne déclenche pas de neutre.
- Raisons lisibles : « crête de sortie ≥ 0,999 FS », « true-peak estimé … > 1,5 », « ΔRMS … », « centre (voix/aigus médians) Δ … », « largeur : side … % / corrélation … », « saut d'échantillon … », « dérive d'équilibre … », « largeur élevée : … (source … ; réduction adaptative) », « basses Δ … ».

### Seuils et justification

- **Seuils de largeur relatifs à la source** : un master naturellement large (piano seul : side 24 %, corrélation 0,04) ne doit pas être signalé pour ce qu'il est déjà ; l'étage n'est signalé que s'il pousse la sortie au-delà de la limite absolue **ou** au-delà de la valeur de la source + une marge. En v0.25, 38 % de side / corrélation 0,02 en absolu déclenchaient 1 484 ticks de veto sur les matériaux déjà larges.
- **25–26 % de side** (énergie latérale / énergie totale) ≈ corrélation 0–0,2 : au-delà, le contenu latéral rivalise avec le centre ; **+10 pt sur la source** borne ce que l'étage peut ajouter.
- `DRIFT_LIMIT_DB = 4,5` : l'orbite DREAMSCAPE (azimut ≤ 0,85, ITD + ILD + ombre de tête sur le champ) produit une dérive d'équilibre du champ de plusieurs dB ; 4,5 dB signale une dérive anormale (mesuré : max 4,63 dB sur `calm_piano` DIRECTOR, 4,61 dB sur `calm_piano` CINEMATIC, 4,30 dB sur `wide_stereo_electronic` DREAMSCAPE — voir §5).
- `RMS_LIMIT_DB = 1,8`, `BASS_LIMIT_DB = 1,8`, `CENTRE_LIMIT_DB = 2,5`, `TP_CEILING_DB = +1,5`.
- **Trim adaptatif au lieu du neutre** : en v0.26, un drapeau souple de largeur avec référence source ne coupe plus la scène (pompage) ; le directeur réduit sa demande par paliers de 350 ms jusqu'à revenir sous la limite.

## 4. True-peak estimé — limite connue

Hermite cubique ×4 sur les 256 derniers échantillons rendus (tous les intervalles), maximum absolu comparé à la crête d'échantillon. Sur un sinus fs/4 échantillonné à 45° (vrai pic 0,9 = −0,92 dBTP), l'estimation donne ≈ −2,0 dBTP : elle détecte le dépassement inter-échantillon mais **sous-estime d'environ 1 dB**. L'instantané est le dernier bloc : un pic bref entre deux ticks peut passer inaperçu. Le trim de crête et le limiteur final 0,97 d'`EngineCore` restent les garanties principales. Ce n'est pas une certification ITU-R BS.1770.

## 5. Le gardien dans le banc A/B v0.26 (112 rendus, 14 matériaux)

| Config | Veto % (min – max) | Ticks actifs % | Détail |
|---|---|---|---|
| DIRECTOR | 0,0 – **5,3** | 90,1 – 98,9 | 5,3 % sur `calm_piano`, 1,6 % sur `wide_stereo_electronic`, 0 ailleurs |
| CINEMATIC | 0,0 – **21,3** | 77,1 – 98,8 | 21,3 % sur `wide_stereo_electronic`, 8,0 % sur `melancholic_nocturne`, 6,4 % sur `wide_decay_stereo`, 4,3 % sur `electronic_dense`, ≤ 1,1 % ailleurs |
| DREAMSCAPE | 0,0 – **15,4** | 83,0 – 98,9 | 15,4 % sur `wide_stereo_electronic`, 5,3 % sur `wide_decay_stereo`, 2,1 % sur `melancholic_nocturne`, 1,1 % sur `electronic_dense`, 0–0,7 % ailleurs |
| Composants isolés (`width_only`, `depth_only`, `focus_only`, `bass_only`) | **0** | 100 | les composants sont pilotés par le banc sans directeur ni gardien (torture test) |

- **151 ticks de veto** sur les **9 300 ticks** des 42 rendus des 3 modes (1,6 %). Deux causes seulement :
  - **largeur relative à la source** (source déjà large, side source + 6 pt dépassé par instants) : `wide_stereo_electronic` CINÉMATIQUE 21,3 %, DREAMSCAPE 15,4 % ; `melancholic_nocturne` CINÉMATIQUE 8,0 % (31 ticks de drapeau souple largeur), DREAMSCAPE 2,1 % ; `wide_decay_stereo` CINÉMATIQUE 6,4 %, DREAMSCAPE 5,3 % ; `electronic_dense` CINÉMATIQUE 4,3 %, DREAMSCAPE 1,1 % ; `pop_voice_stereo` CINÉMATIQUE 2,5 % ; `calm_piano` CINÉMATIQUE 1,1 % (7 ticks de drapeau largeur). Le drapeau souple de largeur avec référence source ne coupe pas la scène (trim adaptatif ×0,82 toutes les 350 ms) ; le neutre n'arrive que si des ticks souples consécutifs s'additionnent.
  - **dérive d'équilibre > 4,5 dB** (drapeau souple `GUARD_FOCUS` → azimut ×0,45, puis 3 ticks souples consécutifs → neutre 500 ms) : `calm_piano` DIRECTOR (dérive max 4,63 dB, 5,3 % de ticks en veto, 0 tick de drapeau largeur) et `wide_stereo_electronic` DIRECTOR (4,56 dB, 1,6 %).
- **Aucun veto** pour crête, true-peak estimé, ΔRMS, Δ basses, Δ centre ou saut dans les 3 modes.
- **Dérive d'équilibre** max absolue atteinte : 4,63 dB (`calm_piano` DIRECTOR), 4,61 dB (`calm_piano` CINÉMATIQUE), 4,56 dB (`wide_stereo_electronic` DIRECTOR), 4,35 dB (`wide_stereo_electronic` CINÉMATIQUE), 4,30 dB (`wide_stereo_electronic` DREAMSCAPE), 4,07 dB (`voice_choir` DIRECTOR). Sur `calm_piano` (piano seul à silences) et les masters à 0 dBFS, l'équilibre instantané du mix est très asymétrique : la dérive mesurée dépasse légèrement 4,5 dB à certains ticks sans faute de l'étage, et le neutre 500 ms qui suit est un excès de prudence.
- **ΔRMS télémétré** max : 1,11 dB (DIRECTOR), 1,88 dB (CINÉMATIQUE, `orchestra_crescendo`), 1,82 dB (DREAMSCAPE, `wide_decay_stereo`) ; **Δ basses** max 1,92 / 2,25 / 2,17 dB et **Δ centre** max 0,95 / 1,88 / 1,74 dB — dépassements transitoires lissés sur les matériaux à crête 0 dBFS ou à crescendo, sans veto (le lissage τ 0,4 s et le rider rattrapent).
- Trim de crête actif (min `peak_trim`) : 0,77 (DIRECTOR), 0,65 (CINÉMATIQUE), 0,72 (DREAMSCAPE) sur les masters à 0 dBFS ; 1,00 partout ailleurs.

## 6. Retour au neutre

- Veto dur → neutre immédiat (`neutral = true`) ; l'étage ramène ses paramètres lissés à 0 en ~0,5 s et laisse la queue de réverbération s'éteindre jusqu'au silence numérique exact (reset dès que le send < 10⁻⁶ et la crête wet < 3×10⁻⁵).
- 3 ticks souples (hors trim adaptatif) → neutre 500 ms.
- Observation initiale (0,8 s), silence (≥ 1,5 s sans signal valide) → neutre.
- Désactiver SMART Immersive remet `setMusicSpatialV026(null)` → passthrough bit-exact.

## Limites déclarées

- Aucune écoute humaine, aucun Pixel 6a / Android 16 : les seuils sont des garde-fous numériques, pas une validation perceptuelle.
- Les seuils (20/26 %, +6/+10 pt, 0,20/0,12, 4,5 dB, 1,8 dB, 2,5 dB, +1,5 dBTP) sont des choix de conception, pas le résultat d'une étude d'écoute.
- Le gardien de contrôle échantillonne la télémétrie toutes les 50 ms ; un événement très bref peut lui échapper (l'étage audio et le limiteur final restent en première ligne).
- La dérive d'équilibre est mesurée sur le mix complet (sortie − entrée) : sur un morceau à silences et à équilibre instantané asymétrique (`calm_piano`), elle peut approcher le seuil sans qu'il y ait de faute de l'étage.
