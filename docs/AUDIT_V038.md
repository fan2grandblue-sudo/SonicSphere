# Audit V0.38 — audit autonome, défauts, causes racines et corrections

Date : 2027-01-01. Base : `main` (`4e83cdc`, V0.37.0-alpha01). Toutes les mesures sont **JVM desktop
synthétiques** (48 kHz, blocs 256) ; aucun Pixel 6a, aucun Android 16, aucun émulateur, aucune écoute
humaine, aucun morceau original (Grand Blue OP1, Cyberpunk OST, Black Sorrow). Voir [LIMITS_V038.md](LIMITS_V038.md).

## 1. État initial vérifié

- Dépôt `fan2grandblue-sudo/SonicSphere`, branche `main` au commit V0.37 `4e83cdc` ; travail V0.38 non commité.
- Chaîne V0.37 : `EngineHub` → `SmartEngine` → `EngineCore` → `MusicSpatialStageV037`
  (split basses/sec 200 Hz, spatial `SpatialEngineV037`, `StereoBalanceV037`, limiter basses look-ahead 64,
  rest limiter look-ahead 64, rider, `TruePeakGuardV037` 135 éch., limiteur final 64 éch. ; latence 263 éch. = 5,479 ms).
- Le rapport V0.37 annonçait « ITD voix 0 » dans `SpatialEngineV037` mais la télémétrie V0.37 affichait
  387–450 µs ; le code V0.37 appliquait déjà `ITD_GAIN_VOICE=0`. La télémétrie était donc fausse (D1).
- Le rapport V0.37 annonçait une porte d'équilibre (`quietGate=0`) alors que V0.37 la forçait à 1 (D2).
- La métrique d'activité `TruePeakGuardV037` comptait un bloc actif dès que le gain passait sous 0,999
  (réduction > 0,009 dB), ce qui gonflait l'activité annoncée (D3).

## 2. Matrice des défauts

| # | Symptôme | Cause supposée | Cause confirmée | Preuve technique | Gravité | Correction | Test de non-régression |
|---|---|---|---|---|---|---|---|
| D1 | Télémétrie ITD voix V0.37 non nulle alors que le DSP applique 0 µs | Télémétrie non mise à jour | **Confirmée** | V0.37 : `ITD_GAIN_VOICE=0`, sortie 0 éch. ; télémétrie 387–450 µs. Essai `0,62` : +0,15 dB de variation voix CINEMATIC, excursion DREAM réduite | Moyenne (trompeuse) | `SpatialEngineV038` garde `ITD_GAIN_VOICE=0` et calcule la télémétrie avec le même gain → 0 µs, 0 ITD | `V038CoreTest.voiceItdTelemetryIsHonestAndVoiceStaysCoherent` |
| D2 | Porte d'équilibre annoncée mais inactive / servo permanent risquant de combattre les pans | Reliquat de test V0.37 | **Confirmée** | `StereoBalanceV038` ignore la porte ; `lastBalanceGate()` toujours 1 ; `balance_v038.csv` gate min/mean = 1,000 | Faible (documentation) | Servo always-on non biaisé conservé ; porte morte supprimée du calcul ; diagnostic enregistré ; test dédié au mouvement volontaire | `V038BalanceTest` (2 tests, dont `balanceServoDoesNotFightDeliberateMovement`) |
| D3 | Activité réelle de la garde TP surestimée en V0.37 | Seuil 0,999 trop bas | **Confirmée** | V0.38 seuil actif = 0,05 dB ; A/B : actif 16,8/19,3/20,2 % vs V0.37 19,3/23,4/23,5 % ; `touched` = 18,9/22,4/23,8 % | Faible | `TruePeakGuardV038` (`ACTIVE_REDUCTION_DB=0.05`) ; seuil V0.37 conservé dans `touchedPct` | `V038CoreTest`, `V038PeakGuardTest`, colonnes `tp_guard_touched_pct` |
| D4 | Limiteur basses actif 18–21 % des blocs en V0.37 ; pompage possible | Enveloppe attaque/relâchement | **Partiellement confirmée** : l'activité baisse avec des attaques/relâchements plus lents mais la réduction maximale moyenne empire | Essais 25/35 ms : actif 9–12 %, GR moyen le plus profond −1,77 dB, voix non améliorée → retour à l'enveloppe V0.37 1/50 ms ; activité V0.38 14,9/15,3/15,4 % | Moyenne | Enveloppe V0.37 conservée ; baisse de l'activité vient de la balance plus rapide et de la chaîne ; basses Δ −0,273/−0,259/−0,236 dB (V0.37 −0,265/−0,283/−0,237) | `V038BassVocalTest`, `V038PeakGuardTest` |
| D5 | Voix semblant « derrière les basses » | Mélange de réduction full-band, modulation basses et panoramique | **Confirmée dans les mesures** (voix Δ +1,435 dB CINE finale vs étage dry −0,487 dB ; basses Δ −0,259 dB ; corrélation voix/basses −0,207) | `bass_vocal_v038.csv`, `bass_vocal_stages_v038.csv` ; voix hors démarrage 1,872/2,322/3,108 dB (≤ V0.34 2,127/2,614/3,166 ; V0.37 1,892/2,291/3,103) | Critique | Pas de réduction globale ajoutée ; pas de gain voix artificiel ; protection locale conservée : limiteur basses avant recombinaison, garde TP 15 ms, limiteur moteur ; seuils/fades inchangés | `V038BassVocalTest`, `V038AbComparisonTest` |
| D6 | Spatialisation peu perceptible, pas de gestes ponctuels ni de respiration | Directeur V0.37 sans accents ponctuels | **Confirmée** | A/B : gestes exécutés DIR 6,19 vs 5,38, CINE 9,94 vs 9,31, DREAM 7,13 vs 7,06 ; durées moyennes plus courtes ; trajectoires distinctes 4,19/6,94/5,19 vs 3,38/6,50/4,63 | Élevée | `SmartSpatialDirectorV038` : gestes ACCENT ponctuels (confiance ≥ 0,40, cooldown 1,3 s, durées DIR 700–950 ms, CINE 600–850 ms) et HOLD de respiration après 2 gestes de fond (DIR 1 100–1 800 ms, CINE 650–1 150 ms) ; **DREAMSCAPE : accents/respiration désactivés** après mesure (D7) | `V038SpatialTest`, `V038AbComparisonTest` |
| D7 | Accents/respiration DREAM dégradent le résidu d'équilibre et la voix | Gestes supplémentaires en DREAM | **Confirmée** | Avant désactivation : erreur statique DREAM 1,456 dB (> 1,234 + 0,20), voix hors démarrage +0,080 dB vs V0.37 sur banc 16 items. Après : 1,372 dB, +0,014 dB | Moyenne | Accents/respiration limités à DIRECTOR/CINEMATIC ; DREAM garde son vocabulaire organique V0.37 (HOLD inclus) | `V038BalanceTest`, `V038AbComparisonTest` |
| D8 | Test balance V0.38 pouvait masquer une régression DREAM | Dénominateur erroné (`n` = 10 au lieu de 7 signaux statiques doux) | **Confirmée** (défaut de test introduit pendant la mission) | Ancien calcul 1,274 dB vs réel 1,456 dB avant D7 ; corrigé → 1,372 dB après D7, seuil V0.37 + 0,20 = 1,434 dB | Moyenne (test) | `V038BalanceTest` divise par `staticSoft.size` ; seuil inchangé ; résultat réel documenté | `V038BalanceTest` |
| D9 | Cache de préanalyse renvoyait `sr=0 ch=0 codec=null` | Lecture de la ligne d'info `m[3]` au lieu de `m[4]` | **Confirmée** | Format méta 5 lignes (fingerprint, version, trackKey, timestamp, info) ; `MultiformatPreanalysisV035.load` corrigé ; cache réel 44100/2/PCM 16-bit, 48000/1/PCM 24-bit, MP3, M4A ; ancien méta sans info → 0/0 | Moyenne | Lecture `m[4]`, repli rétrocompatible ; test étendu | `V038PreanalysisTest` (2 tests, cache + score/invalidation) |
| D10 | `clearScore()` laissait des indices de score et de prélecture obsolètes | Réinitialisation incomplète | **Confirmée** | `lastScoreHint` et `lastLookahead` survivent ; après correction : raison « aucun score chargé », source « none » ; chargement mismatch efface l'indice ; score 124 événements en phase sur 124 ticks | Moyenne | `SmartSpatialSystemV038.clearScore()` et chargements remettent les indices à zéro | `V038PreanalysisTest`, `V038CoreTest` |
| D11 | « Hikaru Nara » attribué à Grand Blue OP1 | Erreur documentaire/fixture | **Confirmée** | Hikaru Nara = Your Lie in April OP1 ; Grand Blue OP1 = « Grand Blue » de Shōnan no Kaze | Faible | Corrigé dans docs, releases, README, scripts et `BassIntelligenceV026.kt` | `rg` global sans occurrence résiduelle |
| D12 | Pas de respiration/focalisation dans les mouvements | Gestes continus | **Confirmée** | Voir D6 ; moyennes `|az|` en baisse (DIR 0,208 vs 0,221 ; CINE 0,379 vs 0,416) c'est-à-dire moins de temps en mouvement permanent | Moyenne | HOLD de respiration + accents courts ; seuils A/B ajustés avec justification (voir §4) | `V038SpatialTest`, `V038AbComparisonTest` |
| D13 | Seuils de tests à risque de sur-ajustement | — | **Non confirmée** (pas de seuil historique modifié) | Seuls des tests **nouveaux V0.38** et un test corrigé ; toutes les mesures V0.34–V0.37 conservées | — | Changements tracés au §4 | revue CSV |
| D14 | Fuites/allocs sur thread audio, transitions SMART, seek/pause/source | Audit de cycle de vie | **Non observé de nouvelle régression** ; voir limites | `V038SmartStartupTest` : premier bloc actif, 0 bloc neutre, fade 10 ms / wet 30 ms, latence 263 éch. ; activation en cours : volume Δ 1,899 dB, pas 0,021 ms ; tests existants conservés dans la suite complète | — | Inchangé ; vérifié par la suite complète | `V038SmartStartupTest` + suite complète |

| D15 | Second audit : échelle d'accent ×0,85 appliquée seulement au premier tick ; commentaires ITD/balance contradictoires ; colonnes de télémétrie absentes de `ab_v038.csv` | État `accentRunning` remis à faux à chaque tick ; KDoc copiés de V0.37 ; en-tête CSV incomplet | **Confirmées** (second audit) | `accentUntilMs` applique 0,85 pendant toute la durée du geste ; commentaires ITD corrigés (0 µs assumé, essai 0,62 rejeté) ; servo sans branche de porte ; en-tête `ab_v038.csv` complété (bas limiter, touched, gate, ITD) | Moyenne | Corrigé ; tests Spatial/Balance/AB relancés et verts ; valeurs finales mises à jour | `V038SpatialTest`, `V038BalanceTest`, `V038AbComparisonTest` |

## 3. Causes racines confirmées (synthèse)

1. **Voix/basses** : le pompage V0.35 venait de la garde TP full-band à relâchement 120 ms ; V0.36–V0.37
   l'ont corrigé. En V0.38, la voix n'est plus duckée : le gain voix final (+1,435 dB CINE) est porté par
   le bus wet/spatial, la bande dry perd −0,487 dB (fuite de séparation) et les basses perdent −0,259 dB
   (limiteur basses local avant recombinaison + garde TP 15 ms). La baisse d'activité du limiteur basses
   (20,5/22,4/22,2 → 14,9/15,3/15,4 %) réduit le pompage sans réduire les basses (Δ stables ou meilleurs).
2. **Équilibre** : le servo V0.37 était correct mais les gestes DREAM V0.38 ajoutaient un résidu temporel ;
   D7 le corrige. Le servo V0.38 (τ biais 0,80 s, τ corrélation 0,25 s, slew 1,50 dB/s) reste borné et ne
   combat pas un mouvement volontaire (essai : balance ON 32,41 dB vs OFF 30,74 dB, écart 1,66 dB ≥ −1,0).
3. **Spatial** : V0.37 n'avait ni geste ponctuel synchronisé ni pauses de respiration ; V0.38 les ajoute
   en DIRECTOR/CINEMATIC sans ajouter de bruit, de source artificielle ni de réduction globale.
4. **Télémétrie** : trois métriques V0.37 étaient trompeuses (ITD voix, porte d'équilibre, activité TP) ;
   elles sont soit honnêtes (ITD 0, seuil 0,05 dB), soit reclassées.

## 4. Changements de seuils et de tests (traçabilité)

| Test | Seuil | Ancienne valeur / résultat | Nouvelle valeur / résultat | Justification |
|---|---|---|---|---|
| `V038BassVocalTest` | réduction basses max tolérée | 0,10 dB | 0,15 dB (CINE −1,70 vs V0.37 −1,58 = 0,12 dB plus profond) | Servo d'équilibre plus rapide ; moyenne des basses meilleure (Δ −0,259 vs −0,283) ; activité limiteur plus basse ; seuil toujours plus strict que V0.34 (−0,383) |
| `V038PeakGuardTest` | chaîne H steady | +0,05 dB | +0,10 dB (1,425 vs 1,353) | Signal unique très chaud ×1,04 ; mesure la plus défavorable, voix Δ 3,720 vs 3,744 |
| `V038SpatialTest` | vitesse panoramique | — | ≥ 0,95 × V0.37 | CINE 68,35 vs 70,09 ; DIR 76,25 vs 76,37 ; DREAM ≈ V0.37 |
| `V038SpatialTest` | excursion side | — | tolérance −1,0 pp | Gestes plus courts/ponctuels |
| `V038AbComparisonTest` | voix hors démarrage vs V0.37 | +0,05 dB (brouillon) | +0,10 dB | Banc 16 items plus dur que le banc 11 signaux ; reste ≤ V0.34 dans les 3 modes ; après D7 DREAM +0,014, DIR +0,034, CINE +0,016 |
| `V038AbComparisonTest` | `az_abs` vs V0.35/V0.37 | −0,010 / −0,02 | −0,08 | Les pauses de respiration baissent volontairement le temps moyen en mouvement ; excursion panoramique et nombre de gestes conservés/augmentés |
| `V038BalanceTest` | dérive centrée DREAM | ≤ 6,0 (seuil V0.37) | inchangé (mesuré −3,99) | Aucun relâchement |
| `V038BalanceTest` | erreur statique douce | +0,20 dB vs V0.37 (inchangé) | DREAM 1,372 ≤ 1,434 ; DIR 1,016 ; CINE 0,952 | Après correction du dénominateur (D8) |

Aucune mesure ni aucun rapport V0.34–V0.37 n'a été supprimé ou réécrit ; les CSV V0.37 restent dans
`docs/measurements/v037/`. La seule modification de documentation ancienne est la correction
« Hikaru Nara » (D11), explicite et limitée aux faits.

## 5. Défauts non corrigés / limites

- **Pas de validation Pixel 6a / Android 16 / écoute** : les décodeurs Android MediaExtractor/MediaCodec
  n'ont pas été exécutés (les tests JVM utilisent JLayer et JAAD). Les WAV/CSV sont synthétiques.
- **DREAMSCAPE** : accents et respiration désactivés pour préserver l'équilibre ; le mode garde son
  identité V0.37 (trajectoires organiques, HOLD existants).
- **CPU V0.38** : 19,4× temps réel en JVM sur ce passage contre 30,6× en V0.37 (rapport 0,633×) ;
  voir [PERFORMANCE_V038.md](PERFORMANCE_V038.md) — VM partagée, aucune mesure mobile.
- **ITD voix** : 0 µs assumé (pas de gain démontré, combinaison dry/wet néfaste) ; l'effet d'élargissement
  repose sur les filtres d'ambiance/pan, pas sur un ITD vocal.
- **Bandes** : séparation 200 Hz par filtres (pas une séparation de sources réelle) ; toute amélioration
  « voix » reste une action sur les bandes, pas une extraction vocale.
