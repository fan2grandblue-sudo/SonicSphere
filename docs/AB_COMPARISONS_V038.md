# Comparaisons A/B et V0.34 → V0.38

## 1. Protocole A/B « une variable à la fois »

Banc `V038PeakGuardTest` : même signal de test (mix chaud, 48 kHz, blocs 256), mêmes conditions initiales
pour toutes les configs ; sorties WAV `pg_*` et CSV `peak_guard_ab_v038.csv`. Détail complet dans
[PEAK_GUARD_ANALYSIS_V038.md](PEAK_GUARD_ANALYSIS_V038.md).

| Config | Variable modifiée | Rôle |
|---|---|---|
| A | aucune (original) | Référence : true peak 1,0445, 6 clips |
| B | protection finale (rest + garde TP) désactivée | Mesure le danger sans protection ; Bs = sécurité indépendante 0,95 |
| C | limiteur basses désactivé | Mesure son rôle local (la garde TP compense alors : 7,0 % actif, −1,46 dB) |
| D | rider/AGC désactivé | Mesure la stabilité (voix +5,07 dB, limiteur basses 34,9 %) |
| E | spatialisation désactivée | Référence sans wet/pan |
| F | spatialisation sans balance | Mesure le servo (err 0,123 vs 0,175) |
| G | chaque protection activée seule | Isolement : basses seule 0,9603 ; rest seule 1,0185 (6 clips) ; rider 1,0135 (5 clips) ; balance 1,0186 ; TP seule 0,9770 ; spatial seul 1,2689 (205 clips !) ; bass tamer 1,0185 |
| H | combinaisons | spatial+TP 0,9802 ; scène complète sans TP 0,9933 ; scène V0.38 0,9752 ; chaîne V0.37/V0.38 |

Constats : la spatialisation seule est dangereuse (1,27 ; 205 clips) → protection finale indispensable.
Le limiteur basses évite à la garde TP de réduire jusqu'à −1,46 dB ; le rider est le plus gros
consommateur de marge ; la sécurité indépendante Bs ramène B à 0,9511 sans clip.

## 2. Comparaison V0.34 / V0.35 / V0.36 / V0.37 / V0.38

Banc `V038AbComparisonTest` : 16 items synthétiques × 5 versions × 3 modes = 240 rendus (`ab_v038.csv`,
`ab_summary_v038.csv`), mêmes signaux et conditions. Les valeurs V0.34–V0.37 sont recalculées avec la
même chaîne de test (les anciens rapports restent dans `docs/`).

| Version | Mode | Voix hors dém. (dB) | Voix brute (dB) | p05 voix (dB) | Basses Δ (dB) | True peak max | Pan (dB) | Side (%) | `|az|` | Gestes | Garde TP active (%) | Lim. basses actif (%) |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| V0.34 | DIR | 2,231 | 2,343 | −0,566 | −0,216 | 1,0532 | 6,68 | 19,22 | 0,204 | 5,38 | 0 | 0 |
| V0.35 | DIR | 2,180 | 2,786 | −0,591 | −0,209 | — | 6,88 | 19,35 | 0,211 | 5,38 | 37,3* | 0 |
| V0.36 | DIR | 1,966 | 2,501 | −0,332 | −0,064 | 0,9693 | 6,27 | 18,56 | 0,211 | 5,38 | 18,0 | 0 |
| V0.37 | DIR | 1,949 | 2,501 | −0,206 | −0,130 | 0,9803 | 6,82 | 19,82 | 0,240 | 5,38 | 16,3 | 18,5 |
| **V0.38** | **DIR** | **1,976** | **2,524** | **−0,209** | **−0,127** | **0,9802** | **7,13** | **19,83** | **0,223** | **6,19** | **15,1** (touché 16,3) | **12,9** |
| V0.34 | CINE | 3,065 | 3,123 | −0,566 | −0,214 | 1,0532 | 8,01 | 25,58 | 0,444 | 8,19 | 0 | 0 |
| V0.35 | CINE | 3,028 | 3,552 | −0,474 | −0,190 | — | 7,96 | 26,23 | 0,431 | 9,25 | 39,3* | 0 |
| V0.36 | CINE | 2,853 | 3,304 | −0,261 | −0,021 | 0,9693 | 7,83 | 24,69 | 0,431 | 9,25 | 18,8 | 0 |
| V0.37 | CINE | 3,030 | 3,536 | −0,204 | −0,078 | 0,9803 | 8,28 | 27,35 | 0,441 | 9,31 | 17,5 | 21,0 |
| **V0.38** | **CINE** | **3,046** | **3,524** | **−0,162** | **−0,052** | **0,9802** | **8,21** | **27,18** | **0,381** | **9,94** | **16,2** (touché 17,6) | **13,9** |
| V0.34 | DREAM | 3,396 | 3,502 | −0,571 | −0,216 | 1,0532 | 7,77 | 26,50 | 0,454 | 6,69 | 0 | 0 |
| V0.35 | DREAM | 3,314 | 3,758 | −0,447 | −0,181 | — | 7,64 | 26,76 | 0,432 | 7,06 | 40,5* | 0 |
| V0.36 | DREAM | 3,198 | 3,544 | −0,225 | −0,014 | 0,9693 | 7,30 | 25,47 | 0,432 | 7,06 | 18,4 | 0 |
| V0.37 | DREAM | 3,264 | 3,688 | −0,131 | −0,053 | 0,9803 | 7,82 | 28,24 | 0,439 | 7,06 | 17,3 | 20,4 |
| **V0.38** | **DREAM** | **3,278** | **3,685** | **−0,087** | **−0,041** | **0,9802** | **7,95** | **28,22** | **0,397** | **7,13** | **15,9** (touché 17,3) | **13,6** |

\* V0.35 : ancienne métrique d'activité (seuil 0,999) non comparable directement ; V0.38 donne les deux
(active ≥ 0,05 dB, touchée seuil V0.37).

Autres indicateurs (`ab_summary_v038.csv`) :

- Balance : |biais| final 0,439/0,629/0,697 (V0.37 0,426/0,585/0,628) ; biais signé −0,015/+0,037/+0,055.
- Gestes : 6,19/9,94/7,13 ; trajectoires distinctes 4,19/6,94/5,19 ; durée moyenne 1,41/0,84/1,10 s.
- Limiteur basses : réduction max −1,57/−1,62/−1,64 dB (V0.37 −1,51/−1,66/−1,65).
- CPU JVM (thread) : DIR 20,1× vs V0.37 32,9× ; CINE 19,9× vs 31,2× ; DREAM 20,1× vs 33,8× (rapport 0,590–0,637×, moyenne 0,615×) ;
  voir [PERFORMANCE_V038.md](PERFORMANCE_V038.md).
- Tas JVM : 51,9 → 52,2 Mo (+0,3 Mo).

## 3. Lecture honnête

- **Gains** : activité du limiteur basses en nette baisse ; gestes plus nombreux et plus courts ;
  pauses de respiration ; basses Δ meilleures que V0.37 en CINE/DREAM ; p05 voix meilleur partout ;
  biais signé amélioré ; pic true peak sous 0,98.
- **Neutre / en retrait** : voix hors démarrage légèrement au-dessus de V0.37 (+0,03/+0,02/+0,01 sur
  ce banc ; le banc 11 signaux donne +0,01/−0,03/0,00) ; `|az|` et vitesse CINE en baisse (pauses) ;
  erreur balance A/B en hausse ; DREAM errAbs 1,372 > 1,234 ; CPU JVM ~0,63× V0.37.
- **Pas de supériorité globale déclarée** : V0.38 est une évolution différente sur plusieurs axes, pas
  « meilleure partout ». Aucune écoute réelle ni validation Pixel 6a.

## 4. Protocole d'écoute suggéré (non exécuté)

Sur Pixel 6a / Android 16, comparer en aveugle V0.37 et V0.38 sur : « Grand Blue » (Shōnan no Kaze,
Grand Blue OP1), « I Really Want to Stay at Your House » (Cyberpunk OST), « Black Sorrow », « Hikaru Nara »
(Your Lie in April OP1), en DIRECTOR/CINEMATIC/DREAMSCAPE, casque filaire puis Bluetooth : voix
intelligible et stable, basses conservées, absence de pompage, mouvements ponctuels perceptibles,
pauses de respiration, centre stable, panoramas artistiques respectés, trois modes distincts.
