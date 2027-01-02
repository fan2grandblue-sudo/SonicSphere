# Limites de validation — V0.42.0-alpha01

## Ce qui n'a pas été fait / ne peut pas être affirmé

1. **Aucun appareil physique** : pas de Pixel 6a, pas d'Android 16, pas d'émulateur, pas d'AudioTrack /
   AAudio réel, pas de mesure ART. Toutes les mesures CPU, mémoire et latence sont **JVM desktop**
   (HotSpot OpenJDK 17) ; elles ne doivent pas être présentées comme des performances Pixel 6a.
2. **Aucune écoute humaine** : aucun test perceptif de focus, d'immersion, de naturel vocal, de
   pompage ou de musicalité. Un test vert ou une métrique stable ne prouve pas une bonne perception.
3. **Aucun morceau musical réel** : uniquement des signaux synthétiques (dont WAV/MP3/M4A générés
   par les tests). Les morceaux cités (Grand Blue OP1, Cyberpunk OST, etc.) n'étaient pas disponibles.
4. **Pas de séparation de sources** : les couches « voix » et « basses » sont des bandes du mix
   (splits fréquentiels + copies spatialisées), pas des stems isolés. Aucune séparation n'est revendiquée.
5. **Garde true-peak non certifiée ITU-R BS.1770** : estimateur 4× 12 taps, erreur mesurée −0,072 dB
   à 17 kHz, −0,007 dB à 11,3 kHz ; la référence 16× sinc n'est pas un instrument certifié non plus.
   Aucune conformité ITU officielle.
6. **Préanalyse limitée** : WAV/MP3/M4A synthétiques, cache/invalidation/cache legacy/ALAC corrompu/
   annulation testés ; fichiers réels corrompus, très longs, métadonnées variées non couverts.
7. **Cycle de vie mobile non testé** : perte de capture, routage Bluetooth/casque, appels,
   interruptions, verrouillage écran, changement de piste simultané à la préanalyse ne sont pas
   instrumentables sans appareil. Les tests JVM couvrent démarrage, activation en cours de lecture,
   pause/reprise, modes, changement de source, seek, fallback de score.
8. **Interface** : aucun test visuel/UI ; pas de refonte UI en V0.42.
9. **Latence réelle** : latence de chaîne DSP JVM mesurée (263 échantillons = 5,479 ms à 48 kHz) ;
   latence de sortie AudioTrack et latence perçue non mesurées.
10. **HRTF** : modèle paramétrique « lite », pas de HRTF mesuré, pas de validation binaurale.
11. **CI GitHub** : la CI Android était en échec sur `main` avant V0.42 (OOM de compilation, voir
    `AUDIT_V042.md` A3). Le heap Gradle/Kotlin est corrigé dans `gradle.properties` (poussé), mais
    le **timeout 90 min n'a pas pu être appliqué** : le PAT n'a pas le scope `workflow` (push git
    rejeté, API GitHub 403) ; `.github/workflows/android-ci.yml` reste à 40 min. La suite complète
    JVM mesurée ici dure 42 min 07 s (2 forks) : la CI peut donc dépasser 40 min. À corriger via
    l'UI GitHub ou un jeton avec scope `workflow`. Le résultat du workflow après poussée sur `main`
    reste à vérifier dans l'onglet Actions (`Android CI`). Le workflow `Android Release` ne
    reconstruit pas l'APK tant que les 4 secrets de signature ne sont pas configurés (l'APK publié
    est construit localement).

## Résultats négatifs et régressions mesurés

- **Spatialisation — régression de largeur et de mouvement** : après retrait du side lift wet
  (qui dégradait la voix), V0.42 mesure pan 8,82/12,23/12,32 dB, vitesse 59,38/68,79/70,93 dB/s,
  side 16,59/26,19/28,18 %, side excursion 26,90/44,17/45,81 %, width excursion
  27,23/45,07/46,95 % (DIR/CINE/DREAM). **11 bornes historiques pré-enregistrées ne sont pas
  tenues** (5 DIRECTOR, 3 CINEMATIC, 3 DREAMSCAPE ; détails dans `SPATIALIZATION_V042.md`) ;
  `V042SpatialTest` reste en échec (aucun seuil élargi, aucun paramètre remonté pour le chiffre).
  Les identités des 3 modes, les gestes (5,88/9,75/6,75) et pan/vitesse CINE/DREAM au-dessus de
  V0.37 sont conservés ; DIRECTOR est sous V0.37/V0.40/V0.41 en pan, vitesse et largeur.
- **Voix/basses — ducking moyen en régression** : −0,455/−0,657/−0,545 dB contre −0,434/−0,584/−0,504
  V0.41. L'assertion pré-enregistrée `ducking ≥ V0.41 − 0,012 dB` **échoue** (`V042BassVocalTest`,
  4 autres tests de la classe passent ; seuil non élargi). Stabilité vocale (step
  1,766/2,249/2,765 dB) et énergie des basses (−0,178/−0,206/−0,179 dB) améliorées vs V0.41 et,
  pour le step, meilleures que V0.40. `compressed_mix` : voix −3,83/−3,90/−4,15 dB sous garde TP,
  TP 0,9796, 0 clip.
- **A/B 16 matériaux — dérive d'un cas** : `melancholic_nocturne/DREAMSCAPE` mesure
  `balance_drift_db = 7,73 dB` > borne pré-enregistrée 7,00 dB, d'où l'échec de
  `V042AbComparisonTest` (1 test). Ce n'est pas un biais moteur : `balance_err_bias_db = −0,08 dB`
  (entrée 1,19 dB, sortie 0,01 dB) et `balance_move_mean = 0,64` ; la dérive première/dernière
  seconde est dominée par le mouvement volontaire C de DREAMSCAPE. Moyenne |drift| V0.42
  0,724/1,059/1,671 dB (V0.41 0,900/1,101/1,677 ; V0.37 0,788/0,796/0,754). Seuil non élargi.
- **Bruit de phase transitoire du moteur spatial** : pire fenêtre 250 ms de |B| gelé = 3,623 dB
  (`sudden_transitions/DIRECTOR`), identique V0.41 (3,623) et proche V0.37 (3,855) ; non corrigé.
- **B fenêtre moyenne** : +0,006 à +0,011 dB vs V0.41 ; B signé gelé ≤ 0,005 dB.
- **`rest_err_max`** : 1,549 dB sur une fenêtre « calme » d'`electronic_dense/CINEMATIC` (V0.41
  2,779 ; V0.37 2,480 ; C résiduel ≤ 0,12 rad + wet de base) ; moyenne par mode 0,209/0,442/0
  contre 0,302/0,732/0 V0.41 (améliorée).
- **Échecs de tests V0.42 (seuils pré-enregistrés non élargis)** : `V042FocusAbcTest` (pan
  DIRECTOR 7,01 < 7,29 ; C DIRECTOR 0,916 < 0,940 ; latéralité 17,6/22,6/23,6 % sous 90 % de V0.40),
  `V042SpatialTest` (11 bornes), `V042BassVocalTest` (ducking), `V042AbComparisonTest` (drift
  `melancholic_nocturne/DREAM` 7,73 > 7,00, biais moteur −0,08 dB).
- **Voix/basses** : voir `BASS_VOCAL_V042.md` pour les valeurs finales (variation vocale, ducking,
  basses, `compressed_mix`). Les protections restent actives : aucune réduction globale des basses,
  aucun boost vocal, aucun élargissement du mix entier. Le p05 CINEMATIC (−0,101 dB) est négatif
  (V0.41 +0,023, V0.40 −0,020).
- **Distorsion chaîne complète** : l'IMD de chaîne dépend des gestes réels du directeur (modulation
  de gain) ; voir `PROTECTION_V042.md` et `distortion_v042.csv` pour les valeurs V0.40/V0.41/V0.42.
- **`V036Chain` true peak** : le 1,0184/1,0238 historique est un artefact de zéro-remplissage de fin
  de buffer (263 échantillons) ; sur l'intérieur valide, V0.42 = 0,97139 (référence 16× sinc
  0,97131), crête échantillonnée 0,96981, pré-limiteur 0,97890, GR limiteur 0,081 dB. Aucune
  protection ajoutée après la garde.
- **Dette technique** : `MusicSpatialStageV042.kt` ≈ 2 080 lignes, duplication V0.37–V0.42, copies
  `SpatialEngineV042`/`StereoBalanceV042` identiques DSP ; pas de refonte d'architecture en V0.42.

## Ce qui reste à vérifier sur appareil / à l'écoute

- Écoute comparative V0.41 vs V0.42 sur vrais morceaux (focus, voix, basses, largeur, mouvements),
  surtout DIRECTOR largeur et DREAMSCAPE mouvement.
- Stabilité ART/CPU/mémoire sur Pixel 6a, pire cas thermique, latence AudioTrack.
- Cycle de vie réel (Bluetooth, appels, perte de focus, changement de piste, seek, préanalyse).
- Validation ITU-R BS.1770 si une conformité true-peak est exigée.
- Séparation de sources réelle : hors périmètre temps réel (`OPEN_SOURCE_RESEARCH_V042.md`).
- Vérifier le run `Android CI` après poussée sur `main` (heap 3 Go ; timeout workflow resté à 40 min, à modifier via l'UI GitHub).
