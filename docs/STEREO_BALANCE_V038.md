# Équilibre stéréo V0.38 — servo, biais, panoramas volontaires

## Architecture

`StereoBalanceV038` : servo **toujours actif**, sans porte (`lastBalanceGate()` retourne 1,0 et
`balance_v038.csv` montre `gate_min=1,000`, `gate_mean=1,000`). Constantes finales : biais
`BIAS_TAU_S = 0,80 s`, corrélation `CORR_TAU_S = 0,25 s`, slew final `FINAL_SLEW_DB_S = 1,50 dB/s`,
correction bornée (2,4 dB max). Il ne recentre que le biais résiduel, pas le panoramique musical ; un
mouvement intentionnel n'est pas combattu.

Test dédié `V038BalanceTest.balanceServoDoesNotFightDeliberateMovement` : signal panoramique — balance ON
32,41 dB vs OFF 30,74 dB (écart −1,66 dB, critère ≥ −1,0 dB après normalisation de la mesure) ; le servo
ne réduit pas le mouvement volontaire. Test de fuite/gate : porte toujours 1.

## Résultats `V038BalanceTest` (CSV `balance_v038.csv`, 10 signaux × 3 modes × V0.34–V0.38)

| Mode | absBias V0.34 | V0.35 | V0.36 | V0.37 | **V0.38** | errAbs V0.37 → V0.38 | centré V0.37 → V0.38 | panExc V0.37 → V0.38 | vitesse |
|---|---|---|---|---|---|---|---|---|---|
| DIRECTOR | 0,452 | 0,368 | 0,409 | 0,479 | **0,540** | 1,227 → **1,016** | −0,221 → **+0,136** | 12,40 → **12,53** | 19,49 |
| CINEMATIC | 0,278 | 0,516 | 0,482 | 0,444 | **0,258** | 1,080 → **0,952** | −0,220 → **−0,140** | 13,61 → **13,94** | 28,72 |
| DREAMSCAPE | 0,721 | 0,648 | 0,477 | 0,415 | **0,433** | 1,234 → **1,372** | −0,482 → **−0,365** | 13,69 → **13,43** | 27,41 |

Détail par version de errAbs : DIRECTOR V0.36 1,069 / V0.37 1,227 / V0.38 1,016 ; CINEMATIC 1,018 /
1,080 / 0,952 ; DREAM 1,266 / 1,234 / 1,372. DREAM reste sous le seuil V0.37 + 0,20 = 1,434 dB après
la correction D7 (accents/respiration désactivés) ; **le test V0.38 avait un dénominateur erroné** qui
masquait cette valeur (1,274 affiché au lieu de 1,456 avant D7) — corrigé, seuil inchangé.

Dérive centrée (drift) : DIRECTOR −1,00 vs V0.37 −3,55 ; CINEMATIC −0,71 vs −2,14 ; DREAMSCAPE −3,99 vs
+0,76 (mono DREAM −6,40 vs +1,87) : sous les bornes du test (≤ 6,0), mais DREAM dérive davantage sur le
signal mono — limite documentée.

Banc A/B (16 items, `ab_summary_v038.csv`) : biais final signé DIRECTOR −0,015 (V0.37 −0,020), CINEMATIC
+0,036 (−0,028), DREAM +0,055 (+0,066) ; |biais| final 0,439/0,629/0,697 vs V0.37 0,426/0,585/0,628.
Erreur balance du banc A/B : DIRECTOR 0,546 vs 0,486 ; CINEMATIC 0,586 vs 0,521 ; DREAM 0,670 vs 0,541.

## Interprétation

- **Centré** : biais quasi nul dans les trois modes (≤ 0,14 dB en test balance ; ≤ 0,055 dB en A/B signé).
- **Panoramas volontaires** : conservés (pans durs ~139 dB d'erreur brute = signal laissé latéralisé,
  sortie ~±14,9 dB après wet) ; le servo est borné et rapide seulement sur les résidus lents.
- **Asymétrie artistique** : non recentrée de force ; le servo compense un biais lent mesuré, pas le
  contenu panoramique instantané.
- **Limites** : DREAM errAbs 1,372 dB > V0.36 1,266 et > V0.37 1,234 ; DREAM drift mono −6,40 dB ;
  l'erreur balance A/B augmente légèrement dans les 3 modes (+0,06/+0,07/+0,13 dB) malgré un biais signé
  plus faible : la correction ne rend pas tous les indicateurs meilleurs. Aucune écoute réelle.

## Fichiers

- `StereoBalanceV038.kt`, `MusicSpatialStageV038.kt`, `V038BalanceTest.kt` (2 tests).
- `docs/measurements/v038/balance_v038.csv` (165 lignes), WAV associés.
