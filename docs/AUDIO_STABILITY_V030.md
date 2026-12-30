# Stabilité audio v0.30 — résultats mesurés

Source : `V030StabilityTest` (12 items × v029/v030 = 24 lignes, `stability_v030.csv`) et test de queue
(`tail_v030.csv`). Mesures JVM 48 kHz sur sorties rendues ; aucune écoute humaine, aucun Pixel 6a.

## 1. Intégrité et protections
| Indicateur | v0.29 (12 items) | v0.30 (12 items) |
|---|---|---|
| Écrêtage dur (échantillons) | 0 | **0** |
| Crête max | 0,970 | 0,970 (0,9701 max mesuré) |
| Ticks neutres | 0,4–0,8 % | 0,4–0,8 % (silence uniquement) |
| Trim gardien | 0 % | **0 %** |
| Veto gardien | 0 % | **0 %** |
| Ticks utilisables | 99,2–99,5 % | 99,2–99,5 % |
| GR limiteur max | — | **6,58 dB** (`compressed_mix_dreamscape`), 6,09 dB (`electronic_dense`), ≤ 4,99 dB ailleurs |
| Sorties finies | 12/12 | 12/12 |
| Dropouts réverb (> 12 dB/64 ms) | 0 | 0 (items musicaux) |
| Ticks actifs réverb. v0.29 (off %) | 0 % off partout | — |
| Ticks off réverb. v0.30 | — | 0 % (`hot_bass_voice`, `compressed_mix`), 40 % (`sudden_transitions`), 58–62 % (`calm_piano`, `melancholic_nocturne`), 70 % (`electronic_dense`) |

Interprétation : plus aucun trim/veto du gardien sur de la musique normale ; le neutre n'apparaît que
sur silence numérique ou urgence technique. Le gardien reste armé pour les niveaux dangereux
(non fini, > 2,5 FS), les coupures, la dérive persistante et les sauts ΔRMS > 3,2/5,0 dB.
Le GR limiteur atteint 6,6 dB sur les deux masters déjà saturés : ce n'est pas un pompage ajouté mais
la protection nécessaire pour tenir le plafond 0,97 sans écrêtage ; ce niveau de réduction reste
élevé et devra être vérifié à l'écoute.

## 2. Queue de réverbération après arrêt/pause (`tail_v030.csv`)
Demande coupée à −60 dB, wet tenu, queue naturelle de `ReverbUnit` :

| Fenêtre | v0.29 (dBFS) | v0.30 (dBFS) |
|---|---|---|
| 0,15–0,35 s | −34,98 | −32,31 |
| 0,5–0,85 s | −41,56 | −41,07 |
| 1,1–1,6 s | −54,87 | −54,38 |
| 2,5–3,0 s | −79,68 | −76,09 |

`rev_tail_held_ticks = 56` (≈ 3,6 s) dans les deux versions. `rev_dropouts = 1` dans le CSV
correspond à la **demande** passant à −60 dB (off) à la pause, pas à une coupure du signal : le wet
est maintenu et décroît naturellement, sans silence brutal. En v0.30, la réverbération est en plus
réellement éteinte 40–100 % du temps sur plusieurs items (voir ci-dessus), ce qui n'était jamais le
cas en v0.29.

## 3. Voix, basses, dynamique
- Panneau basses chaudes (`hot_bass_voice`) : p05 voix moyen ≈ −0,20 dB en v0.30 (v0.29 +0,18) ;
  pas de voix max ≈ 2,1 dB (v0.29 1,2 — gestes plus rapides) ; couplage voix/basses ≈ −0,34
  (v0.29 −0,47, amélioration) ; Δ sub ≈ −0,32 dB (v0.29 −0,89) : basses **moins atténuées** qu'en
  v0.29, pas « réduites pour masquer » ; Δ dynamique ≈ −0,54 dB (v0.29 −0,67) ; GR limiteur moyen
  ≈ 2,28 dB (v0.29 1,55).
- Voix/Brickwall : `brickwall_pop` reste couplé (−0,84 ; voix osc ~245/min) et `compressed_mix` a une
  voix p05 ≈ −5,8 dB, gain voix ≈ −4,7 dB : **limite réelle** sur masters saturés.
- Budget : aucun écrêtage, aucune coupure, aucune valeur non finie dans les 24 rendus.

Voir aussi `docs/LIMITS_V030.md` et `docs/AB_COMPARISONS_V030.md`.
