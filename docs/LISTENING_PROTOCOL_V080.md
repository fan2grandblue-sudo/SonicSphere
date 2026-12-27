# Protocole d'écoute comparative V0.8

> Objectif : comparer honnêtement les modes et les deux personnalités SMART sur des extraits
> identiques, à niveaux proches, et consigner les défauts. **Ce protocole n'a pas été exécuté**
> dans l'environnement de développement (aucune sortie audio) : il est prêt à être utilisé sur
> Pixel 6a ou tout appareil Android.

## 1. Matériel et préparation

- Appareil : Pixel 6a (ou autre Android 10–15), casque filaire ou Bluetooth **et** haut-parleurs.
- Volume système fixé une fois pour toutes ; volume logiciel Sonic Sphere à 100 % (ne pas
  changer entre les modes comparés).
- Désactiver tout effet système (égaliseur, Dolby Atmos, protection auditive, adaptateur
  Bluetooth LDAC/LC3 si possible pour limiter les variables).
- Installer l'APK v0.8.0-alpha01 et vérifier `sha256sum` (voir README).
- Importer 6 à 8 extraits locaux (WAV/FLAC de préférence) d'environ 60–90 s :
  1. **Calme** (piano, nappe, voix douce) ;
  2. **Acoustique** (guitare/voix, enregistrement naturel) ;
  3. **Pop** produite, voix centrale ;
  4. **Rock** guitares + batterie ;
  5. **Électro** avec basses profondes ;
  6. **Orchestral** (cordes, cuivres, grande dynamique) ;
  7. **Voix très présente** (podcast ou titre vocal a cappella) ;
  8. **Instrumental** (jazz, classique de chambre) ;
  9. **Transition brutale** (silence → drop) et **longue montée progressive** (si disponibles,
  sinon créer avec un morceau électro progressif).
- Optionnel : un second appareil ou une interface pour mesurer le niveau (LUFS/SPL) et vérifier
  que les comparaisons restent dans ±1 dB. À défaut, utiliser le même réglage de volume et
  signaler les écarts perçus.

## 2. Précautions contre le biais de volume

- Un mode plus fort paraît presque toujours « meilleur ». Pour chaque comparaison, ajuster le
  volume logiciel (0–150 %) ou le master Intensity pour égaliser le niveau perçu avant de juger.
- Utiliser **Stereo Reference** pour connaître le niveau de référence non traité.
- Ne juger qu'après au moins 20 s d'écoute par extrait et par mode ; éviter les sessions de plus
  de 30 minutes sans pause auditive.

## 3. Séquences de comparaison

### A. Référence et modes spatiaux
Pour chaque extrait (casque d'abord, puis enceintes si possible) :
1. Original (hors application) → 2. **Stereo Reference** → 3. **3D Spatial** → 4. **4D Motion** →
5. **8D Orbit** → 6. **16D Multilayer** → 7. **360° Immersive**.

Questions :
- Le centre (voix, grosse caisse, basse) reste-t-il stable et à sa place ?
- Le mouvement (4D/8D) est-il musical ou distrayant ? Sur quels titres est-il injustifié ?
- 16D apporte-t-il quelque chose de plus que 8D, sans bouillie ?
- 360° élargit-il sans creuser un trou au centre ni durcir les aigus ?
- Y a-t-il un creux de volume ou un déséquilibre gauche/droite ?

### B. Modes Ambient / Space
1. **Reverb / Room** → 2. **Concert / Live** → 3. **Horizon** → 4. **Ambient / Enveloppant** →
5. **Focus** → 6. **Cinema** → 7. **Gaming** → 8. **Night**.

Questions :
- La réverbération est-elle crédible, ou sonne-t-elle « boîte à chaussures » / métallique ?
- Concert ajoute-t-il de la présence live sans noyer les paroles ?
- Horizon et Ambient sont-ils distincts à l'oreille ?
- Focus aide-t-il la parole sans étouffer la musique ?
- Night réduit-il les écarts sans écraser la musique ? Le plafond 0,85 est-il audible ?

### C. Modes Music
1. **Music** → 2. **Vocal Clarity** → 3. **Instrumental** → 4. **Bass Enhancement** →
5. **Graphic EQ**, **Adaptive Bass**, **Treble**, **Dialogue**, **Crossfeed**, **Widening**
(outils complémentaires).

Questions :
- Music est-il équilibré sur pop/rock/électro ? Le +1,5 dB à 8 kHz est-il agressif sur les
  cymbales ?
- Music et Instrumental sont-ils clairement distincts (coupe 250 Hz + compression) ?
- Instrumental respecte-t-il les transitoires (attaque lente 30 ms) ?
- Vocal améliore-t-il l'intelligibilité sans sifflantes ?
- Bass ajoute-t-il des basses perçues sans distorsion ni masquage de la voix ?
- Crossfeed et Widening : effet sur la largeur et la compatibilité mono ?

### D. Protection
1. **Peak Guard** sur un extrait très fort ou un master saturé, comparé à Stereo Reference :
   le niveau baisse-t-il proprement ? Entend-on de la pompe ou de la distorsion ?
2. **Adaptive**, **Headphone Adapt**, **Custom** : vérifier la bascule casque/haut-parleur pour
   Headphone Adapt, le comportement sur passage faible/fort pour Adaptive.

### E. SMART Balanced vs SMART Immersive
Utiliser des extraits de 60–90 s contenant des transitions (couplet → refrain, montée → climax,
break). Activer SMART depuis l'accueil ou Modes ; vérifier la personnalité affichée :
1. Extraits calmes : **Balanced** doit rester proche de la référence ; **Immersive** peut ouvrir
   légèrement l'espace, sans réverbération envahissante.
2. Extraits énergiques : Immersive peut passer en 360/8D et monter l'intensité ; vérifier que le
   mouvement reste lié à la section et ne devient pas permanent.
3. Break/silence : le mouvement doit se figer ou disparaître, l'intensité baisser doucement.
4. Voix parlée ou chantée stable : Voice Anchor doit limiter le mouvement et la largeur.
5. Écouter 3 minutes d'affilée : noter tout changement de traitement perçu comme frénétique
   (profil, largeur, intensité). Lire ce que l'écran SMART affiche (section estimée, élément
   dominant, « aucune nouvelle intervention ») et comparer avec ce qui est entendu.

## 4. Grille de notation (par extrait et par mode)

Noter de 1 (mauvais) à 5 (excellent), en citant le défaut précis :

| Critère | Note | Commentaire / défaut constaté |
|---|---|---|
| Naturalité du timbre | | |
| Intelligibilité de la voix | | |
| Stabilité du centre | | |
| Qualité de l'espace / profondeur | | |
| Mouvement (si applicable) : musical / distrayant | | |
| Dynamique et transitoires préservés | | |
| Absence de dureté, sifflantes, distorsion | | |
| Absence de saut de volume / pompage | | |
| Équilibre avec le niveau de référence | | |
| Apport perçu vs Stereo Reference | | |

Pour SMART, ajouter :
- nombre de changements de traitement remarqués en 90 s ;
- cohérence entre l'état affiché et le ressenti ;
- qualité des transitions (couplet → refrain, montée → climax, break).

## 5. Défauts à consigner en priorité

- Timbre métallique, sifflantes, voix projetée en arrière ou décentrée.
- Basses qui envahissent tout, pompage, distorsion, saturation.
- Mouvement permanent sur un morceau qui ne le justifie pas.
- Réverbération trop longue ou trop présente (Immersive, Concert, Reverb).
- Changements brusques de volume ou de largeur (surtout SMART).
- Comportement différent entre casque filaire, Bluetooth et haut-parleurs.

## 6. Rapport d'écoute à produire

Remplir un tableau par extrait, joindre les notes, et lister :
1. les modes retenus tels quels ;
2. les modes à retoucher (avec le défaut et l'extrait) ;
3. les combinaisons SMART à ajuster (seuils, plafonds, budgets d'ambiance) ;
4. les défauts matériels / Bluetooth non attribuables à l'application.

Tant que ce protocole n'a pas été exécuté sur un appareil, les modes et SMART restent au statut
**« tests JVM réussis, validation à l'écoute non réalisée »**.
