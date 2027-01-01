# Limites V0.32

## Validation

- **Aucune écoute humaine** : toutes les mesures sont des mesures de niveau, de crête, de débit ou de distorsion sur signaux ; la qualité perçue n'est pas validée.
- **Aucun test Pixel 6a / Android 16**, aucun émulateur, aucun test instrumenté. Les chiffres de performance sont desktop JVM ; la mémoire mesurée est le tas JVM, pas la RSS Android.
- **UI non vue**, `lintDebug` non relancé.
- **YouTube / Musicolet** non testés ; **morceaux commerciaux** non testés (« I Really Want to Stay at Your House », « Hikaru Nara » (Your Lie in April OP1), « Grand Blue » de Shōnan no Kaze (Grand Blue OP1), « Black Sorrow ») — matériaux synthétiques et substituts uniquement.
- **Recherche open source en ligne indisponible** le 30 décembre 2026 : aucun ajout de dépendance, licences non revérifiées (voir [OPEN_SOURCE_AUDIO_V032.md](OPEN_SOURCE_AUDIO_V032.md)).
- Pas de HRTF mesurée (modèle paramétrique « HRTF-lite »), **pas de séparation de sources** revendiquée : la « voix » est une bande 180–1400 Hz / 300–3400 Hz plus un ancrage du directeur.

## Qualité mesurée

- **Voix** : récupération nette contre V031 (+0,20 / +0,71 / +0,97 dB sur p05), mais **DIRECTOR reste 0,18 dB sous V030** et CINEMATIC 0,10 dB sous V030 ; DREAMSCAPE est à +0,02 dB.
- **Matériaux chauds ou voix seule** toujours sous V030 en CINE : `voice_only` −0,69 dB, `compressed_mix` −0,67 dB (`p05` −5,98 dB), `hot_bass_voice` −0,65 dB, `bass_drop_voice` −0,39 dB, `brickwall_pop` −0,32 dB (écart V032 − V030 sur p05).
- **GR moyenne du limiteur** : +0,04 / +0,08 / +0,07 dB par rapport à V031 (le garde-fou wet plus léger laisse plus de crêtes au limiteur), reste sous V030 de ~0,16 dB.
- **Masters saturés** : `compressed_mix` DREAMSCAPE — crête pré-limiteur 1,703 FS, GR limiteur moyenne 3,27 dB / max 4,89 dB, protecteur du bus reste actif 99,2 % des blocs (il n'est donc plus « transitoire seulement » sur ce cas), garde-fou wet −2,13 dB. Le limiteur reste sollicité.
- **Distorsion ajoutée sur signaux chauds** : le protecteur look-ahead du bus reste introduit une modulation de gain faible mais mesurable — THD 440 Hz à amplitude 0,90 : −54,9 dB (V030 −69,3, V031 −66,7) ; IMD deux tons 1,00 + 1,35 kHz à 0,42 : −45,1 dB (V030 −70,6, V031 −67,4). Aux niveaux modérés, l'étage est linéaire (THD/IMD < −62 dB) sur les trois versions.
- **Bandes voix** : la bande 180–1400 Hz min à l'étage reste à −0,37 / −0,42 / −0,43 dB (V030 −0,12 / −0,19 / −0,25). Le pas vocal max reste supérieur à V030 (+0,04 / +0,32 / +0,33 dB).
- **Tasseur de basses** : actif 7,6 % des blocs en moyenne mais encore 66,7 % sur `brickwall_pop` et 17,6 % sur `powerful_bass` ; plancher 0,82 (−1,72 dB).
- **Power matching** borné 0,82–1,22, τ 45 ms : il compense la perte des filtres de l'unité, il ne peut pas corriger une source elle-même modulée.
- **`estimatedPeak`** est une moyenne de deux échantillons consécutifs : pas un true-peak normalisé.
- **Latence / allocations** : pas de nouvelle mesure d'allocations par bloc en V032 (l'étage n'alloue pas dans `process`, les helpers n'introduisent aucun objet) ; la latence directe reste 0 échantillon (traitement en place).
- **Spatial** : les directives et gestes sont ceux de V031 (20 gestes, 3 modes) ; le rendu stéréo diffère légèrement (`side_out_pct` jusqu'à +0,62 pt, corrélation −0,012 en DIRECTOR) du fait du profil porteur voix et de `midWetScale`. La supériorité perceptuelle DIRECTOR / CINEMATIC / DREAMSCAPE reste à confirmer à l'écoute.
- **Banc** : 16 matériaux synthétiques, 8 s, un seul ordre de rendu, JVM desktop sur VM partagée ; les valeurs absolues peuvent varier d'une machine à l'autre. Les chiffres V030/V031 de ce banc diffèrent de ceux publiés en V031 (panneau 9 items) : toujours comparer V030/V031/V032 dans le même CSV (`ab_v032.csv`).
- **Spatial Score** : le suiveur SSSCORE2 est celui de V031 (copié), aucune extension V032.
- **PR GitHub** : non créable avec le jeton disponible (HTTP 403) → fusion `--no-ff` sur `main` documentée dans la fiche de release.
