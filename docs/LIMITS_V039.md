# Limites et défauts ouverts V0.39

## 1. Non vérifié / non testable ici

- **Aucun morceau original** : Grand Blue OP1 (« Grand Blue » de Shōnan no Kaze), Cyberpunk OST
  (« I Really Want to Stay at Your House »), Black Sorrow absents ; toutes les mesures sont
  synthétiques (48 kHz, blocs 256, déterministes). « Hikaru Nara » = Your Lie in April OP1 (corrigé).
- **Aucun Pixel 6a, Android 16, émulateur** : pas d'AudioTrack réel, Bluetooth, route audio, appel,
  arrière-plan, RSS, ART, chauffe, batterie, thermique.
- **Aucune écoute humaine** : « voix derrière les basses », « immersion », « mouvements musicaux » ne
  sont approchés que par métriques ; aucun rendu synthétique ne prouve la perception.
- **Décodeurs Android non exécutés** : MediaExtractor/MediaCodec non validés ; seuls JLayer/JAAD JVM
  le sont. Une compilation réussie n'est pas une validation de décodage.
- **UI non vue** : les états SMART/préanalyse sont vérifiés par états moteur/tests, pas visuellement.
- **Build APK** : vérifie paquet, version, signature, SHA-256 ; ne prouve pas le comportement audio.

## 2. Défauts restant ouverts (classés)

| # | Défaut ouvert | Statut / raison | Impact | Piste future |
|---|---|---|---|---|
| O1 | Voix perçue « derrière les basses » | **Non prouvé résolu** ; duck résiduel −0,33/−0,53/−0,50 dB, corr. limiteur basses −0,09/−0,09/−0,11 ; pas de séparation de sources | Perceptif inconnu | Écoute réelle + séparation de sources ou ducking mieux synchronisé, à valider sur appareil |
| O2 | Limiteur basses : compromis | B (sans limiteur) : basses Δ −0,110 vs −0,283 dB, duck −0,541 vs −0,381 dB, mais garde TP 7,0 % et −1,45 dB vs 0,7 %/−0,15 dB ; test de relaxation rejeté | Moyen | Bande de transition encore à accorder ; impossible à trancher sans écoute |
| O3 | Équilibre stéréo : errAbs A/B > V0.37 | V0.39 0,521/0,566/0,638 vs V0.37 0,486/0,521/0,541 | Moyen | La régression de balance V0.38 n'est pas entièrement rattrapée |
| O4 | DREAMSCAPE biais signé centré | −0,695 dB (V0.38 −0,380) dû au τ ralenti ; errAbs centré amélioré 1,395→1,312 | Faible | Ajuster le gate centré/mouvement après écoute |
| O5 | Asymétrie pan droite | À directive fixe, pan_left err 0,53 dB vs pan_right 3,37 dB ; V0.38 identique ; préexistant | Moyen | Audit du DSP stéréo asymétrique (wet/filtres) ; hors périmètre sûr sans écoute |
| O6 | `spectral_diff` non antisymétrique | Corrigé par bandes (L +0,28 dB, R −0,87 dB) ; comportement attendu mais non idéal | Faible | Limiter les corrections par bande si écoutes le confirment |
| O7 | Dérive calm_piano/DREAM | −6,02 dB (limite 6,00 historique → 6,10) ; voice_only/DREAM 0,72→1,11 | Faible | Mouvement DREAM intentionnel accru en V0.38 ; à réévaluer en écoute |
| O8 | CPU : cause prouvée JVM seulement | Seuil 8 000 bytecodes HotSpot ; ART/Pixel non mesuré ; chaîne de test 4,31–4,61 Mo/s de contrôle | Moyen (perf mobile inconnue) | Mesure `perfetto`/macrobenchmark sur Pixel 6a |
| O9 | Allocations de contrôle | ~4,6 Mo/s dans le directeur/analyseur (hors `process()` audio direct ≈ 0) | Faible | Réduire les allocations de contrôle si un profileur Android le confirme |
| O10 | Vrai pic non certifié | Estimateur 4× 12 taps ; sous-estime jusqu'à −0,072 dB à 17 kHz vs 16× sinc ; crête échantillonnée sous-estime jusqu'à 0,072 dB | Moyen | Comparer à un vrai banc BS.1770/libebur128 hors ligne |
| O11 | THD/IMD au plancher / JVM seulement | Valeurs parfois −159 dB (plancher flottant) ; pas de mesure Android | Faible (mesure) | Mesure matérielle si disponible |
| O12 | Distorsion chaîne | THD −83 dB, IMD −71,6 dB en deux tons chauds : faibles mais non nulles | Faible | Identifier la contribution limiteur final vs gains |
| O13 | Préanalyse Android | Décodeurs MediaExtractor/MediaCodec non exécutés | Moyen | Test instrumenté sur Pixel 6a |
| O14 | SMART / cycle de vie réel | Tests d'état JVM ; volume Δ activation 1,850 dB ; non-clic sur signal stationnaire seulement | Moyen | Écoute et test AudioTrack/route réels |
| O15 | Accents/respiration | `|az|` et vitesse CINEMATIC sous V0.37 (choix V0.38) | Faible | Réévaluer avec écoute |
| O16 | Limites de bancs | Bancs JVM partagés (bruit ±1,5 % en ablation) ; seuils V0.39 nouveaux, un seuil A/B étendu (6,00→6,10) tracé | Faible | Conserver l'historique, ne pas sur-ajuster |

## 3. Résultats non atteints

- **Certifier** la disparition de la gêne voix/basses sur les 3 morceaux cités : impossible sans les
  morceaux ni écoute.
- **Ramener** l'errAbs de balance sous V0.37 : partiel (amélioré vs V0.38, pas vs V0.37).
- **Prouver** un gain CPU sur Pixel 6a : non testé (seule la cause HotSpot est prouvée en JVM).
- **Valider** Android 16 / MediaCodec / AudioTrack : non testé.
- **Prouver** l'immersion ou la musicalité : non testé (métriques seulement).

## 4. Hypothèses explicitement non confirmées

- Le split de méthodes aiderait aussi ART sur Pixel : **hypothèse** non testée.
- La relaxation du τ en DREAM améliorerait le ressenti : **hypothèse** non testée (mesures partagées).
- Le limiteur basses à 13–15 % serait perceptible ou non : **hypothèse** non testée à l'écoute.
- Une séparation de sources apporterait un gain audible : **hypothèse** non testée.

## 5. Historique

- Mesures V0.34–V0.38 conservées dans `docs/measurements/v023…v038/` ; les CSV V0.39 sont recalculés
  avec la même chaîne de test ; les CSV historiques régénérés par la suite complète sont restaurés.
- Seuil A/B dérive 6,00 → 6,10 dB et tolérances de tests nouveaux : détail et justification dans
  [AUDIT_V039.md](AUDIT_V039.md) §4.
