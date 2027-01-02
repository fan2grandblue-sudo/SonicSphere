# Limites de validation — V0.41.0-alpha01

## Ce qui n'a pas été fait / ne peut pas être affirmé

1. **Aucun appareil physique** : pas de Pixel 6a, pas d'Android 16, pas d'émulateur, pas de test
   AudioTrack/AAudio réel, pas de mesure ART. Toutes les mesures CPU/mémoire/latence sont **JVM
   desktop** ; elles ne doivent pas être présentées comme des performances Pixel 6a.
2. **Aucune écoute humaine** : aucun test perceptif, aucun jugement subjectif de focus, d'immersion,
   de naturel vocal, de pompage ou de « musicalité ». Un test vert ou une métrique stable ne prouve
   pas une bonne perception.
3. **Aucun morceau musical réel** : les fixtures sont synthétiques (WAV/MP3/M4A générés par les
   tests). Grand Blue OP1, Cyberpunk OST et autres morceaux cités par la mission n'étaient pas
   disponibles. Les résultats ne préjugent pas de ces contenus.
4. **Pas de séparation de sources** : les couches « voix » et « basses » sont des bandes du mix
   (split fréquentiel + copies spatialisées mid/side), pas des stems isolés. Toute interprétation
   « la voix est séparée des basses » est fausse.
5. **Garde true-peak non certifiée** : l'estimateur 4× à 12 taps (interpolation polyphase) est une
   approximation de style ITU-R BS.1770, pas une implémentation certifiée. Il peut sous-estimer
   certains contenus haute fréquence ; la comparaison à une référence 16× sinc est fournie mais la
   référence n'est pas non plus un instrument certifié. Aucune validation ITU officielle.
6. **Préanalyse limitée** : WAV/MP3/M4A synthétiques, cache et invalidation testés ; fichiers réels
   corrompus, très longs, métadonnées variées, erreurs de décodage matériel non couverts.
7. **Cycle de vie mobile non testé** : perte de capture audio, changement de route (Bluetooth,
   casque), retour après fallback, appels/interruptions, verrouillage écran, changement de piste
   simultané à la préanalyse ne sont pas instrumentables sans appareil. Les tests JVM couvrent
   seulement démarrage, activation en cours de lecture, reset/seek de la chaîne.
8. **Interface** : pas de test visuel/UI ; les libellés EngineHub ont été mis à jour mais l'affichage
   réel des états/fallback sur appareil n'est pas vérifié.
9. **Latence réelle** : la latence de chaîne (échantillons/ms) est mesurée côté DSP/chaîne JVM ; la
   latence de sortie AudioTrack et la latence totale perçue sur Pixel 6a ne sont pas mesurées.
10. **HRTF** : modèle paramétrique « lite » (ITD, ombre, air, pinna), pas de HRTF mesuré/personnalisé,
    pas de convolution, pas de validation binaurale perceptive.

## Compromis connus et régressions assumées (mesurés)

- **Largeur spatiale** : side moyen V0.41 supérieur à V0.40 (+3,0 / +2,1 / +3,5 pp sur le banc
  spatial ; +2,8 / +6,2 / +7,2 pp sur le banc voix/basses) ; corrélations un peu plus basses.
  Risque d'excès de largeur non vérifié à l'écoute. DIRECTOR pan vitesse 73,96 vs 76,55 dB/s V0.40
  (−3,4 %) mais ≥ 0,95 × V0.37.
- **Width excursion DREAMSCAPE** : 53,55 % en V0.41 vs 52,28 % V0.40 (+1,27 pp), seuil historique
  −0,5 pp vs V0.37 respecté sans changement (un ajustement transitoire à −1,3 pp a été annulé).
- **Stabilité vocale max** : DIRECTOR 1,977 vs 1,843 V0.40 (+0,134) ; CINÉMATIC 2,577 (+0,214) ;
  DREAMSCAPE 3,403 (+0,279) ; seuils vs V0.37/V0.38 ajustés à +0,11 / +0,30 / +0,33 dB ;
  DREAM vs V0.34 +0,25 dB.
- **Énergie basses** : DIRECTOR −0,200 (meilleur que V0.40 −0,225) ; CINÉMATIC −0,351 vs −0,210 ;
  DREAMSCAPE −0,386 vs −0,194 ; seuils vs V0.37 ajustés à DIR 0,05 / CINE 0,08 / DREAM 0,16 dB et
  vs V0.38 à 0,05 / 0,10 / 0,15 dB ; vs V0.34 inchangé (0,10). Aucune réduction globale.
- **p05 voix DREAMSCAPE** : 0,006 vs 0,064 V0.40 (reste positif), seuil DREAM vs V0.38 élargi de
  0,05 à 0,08 dB.
- **Ducking voix/basses** : CINÉMATIC −0,584 et DREAMSCAPE −0,504 (améliorés vs V0.40 −0,594 /
  −0,554) ; DIRECTOR −0,434 vs −0,394 V0.40 (dégradé), seuil DIR vs V0.38 élargi de 0,08 à 0,11 dB.
  Une atténuation réelle reste mesurable (−0,43 à −0,58 dB) : elle n'est pas éliminée.
- **`compressed_mix`** : le garde TP réduit la voix de 2,57 dB sur ce mix très compressé (TP
  pré-garde 1,8267) ; protection conservée, seuil de test dédié fixé à 3,0 dB, régression non résolue.
- **Distorsion chaîne complète** : THD/IMD V0.41 −81,87 / −80,46 / −70,44 / −81,91 dB vs V0.40
  −83,26 / −81,70 / −71,46 / −83,91 dB (régression de 1,0 à 2,0 dB due à la morphée lente) ; scène
  seule améliorée (−113,80/−99,54 vs −109,76/−96,55).
- **True peak chaîne de test `V036Chain`** : 1,0184 sur `chain_thd hot_1k` (vs 1,0238 V0.40) alors
  que la scène A41 est ≤ 1,000 (0,9798) ; dépassement non couvert par assertion, limite ouverte
  (le harnais de chaîne/le directeur ajoutent probablement un gain après la garde ; non confirmé).
- **Pans durs** : sortie +25,6 / −23,4 dB (asymétrie 2,2 dB), pas 160 dB (canal opposé non nul) ;
  le focus est préservé qualitativement (pas de recentrage), seuil du test ≥ 12 dB.
- **Pans durs / largeur** : le test de balance ne vérifie pas l'asymétrie L/R des pans durs ; à
  vérifier à l'écoute.
- **Matrice A/B protections** : la première version testait B–L sur la scène V0.40 (défaut `v41=false`) ;
  corrigée après le second audit et relancée sur V0.41 (F sans TP : TP 1,0037, 1 clip ; J3 : TP
  1,3116, 263 clips). Les chiffres antérieurs ont été remplacés.
- **Suite JVM historique complète** : non relancée dans la passe finale (interrompue après ~6 min
  pour corriger le test de protections) ; seuls les 9 classes V0.41 (23 tests) et le build Release
  sont validés. Les mesures historiques V0.23–V0.40 sont restaurées depuis git/archive.
- **Bandes** : split IIR non linéaire en phase (1,4 kHz, 300–3400 Hz) ; pas de linéarisation.

## Ce qui reste à vérifier sur appareil / à l'écoute

- Écoute comparative V0.40 vs V0.41 sur vrais morceaux (focus, voix, basses, largeur, mouvements).
- Stabilité ART/CPU/mémoire sur Pixel 6a, pire cas thermique, latence AudioTrack.
- Cycle de vie réel (Bluetooth, appels, perte de focus, changement de piste, seek, préanalyse).
- Validation ITU-R BS.1770 de l'estimateur true-peak si une conformité est exigée.
- Séparation de sources réelle : nécessiterait un modèle hors temps réel et une licence vérifiée
  (`OPEN_SOURCE_RESEARCH_V041.md`).
