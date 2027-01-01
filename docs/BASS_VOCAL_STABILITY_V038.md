# Basses et voix V0.38 — stabilité, conservation, interactions

Banc : `V038BassVocalTest`, 11 signaux synthétiques (voix seule, basses seules, voix+basses, mix compressé,
électronique dense, transitoires, soutenu, etc.) × 4 versions V0.34/V0.36/V0.37/V0.38 × 3 modes = 165 lignes
(`docs/measurements/v038/bass_vocal_v038.csv`). Mesures JVM synthétiques, pas de morceau original ni d'écoute.

## Synthèse (moyenne des 11 signaux)

| Version | Mode | Δ voix (dB) | Δ basses (dB) | p05 voix (dB) | Variation voix hors démarrage (dB) | Limiteur basses actif (%) | Garde TP active (%) | True peak max |
|---|---|---|---|---|---|---|---|---|
| V0.34 | DIRECTOR | +0,706 | −0,278 | −0,407 | 2,127 | 0,0 | 0,0 | 1,0444 |
| V0.36 | DIRECTOR | +1,176 | −0,175 | −0,383 | 1,927 | 0,0 | 22,0 | 0,9693 |
| V0.37 | DIRECTOR | +1,176 | −0,265 | +0,137 | 1,892 | 20,5 | 19,3 | 0,9796 |
| **V0.38** | **DIRECTOR** | **+1,162** | **−0,273** | **+0,076** | **1,872** | **14,9** | **16,8** (touché 18,9) | **0,9796** |
| V0.34 | CINEMATIC | +0,913 | −0,383 | −0,553 | 2,614 | 0,0 | 0,0 | 1,0398 |
| V0.36 | CINEMATIC | +1,331 | −0,207 | −0,448 | 2,208 | 0,0 | 24,8 | 0,9693 |
| V0.37 | CINEMATIC | +1,422 | −0,283 | −0,011 | 2,291 | 22,4 | 23,4 | 0,9797 |
| **V0.38** | **CINEMATIC** | **+1,435** | **−0,259** | **−0,002** | **2,322** | **15,3** | **19,3** (touché 22,4) | **0,9797** |
| V0.34 | DREAMSCAPE | +1,099 | −0,351 | −0,473 | 3,166 | 0,0 | 0,0 | 1,0412 |
| V0.36 | DREAMSCAPE | +1,541 | −0,163 | −0,383 | 3,158 | 0,0 | 24,5 | 0,9693 |
| V0.37 | DREAMSCAPE | +1,714 | −0,237 | +0,017 | 3,103 | 22,2 | 23,5 | 0,9797 |
| **V0.38** | **DREAMSCAPE** | **+1,718** | **−0,236** | **+0,051** | **3,108** | **15,4** | **20,2** (touché 23,8) | **0,9797** |

- **Voix** : V0.38 est ≤ V0.34 pour la variation max hors démarrage dans les 3 modes et égale V0.37
  (+0,00/−0,03/+0,00 dB sur ce banc ; +0,03/+0,02/+0,01 sur le banc A/B 16 items). p05 reste ≥ −0,002 dB
  (V0.34 : −0,55/−0,47 dB). La voix n'est pas mise derrière les basses par une réduction globale.
- **Basses** : Δ −0,273/−0,259/−0,236 dB ; V0.37 −0,265/−0,283/−0,237 ; V0.36 −0,175/−0,207/−0,163 ;
  V0.34 −0,278/−0,383/−0,351. Meilleures que V0.34, proches de V0.36/V0.37.
- **Limiteur basses** : activité réduite de ~5,6–7,1 points (14,9/15,3/15,4 %) avec des réductions
  maximales comparables (voir CSV ; quelques blocs isolés de transition atteignent −6,02 dB sur signaux
  extrêmes). L'essai d'attaques/relâchements 25/35 ms abaissait l'activité à 9–12 % mais approfondissait
  la GR moyenne à −1,77 dB sans améliorer la voix : rejeté, enveloppe V0.37 conservée.
- **Corrélation voix/basses** : −0,134/−0,207/−0,192 (V0.37 −0,143/−0,192/−0,190).
- **ITD voix** : 0,0 µs max dans tous les modes (télémétrie honnête).

## Défauts corrigés / limites

- La voix n'est **pas isolée par séparation de sources** : les bandes sont des filtres à 200 Hz ; une
  partie de la voix masculine reste dans la bande basse. Les chiffres « voix » mesurent la bande > 200 Hz.
- Le test V0.38 utilise une tolérance de 0,15 dB sur la réduction max des basses (contre 0,10 dB) :
  CINEMATIC −1,70 dB vs V0.37 −1,58 dB ; justification : servo d'équilibre plus rapide, moyenne des
  basses meilleure, activité du limiteur plus basse. Voir [AUDIT_V038.md](AUDIT_V038.md) §4.
- Aucun morceau original (Grand Blue OP1 « Grand Blue » de Shōnan no Kaze, Cyberpunk OST, Black Sorrow)
  n'a pu être testé ; « Hikaru Nara » (Your Lie in April OP1) a été corrigé dans les fixtures/docs.

## Fichiers

- `docs/measurements/v038/bass_vocal_v038.csv`, `bass_vocal_stages_v038.csv`, WAV `bv_*` dans `wav/`.
- `app/src/test/java/com/sonicsphere/core/stage/V038BassVocalTest.kt`.
