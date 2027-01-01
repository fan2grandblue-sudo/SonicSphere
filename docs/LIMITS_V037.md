# Limites V0.37

## 1. Ce qui n'a pas pu être vérifié

- **Aucun morceau original** : Grand Blue OP1 et Cyberpunk OST ne sont pas présents dans
  l'environnement de travail. Toutes les mesures viennent de signaux synthétiques (déterministes,
  48 kHz, blocs 256). Aucune conclusion ne peut être tirée sur le rendu exact de ces morceaux.
- **Aucun Pixel 6a, aucun Android 16, aucun émulateur** : pas de mesure AudioTrack réelle, pas de
  latence Bluetooth, pas de RSS Android, pas de profileur ART/GPU, pas de test de chauffe.
- **Aucune écoute réelle** (casque, enceinte, téléphone) : les qualificatifs « voix derrière les
  basses », « spatialisation faible » ou « mouvements faibles » sont approchés par des métriques
  (stabilité voix, Δ basses, excursion, side, azimut) et non validés à l'oreille.
- Le build APK et les tests JVM vérifient l'intégrité du paquet et la non-régression code, pas le
  rendu sonore sur appareil.

## 2. Limites techniques connues

1. **Marge de crête vraie réduite** : le plafond d'étage V0.37 est passé de 0,950 (V0.36) à 0,975
   pour réduire la sollicitation de la garde TP. La crête vraie estimée max mesurée est 0,9803 en
   A/B et 0,9751 sur le banc Peak Guard : sous 1,0 et sans hard clip, mais avec ~2 % de marge au
   lieu de ~5 %. Le limiteur final moteur reste à 0,97 (GR max 0,035 dB en A/B).
2. **Biais centré DIRECTOR** : 0,570 dB en V0.37 contre 0,478 dB en V0.36 et 0,556 dB en V0.35 ;
   la borne du test est 0,576 dB. CINEMATIC : 0,330 dB contre 0,304 dB en V0.36. Le servo
   d'équilibre reste borné à 2,4 dB et toujours actif.
3. **Erreur absolue statique DIRECTOR/CINEMATIC** : 1,232 / 1,238 dB en V0.37 contre 1,060 /
   1,201 dB en V0.36 (mais sous V0.35 : 1,269 / 1,251 dB).
4. **Basses légèrement moins conservées que V0.36** : Δ basses A/B −0,130 / −0,078 / −0,053 dB
   contre −0,064 / −0,021 / −0,014 dB en V0.36 (mais meilleures que V0.34 : −0,216 dB). Sur les
   mixes très compressés, le limiteur basses peut réduire davantage (banc V0.37 : cas
   `compressed_mix` proche du plancher, limiteur basses actif 56 % sur `voice_sustained_bass`).
5. **Voix CINEMATIC/DREAMSCAPE** : variation max hors démarrage 3,03 / 3,26 dB contre 2,85 / 3,20
   en V0.36 (mais ≤ V0.34 : 3,07 / 3,40). La voix n'est plus duckée par la garde TP.
6. **Pans durs** : l'ambiance wet remplit le canal opposé ; la balance de sortie tombe à ~16–21 dB
   (contre ~160 dB en entrée), comme en V0.36. Le pan est conservé en signe et forte latéralisation,
   pas en rapport dB absolu.
7. **CPU** : 23–27× temps réel en JVM desktop selon la charge (pire item 14,1× en suite complète).
   Rapport V0.37/V0.36 en temps thread CPU : 0,823× en suite complète (0,768–0,920×), 0,927–1,047×
   en passages isolés ; la VM partagée et la fréquence CPU variable expliquent l'écart. Aucune
   mesure Android ; marge mobile théorique seulement. Mémoire : tas JVM 206,9 → 241,2 Mo en suite
   complète, 47,5 → 43,8 Mo en isolé.
8. **Crossfade d'activation** : 30 ms de mélange direct/traité avec retard 199 échantillons non
   validé à l'écoute ; le test de non-clic utilise un signal stationnaire.
9. **Démarrage** : la latence incompressible du pipeline est 263 échantillons = 5,479 ms
   (look-ahead rest/basses 64 + garde TP 135 + limiteur moteur 64) ; les 5,479 ms de pré-roll au
   premier démarrage sont normaux mais ne sont pas une latence Android complète.
10. **DIRECTOR** : excursion panoramique 6,82 dB contre 6,88 dB en V0.35 (−0,8 %) ; compromis
    assumé pour le biais centré.
11. **Bancs** : les valeurs historiques V0.34–V0.36 des CSV V0.37 sont recalculées avec les mêmes
    signaux et chaînes de test ; de petites différences avec les rapports V0.35/V0.36 peuvent
    exister si les bancs de l'époque avaient des signaux différents.
12. **Test `V037BalanceStagesTest`** : l'assertion de mouvement ne s'applique qu'aux signaux doux
    (ratio ≥ 0,85) ; les pans durs sont vérifiés en signe/latéralisation/V0.36 ±1,5 dB, pas en
    excursion brute.
