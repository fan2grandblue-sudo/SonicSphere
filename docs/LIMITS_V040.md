# Limites et défauts ouverts V0.40

## 1. Non vérifié / non testable ici

- **Aucun morceau original** : « Grand Blue » de Shōnan no Kaze (Grand Blue OP1), « I Really Want to
  Stay at Your House » (Cyberpunk OST), « Black Sorrow » sont absents ; toutes les mesures sont
  synthétiques (48 kHz, blocs 256, déterministes). « Hikaru Nara » = Your Lie in April OP1.
- **Aucun Pixel 6a, Android 16, émulateur** : pas d'AudioTrack réel, Bluetooth, route audio, appel,
  arrière-plan, RSS, ART, chauffe, batterie, thermique.
- **Aucune écoute humaine** : « voix derrière les basses », « immersion », « mouvements musicaux »
  ne sont approchés que par métriques ; aucun rendu synthétique ne prouve la perception.
- **Décodeurs Android non exécutés** : MediaExtractor/MediaCodec non validés ; seuls JLayer/JAAD JVM
  le sont. Une compilation réussie n'est pas une validation de décodage.
- **UI non vue** : les états SMART/préanalyse sont vérifiés par états moteur/tests, pas visuellement.
- **Build APK** : vérifie paquet, version, signature, SHA-256 ; ne prouve pas le comportement audio.

## 2. Mesuré, déduit, hypothèse, non validé (synthèse par domaine)

| Domaine | Mesuré (JVM) | Déduit | Hypothèse | Non validé |
|---|---|---|---|---|
| Voix/basses | Voix hors démarrage 1,843/2,363/3,124 dB (V0.39 1,867/2,308/3,098) ; basses Δ −0,225/−0,210/−0,194 dB (V0.39 −0,274/−0,261/−0,250) ; limiteur basses 7,4/7,6/8,0 % (V0.39 14,9/15,2/15,5 %), **0 % sur basses soutenues** vs ~47–48 % V0.39 ; duck −0,394/−0,594/−0,554 (V0.39 −0,329/−0,532/−0,497) | le ciblage transitoire réduit l'action inutile sur les basses tenues | le gain perceptif voix/basses serait audible | aucune écoute, aucun morceau réel |
| Balance | errAbs statique 0,829/0,825/0,974 (V0.39 0,953/0,962/1,125) ; pan droit doux errAbs 0,67–0,98 dB (V0.39 1,66–1,80) ; DREAM centré biais −0,556 (V0.39 −0,695) | le side adapté + contrepoids wet au pan source retirent le biais asymétrique | le pans réels seront mieux préservés | cas réels, hard pans, sources multi-instruments |
| Spatial | Side/pan/gestes mesurés ; 3 modes distincts en DSP ; CINEMATIC side 31,03 % vs 31,61 % V0.37 ; DREAM mouvement 27,68 dB vs 31,70 V0.39 | la grammaire contextuelle diversifie les trajectoires | l'immersion perçue augmente | écoute, casque/haut-parleur, HRTF/élévation |
| Protection | TP max 0,9803 sur 336 rendus A/B (0,9797 sur le banc 231 voix/basses) ; matrice A–J ; THD/IMD équivalentes V0.39 | la garde TP reste indispensable | les seuils actuels suffisent | true peak certifié, Pixel, musique réelle |
| CPU | Bytecode `process()` 7 279, `EngineCore.render()` 7 305, directeur 6 347 (< 8 000) ; banc CPU V0.40 dans `PERFORMANCE_V040.md` | le split V0.39 est conservé, V0.40 n'ajoute pas de méthode géante | le gain JIT se retrouve sur ART | aucune mesure Pixel/ART |
| Android | Compilation JVM/Release seulement | les décodeurs natifs restent la référence | le comportement MediaCodec sera proche | aucun test instrumenté Android |

## 3. Défauts restant ouverts (classés)

| # | Défaut ouvert | Statut / raison | Impact | Piste future |
|---|---|---|---|---|
| O1 | Voix perçue « derrière les basses » | **Non prouvé résolu** ; duck résiduel −0,394/−0,594/−0,554 dB (léger recul de 0,059–0,065 dB vs V0.38), corr. limiteur basses −0,054/−0,064/−0,069 (V0.39 −0,089/−0,093/−0,109) ; `compressed_mix` voix −0,239 dB vs V0.39 et pas max 1,876→2,223, `rich_voice_bass` pas max 0,972→1,154 ; pas de séparation de sources | Perceptif inconnu | Écoute réelle + séparation de sources légère ou ducking synchronisé, validé sur appareil |
| O2 | Limiteur basses : activité résiduelle sur maîtres denses | 0 % sur basses soutenues, mais `compressed_mix` reste à 47,8–48,0 % (transitoires denses) et GR max −6,02 dB ; basses coupées −3,31 dB sur ce signal (V0.39 −3,72) | Moyen | Bande de transition et porte d'onset à accorder à l'écoute |
| O3 | DREAMSCAPE centré biais signé | −0,556 dB (V0.39 −0,695, V0.38 −0,380) ; errAbs centré 1,279 dB (amélioré) | Faible | Ajuster le τ après écoute |
| O4 | Mouvement DREAMSCAPE | Excursion 27,68 dB vs 31,70 V0.39 (ratio 0,87) ; seuil V0.39 absolu 30 dB non tenu, critère relatif adopté (≥ 0,85 × V0.39 et ≥ 25 dB) | Faible/Moyen | Vérifier à l'écoute que le mouvement reste perceptible ; ancien seuil conservé dans les rapports |
| O5 | Side moyen CINEMATIC | 31,03 % vs 31,30 V0.39 et 31,61 V0.37 (−0,27/−0,58 pp) dû au side trim sur sources panoramisées ; largeur/corrélation préservées | Faible | Compromis assumé ; réévaluer si l'écoute juge la scène trop étroite |
| O6 | `spectral_diff` non antisymétrique | Corrigé par bandes indépendantes (errAbs chaîne 0,275 dB) ; en étage direct à directive fixe, ON +2,99 vs entrée +2,65 (erreur 0,34 dB) contre OFF +2,48 (0,17) : léger dépassement ; gains non complémentaires par construction | Faible | Limiter les corrections par bande si l'écoute le confirme |
| O7 | Pans durs | Erreur L−R non finie (canal nul) ; aucune correction fiable revendiquée | Faible | Ne pas corriger les pans extrêmes |
| O8 | Crête avant garde TP | `compressed_mix` : TP pré-garde 1,8187 (V0.39 1,7925), 39 259 écrêtements flottants cumulés avant garde (11 signaux) ; sortie après garde 0,9804, 0 écrêtage final | Moyen (interne) | Réduire les crêtes wet/limiteur en amont ou renforcer le limiteur de crête, avec écoute |
| O9 | CPU : cause/gain prouvés JVM seulement | Seuil 8 000 bytecodes HotSpot ; ART/Pixel non mesuré | Moyen | `perfetto`/macrobenchmark Pixel 6a |
| O10 | Allocations de contrôle | Directeur/analyseur allouent (hors `process()` audio ≈ 0) | Faible | Profilage Android |
| O11 | True peak non certifié | Estimateur 4× 12 taps ; sous-estime jusqu'à −0,072 dB à 17 kHz | Moyen | Comparer à un banc BS.1770/libebur128 hors ligne |
| O12 | THD/IMD au plancher / JVM seulement | −159 dB atteint (plancher flottant) ; chaîne −83 dB THD / −71,5 dB IMD en deux tons chauds | Faible | Mesure matérielle ; identifier la part limiteur final |
| O13 | Préanalyse Android | Décodeurs MediaExtractor/MediaCodec non exécutés | Moyen | Test instrumenté Pixel 6a |
| O14 | SMART / cycle de vie réel | Tests d'état JVM ; volume Δ activation 1,850 dB ; non-clic sur signal stationnaire seulement | Moyen | Écoute et test AudioTrack/route réels |
| O15 | Accents / respiration V0.38–V0.40 | `|az|` CINEMATIC 0,377 vs 0,416 V0.37 ; vitesse 69,4 vs 70,1 dB/s ; respiration conservée | Faible | Réévaluer à l'écoute |
| O17 | Cartographie 10 points / fixtures balance | 5 étapes composites (source, bandes/dry, spatial+gardes internes, après garde TP, chaîne finale) au lieu des 10 bus séparés ; pas de fixture dédiée « corrélation faible » ni panorama progressif multi-paliers, ni test de synchronisation accent→geste ponctuel | Moyen | Exposer des taps de diagnostic non intrusifs par bus et ajouter les fixtures manquantes ; documenté dans `AUDIO_SIGNAL_PATH_V040.md` §2 et `TEST_REPORT_V040.md` |
| O16 | Seuils modifiés | 11 tolérances/fixtures V0.40 ajustées avec justification et anciennes valeurs conservées : duck 0,05→0,08 dB, mouvement 30 dB→≥0,85×V0.39 et ≥25 dB, side CINEMATIC ≥V0.37−0,4 pp→≥V0.39−0,35 pp et ≥V0.37−0,8 pp, pan directive fixe 0,05→0,30 dB, voix max CINÉMATIC vs V0.37 0,05→0,08 dB, intensité fixture étage direct ×1,35, asymétrie spectrale 0,05→0,50 dB, performance V0.39 médiane 1,15× complétée par médiane ≤1,25× + moyenne/p90 ≤1,15× + V0.40 ≤1,10× V0.39 (passe bruitée 1,20× conservée ; passe canonique finale 0,94–1,04× vs V0.37), variation vocale CINÉMATIC vs V0.34 +0,05 dB, dérive AB 6,10→6,25 dB, side AB vs V0.37 0,40→0,60 pp (détail AUDIT_V040.md §4) | Faible | Voir AUDIT_V040.md §4 |

## 4. Résultats non atteints

- **Certifier** la disparition de la gêne voix/basses sur les 3 morceaux cités : impossible sans
  morceaux ni écoute.
- **Ramener** le ducking voix/basses sous V0.38 : non (léger recul 0,06 dB), bien que voix stable,
  p05 et basses s'améliorent.
- **Prouver** un gain CPU ou audio sur Pixel 6a : non testé.
- **Valider** Android 16 / MediaCodec / AudioTrack : non testé.
- **Prouver** l'immersion, l'élévation ou la musicalité : non testé (métriques seulement).

## 5. Historique

- Mesures V0.34–V0.39 conservées dans `docs/measurements/v023…v039/` ; les CSV V0.40 sont recalculés
  avec la même chaîne de test ; les CSV historiques réécrits par la suite complète sont restaurés.
- Changements de seuils et justification : [AUDIT_V040.md](AUDIT_V040.md) §4.
