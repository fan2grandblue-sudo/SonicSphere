# Limites restantes v0.30

## Validation
- Aucune écoute humaine : les trois modes, la reverb, les gestes rapides et la voix ne sont **pas
  validés à l'oreille**. Les mesures JVM ne remplacent pas une écoute.
- Aucun test Pixel 6a / Android 16, aucun émulateur, aucun test instrumenté, UI non vue,
  `lintDebug` non relancé. CPU/RSS/latence réels inconnus (seuls des chiffres JVM desktop existent).
- Morceaux commerciaux « I Really Want to Stay at Your House », « Hikaru Nara » (Your Lie in April OP1), « Grand Blue » de Shōnan no Kaze (Grand Blue OP1), « Black Sorrow »
  non testés (non disponibles). Les extraits réels libres et signaux synthétiques ne les remplacent pas.
- Aucun test YouTube ni Musicolet ; la capture externe réelle et sa latence/position ne sont pas
  vérifiées.

## Audio
- Masters déjà saturés/brickwallés : GR limiteur jusqu'à 6,6 dB, voix p05 jusqu'à −5,8 dB et
  oscillations de voix ~245/min, couplage voix/basses résiduel jusqu'à −0,84. La protection empêche
  l'écrêtage mais ne peut pas restaurer une dynamique absente de la source.
- Voix tenue synthétique : les gestes plus rapides de v0.30 augmentent les pas de voix (≈ 2,1 dB moyen,
  max ~2,9 dB, oscillations ~205/min) ; p05 voix ≈ −0,2 dB. À vérifier à l'écoute.
- Interaction reverb/mix : sur `structured_track`, reverb ON porte les pas de voix à 5,35 dB contre
  2,71 OFF ; sur `hot_bass_voice`, couplage −0,35 ON vs −0,25 OFF. Atténué mais non nul.
- Aucune impression de hauteur réelle / Dolby Atmos : HRTF paramétrique du projet uniquement.
  « Immersive 360 » n'est pas certifié Dolby.
- Sources déjà larges : largeur/side boost réduits ; l'azimut/air restent actifs.
- CINÉMATIQUE vs DREAMSCAPE : différences plus fines (side +0,55 dB, reverb −1,3 dB, air, durées) ;
  différenciation à confirmer à l'écoute.

## Intelligence musicale
- Heuristiques non entraînées ; probabilités = cohérence interne, non calibrées ; pas de précision
  chiffrée sur de vraies chansons.
- Biais `INTRO` sur extraits < 14 s ; `fast_percussion` 100 % UNKNOWN ; abstention parfois lente.
- Émotions (mélancolie/nostalgie/rêveuse) sans modèle de hauteur/mode, explicitement peu fiables.
- Synthés, cordes, guitares, pianos : indéterminés (pas de séparation de sources).
- Aucun modèle embarqué (décision justifiée dans `docs/OPEN_SOURCE_MUSIC_AI_V030.md`) ; aucune
  vérification en ligne des dépôts/licences pendant cette session.

## Spatial Score et connaissances
- Pré-analyse limitée aux WAV accessibles (`file://`/`content://`), pas de MP3/FLAC/OGG/AAC complet.
- Aucun score pré-calculé pour YouTube/Musicolet : temps réel seulement.
- Enrichissement documentaire externe (Google) : non branché, aucune permission INTERNET, cache local
  seulement ; politique testée mais aucun fournisseur réel connecté.

## Livraison
- APK Release signé localement (pas de secrets de signature dans GitHub Actions).
- PR GitHub probablement refusée (jeton sans `pull_requests: write`, 403 constaté en v0.29) →
  intégration documentée par merge `--no-ff` sur `main` si nécessaire.
